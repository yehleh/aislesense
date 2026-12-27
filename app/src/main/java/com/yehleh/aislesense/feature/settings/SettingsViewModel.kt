package com.yehleh.aislesense.feature.settings

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import com.yehleh.aislesense.data.prefs.ThemeMode
import com.yehleh.aislesense.data.prefs.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Whether price entry and price summaries are shown; provided near the nav host. */
val LocalShowPrices = staticCompositionLocalOf { true }

@HiltViewModel
class SettingsViewModel @Inject constructor(private val prefs: UserPreferences) : ViewModel() {
    val showPrices: StateFlow<Boolean> = prefs.showPrices
    val themeMode: StateFlow<ThemeMode> = prefs.themeMode
    val seenTutorialPrompt: StateFlow<Boolean> = prefs.seenTutorialPrompt

    private val _dismissedOfferThisSession = MutableStateFlow(false)
    val dismissedOfferThisSession: StateFlow<Boolean> = _dismissedOfferThisSession.asStateFlow()

    fun setShowPrices(enabled: Boolean) = prefs.setShowPrices(enabled)
    fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    fun markTutorialPromptSeen() = prefs.markTutorialPromptSeen()
    fun dismissTutorialOfferForSession() {
        _dismissedOfferThisSession.value = true
    }
}
