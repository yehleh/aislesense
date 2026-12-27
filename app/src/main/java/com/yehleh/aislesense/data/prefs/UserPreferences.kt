package com.yehleh.aislesense.data.prefs

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** User-selectable color theme. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    fun isDark(systemInDarkTheme: Boolean): Boolean = when (this) {
        SYSTEM -> systemInDarkTheme
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/** Small key-value settings store. */
@Singleton
class UserPreferences @Inject constructor(@ApplicationContext context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private val _showPrices = MutableStateFlow(prefs.getBoolean(KEY_SHOW_PRICES, true))
    val showPrices: StateFlow<Boolean> = _showPrices.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.fromStored(prefs.getString(KEY_THEME_MODE, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _seenTutorialPrompt = MutableStateFlow(prefs.getBoolean(KEY_SEEN_TUTORIAL_PROMPT, false))
    val seenTutorialPrompt: StateFlow<Boolean> = _seenTutorialPrompt.asStateFlow()

    fun setShowPrices(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PRICES, enabled).apply()
        _showPrices.value = enabled
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun markTutorialPromptSeen() {
        if (_seenTutorialPrompt.value) return
        prefs.edit().putBoolean(KEY_SEEN_TUTORIAL_PROMPT, true).apply()
        _seenTutorialPrompt.value = true
    }

    private companion object {
        const val NAME = "aislesense_prefs"
        const val KEY_SHOW_PRICES = "show_prices"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_SEEN_TUTORIAL_PROMPT = "seen_tutorial_prompt"
    }
}
