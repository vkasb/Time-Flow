package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import java.util.UUID

enum class RepeatType(val label: String) {
    ONE_TIME("One-time Event"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    CUSTOM_INTERVAL("Custom Interval");

    companion object {
        fun fromString(value: String?): RepeatType {
            return entries.firstOrNull { it.name == value } ?: ONE_TIME
        }
    }
}

enum class BlockStatus {
    PAST,
    ACTIVE,
    UPCOMING,
    SCHEDULED
}

enum class ShiftScope(val label: String) {
    REMAINING("Remaining blocks"),
    ALL("All blocks on date"),
    SELECTED("Selected blocks")
}

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val emoji: String,
    val colorHex: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "time_blocks")
data class TimeBlockEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val tagId: String,
    val emoji: String,
    val colorHex: String,
    val notes: String = "",
    val repeatType: String = RepeatType.ONE_TIME.name,
    val dateKey: String,
    val weeklyDaysCsv: String = "1,2,3,4,5",
    val intervalDays: Int = 2,
    val reminderEnabled: Boolean = true,
    val preAlarmMinutes: Int = 5,
    val alertSound: Boolean = true,
    val alertVibrate: Boolean = true,
    val alertNotification: Boolean = true,
    val alertVoice: Boolean = true,
    val customToneUri: String = "",
    val customToneTitle: String = "",
    val sourceTemplateId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val customVoiceMessage: String = ""
) {
    val durationMinutes: Int
        get() = (endMinutes - startMinutes).coerceAtLeast(1)

    fun parsedRepeatType(): RepeatType = RepeatType.fromString(repeatType)

    fun parsedWeeklyDays(): Set<Int> {
        return weeklyDaysCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
    }
}

@Entity(tableName = "custom_reminders")
data class CustomReminderEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val emoji: String = "🔔",
    val colorHex: String = "#1D4ED8",
    val dateKey: String,
    val timeMinutes: Int,
    val repeatType: String = RepeatType.ONE_TIME.name,
    val weeklyDaysCsv: String = "1,2,3,4,5",
    val intervalDays: Int = 2,
    val reminderEnabled: Boolean = true,
    val preAlarmMinutes: Int = 0,
    val alertSound: Boolean = true,
    val alertVibrate: Boolean = true,
    val alertNotification: Boolean = true,
    val alertVoice: Boolean = true,
    val builtInToneId: String = "",
    val customToneUri: String = "",
    val customToneTitle: String = "",
    val customVoiceMessage: String = "",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun parsedRepeatType(): RepeatType = RepeatType.fromString(repeatType)

    fun parsedWeeklyDays(): Set<Int> {
        return weeklyDaysCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
    }
}

@Entity(tableName = "block_completions")
data class BlockCompletionEntity(
    @PrimaryKey val id: String,
    val blockId: String,
    val dateKey: String,
    val completedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun makeId(blockId: String, dateKey: String): String = "${blockId}_${dateKey}"
    }
}

@Entity(tableName = "day_templates")
data class DayTemplateEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val emoji: String = "📋",
    val blocksJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class TemplateBlockDto(
    val title: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val tagId: String,
    val emoji: String,
    val colorHex: String,
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    val preAlarmMinutes: Int = 5,
    val alertSound: Boolean = true,
    val alertVibrate: Boolean = true,
    val alertNotification: Boolean = true,
    val alertVoice: Boolean = true,
    val customToneUri: String = "",
    val customToneTitle: String = "",
    val customVoiceMessage: String = ""
) {
    fun isEmptyTime(): Boolean = tagId == EMPTY_TIME_TAG_ID

    companion object {
        const val EMPTY_TIME_TAG_ID = "__empty_time__"
    }
}

@JsonClass(generateAdapter = true)
data class TemplateBlockListWrapper(
    val blocks: List<TemplateBlockDto> = emptyList()
)

data class DayTemplateUiModel(
    val entity: DayTemplateEntity,
    val blocks: List<TemplateBlockDto>
) {
    val activeBlocksCount: Int
        get() = blocks.count { !it.isEmptyTime() }

    val emptySlotsCount: Int
        get() = blocks.count { it.isEmptyTime() }

    val totalMinutes: Int
        get() = blocks.filter { !it.isEmptyTime() }.sumOf { (it.endMinutes - it.startMinutes).coerceAtLeast(0) }
}

sealed interface TimelineItem {
    data class BlockItem(
        val block: TimeBlockEntity,
        val tag: TagEntity?,
        val status: BlockStatus,
        val isCompleted: Boolean,
        val progressFraction: Float = 0f,
        val remainingMinutes: Int = 0,
        val remainingSeconds: Int = 0
    ) : TimelineItem

    data class FreeGapItem(
        val startMinutes: Int,
        val endMinutes: Int
    ) : TimelineItem {
        val durationMinutes: Int get() = (endMinutes - startMinutes).coerceAtLeast(0)
    }
}

enum class AnalyticsPeriod(val label: String, val shortLabel: String) {
    DAILY("Daily", "Daily"),
    WEEKLY("Weekly", "Weekly"),
    MONTHLY("Monthly", "Monthly"),
    HALF_YEARLY("Half Yearly", "6 Mon"),
    YEARLY("Yearly", "Yearly")
}

data class TagStatItem(
    val tag: TagEntity,
    val minutes: Int,
    val percentageOfScheduled: Float
)

