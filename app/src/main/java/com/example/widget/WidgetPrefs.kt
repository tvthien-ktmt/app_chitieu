package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

const val EXTRA_SHORTCUT_TX_TYPE = "extra_shortcut_tx_type"

data class WidgetSnapshot(
    val todayChi: Long?,
    val dateIso: String,
    val hideAmounts: Boolean,
)

/**
 * SharedPreferences store for the home screen widget (`AppWidgetProvider`).
 * Never talks to Firestore; updated strictly by the app when today's CHI changes
 * or when the privacy eye toggle / sign-out state changes.
 */
object WidgetPrefs {
    private const val PREFS_NAME = "vi_nho_widget_prefs"
    private const val KEY_HAS_VALUE = "has_today_chi"
    private const val KEY_TODAY_CHI = "today_chi"
    private const val KEY_DATE_ISO = "date_iso"
    private const val KEY_HIDE_AMOUNTS = "hide_amounts"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(context: Context): WidgetSnapshot {
        val p = prefs(context)
        val hasValue = p.getBoolean(KEY_HAS_VALUE, false)
        val todayChi = if (hasValue) p.getLong(KEY_TODAY_CHI, 0L) else null
        val dateIso = p.getString(KEY_DATE_ISO, "").orEmpty()
        val hideAmounts = p.getBoolean(KEY_HIDE_AMOUNTS, false)
        return WidgetSnapshot(
            todayChi = todayChi,
            dateIso = dateIso,
            hideAmounts = hideAmounts,
        )
    }

    fun updateTodayChi(context: Context, todayChi: Long?, dateIso: String) {
        val editor = prefs(context).edit()
        if (todayChi == null) {
            editor.putBoolean(KEY_HAS_VALUE, false)
                .remove(KEY_TODAY_CHI)
                .putString(KEY_DATE_ISO, dateIso)
        } else {
            editor.putBoolean(KEY_HAS_VALUE, true)
                .putLong(KEY_TODAY_CHI, todayChi)
                .putString(KEY_DATE_ISO, dateIso)
        }
        editor.apply()
        refreshAllWidgets(context)
    }

    fun updateHideAmounts(context: Context, hideAmounts: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_HIDE_AMOUNTS, hideAmounts)
            .apply()
        refreshAllWidgets(context)
    }

    fun clearAndRefresh(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_HAS_VALUE, false)
            .remove(KEY_TODAY_CHI)
            .putString(KEY_DATE_ISO, "")
            .apply()
        refreshAllWidgets(context)
    }

    fun refreshAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(appContext, ViNhoWidgetProvider::class.java),
        )
        if (ids.isEmpty()) return
        val intent = Intent(appContext, ViNhoWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appContext.sendBroadcast(intent)
    }
}
