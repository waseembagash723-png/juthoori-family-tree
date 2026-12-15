package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.engine.QrCodeGenerator
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.ArabicStrings
import com.example.core.i18n.EnglishStrings
import com.example.core.i18n.LocalStrings
import com.example.ui.auth.OnboardingScreen
import com.example.ui.theme.JuthooriTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun app_name_matches_juthoori_branding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Juthoori", appName)
    }

    @Test
    fun qr_code_generator_produces_valid_bitmap() {
        val bmp = QrCodeGenerator.generateQrBitmap("juthoori://invite?code=JTH_TEST1234", sizePx = 128)
        assertNotNull(bmp)
        assertEquals(128, bmp.width)
        assertEquals(128, bmp.height)
    }

    @Test
    fun onboarding_supports_language_toggle_and_skip() {
        var selectedLang = AppLanguage.ARABIC
        var completed = false

        composeTestRule.setContent {
            val strings = if (selectedLang == AppLanguage.ARABIC) ArabicStrings else EnglishStrings
            CompositionLocalProvider(LocalStrings provides strings) {
                JuthooriTheme(isArabic = selectedLang == AppLanguage.ARABIC) {
                    OnboardingScreen(
                        currentLanguage = selectedLang,
                        onLanguageSelected = { selectedLang = it },
                        onComplete = { completed = true }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("onboarding_lang_en").assertIsDisplayed().performClick()
        assertEquals(AppLanguage.ENGLISH, selectedLang)

        composeTestRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed().performClick()
        assertEquals(true, completed)
    }
}
