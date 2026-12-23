package com.yehleh.aislesense.feature.scan

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeminiProtocolTest {

    @Test fun `prompt names the app's sections and schema constrains section enum`() {
        val sections = listOf("Dairy", "Produce")
        assertTrue(GeminiProtocol.prompt(sections).contains("Dairy, Produce"))
        val schema = GeminiProtocol.responseSchema(sections)
        assertEquals(sections, schema.items?.properties?.get("section")?.enum)
    }

    @Test fun `response is parsed, trimmed and deduplicated`() {
        val items = GeminiProtocol.parseItems(
            """[{"name":"Eggs","quantity":"12","section":"Dairy"},{"name":" egg "},{"name":"Bread","quantity":""},{"name":""}]""",
        )
        assertEquals(
            listOf(ParsedItem("Eggs", "12", "Dairy"), ParsedItem("Bread", null, null)),
            items,
        )
    }

    @Test fun `blank response is reported`() {
        val e = runCatching { GeminiProtocol.parseItems("   ") }.exceptionOrNull()
        assertTrue(e is ScanException.Api)
    }

    private fun parser(
        models: List<String>,
        configured: Boolean = true,
        callTimeoutMs: Long = 30_000L,
        runner: ModelRunner,
    ) = GeminiListImageParser(
        configured = { configured },
        config = GeminiConfig(models = models, callTimeoutMs = callTimeoutMs),
        images = ImagePreprocessor(ApplicationProvider.getApplicationContext<Context>()),
        runner = runner,
    )

    @Test fun `request goes to the first model and stops on success`() = runTest {
        val tried = mutableListOf<String>()
        val p = parser(listOf("lite", "backup")) { model, _, _, _ ->
            tried += model
            """[{"name":"Milk"}]"""
        }
        assertEquals(listOf(ParsedItem("Milk")), p.parse(emptyList(), listOf("Dairy")).getOrThrow())
        assertEquals(listOf("lite"), tried)
    }

    @Test fun `overloaded or rate limited models fall back to the next one`() = runTest {
        val tried = mutableListOf<String>()
        val p = parser(listOf("a", "b", "c")) { model, _, _, _ ->
            tried += model
            when (model) {
                "a" -> throw ScanException.Busy()
                "b" -> throw ScanException.RateLimited()
                else -> """[{"name":"Eggs"}]"""
            }
        }
        assertEquals(listOf(ParsedItem("Eggs")), p.parse(emptyList(), listOf("Dairy")).getOrThrow())
        assertEquals(listOf("a", "b", "c"), tried)
    }

    @Test fun `when every model is busy the last busy error is reported`() = runTest {
        val p = parser(listOf("a", "b")) { model, _, _, _ ->
            if (model == "a") throw ScanException.RateLimited() else throw ScanException.Busy()
        }
        val error = p.parse(emptyList(), listOf("Dairy")).exceptionOrNull()
        assertTrue(error is ScanException.Busy)
    }

    @Test fun `a non-transient error is reported without trying other models`() = runTest {
        val tried = mutableListOf<String>()
        val p = parser(listOf("a", "b")) { model, _, _, _ ->
            tried += model
            throw ScanException.Api("The photos were rejected (SAFETY).")
        }
        val error = p.parse(emptyList(), listOf("Dairy")).exceptionOrNull()
        assertEquals("The photos were rejected (SAFETY).", error?.message)
        assertEquals(listOf("a"), tried)
    }

    @Test fun `a model that stalls times out and falls back`() = runTest {
        val tried = mutableListOf<String>()
        val p = parser(listOf("slow", "fast"), callTimeoutMs = 200L) { model, _, _, _ ->
            tried += model
            if (model == "slow") {
                delay(1_000L)
                "[]"
            } else {
                """[{"name":"Bread"}]"""
            }
        }
        assertEquals(listOf(ParsedItem("Bread")), p.parse(emptyList(), listOf("Bakery")).getOrThrow())
        assertEquals(listOf("slow", "fast"), tried)
    }

    @Test fun `unconfigured firebase is reported without calling any model`() = runTest {
        var called = false
        val p = parser(listOf("m"), configured = false) { _, _, _, _ ->
            called = true
            "[]"
        }
        assertFalse(p.isConfigured)
        assertTrue(p.parse(emptyList(), emptyList()).exceptionOrNull() is ScanException.NotConfigured)
        assertFalse(called)
    }
}
