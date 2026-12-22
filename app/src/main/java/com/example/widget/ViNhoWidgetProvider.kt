package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.logic.dateToIso
import com.example.logic.formatMoney
import java.time.LocalDate

/**
 * Lightweight home screen widget showing today's total CHI (or masked / "—" when stale or signed out)
 * plus a quick "+" button that opens the add-CHI transaction form.
 * Never performs network or Firestore calls.
 */
class ViNhoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        val snapshot = WidgetPrefs.read(context)
        val todayIso = dateToIso(LocalDate.now())
        val isFresh = snapshot.todayChi != null && snapshot.dateIso == todayIso
        val valueText = when {
            !isFresh -> "Hôm nay đã chi: —"
            snapshot.hideAmounts -> "Hôm nay đã chi: ••••"
            else -> "Hôm nay đã chi: ${formatMoney(snapshot.todayChi!!)}"
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val addChiIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_WIDGET_ADD_CHI
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_SHORTCUT_TX_TYPE, "CHI")
        }
        val addChiPendingIntent = PendingIntent.getActivity(
            context,
            REQ_ADD_CHI,
            addChiIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val views = RemoteViews(context.packageName, R.layout.widget_vi_nho).apply {
            setTextViewText(R.id.widget_today_chi, valueText)
            setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
            setOnClickPendingIntent(R.id.widget_add_button, addChiPendingIntent)
        }
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    companion object {
        private const val ACTION_WIDGET_ADD_CHI = "com.example.action.WIDGET_ADD_CHI"
        private const val REQ_OPEN_APP = 1001
        private const val REQ_ADD_CHI = 1002
    }
}
