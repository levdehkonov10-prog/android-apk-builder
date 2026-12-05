package com.example.sampleapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAllWidgets(context)
        scheduleNextMinute(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        updateAllWidgets(context)
        scheduleNextMinute(context)
    }

    companion object {
        fun scheduleNextMinute(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ScheduleWidget::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val nextMinute = (System.currentTimeMillis() / 60000 + 1) * 60000
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, nextMinute, pendingIntent)
            } catch (e: SecurityException) {
                alarmManager.set(AlarmManager.RTC, nextMinute, pendingIntent)
            }
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            if (ids.isEmpty()) return

            val cal = Calendar.getInstance()
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
            val nowSec = cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)

            val lessons = Storage.loadDay(context, dayOfWeek).sortedBy { it.startMin }
            val views = RemoteViews(context.packageName, R.layout.widget_schedule)

            val openIntent = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openIntent)

            if (lessons.isEmpty()) {
                views.setTextViewText(R.id.tv_prev, "Сегодня выходной")
                views.setTextViewText(R.id.tv_lesson_num, "Свободный день")
                views.setTextViewText(R.id.tv_time_left, "")
                views.setTextViewText(R.id.tv_current, "Пар нет")
                views.setProgressBar(R.id.pb_progress, 1000, 0, false)
                views.setTextViewText(R.id.tv_next, "Нажмите, чтобы настроить")
                manager.updateAppWidget(ids, views)
                return
            }

            val currentIdx = lessons.indexOfFirst { nowSec in (it.startMin * 60)..(it.endMin * 60) }

            if (currentIdx != -1) {
                val cur = lessons[currentIdx]
                val prev = lessons.getOrNull(currentIdx - 1)
                val next = lessons.getOrNull(currentIdx + 1)

                val totalSec = (cur.endMin - cur.startMin) * 60
                val passedSec = nowSec - cur.startMin * 60
                val progress = ((passedSec.toFloat() / totalSec) * 1000).toInt().coerceIn(0, 1000)
                val leftMin = ((cur.endMin * 60 - nowSec) / 60) + 1

                views.setTextViewText(R.id.tv_prev, if (prev != null) "Прошлый: ${prev.name}" else "Прошлый: начало дня")
                views.setTextViewText(R.id.tv_lesson_num, "${cur.number} пара • ${cur.timeRange()}")
                views.setTextViewText(R.id.tv_time_left, "осталось $leftMin мин")
                views.setTextViewText(R.id.tv_current, cur.name)
                views.setProgressBar(R.id.pb_progress, 1000, progress, false)
                views.setTextViewText(R.id.tv_next, if (next != null) "Следующий: ${next.name} (${next.startStr()})" else "Следующий: конец дня")
            } else {
                val nextIdx = lessons.indexOfFirst { it.startMin * 60 > nowSec }
                if (nextIdx != -1) {
                    val next = lessons[nextIdx]
                    val prev = lessons.getOrNull(nextIdx - 1)
                    val leftMin = ((next.startMin * 60 - nowSec) / 60) + 1

                    val progress = if (prev != null) {
                        val breakTotal = (next.startMin - prev.endMin) * 60
                        val breakPassed = nowSec - prev.endMin * 60
                        ((breakPassed.toFloat() / breakTotal) * 1000).toInt().coerceIn(0, 1000)
                    } else 0

                    views.setTextViewText(R.id.tv_prev, if (prev != null) "Прошлый: ${prev.name}" else "Скоро начало")
                    views.setTextViewText(R.id.tv_lesson_num, if (prev != null) "Перемена" else "До 1-й пары")
                    views.setTextViewText(R.id.tv_time_left, "через $leftMin мин")
                    views.setTextViewText(R.id.tv_current, next.name)
                    views.setProgressBar(R.id.pb_progress, 1000, progress, false)
                    views.setTextViewText(R.id.tv_next, "Начало в ${next.startStr()} (${next.number} пара)")
                } else {
                    val last = lessons.last()
                    views.setTextViewText(R.id.tv_prev, "Последний: ${last.name}")
                    views.setTextViewText(R.id.tv_lesson_num, "Занятия окончены")
                    views.setTextViewText(R.id.tv_time_left, "")
                    views.setTextViewText(R.id.tv_current, "Можно отдыхать")
                    views.setProgressBar(R.id.pb_progress, 1000, 1000, false)
                    views.setTextViewText(R.id.tv_next, "Нажмите для просмотра расписания")
                }
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