data class DailyBarStat(
    val dateKey: String,
    val shortDayLabel: String,
    val scheduledMinutes: Int,
    val freeMinutes: Int,
    val tagMinutes: List<Pair<String, Int>>
)

data class TimeOfDayStat(
    val label: String,
    val timeRange: String,
    val emoji: String,
    val minutes: Int,
    val percentageOfScheduled: Float
)

data class AnalyticsBucketBar(
    val id: String,
    val label: String,
    val scheduledMinutes: Int,
    val capacityMinutes: Int,
    val completedBlocks: Int,
    val totalBlocks: Int,
    val isCurrent: Boolean,
    val tagMinutes: List<Pair<String, Int>>
)

data class AnalyticsSnapshot(
    val period: AnalyticsPeriod = AnalyticsPeriod.DAILY,
    val periodRangeLabel: String = "",
    val totalScheduledMinutes: Int = 0,
    val totalFreeMinutes: Int = 1440,
    val totalCapacityMinutes: Int = 1440,
    val totalBlocksCount: Int = 0,
    val completedBlocksCount: Int = 0,
    val activeDaysCount: Int = 0,
    val totalDaysCount: Int = 1,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val avgDailyScheduledMinutes: Int = 0,
    val peakBucketLabel: String = "—",
    val peakBucketMinutes: Int = 0,
    val weekdayScheduledMinutes: Int = 0,
    val weekendScheduledMinutes: Int = 0,
    val timeOfDayStats: List<TimeOfDayStat> = emptyList(),
    val tagStats: List<TagStatItem> = emptyList(),
    val dailyBars: List<DailyBarStat> = emptyList(),
    val trendBars: List<AnalyticsBucketBar> = emptyList()
)

// JSON Backup & Restore Schema (Moshi codegen)
@JsonClass(generateAdapter = true)
data class BackupTagDto(
    val id: String,
    val name: String,
    val emoji: String,
    val colorHex: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class BackupBlockDto(
    val id: String,
    val title: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val tagId: String,
    val emoji: String,
    val colorHex: String,
    val notes: String = "",
    val repeatType: String = "ONE_TIME",
    val dateKey: String,
    val weeklyDaysCsv: String = "1,2,3,4,5",
    val intervalDays: Int = 2,
    val reminderEnabled: Boolean = true,
    val preAlarmMinutes: Int = 5,
    val alertSound: Boolean = true,
    val alertVibrate: Boolean = true,
    val alertNotification: Boolean = true,
    val alertVoice: Boolean = true,
    val customToneUri: String = "",
    val customToneTitle: String = "",
    val sourceTemplateId: String? = null,
    val createdAt: Long = 0L,
    val customVoiceMessage: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupCompletionDto(
    val id: String,
    val blockId: String,
    val dateKey: String,
    val completedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupTemplateDto(
    val id: String,
    val name: String,
    val description: String = "",
    val emoji: String = "📋",
    val blocks: List<TemplateBlockDto> = emptyList(),
    val createdAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupPreferencesDto(
    val themeMode: String = "SYSTEM",
    val voiceLanguage: String = "EN_US",
    val selectedTone: String = "MARIMBA_CHIME",
    val globalPreAlarmMinutes: Int = 5,
    val enforceGlobalPreAlarm: Boolean = true,
    val use24HourFormat: Boolean = false,
    val speakTimeAfterAlert: Boolean = false,
    val defaultVoiceMessage: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupCustomReminderDto(
    val id: String,
    val title: String,
    val notes: String = "",
    val emoji: String = "🔔",
    val colorHex: String = "#1D4ED8",
    val dateKey: String,
    val timeMinutes: Int,
    val repeatType: String = "ONE_TIME",
    val weeklyDaysCsv: String = "1,2,3,4,5",
    val intervalDays: Int = 2,
    val reminderEnabled: Boolean = true,
    val preAlarmMinutes: Int = 0,
    val alertSound: Boolean = true,
    val alertVibrate: Boolean = true,
    val alertNotification: Boolean = true,
    val alertVoice: Boolean = true,
    val builtInToneId: String = "",
    val customToneUri: String = "",
    val customToneTitle: String = "",
    val customVoiceMessage: String = "",
    val isCompleted: Boolean = false,
    val createdAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CadenceBackupPayload(
    val schemaVersion: Int = 2,
    val appName: String = "Time Flow",
    val exportedAt: Long = System.currentTimeMillis(),
    val tags: List<BackupTagDto> = emptyList(),
    val blocks: List<BackupBlockDto> = emptyList(),
    val completions: List<BackupCompletionDto> = emptyList(),
    val templates: List<BackupTemplateDto> = emptyList(),
    val customReminders: List<BackupCustomReminderDto> = emptyList(),
    val ledgerParties: List<BackupLedgerPartyDto> = emptyList(),
    val ledgerTransactions: List<BackupLedgerTransactionDto> = emptyList(),
    val ledgerReminders: List<BackupLedgerReminderDto> = emptyList(),
    val preferences: BackupPreferencesDto? = null
)

val CuratedEmojis = listOf(
    "📚", "💻", "🏃", "🧘", "☕", "🎯",
    "📝", "🎨", "🍽️", "😴", "📱", "🎧",
    "🧠", "🔬", "📖", "🏋️", "🚶", "🧹",
    "💬", "🛒", "🎸", "🚀", "🌿", "⏰"
)
