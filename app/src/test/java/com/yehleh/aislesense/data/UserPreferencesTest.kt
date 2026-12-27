package com.yehleh.aislesense.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.yehleh.aislesense.data.prefs.ThemeMode
import com.yehleh.aislesense.data.prefs.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserPreferencesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun clearPrefs() {
        context.getSharedPreferences("aislesense_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun `prices are shown by default`() {
        assertTrue(UserPreferences(context).showPrices.value)
    }

    @Test fun `the toggle is saved for next time`() {
        UserPreferences(context).setShowPrices(false)

        assertFalse(UserPreferences(context).showPrices.value)
    }

    @Test fun `theme follows system by default`() {
        assertEquals(ThemeMode.SYSTEM, UserPreferences(context).themeMode.value)
    }

    @Test fun `theme mode is saved for next time`() {
        UserPreferences(context).setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, UserPreferences(context).themeMode.value)
    }

    @Test fun `unknown stored theme falls back to system`() {
        context.getSharedPreferences("aislesense_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("theme_mode", "UNKNOWN")
            .commit()

        assertEquals(ThemeMode.SYSTEM, UserPreferences(context).themeMode.value)
    }

    @Test fun `theme mode resolves dark flag`() {
        assertFalse(ThemeMode.SYSTEM.isDark(systemInDarkTheme = false))
        assertTrue(ThemeMode.SYSTEM.isDark(systemInDarkTheme = true))
        assertFalse(ThemeMode.LIGHT.isDark(systemInDarkTheme = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemInDarkTheme = true))
        assertTrue(ThemeMode.DARK.isDark(systemInDarkTheme = false))
        assertTrue(ThemeMode.DARK.isDark(systemInDarkTheme = true))
    }

    @Test fun `tutorial prompt is unseen by default and persists once marked seen`() {
        assertFalse(UserPreferences(context).seenTutorialPrompt.value)

        UserPreferences(context).markTutorialPromptSeen()

        assertTrue(UserPreferences(context).seenTutorialPrompt.value)
    }
}
