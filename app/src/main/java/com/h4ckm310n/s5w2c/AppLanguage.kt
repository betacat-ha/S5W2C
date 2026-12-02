package com.h4ckm310n.s5w2c

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes

internal enum class AppLanguage(val tag: String, @StringRes val label: Int) {
    SYSTEM("", R.string.language_system),
    ENGLISH("en", R.string.language_english),
    SIMPLIFIED_CHINESE("zh-Hans", R.string.language_simplified_chinese),
    HONG_KONG_CHINESE("zh-Hant-HK", R.string.language_hong_kong_chinese);

    companion object {
        private const val LANGUAGE = "language"

        fun selected(context: Context): AppLanguage {
            val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
                    .substringBefore(',')
            } else {
                preferences(context).getString(LANGUAGE, "")
            }
            return values().firstOrNull { it.tag == tag } ?: SYSTEM
        }

        fun select(context: Context, language: AppLanguage) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java).applicationLocales =
                    LocaleList.forLanguageTags(language.tag)
            } else {
                preferences(context).edit().putString(LANGUAGE, language.tag).apply()
            }
        }

        fun localizedContext(context: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return context
            val language = selected(context)
            if (language == SYSTEM) return context
            val locales = LocaleList.forLanguageTags(language.tag)
            if (context.resources.configuration.locales == locales) return context
            return context.createConfigurationContext(Configuration().apply { setLocales(locales) })
        }

        private fun preferences(context: Context) =
            context.getSharedPreferences("app_language", Context.MODE_PRIVATE)
    }
}

abstract class LocalizedActivity : ComponentActivity() {
    private var attachedLanguage = AppLanguage.SYSTEM

    override fun attachBaseContext(newBase: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            attachedLanguage = AppLanguage.selected(newBase)
        }
        super.attachBaseContext(AppLanguage.localizedContext(newBase))
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && attachedLanguage != AppLanguage.selected(this)) {
            recreate()
        }
    }
}

internal fun Context.appString(@StringRes id: Int, vararg args: Any?): String =
    AppLanguage.localizedContext(this).getString(id, *args)
