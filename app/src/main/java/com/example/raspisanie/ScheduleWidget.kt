package com.example.raspisanie

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalTime

class ScheduleWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(c)) }
    }

    companion object {
        fun refresh(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            manager.getAppWidgetIds(ComponentName(c, ScheduleWidget::class.java))
                .forEach { manager.updateAppWidget(it, build(c)) }
        }

        private fun build(c: Context): RemoteViews {
            val views = RemoteViews(c.packageName, R.layout.widget)
            val now = LocalTime.now().let { it.hour * 60 + it.minute }
            val left = Store.forDate(c, LocalDate.now()).filter { it.end > now }
            val colors = palette(c)
            views.setInt(R.id.root, "setBackgroundResource", colors.widgetBg)
            views.setTextColor(R.id.header, colors.text)
            // точные свои цвета у виджета доступны с Android 12
            if (colors.custom && Build.VERSION.SDK_INT >= 31) {
                views.setColorStateList(R.id.root, "setBackgroundTintList",
                    ColorStateList.valueOf(colors.bg))
            }
            views.removeAllViews(R.id.rows)
            left.take(4).forEach { l ->
                val row = RemoteViews(c.packageName, R.layout.widget_row)
                row.setTextViewText(R.id.time, l.time())
                row.setTextViewText(R.id.title,
                    (if (l.room.isEmpty()) l.title else "${l.title} · ${l.room}") +
                        if (l.homework.isNotEmpty() && !l.done) " · ДЗ" else "")
                row.setTextColor(R.id.time, colors.muted)
                row.setTextColor(R.id.title, colors.text)
                row.setInt(R.id.row, "setBackgroundResource",
                    if (l.start <= now) colors.widgetNow else colors.widgetRow)
                views.addView(R.id.rows, row)
            }
            views.setTextViewText(R.id.header,
                if (left.isEmpty()) "На сегодня всё " else "Сегодня")
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.root, open)
            return views
        }
    }
}
