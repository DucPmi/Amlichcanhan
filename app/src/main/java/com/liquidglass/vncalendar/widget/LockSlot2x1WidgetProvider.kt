package com.liquidglass.vncalendar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.liquidglass.vncalendar.MainActivity
import com.liquidglass.vncalendar.R
import com.liquidglass.vncalendar.data.ScheduleRepository
import com.liquidglass.vncalendar.data.VietnameseLunarCalendar
import com.liquidglass.vncalendar.data.WidgetStyleRepository
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Widget kính cỡ nhỏ 2x1 thiết kế khớp với 2 ô nằm ngay dưới đồng hồ màn hình khóa ColorOS 17.
 */
class LockSlot2x1WidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { appWidgetId -> updateSingleWidget(context, appWidgetManager, appWidgetId) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            LiquidGlassWidgetProvider.ACTION_REFRESH,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> updateAll(context)
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LockSlot2x1WidgetProvider::class.java))
            ids.forEach { updateSingleWidget(context, manager, it) }
        }

        private fun updateSingleWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val zoneId = ZoneId.of("Asia/Ho_Chi_Minh")
            val now = ZonedDateTime.now(zoneId)
            val today = now.toLocalDate()
            val lunar = VietnameseLunarCalendar.convertSolarToLunar(today.dayOfMonth, today.monthValue, today.year)
            val nextEvent = ScheduleRepository(context).loadUpcomingEvents().firstOrNull()
            val styleConfig = WidgetStyleRepository(context).load()
            val palette = WidgetBackgroundRenderer.textPaletteFor(context, styleConfig)

            val views = RemoteViews(context.packageName, R.layout.widget_lock_slot_2x1)

            val bgBitmap = WidgetBackgroundRenderer.renderBackgroundBitmap(
                context = context,
                config = styleConfig,
                widthPx = 360,
                heightPx = 150,
                cornerRadiusPx = 40f
            )
            views.setImageViewBitmap(R.id.slot2x1_bg_image, bgBitmap)

            val title = "ÂL ${lunar.compactDate} • ${lunar.yearCanChi}"
            val sub = if (nextEvent != null) {
                "${nextEvent.formattedTime(zoneId)} ${nextEvent.title}"
            } else {
                lunar.specialLabel ?: "Ngày ${lunar.dayCanChi}"
            }

            views.setTextColor(R.id.slot2x1_title, palette.primaryColor)
            views.setTextColor(R.id.slot2x1_sub, palette.secondaryColor)
            views.setTextViewText(R.id.slot2x1_title, title)
            views.setTextViewText(R.id.slot2x1_sub, sub)

            val pending = PendingIntent.getActivity(
                context,
                appWidgetId + 4000,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.slot2x1_root, pending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
