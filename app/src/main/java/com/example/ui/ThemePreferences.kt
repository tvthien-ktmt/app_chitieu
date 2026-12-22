package com.example.ui

import android.content.Context
import androidx.compose.runtime.compositionLocalOf

enum class ThemeMode(val code: String, val label: String) {
    SYSTEM("SYSTEM", "Theo máy"),
    LIGHT("LIGHT", "Sáng"),
    DARK("DARK", "Tối");

    companion object {
        fun fromCode(raw: String?): ThemeMode =
            entries.firstOrNull { it.code == raw } ?: SYSTEM
    }
}

/**
 * Only stores the theme mode preference (`SYSTEM` / `LIGHT` / `DARK`)
 * so the correct theme is applied synchronously before the first frame.
 */
object ThemePreferences {
    private const val PREFS_NAME = "vi_nho_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getMode(context: Context): ThemeMode =
        ThemeMode.fromCode(prefs(context).getString(KEY_THEME_MODE, ThemeMode.SYSTEM.code))

    fun setMode(context: Context, mode: ThemeMode) {
        prefs(context).edit()
            .putString(KEY_THEME_MODE, mode.code)
            .apply()
    }
}

val LocalThemeMode = compositionLocalOf { ThemeMode.SYSTEM }
val LocalSetThemeMode = compositionLocalOf<(ThemeMode) -> Unit> { {} }
val LocalIsDarkTheme = compositionLocalOf { false }
