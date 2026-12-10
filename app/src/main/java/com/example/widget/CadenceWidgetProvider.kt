package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.CadenceDatabase
import com.example.data.PreferencesRepository
import com.example.data.RepeatType
import com.example.data.TimeBlockEntity
import com.example.util.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Home Screen Widget showing today's current active block, remaining minutes,
 * next upcoming block, and Holiday/Mute status.
 */
class CadenceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgetsNow(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, CadenceWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        updateWidgetsNow(appContext, manager, ids)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private suspend fun updateWidgetsNow(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val db = CadenceDatabase.getInstance(context)
        val prefs = PreferencesRepository(context).getSnapshot()
        val todayKey = DateTimeUtils.todayDateKey()
        val nowMins = DateTimeUtils.currentMinutesOfDay()
        val use24h = prefs.use24HourFormat
        val isMutedToday = prefs.isDateMuted(todayKey)

        val todayBlocks = db.cadenceDao().getAllBlocksSnapshot()
            .filter { occursOnDate(it, todayKey) }
            .sortedWith(compareBy<TimeBlockEntity> { it.startMinutes }.thenBy { it.endMinutes })

        val active = todayBlocks.firstOrNull { nowMins in it.startMinutes until it.endMinutes }
        val next = todayBlocks.firstOrNull { it.startMinutes > nowMins }

        val badgeText = when {
            isMutedToday -> "HOLIDAY · MUTED"
            active != null -> "ACTIVE NOW"
            next != null -> "UPCOMING"
            else -> "OPEN DAY"
        }

        val currentTitle = when {
            active != null -> "${active.emoji} ${active.title}"
            todayBlocks.isEmpty() -> "No blocks scheduled today"
            next != null -> "Free Time right now"
            else -> "All blocks done for today"
        }

        val currentTimeLine = when {
            active != null -> {
                val rem = (active.endMinutes - nowMins).coerceAtLeast(1)
                val range = "${DateTimeUtils.formatMinutesOfDay(active.startMinutes, use24h)}–${DateTimeUtils.formatMinutesOfDay(active.endMinutes, use24h)}"
                "$range · ${DateTimeUtils.formatDuration(rem)} left"
            }
            next != null -> {
                val until = (next.startMinutes - nowMins).coerceAtLeast(1)
                "Free for ${DateTimeUtils.formatDuration(until)} until next block"
            }
            todayBlocks.isEmpty() -> "Tap to add a block or apply a template"
            else -> "${todayBlocks.size} block(s) completed today"
        }

        val nextLine = if (next != null) {
            "Next: ${next.emoji} ${next.title} · ${DateTimeUtils.formatMinutesOfDay(next.startMinutes, use24h)}"
        } else if (active != null) {
            "Last scheduled block for today"
        } else {
            "Tap to open Time Flow Schedule"
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            8801,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val refreshIntent = Intent(context, CadenceWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            8802,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_cadence_schedule).apply {
                setTextViewText(R.id.widget_header_title, "CADENCE · ${DateTimeUtils.formatDateHeader(todayKey).uppercase()}")
                setTextViewText(R.id.widget_status_badge, badgeText)
                setTextViewText(R.id.widget_current_title, currentTitle)
                setTextViewText(R.id.widget_current_time, currentTimeLine)
                setTextViewText(R.id.widget_next_block, nextLine)
                setOnClickPendingIntent(R.id.widget_root, openPending)
                setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun occursOnDate(block: TimeBlockEntity, targetDateKey: String): Boolean {
        return when (block.parsedRepeatType()) {
            RepeatType.ONE_TIME -> block.dateKey == targetDateKey
            RepeatType.DAILY -> DateTimeUtils.daysBetween(block.dateKey, targetDateKey) >= 0
            RepeatType.WEEKLY -> {
                val daysDiff = DateTimeUtils.daysBetween(block.dateKey, targetDateKey)
                val dow = DateTimeUtils.dayOfWeekIso(targetDateKey)
                daysDiff >= 0 && block.parsedWeeklyDays().contains(dow)
            }
            RepeatType.CUSTOM_INTERVAL -> {
                val daysDiff = DateTimeUtils.daysBetween(block.dateKey, targetDateKey)
                val interval = block.intervalDays.coerceAtLeast(1)
                daysDiff >= 0 && (daysDiff % interval == 0)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"

        fun requestUpdate(context: Context) {
            try {
                val appContext = context.applicationContext
                val intent = Intent(appContext, CadenceWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH_WIDGET
                }
                appContext.sendBroadcast(intent)
            } catch (_: Exception) {
                // Safe guard in unit test environments
            }
        }
    }
}
