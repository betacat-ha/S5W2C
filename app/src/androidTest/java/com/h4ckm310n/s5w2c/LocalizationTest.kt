package com.h4ckm310n.s5w2c

import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalizationTest {
    @Test
    fun selectsStringsForSupportedLocalesAndFallsBackToEnglish() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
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
}
