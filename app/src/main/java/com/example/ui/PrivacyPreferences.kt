package com.example.ui

import android.content.Context
import androidx.compose.runtime.compositionLocalOf

/**
 * Only stores a single boolean flag (`hide_amounts`) so the preference
 * is available synchronously before the first frame without flashing numbers.
 */
object PrivacyPreferences {
    private const val PREFS_NAME = "vi_nho_privacy_prefs"
    private const val KEY_HIDE_AMOUNTS = "hide_amounts"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isHidden(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_AMOUNTS, false)

    fun setHidden(context: Context, hidden: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_HIDE_AMOUNTS, hidden)
            .apply()
    }
}

val LocalHideAmounts = compositionLocalOf { false }
val LocalToggleHideAmounts = compositionLocalOf<() -> Unit> { {} }
