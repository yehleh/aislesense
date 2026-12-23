package com.yehleh.aislesense.feature.scan

import android.content.Context
import android.net.Uri
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.yehleh.aislesense.data.normalize.ItemNameNormalizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import java.io.IOException
import javax.inject.Inject

data class GeminiConfig(
    /** Tried in order; the next one is used when a model is overloaded, rate limited or times out. */
    val models: List<String>,
    /** A healthy model reads a list in a few seconds; past this, try the next model instead of waiting. */
    val callTimeoutMs: Long = 30_000L,
)

/** Abstraction over the Firebase AI call so fallback and error handling stay unit-testable. */
internal fun interface ModelRunner {
    suspend fun generate(modelName: String, prompt: String, jpegs: List<ByteArray>, sectionNames: List<String>): String
}

/** Reads shopping list photos with Gemini via Firebase AI Logic (structured JSON output). */
class GeminiListImageParser internal constructor(
    private val configured: () -> Boolean,
    private val config: GeminiConfig,
    private val images: ImagePreprocessor,
    private val runner: ModelRunner,
) : ListImageParser {

    @Inject constructor(
        @ApplicationContext context: Context,
        config: GeminiConfig,
        images: ImagePreprocessor,
    ) : this(
        configured = { FirebaseApp.getApps(context).isNotEmpty() },
        config = config,
        images = images,
        runner = FirebaseModelRunner,
    )

    override val isConfigured: Boolean get() = configured()

    override suspend fun parse(images: List<Uri>, sectionNames: List<String>): Result<List<ParsedItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!isConfigured) throw ScanException.NotConfigured()
                val jpegs = images.map { this@GeminiListImageParser.images.toJpeg(it) ?: throw ScanException.UnreadableImage() }
                val prompt = GeminiProtocol.prompt(sectionNames)
                GeminiProtocol.parseItems(generateWithFallback(prompt, jpegs, sectionNames))
            }
        }

    private suspend fun generateWithFallback(prompt: String, jpegs: List<ByteArray>, sectionNames: List<String>): String {
        var lastError: ScanException? = null
        for (model in config.models) {
            try {
                return withTimeout(config.callTimeoutMs) {
                    runner.generate(model, prompt, jpegs, sectionNames)
                }
            } catch (e: TimeoutCancellationException) {
                lastError = ScanException.Busy(e)
            } catch (e: ScanException) {
                if (!e.isTransient) throw e
                lastError = e
            }
        }
        throw lastError ?: ScanException.Api("No Gemini model is configured.")
    }
}

private object FirebaseModelRunner : ModelRunner {
    override suspend fun generate(
        modelName: String,
        prompt: String,
        jpegs: List<ByteArray>,
        sectionNames: List<String>,
    ): String {
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0f
                responseMimeType = "application/json"
                responseSchema = GeminiProtocol.responseSchema(sectionNames)
            },
        )
        val input = content {
            text(prompt)
            jpegs.forEach { inlineData(it, "image/jpeg") }
        }
        val response = try {
            model.generateContent(input)
        } catch (e: QuotaExceededException) {
            throw ScanException.RateLimited()
        } catch (e: RequestTimeoutException) {
            throw ScanException.Busy(e)
        } catch (e: ServerException) {
            throw ScanException.Busy(e)
        } catch (e: PromptBlockedException) {
            val reason = e.response?.promptFeedback?.blockReason?.name
            throw ScanException.Api(if (reason != null) "The photos were rejected ($reason)." else "The photos were rejected.")
        } catch (e: ResponseStoppedException) {
            throw ScanException.Api(e.message ?: "No answer came back. Try again.")
        } catch (e: FirebaseAIException) {
            if (e.cause is IOException) throw ScanException.Network(e.cause!!)
            throw ScanException.Api(e.message ?: "Request failed.")
        } catch (e: IOException) {
            throw ScanException.Network(e)
        }
        return response.text?.takeIf { it.isNotBlank() }
            ?: throw ScanException.Api("No answer came back. Try again.")
    }
}

/** Prompt, schema and response parsing, kept free of Android types so they can be unit tested. */
internal object GeminiProtocol {
    private val json = Json { ignoreUnknownKeys = true }

    fun prompt(sectionNames: List<String>) = """
        These photos show a shopping list, usually handwritten. Several photos may show different parts of the
        same list or different lists. Extract every item to buy.
        - Correct obvious spelling mistakes and expand abbreviations, but keep the item the writer meant.
        - Capitalize the item name naturally (e.g. "Eggs", "Whole milk", "Paper towels").
        - Put any amount or size written next to the item in "quantity" (e.g. "2", "1 lb", "2 gallons"); otherwise omit it.
        - Skip crossed-out items, headings, dates and doodles.
        - List an item only once even if it appears in several photos.
        - Choose the best grocery store section for each item from: ${sectionNames.joinToString(", ")}.
        If there is no shopping list in the photos, return an empty array.
    """.trimIndent()

    fun responseSchema(sectionNames: List<String>): Schema {
        val sectionSchema = if (sectionNames.isNotEmpty()) Schema.enumeration(sectionNames) else Schema.string()
        return Schema.array(
            items = Schema.obj(
                properties = mapOf(
                    "name" to Schema.string(),
                    "quantity" to Schema.string(),
                    "section" to sectionSchema,
                ),
                optionalProperties = listOf("quantity", "section"),
            ),
        )
    }

    fun parseItems(text: String): List<ParsedItem> {
        if (text.isBlank()) throw ScanException.Api("No answer came back. Try again.")
        val items = json.parseToJsonElement(text).jsonArray.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj.string("name")?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            ParsedItem(
                name = name,
                quantity = obj.string("quantity")?.trim()?.ifEmpty { null },
                suggestedSection = obj.string("section"),
            )
        }
        // The model is asked to dedupe, but enforce it with the same key the catalog uses.
        return items.distinctBy { ItemNameNormalizer.normalize(it.name) }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
