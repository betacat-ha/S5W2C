package com.h4ckm310n.s5w2c

import android.content.res.Configuration
import android.os.LocaleList
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalizationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun selectsStringsForSupportedLocalesAndFallsBackToEnglish() {
        val context = instrumentation.targetContext
        val settingsLabels = mapOf(
            "en,zh-CN" to "Settings",
            "zh-CN" to "设置",
            "zh-SG" to "设置",
            "zh-HK" to "設定",
            "zh-Hant-HK" to "設定",
            "fr-FR" to "Settings"
        )
        for ((languageTags, expected) in settingsLabels) {
            val config = Configuration(context.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags(languageTags))
            }
            val localizedContext = context.createConfigurationContext(config)
            assertEquals(languageTags, expected, localizedContext.getString(R.string.proxy_nav_settings))
        }
    }

    @Test
    fun appliesAndResetsTheAppLanguage() {
        val context = instrumentation.targetContext
        val originalLanguage = AppLanguage.selected(context)
        try {
            instrumentation.runOnMainSync { AppLanguage.select(context, AppLanguage.HONG_KONG_CHINESE) }
            assertEquals(AppLanguage.HONG_KONG_CHINESE, AppLanguage.selected(context))
            val deadline = SystemClock.uptimeMillis() + 8_000
            var label = context.appString(R.string.proxy_nav_settings)
            while (label != "設定" && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(80)
                label = context.appString(R.string.proxy_nav_settings)
            }
            assertEquals("設定", label)

            instrumentation.runOnMainSync { AppLanguage.select(context, AppLanguage.SYSTEM) }
            assertEquals(AppLanguage.SYSTEM, AppLanguage.selected(context))
        } finally {
            instrumentation.runOnMainSync { AppLanguage.select(context, originalLanguage) }
        }
    }
}
