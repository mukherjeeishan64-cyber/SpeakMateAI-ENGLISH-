package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppLanguage
import com.example.core.AppLocaleHelper
import com.example.ui.theme.NotoSansBengaliFont
import com.example.ui.theme.NotoSansDevanagariFont
import com.example.ui.theme.SpeakMateTypography
import com.example.ui.theme.typographyForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLanguageLocalizationTest {

    private val bengaliRegex = Regex("[\\u0980-\\u09FF]")
    private val devanagariRegex = Regex("[\\u0900-\\u097F]")

    @Test
    fun `fromCode maps English Bengali and Hindi variants safely`() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en-US"))
        assertEquals(AppLanguage.BENGALI, AppLanguage.fromCode("bn"))
        assertEquals(AppLanguage.BENGALI, AppLanguage.fromCode("bn-IN"))
        assertEquals(AppLanguage.BENGALI, AppLanguage.fromCode("Bengali"))
        assertEquals(AppLanguage.BENGALI, AppLanguage.fromCode("bangla"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("hi"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("hi-IN"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("Hindi"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode(null))
    }

    @Test
    fun `saved language preference persists and restores`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        AppLocaleHelper.saveLanguage(context, AppLanguage.BENGALI)
        assertEquals(AppLanguage.BENGALI, AppLocaleHelper.getSavedLanguage(context))

        AppLocaleHelper.saveLanguage(context, AppLanguage.HINDI)
        assertEquals(AppLanguage.HINDI, AppLocaleHelper.getSavedLanguage(context))

        AppLocaleHelper.saveLanguage(context, AppLanguage.ENGLISH)
        assertEquals(AppLanguage.ENGLISH, AppLocaleHelper.getSavedLanguage(context))
    }

    @Test
    fun `localized string resources render proper scripts across key screens`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val enCtx = AppLocaleHelper.createLocalizedContext(base, AppLanguage.ENGLISH)
        val bnCtx = AppLocaleHelper.createLocalizedContext(base, AppLanguage.BENGALI)
        val hiCtx = AppLocaleHelper.createLocalizedContext(base, AppLanguage.HINDI)

        val keyIds = listOf(
            R.string.nav_home,
            R.string.nav_tutor,
            R.string.title_profile_settings,
            R.string.paywall_unlock_title,
            R.string.plans_choose_title,
            R.string.payment_verified_title,
            R.string.payment_history_title,
            R.string.onboarding_title,
            R.string.notif_gate_title,
            R.string.reminder_notif_title,
            R.string.error_mic_permission,
            R.string.language_section_title
        )

        for (resId in keyIds) {
            val en = enCtx.getString(resId)
            val bn = bnCtx.getString(resId)
            val hi = hiCtx.getString(resId)

            assertTrue("English blank for $resId", en.isNotBlank())
            assertTrue("Bengali missing script for $resId: $bn", bengaliRegex.containsMatchIn(bn))
            assertTrue("Hindi missing Devanagari script for $resId: $hi", devanagariRegex.containsMatchIn(hi))
            assertNotEquals("Bengali equals English for $resId", en, bn)
            assertNotEquals("Hindi equals English for $resId", en, hi)
        }
    }

    @Test
    fun `typography selects bundled Indic fonts for Bengali and Hindi`() {
        assertEquals(SpeakMateTypography, typographyForLanguage("en"))
        assertEquals(NotoSansBengaliFont, typographyForLanguage("bn").bodyLarge.fontFamily)
        assertEquals(NotoSansDevanagariFont, typographyForLanguage("hi").bodyLarge.fontFamily)
    }
}
