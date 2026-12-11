package com.example.data

import com.example.ui.theme.ThemeMode
import com.example.util.DateTimeUtils
import com.example.util.VoiceLanguage
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class CadenceRepository(
    private val dao: CadenceDao,
    private val ledgerDao: LedgerDao,
    private val preferencesRepository: PreferencesRepository
) {
    private val moshi: Moshi = Moshi.Builder().build()
    private val templateListAdapter = moshi.adapter(TemplateBlockListWrapper::class.java)
    private val backupAdapter = moshi.adapter(CadenceBackupPayload::class.java).indent("  ")

    val tagsFlow: Flow<List<TagEntity>> = dao.observeTags()
    val blocksFlow: Flow<List<TimeBlockEntity>> = dao.observeAllBlocks()
    val completionsFlow: Flow<List<BlockCompletionEntity>> = dao.observeAllCompletions()
    val customRemindersFlow: Flow<List<CustomReminderEntity>> = dao.observeCustomReminders()
    val templatesFlow: Flow<List<DayTemplateUiModel>> = dao.observeTemplates().map { entities ->
        entities.map { entity ->
            DayTemplateUiModel(
                entity = entity,
                blocks = decodeTemplateBlocks(entity.blocksJson)
            )
        }
    }

    suspend fun ensureDefaultDataSeeded() {
        val prefs = preferencesRepository.getSnapshot()
        val existingTags = dao.getTagsSnapshot()
        if (!prefs.hasSeededDefaults || existingTags.isEmpty()) {
            if (existingTags.isEmpty()) {
                dao.upsertTags(defaultTags())
            }
            if (!prefs.hasSeededDefaults && dao.getTemplatesSnapshot().isEmpty()) {
                dao.upsertTemplates(defaultStarterTemplates())
            }
            preferencesRepository.markDefaultsSeeded()
        }
    }

    // --- Tag CRUD ---
    suspend fun saveTag(tag: TagEntity) = dao.upsertTag(tag)
    suspend fun deleteTag(tagId: String) = dao.deleteTagById(tagId)

    // --- Block CRUD ---
    suspend fun saveBlock(block: TimeBlockEntity) = dao.upsertBlock(block)

    suspend fun duplicateBlock(block: TimeBlockEntity) {
        val duration = block.durationMinutes
        val nextStart = (block.endMinutes).coerceAtMost(1440 - duration).coerceAtLeast(0)
        val nextEnd = (nextStart + duration).coerceAtMost(1440)
        val copy = block.copy(
            id = UUID.randomUUID().toString(),
            title = "${block.title} (Copy)",
            startMinutes = nextStart,
            endMinutes = nextEnd,
            sourceTemplateId = null,
            createdAt = System.currentTimeMillis()
        )
        dao.upsertBlock(copy)
    }

    suspend fun deleteBlock(blockId: String) {
        dao.deleteCompletionsForBlock(blockId)
        dao.deleteBlockById(blockId)
    }

    // --- Custom Reminder CRUD ---
    suspend fun saveCustomReminder(reminder: CustomReminderEntity) = dao.upsertCustomReminder(reminder)

    suspend fun duplicateCustomReminder(reminder: CustomReminderEntity) {
        val copy = reminder.copy(
            id = UUID.randomUUID().toString(),
            title = "${reminder.title} (Copy)",
            isCompleted = false,
            createdAt = System.currentTimeMillis()
        )
        dao.upsertCustomReminder(copy)
    }

    suspend fun deleteCustomReminder(reminderId: String) = dao.deleteCustomReminderById(reminderId)

    suspend fun toggleCustomReminderEnabled(reminder: CustomReminderEntity) {
        dao.upsertCustomReminder(reminder.copy(reminderEnabled = !reminder.reminderEnabled))
    }

    suspend fun toggleCustomReminderCompleted(reminder: CustomReminderEntity) {
        dao.upsertCustomReminder(reminder.copy(isCompleted = !reminder.isCompleted))
    }

    fun occursOnReminderDate(reminder: CustomReminderEntity, targetDateKey: String): Boolean {
        return when (reminder.parsedRepeatType()) {
            RepeatType.ONE_TIME -> reminder.dateKey == targetDateKey
            RepeatType.DAILY -> DateTimeUtils.daysBetween(reminder.dateKey, targetDateKey) >= 0
            RepeatType.WEEKLY -> {
                val daysDiff = DateTimeUtils.daysBetween(reminder.dateKey, targetDateKey)
                val dow = DateTimeUtils.dayOfWeekIso(targetDateKey)
                daysDiff >= 0 && reminder.parsedWeeklyDays().contains(dow)
            }
            RepeatType.CUSTOM_INTERVAL -> {
                val daysDiff = DateTimeUtils.daysBetween(reminder.dateKey, targetDateKey)
                val interval = reminder.intervalDays.coerceAtLeast(1)
                daysDiff >= 0 && (daysDiff % interval == 0)
            }
        }
    }

    suspend fun toggleBlockCompletion(blockId: String, dateKey: String, currentlyCompleted: Boolean) {
        val compId = BlockCompletionEntity.makeId(blockId, dateKey)
        if (currentlyCompleted) {
            dao.deleteCompletionById(compId)
        } else {
            dao.upsertCompletion(
                BlockCompletionEntity(
                    id = compId,
                    blockId = blockId,
                    dateKey = dateKey
                )
            )
        }
    }

    /**
     * Quick Shift / Delay Tool: shifts target blocks by deltaMinutes, clamping cleanly to 0..1440.
     */
    suspend fun shiftBlocks(blocksToShift: List<TimeBlockEntity>, deltaMinutes: Int) {
        if (blocksToShift.isEmpty() || deltaMinutes == 0) return
        val updated = blocksToShift.map { block ->
            val duration = block.durationMinutes
            val newStart = (block.startMinutes + deltaMinutes).coerceIn(0, (1440 - duration).coerceAtLeast(0))
            val newEnd = (newStart + duration).coerceIn(newStart + 1, 1440)
            block.copy(
                startMinutes = newStart,
                endMinutes = newEnd
            )
        }
        dao.upsertBlocks(updated)
    }

    suspend fun setBlocksDuration(blocksToUpdate: List<TimeBlockEntity>, durationMinutes: Int) {
        if (blocksToUpdate.isEmpty()) return
        val clampedDur = durationMinutes.coerceIn(1, 720)
        val updated = blocksToUpdate.map { block ->
            val newEnd = (block.startMinutes + clampedDur).coerceIn(block.startMinutes + 1, 1440)
            block.copy(endMinutes = newEnd)
        }
        dao.upsertBlocks(updated)
    }

    // --- Day Templates ---
    fun normalizeTemplateBlocksWithEmptyTime(blocks: List<TemplateBlockDto>): List<TemplateBlockDto> {
        val realBlocks = blocks
            .filter { !it.isEmptyTime() }
            .sortedWith(compareBy<TemplateBlockDto> { it.startMinutes }.thenBy { it.endMinutes })
        if (realBlocks.isEmpty()) return emptyList()

        val result = mutableListOf<TemplateBlockDto>()
        var cursor = 0
        realBlocks.forEach { block ->
            val clampedStart = block.startMinutes.coerceIn(0, 1439)
            val clampedEnd = block.endMinutes.coerceIn(clampedStart + 1, 1440)
            if (clampedStart > cursor) {
                result.add(makeEmptyTimeBlock(cursor, clampedStart))
            }
            result.add(block.copy(startMinutes = clampedStart, endMinutes = clampedEnd))
            cursor = maxOf(cursor, clampedEnd)
        }
        if (cursor < 1440) {
            result.add(makeEmptyTimeBlock(cursor, 1440))
        }
        return result
    }

    private fun makeEmptyTimeBlock(startMinutes: Int, endMinutes: Int): TemplateBlockDto {
        return TemplateBlockDto(
            title = "Empty Time",
            startMinutes = startMinutes,
            endMinutes = endMinutes,
            tagId = TemplateBlockDto.EMPTY_TIME_TAG_ID,
            emoji = "⏳",
            colorHex = "#64748B",
            notes = "Auto-filled empty time slot",
            reminderEnabled = false,
            preAlarmMinutes = 0,
            alertSound = false,
            alertVibrate = false,
            alertNotification = false,
            alertVoice = false
        )
    }

    suspend fun saveDayAsTemplate(
        name: String,
        description: String,
        emoji: String,
        blocksOnDay: List<TimeBlockEntity>
    ) {
        val dtos = normalizeTemplateBlocksWithEmptyTime(
            blocksOnDay
                .sortedBy { it.startMinutes }
                .map { b ->
                    TemplateBlockDto(
                        title = b.title,
                        startMinutes = b.startMinutes,
                        endMinutes = b.endMinutes,
                        tagId = b.tagId,
                        emoji = b.emoji,
                        colorHex = b.colorHex,
                        notes = b.notes,
                        reminderEnabled = b.reminderEnabled,
                        preAlarmMinutes = b.preAlarmMinutes,
                        alertSound = b.alertSound,
                        alertVibrate = b.alertVibrate,
                        alertNotification = b.alertNotification,
                        alertVoice = b.alertVoice,
                        customToneUri = b.customToneUri,
                        customToneTitle = b.customToneTitle,
                        customVoiceMessage = b.customVoiceMessage
                    )
                }
        )
        val json = encodeTemplateBlocks(dtos)
        dao.upsertTemplate(
            DayTemplateEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                description = description.trim(),
                emoji = emoji,
                blocksJson = json,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveCustomTemplate(
        existingId: String?,
        name: String,
        description: String,
        emoji: String,
        blocks: List<TemplateBlockDto>
    ) {
        val normalized = normalizeTemplateBlocksWithEmptyTime(blocks)
        val json = encodeTemplateBlocks(normalized)
        dao.upsertTemplate(
            DayTemplateEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                name = name.trim(),
                description = description.trim(),
                emoji = emoji.ifBlank { "📋" },
                blocksJson = json,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun applyTemplateToDate(
        template: DayTemplateUiModel,
        targetDateKey: String,
        replaceExistingOneTime: Boolean
    ) {
        if (replaceExistingOneTime) {
            val existingFromSameTemplate = dao.getAllBlocksSnapshot().filter {
                it.parsedRepeatType() == RepeatType.ONE_TIME &&
                    it.dateKey == targetDateKey &&
                    it.sourceTemplateId == template.entity.id
            }
            existingFromSameTemplate.forEach {
                dao.deleteCompletionsForBlock(it.id)
                dao.deleteBlockById(it.id)
            }
        }
        val created = template.blocks
            .filter { !it.isEmptyTime() }
            .map { dto ->
                TimeBlockEntity(
                    id = UUID.randomUUID().toString(),
                    title = dto.title,
                    startMinutes = dto.startMinutes,
                    endMinutes = dto.endMinutes,
                    tagId = dto.tagId,
                    emoji = dto.emoji,
                    colorHex = dto.colorHex,
                    notes = dto.notes,
                    repeatType = RepeatType.ONE_TIME.name,
                    dateKey = targetDateKey,
                    reminderEnabled = dto.reminderEnabled,
                    preAlarmMinutes = dto.preAlarmMinutes,
                    alertSound = dto.alertSound,
                    alertVibrate = dto.alertVibrate,
                    alertNotification = dto.alertNotification,
                    alertVoice = dto.alertVoice,
                    customToneUri = dto.customToneUri,
                    customToneTitle = dto.customToneTitle,
                    sourceTemplateId = template.entity.id,
                    customVoiceMessage = dto.customVoiceMessage
                )
            }
        dao.upsertBlocks(created)
    }

    /**
     * Applies a Day Template across selected weekdays (Mon..Sun) as Weekly recurring blocks
     * starting from startDateKey.
     */
    suspend fun applyTemplateToWeekdays(
        template: DayTemplateUiModel,
        selectedWeekdays: Set<Int>,
        startDateKey: String
    ) {
        if (selectedWeekdays.isEmpty()) return
        val csv = selectedWeekdays.sorted().joinToString(",")
        val created = template.blocks
            .filter { !it.isEmptyTime() }
            .map { dto ->
                TimeBlockEntity(
                    id = UUID.randomUUID().toString(),
                    title = dto.title,
                    startMinutes = dto.startMinutes,
                    endMinutes = dto.endMinutes,
                    tagId = dto.tagId,
                    emoji = dto.emoji,
                    colorHex = dto.colorHex,
                    notes = dto.notes,
                    repeatType = RepeatType.WEEKLY.name,
                    dateKey = startDateKey,
                    weeklyDaysCsv = csv,
                    reminderEnabled = dto.reminderEnabled,
                    preAlarmMinutes = dto.preAlarmMinutes,
                    alertSound = dto.alertSound,
                    alertVibrate = dto.alertVibrate,
                    alertNotification = dto.alertNotification,
                    alertVoice = dto.alertVoice,
                    customToneUri = dto.customToneUri,
                    customToneTitle = dto.customToneTitle,
                    sourceTemplateId = template.entity.id,
                    customVoiceMessage = dto.customVoiceMessage
                )
            }
        dao.upsertBlocks(created)
    }

    /**
     * Live-syncs an edited template to all already-applied Schedule blocks linked via sourceTemplateId,
     * preserving their repeatType, anchor dateKey, weeklyDaysCsv, and intervalDays.
     * Returns the total number of synced schedule blocks (0 if template was not yet applied).
     */
    suspend fun syncTemplateToSchedule(template: DayTemplateUiModel): Int {
        val existingLinked = dao.getAllBlocksSnapshot().filter { it.sourceTemplateId == template.entity.id }
        if (existingLinked.isEmpty()) return 0

        data class ScheduleGroupKey(
            val repeatType: String,
            val dateKey: String,
            val weeklyDaysCsv: String,
            val intervalDays: Int
        )

        val distinctGroups = existingLinked
            .map { ScheduleGroupKey(it.repeatType, it.dateKey, it.weeklyDaysCsv, it.intervalDays) }
            .distinct()

        dao.deleteCompletionsForTemplate(template.entity.id)
        dao.deleteBlocksBySourceTemplate(template.entity.id)

        val realDtos = template.blocks.filter { !it.isEmptyTime() }
        val recreated = mutableListOf<TimeBlockEntity>()
        distinctGroups.forEach { group ->
            realDtos.forEach { dto ->
                recreated.add(
                    TimeBlockEntity(
                        id = UUID.randomUUID().toString(),
                        title = dto.title,
                        startMinutes = dto.startMinutes,
                        endMinutes = dto.endMinutes,
                        tagId = dto.tagId,
                        emoji = dto.emoji,
                        colorHex = dto.colorHex,
                        notes = dto.notes,
                        repeatType = group.repeatType,
                        dateKey = group.dateKey,
                        weeklyDaysCsv = group.weeklyDaysCsv,
                        intervalDays = group.intervalDays,
                        reminderEnabled = dto.reminderEnabled,
                        preAlarmMinutes = dto.preAlarmMinutes,
                        alertSound = dto.alertSound,
                        alertVibrate = dto.alertVibrate,
                        alertNotification = dto.alertNotification,
                        alertVoice = dto.alertVoice,
                        customToneUri = dto.customToneUri,
                        customToneTitle = dto.customToneTitle,
                        sourceTemplateId = template.entity.id,
                        customVoiceMessage = dto.customVoiceMessage
                    )
                )
            }
        }
        if (recreated.isNotEmpty()) {
            dao.upsertBlocks(recreated)
        }
        return recreated.size
    }

    suspend fun deleteTemplate(templateId: String) = dao.deleteTemplateAndCascade(templateId)

    // --- Recurrence & Timeline Computation ---
    fun occursOnDate(block: TimeBlockEntity, targetDateKey: String): Boolean {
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

    fun blocksForDate(allBlocks: List<TimeBlockEntity>, dateKey: String): List<TimeBlockEntity> {
        return allBlocks
            .filter { occursOnDate(it, dateKey) }
            .sortedWith(compareBy<TimeBlockEntity> { it.startMinutes }.thenBy { it.endMinutes })
    }

    fun buildTimelineItems(
        blocks: List<TimeBlockEntity>,
        tagsById: Map<String, TagEntity>,
        completedIds: Set<String>,
        dateKey: String,
        todayKey: String,
        nowMinutes: Int,
        nowSecondsOfDay: Int = nowMinutes * 60
    ): List<TimelineItem> {
        if (blocks.isEmpty()) return emptyList()
        val isToday = dateKey == todayKey
        val isPastDate = DateTimeUtils.daysBetween(todayKey, dateKey) < 0

        // Determine first upcoming block if today
        val firstUpcomingId = if (isToday) {
            blocks.firstOrNull { it.startMinutes > nowMinutes }?.id
        } else null

        val result = mutableListOf<TimelineItem>()
        var cursor = 0

        blocks.forEach { block ->
            val clampedStart = block.startMinutes.coerceIn(0, 1440)
            val clampedEnd = block.endMinutes.coerceIn(clampedStart, 1440)
            if (clampedStart > cursor) {
                result.add(
                    TimelineItem.FreeGapItem(
                        startMinutes = cursor,
                        endMinutes = clampedStart
                    )
                )
            }

            val compKey = BlockCompletionEntity.makeId(block.id, dateKey)
            val isCompleted = completedIds.contains(compKey)

            val status = when {
                isToday && nowMinutes in block.startMinutes until block.endMinutes -> BlockStatus.ACTIVE
                isToday && block.id == firstUpcomingId -> BlockStatus.UPCOMING
                isToday && block.endMinutes <= nowMinutes -> BlockStatus.PAST
                isPastDate -> BlockStatus.PAST
                else -> BlockStatus.SCHEDULED
            }

            val totalSec = (block.durationMinutes * 60).coerceAtLeast(60)
            val elapsedSec = if (status == BlockStatus.ACTIVE) {
                (nowSecondsOfDay - block.startMinutes * 60).coerceIn(0, totalSec)
            } else 0

            val progress = if (status == BlockStatus.ACTIVE) {
                (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
            } else if (isCompleted || status == BlockStatus.PAST) {
                1f
            } else {
                0f
            }

            val remainingSec = if (status == BlockStatus.ACTIVE) {
                (totalSec - elapsedSec).coerceAtLeast(0)
            } else {
                totalSec
            }

            val remainingMins = if (status == BlockStatus.ACTIVE) {
                ((remainingSec + 59) / 60).coerceAtLeast(0)
            } else {
                block.durationMinutes
            }

            result.add(
                TimelineItem.BlockItem(
                    block = block,
                    tag = tagsById[block.tagId],
                    status = status,
                    isCompleted = isCompleted,
                    progressFraction = progress,
                    remainingMinutes = remainingMins,
                    remainingSeconds = remainingSec
                )
            )
            cursor = maxOf(cursor, clampedEnd)
        }

        if (cursor < 1440) {
            result.add(
                TimelineItem.FreeGapItem(
                    startMinutes = cursor,
                    endMinutes = 1440
                )
            )
        }
        return result
    }

    /**
     * Computes merged non-overlapping scheduled minutes for a day (never exceeds 1440m).
     */
    fun computeMergedScheduledMinutes(blocks: List<TimeBlockEntity>): Int {
        if (blocks.isEmpty()) return 0
        val sorted = blocks.sortedBy { it.startMinutes }
        var total = 0
        var curStart = sorted[0].startMinutes.coerceIn(0, 1440)
        var curEnd = sorted[0].endMinutes.coerceIn(curStart, 1440)
        for (i in 1 until sorted.size) {
            val s = sorted[i].startMinutes.coerceIn(0, 1440)
            val e = sorted[i].endMinutes.coerceIn(s, 1440)
            if (s <= curEnd) {
                curEnd = maxOf(curEnd, e)
            } else {
                total += (curEnd - curStart)
                curStart = s
                curEnd = e
            }
        }
        total += (curEnd - curStart)
        return total.coerceIn(0, 1440)
    }

    fun computePeriodAnalytics(
        period: AnalyticsPeriod,
        anchorDateKey: String,
        allBlocks: List<TimeBlockEntity>,
        tags: List<TagEntity>,
        completedIds: Set<String>
    ): AnalyticsSnapshot {
        val monthRanges = when (period) {
            AnalyticsPeriod.HALF_YEARLY -> DateTimeUtils.monthRangesEndingAt(anchorDateKey, 6)
            AnalyticsPeriod.YEARLY -> DateTimeUtils.monthRangesEndingAt(anchorDateKey, 12)
            else -> emptyList()
        }

        val dateKeys: List<String> = when (period) {
            AnalyticsPeriod.DAILY -> listOf(anchorDateKey)
            AnalyticsPeriod.WEEKLY -> DateTimeUtils.last7DateKeys(anchorDateKey)
            AnalyticsPeriod.MONTHLY -> DateTimeUtils.dateKeysInLastDays(anchorDateKey, 30)
            AnalyticsPeriod.HALF_YEARLY,
            AnalyticsPeriod.YEARLY -> monthRanges.flatMap { it.dateKeys }
        }

        val rangeLabel = when (period) {
            AnalyticsPeriod.DAILY -> DateTimeUtils.formatShortDateWithYear(anchorDateKey)
            AnalyticsPeriod.WEEKLY -> "${DateTimeUtils.formatMonthDayShort(dateKeys.first())} – ${DateTimeUtils.formatMonthDayShort(dateKeys.last())}"
            AnalyticsPeriod.MONTHLY -> "30 Days · ${DateTimeUtils.formatMonthDayShort(dateKeys.first())} – ${DateTimeUtils.formatMonthDayShort(dateKeys.last())}"
            AnalyticsPeriod.HALF_YEARLY -> "6 Months · ${monthRanges.first().shortLabel} – ${monthRanges.last().fullLabel}"
            AnalyticsPeriod.YEARLY -> "12 Months · ${monthRanges.first().fullLabel} – ${monthRanges.last().fullLabel}"
        }

        return computeAnalyticsInternal(
            period = period,
            periodRangeLabel = rangeLabel,
            dateKeys = dateKeys,
            monthRanges = monthRanges,
            anchorDateKey = anchorDateKey,
            allBlocks = allBlocks,
            tags = tags,
            completedIds = completedIds
        )
    }

    fun computeAnalytics(
        dateKeys: List<String>,
        allBlocks: List<TimeBlockEntity>,
        tags: List<TagEntity>,
        completedIds: Set<String>
    ): AnalyticsSnapshot {
        val period = if (dateKeys.size <= 1) AnalyticsPeriod.DAILY else AnalyticsPeriod.WEEKLY
        val anchor = dateKeys.lastOrNull() ?: DateTimeUtils.todayDateKey()
        val label = if (dateKeys.size <= 1) {
            DateTimeUtils.formatShortDateWithYear(anchor)
        } else {
            "${DateTimeUtils.formatMonthDayShort(dateKeys.first())} – ${DateTimeUtils.formatMonthDayShort(dateKeys.last())}"
        }
        return computeAnalyticsInternal(
            period = period,
            periodRangeLabel = label,
            dateKeys = dateKeys,
            monthRanges = emptyList(),
            anchorDateKey = anchor,
            allBlocks = allBlocks,
            tags = tags,
            completedIds = completedIds
        )
    }

    private fun computeAnalyticsInternal(
        period: AnalyticsPeriod,
        periodRangeLabel: String,
        dateKeys: List<String>,
        monthRanges: List<DateTimeUtils.MonthDateRange>,
        anchorDateKey: String,
        allBlocks: List<TimeBlockEntity>,
        tags: List<TagEntity>,
        completedIds: Set<String>
    ): AnalyticsSnapshot {
        val tagsById = tags.associateBy { it.id }
        val fallbackTag = tags.firstOrNull() ?: defaultTags().last()

        val tagTotals = mutableMapOf<String, Int>()
        var totalScheduledMerged = 0
        var totalBlocksCount = 0
        var completedCount = 0
        var activeDaysCount = 0
        var weekdayScheduledMinutes = 0
        var weekendScheduledMinutes = 0

        var morningMins = 0     // 05:00 - 12:00 (300..720)
        var afternoonMins = 0   // 12:00 - 17:00 (720..1020)
        var eveningMins = 0     // 17:00 - 21:00 (1020..1260)
        var nightMins = 0       // 21:00 - 05:00 (0..300 + 1260..1440)

        var bestStreak = 0
        var runningStreak = 0
        val dayHasCompletion = mutableListOf<Boolean>()

        val dailyBars = mutableListOf<DailyBarStat>()
        val dayStatsByKey = mutableMapOf<String, Triple<Int, Int, Int>>() // scheduled, completed, total
        val dayTagMapByKey = mutableMapOf<String, Map<String, Int>>()

        // For Daily 4-hour block buckets
        val dailySlotScheduled = IntArray(6)
        val dailySlotTags = Array(6) { mutableMapOf<String, Int>() }

        dateKeys.forEach { dk ->
            val dayBlocks = blocksForDate(allBlocks, dk)
            val dayTotal = dayBlocks.size
            val dayCompleted = dayBlocks.count { b ->
                completedIds.contains(BlockCompletionEntity.makeId(b.id, dk))
            }
            totalBlocksCount += dayTotal
            completedCount += dayCompleted

            if (dayCompleted > 0) {
                runningStreak++
                if (runningStreak > bestStreak) bestStreak = runningStreak
                dayHasCompletion.add(true)
            } else {
                runningStreak = 0
                dayHasCompletion.add(false)
            }

            val dayScheduled = computeMergedScheduledMinutes(dayBlocks)
            if (dayScheduled > 0) activeDaysCount++
            totalScheduledMerged += dayScheduled

            val dow = DateTimeUtils.dayOfWeekIso(dk)
            if (dow <= 5) {
                weekdayScheduledMinutes += dayScheduled
            } else {
                weekendScheduledMinutes += dayScheduled
            }

            val dayTagMap = mutableMapOf<String, Int>()
            dayBlocks.forEach { b ->
                val resolvedTagId = if (tagsById.containsKey(b.tagId)) b.tagId else fallbackTag.id
                tagTotals[resolvedTagId] = (tagTotals[resolvedTagId] ?: 0) + b.durationMinutes
                dayTagMap[resolvedTagId] = (dayTagMap[resolvedTagId] ?: 0) + b.durationMinutes

                val s = b.startMinutes.coerceIn(0, 1440)
                val e = b.endMinutes.coerceIn(s, 1440)
                morningMins += overlapMinutes(s, e, 300, 720)
                afternoonMins += overlapMinutes(s, e, 720, 1020)
                eveningMins += overlapMinutes(s, e, 1020, 1260)
                nightMins += overlapMinutes(s, e, 0, 300) + overlapMinutes(s, e, 1260, 1440)

                if (period == AnalyticsPeriod.DAILY && dk == anchorDateKey) {
                    for (slotIdx in 0 until 6) {
                        val slotStart = slotIdx * 240
                        val slotEnd = slotStart + 240
                        val ov = overlapMinutes(s, e, slotStart, slotEnd)
                        if (ov > 0) {
                            dailySlotScheduled[slotIdx] = (dailySlotScheduled[slotIdx] + ov).coerceAtMost(240)
                            dailySlotTags[slotIdx][resolvedTagId] = (dailySlotTags[slotIdx][resolvedTagId] ?: 0) + ov
                        }
                    }
                }
            }

            dayStatsByKey[dk] = Triple(dayScheduled, dayCompleted, dayTotal)
            dayTagMapByKey[dk] = dayTagMap

            dailyBars.add(
                DailyBarStat(
                    dateKey = dk,
                    shortDayLabel = DateTimeUtils.formatShortWeekday(dk),
                    scheduledMinutes = dayScheduled,
                    freeMinutes = (1440 - dayScheduled).coerceAtLeast(0),
                    tagMinutes = dayTagMap.entries
                        .sortedByDescending { it.value }
                        .map { (tid, mins) ->
                            val hex = tagsById[tid]?.colorHex ?: fallbackTag.colorHex
                            hex to mins
                        }
                )
            )
        }

        // Current streak ending at last day (or yesterday if last day has 0 completions so far)
        var currentStreak = 0
        if (dayHasCompletion.isNotEmpty()) {
            var idx = dayHasCompletion.lastIndex
            if (!dayHasCompletion[idx] && idx > 0 && dayHasCompletion[idx - 1]) {
                idx -= 1
            }
            while (idx >= 0 && dayHasCompletion[idx]) {
                currentStreak++
                idx--
            }
        }

        val totalTagSum = tagTotals.values.sum().coerceAtLeast(1)
        val tagStats = tagTotals.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .mapNotNull { (tid, mins) ->
                val tag = tagsById[tid] ?: return@mapNotNull null
                TagStatItem(
                    tag = tag,
                    minutes = mins,
                    percentageOfScheduled = (mins.toFloat() / totalTagSum.toFloat()) * 100f
                )
            }

        val totalTodSum = (morningMins + afternoonMins + eveningMins + nightMins).coerceAtLeast(1)
        val timeOfDayStats = listOf(
            TimeOfDayStat("Morning", "5 AM – 12 PM", "🌅", morningMins, (morningMins.toFloat() / totalTodSum) * 100f),
            TimeOfDayStat("Afternoon", "12 PM – 5 PM", "☀️", afternoonMins, (afternoonMins.toFloat() / totalTodSum) * 100f),
            TimeOfDayStat("Evening", "5 PM – 9 PM", "🌆", eveningMins, (eveningMins.toFloat() / totalTodSum) * 100f),
            TimeOfDayStat("Night", "9 PM – 5 AM", "🌙", nightMins, (nightMins.toFloat() / totalTodSum) * 100f)
        )

        val trendBars: List<AnalyticsBucketBar> = when (period) {
            AnalyticsPeriod.DAILY -> {
                val labels = listOf("12a–4a", "4a–8a", "8a–12p", "12p–4p", "4p–8p", "8p–12a")
                (0 until 6).map { idx ->
                    val tagPairs = dailySlotTags[idx].entries
                        .sortedByDescending { it.value }
                        .map { (tid, mins) -> (tagsById[tid]?.colorHex ?: fallbackTag.colorHex) to mins }
                    AnalyticsBucketBar(
                        id = "slot_$idx",
                        label = labels[idx],
                        scheduledMinutes = dailySlotScheduled[idx],
                        capacityMinutes = 240,
                        completedBlocks = 0,
                        totalBlocks = 0,
                        isCurrent = false,
                        tagMinutes = tagPairs
                    )
                }
            }
            AnalyticsPeriod.WEEKLY -> {
                dailyBars.map { day ->
                    val stats = dayStatsByKey[day.dateKey] ?: Triple(0, 0, 0)
                    AnalyticsBucketBar(
                        id = day.dateKey,
                        label = day.shortDayLabel.take(3),
                        scheduledMinutes = day.scheduledMinutes,
                        capacityMinutes = 1440,
                        completedBlocks = stats.second,
                        totalBlocks = stats.third,
                        isCurrent = day.dateKey == anchorDateKey,
                        tagMinutes = day.tagMinutes
                    )
                }
            }
            AnalyticsPeriod.MONTHLY -> {
                dailyBars.map { day ->
                    val stats = dayStatsByKey[day.dateKey] ?: Triple(0, 0, 0)
                    AnalyticsBucketBar(
                        id = day.dateKey,
                        label = DateTimeUtils.formatDayNumber(day.dateKey),
                        scheduledMinutes = day.scheduledMinutes,
                        capacityMinutes = 1440,
                        completedBlocks = stats.second,
                        totalBlocks = stats.third,
                        isCurrent = day.dateKey == anchorDateKey,
                        tagMinutes = day.tagMinutes
                    )
                }
            }
            AnalyticsPeriod.HALF_YEARLY,
            AnalyticsPeriod.YEARLY -> {
                monthRanges.mapIndexed { idx, mRange ->
                    var mScheduled = 0
                    var mCompleted = 0
                    var mTotal = 0
                    val mTags = mutableMapOf<String, Int>()
                    mRange.dateKeys.forEach { dk ->
                        val stats = dayStatsByKey[dk]
                        if (stats != null) {
                            mScheduled += stats.first
                            mCompleted += stats.second
                            mTotal += stats.third
                        }
                        dayTagMapByKey[dk]?.forEach { (tid, mins) ->
                            mTags[tid] = (mTags[tid] ?: 0) + mins
                        }
                    }
                    AnalyticsBucketBar(
                        id = "month_${idx}_${mRange.shortLabel}",
                        label = mRange.shortLabel,
                        scheduledMinutes = mScheduled,
                        capacityMinutes = (mRange.dateKeys.size * 1440).coerceAtLeast(1440),
                        completedBlocks = mCompleted,
                        totalBlocks = mTotal,
                        isCurrent = mRange.isCurrentMonth,
                        tagMinutes = mTags.entries
                            .sortedByDescending { it.value }
                            .map { (tid, mins) -> (tagsById[tid]?.colorHex ?: fallbackTag.colorHex) to mins }
                    )
                }
            }
        }

        val peakBucket = trendBars.maxByOrNull { it.scheduledMinutes }
        val totalCapacity = (dateKeys.size * 1440).coerceAtLeast(1440)
        val totalFree = (totalCapacity - totalScheduledMerged).coerceAtLeast(0)
        val avgDaily = if (dateKeys.isNotEmpty()) totalScheduledMerged / dateKeys.size else 0

        return AnalyticsSnapshot(
            period = period,
            periodRangeLabel = periodRangeLabel,
            totalScheduledMinutes = totalScheduledMerged,
            totalFreeMinutes = totalFree,
            totalCapacityMinutes = totalCapacity,
            totalBlocksCount = totalBlocksCount,
            completedBlocksCount = completedCount,
            activeDaysCount = activeDaysCount,
            totalDaysCount = dateKeys.size.coerceAtLeast(1),
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            avgDailyScheduledMinutes = avgDaily,
            peakBucketLabel = if ((peakBucket?.scheduledMinutes ?: 0) > 0) peakBucket?.label ?: "—" else "—",
            peakBucketMinutes = peakBucket?.scheduledMinutes ?: 0,
            weekdayScheduledMinutes = weekdayScheduledMinutes,
            weekendScheduledMinutes = weekendScheduledMinutes,
            timeOfDayStats = timeOfDayStats,
            tagStats = tagStats,
            dailyBars = dailyBars,
            trendBars = trendBars
        )
    }

    private fun overlapMinutes(startA: Int, endA: Int, startB: Int, endB: Int): Int {
        val s = maxOf(startA, startB)
        val e = minOf(endA, endB)
        return (e - s).coerceAtLeast(0)
    }

    // --- JSON Export & Import ---
    suspend fun exportToJson(): String {
        val tags = dao.getTagsSnapshot()
        val blocks = dao.getAllBlocksSnapshot()
        val completions = dao.getAllCompletionsSnapshot()
        val templates = dao.getTemplatesSnapshot()
        val customReminders = dao.getCustomRemindersSnapshot()
        val prefs = preferencesRepository.getSnapshot()

        val payload = CadenceBackupPayload(
            schemaVersion = 3,
            appName = "Time Flow",
            exportedAt = System.currentTimeMillis(),
            tags = tags.map {
                BackupTagDto(it.id, it.name, it.emoji, it.colorHex, it.isDefault, it.sortOrder)
            },
            blocks = blocks.map {
                BackupBlockDto(
                    id = it.id,
                    title = it.title,
                    startMinutes = it.startMinutes,
                    endMinutes = it.endMinutes,
                    tagId = it.tagId,
                    emoji = it.emoji,
                    colorHex = it.colorHex,
                    notes = it.notes,
                    repeatType = it.repeatType,
                    dateKey = it.dateKey,
                    weeklyDaysCsv = it.weeklyDaysCsv,
                    intervalDays = it.intervalDays,
                    reminderEnabled = it.reminderEnabled,
                    preAlarmMinutes = it.preAlarmMinutes,
                    alertSound = it.alertSound,
                    alertVibrate = it.alertVibrate,
                    alertNotification = it.alertNotification,
                    alertVoice = it.alertVoice,
                    customToneUri = it.customToneUri,
                    customToneTitle = it.customToneTitle,
                    sourceTemplateId = it.sourceTemplateId,
                    createdAt = it.createdAt,
                    customVoiceMessage = it.customVoiceMessage
                )
            },
            completions = completions.map {
                BackupCompletionDto(it.id, it.blockId, it.dateKey, it.completedAt)
            },
            templates = templates.map {
                BackupTemplateDto(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    emoji = it.emoji,
                    blocks = decodeTemplateBlocks(it.blocksJson),
                    createdAt = it.createdAt
                )
            },
            customReminders = customReminders.map { r ->
                BackupCustomReminderDto(
                    id = r.id,
                    title = r.title,
                    notes = r.notes,
                    emoji = r.emoji,
                    colorHex = r.colorHex,
                    dateKey = r.dateKey,
                    timeMinutes = r.timeMinutes,
                    repeatType = r.repeatType,
                    weeklyDaysCsv = r.weeklyDaysCsv,
                    intervalDays = r.intervalDays,
                    reminderEnabled = r.reminderEnabled,
                    preAlarmMinutes = r.preAlarmMinutes,
                    alertSound = r.alertSound,
                    alertVibrate = r.alertVibrate,
                    alertNotification = r.alertNotification,
                    alertVoice = r.alertVoice,
                    builtInToneId = r.builtInToneId,
                    customToneUri = r.customToneUri,
                    customToneTitle = r.customToneTitle,
                    customVoiceMessage = r.customVoiceMessage,
                    isCompleted = r.isCompleted,
                    createdAt = r.createdAt
                )
            },
            preferences = BackupPreferencesDto(
                themeMode = prefs.themeMode.name,
                voiceLanguage = prefs.voiceLanguage.code,
                selectedTone = prefs.selectedTone.id,
                globalPreAlarmMinutes = prefs.globalPreAlarmMinutes,
                enforceGlobalPreAlarm = prefs.enforceGlobalPreAlarm,
                use24HourFormat = prefs.use24HourFormat,
                speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                defaultVoiceMessage = prefs.defaultVoiceMessage
            )
        )
        return backupAdapter.toJson(payload)
    }

    suspend fun importFromJson(jsonString: String): Result<String> {
        return try {
            val payload = backupAdapter.fromJson(jsonString.trim())
                ?: return Result.failure(IllegalArgumentException("Empty or unreadable JSON backup."))

            val tags = if (payload.tags.isNotEmpty()) {
                payload.tags.map {
                    TagEntity(it.id, it.name, it.emoji, it.colorHex, it.isDefault, it.sortOrder)
                }
            } else {
                defaultTags()
            }

            val blocks = payload.blocks.map {
                TimeBlockEntity(
                    id = it.id,
                    title = it.title,
                    startMinutes = it.startMinutes.coerceIn(0, 1439),
                    endMinutes = it.endMinutes.coerceIn((it.startMinutes + 1).coerceAtMost(1440), 1440),
                    tagId = it.tagId,
                    emoji = it.emoji,
                    colorHex = it.colorHex,
                    notes = it.notes,
                    repeatType = it.repeatType,
                    dateKey = it.dateKey,
                    weeklyDaysCsv = it.weeklyDaysCsv,
                    intervalDays = it.intervalDays.coerceAtLeast(1),
                    reminderEnabled = it.reminderEnabled,
                    preAlarmMinutes = it.preAlarmMinutes.coerceAtLeast(0),
                    alertSound = it.alertSound,
                    alertVibrate = it.alertVibrate,
                    alertNotification = it.alertNotification,
                    alertVoice = it.alertVoice,
                    customToneUri = it.customToneUri,
                    customToneTitle = it.customToneTitle,
                    sourceTemplateId = it.sourceTemplateId,
                    createdAt = it.createdAt,
                    customVoiceMessage = it.customVoiceMessage
                )
            }

            val completions = payload.completions.map {
                BlockCompletionEntity(it.id, it.blockId, it.dateKey, it.completedAt)
            }

            val templates = payload.templates.map {
                DayTemplateEntity(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    emoji = it.emoji,
                    blocksJson = encodeTemplateBlocks(it.blocks),
                    createdAt = it.createdAt
                )
            }

            val customReminders = payload.customReminders.map { r ->
                CustomReminderEntity(
                    id = r.id,
                    title = r.title,
                    notes = r.notes,
                    emoji = r.emoji,
                    colorHex = r.colorHex,
                    dateKey = r.dateKey,
                    timeMinutes = r.timeMinutes.coerceIn(0, 1439),
                    repeatType = r.repeatType,
                    weeklyDaysCsv = r.weeklyDaysCsv,
                    intervalDays = r.intervalDays.coerceAtLeast(1),
                    reminderEnabled = r.reminderEnabled,
                    preAlarmMinutes = r.preAlarmMinutes.coerceAtLeast(0),
                    alertSound = r.alertSound,
                    alertVibrate = r.alertVibrate,
                    alertNotification = r.alertNotification,
                    alertVoice = r.alertVoice,
                    builtInToneId = r.builtInToneId,
                    customToneUri = r.customToneUri,
                    customToneTitle = r.customToneTitle,
                    customVoiceMessage = r.customVoiceMessage,
                    isCompleted = r.isCompleted,
                    createdAt = r.createdAt
                )
            }

            dao.replaceAllData(tags, blocks, completions, templates, customReminders)

            payload.preferences?.let { p ->
                val mode = ThemeMode.entries.firstOrNull { it.name == p.themeMode } ?: ThemeMode.SYSTEM
                preferencesRepository.setThemeMode(mode)
                preferencesRepository.setVoiceLanguage(VoiceLanguage.fromCode(p.voiceLanguage))
                preferencesRepository.setAlertTone(com.example.util.AlertTone.fromId(p.selectedTone))
                preferencesRepository.setGlobalPreAlarmMinutes(p.globalPreAlarmMinutes)
                preferencesRepository.setEnforceGlobalPreAlarm(p.enforceGlobalPreAlarm)
                preferencesRepository.setUse24HourFormat(p.use24HourFormat)
                preferencesRepository.setSpeakTimeAfterAlert(p.speakTimeAfterAlert)
                preferencesRepository.setDefaultVoiceMessage(p.defaultVoiceMessage)
            }

            Result.success("Restored ${blocks.size} blocks, ${templates.size} templates, ${customReminders.size} reminders.")
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid Time Flow JSON: ${e.localizedMessage ?: "Parse error"}"))
        }
    }

    private fun encodeTemplateBlocks(blocks: List<TemplateBlockDto>): String {
        return templateListAdapter.toJson(TemplateBlockListWrapper(blocks))
    }

    private fun decodeTemplateBlocks(json: String): List<TemplateBlockDto> {
        return try {
            templateListAdapter.fromJson(json)?.blocks ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun defaultTags(): List<TagEntity> = listOf(
        TagEntity(id = "tag_study", name = "Study", emoji = "📚", colorHex = "#D94E28", isDefault = true, sortOrder = 0),
        TagEntity(id = "tag_work", name = "Work", emoji = "💻", colorHex = "#2563EB", isDefault = true, sortOrder = 1),
        TagEntity(id = "tag_health", name = "Health", emoji = "🏃", colorHex = "#0F766E", isDefault = true, sortOrder = 2),
        TagEntity(id = "tag_rest", name = "Rest", emoji = "😴", colorHex = "#7C3AED", isDefault = true, sortOrder = 3),
        TagEntity(id = "tag_personal", name = "Personal", emoji = "🌿", colorHex = "#D97706", isDefault = true, sortOrder = 4),
        TagEntity(id = "tag_screen", name = "Screen/Misc", emoji = "📱", colorHex = "#475569", isDefault = true, sortOrder = 5)
    )

    private fun defaultStarterTemplates(): List<DayTemplateEntity> {
        val weekdayStudy = listOf(
            TemplateBlockDto("Morning Mobility & Run", 7 * 60, 7 * 60 + 45, "tag_health", "🏃", "#0F766E", "Warmup, 25m outdoor run, stretch"),
            TemplateBlockDto("Deep Study Session I", 9 * 60, 11 * 60, "tag_study", "📚", "#D94E28", "Core concepts & problem sets (phone away)"),
            TemplateBlockDto("Project Work & Admin", 11 * 60 + 30, 13 * 60, "tag_work", "💻", "#2563EB", "Emails, planning, deliverables"),
            TemplateBlockDto("Lunch & Recharge", 13 * 60, 14 * 60, "tag_rest", "🍽️", "#7C3AED", "Unplugged meal and short walk"),
            TemplateBlockDto("Deep Study Session II", 14 * 60 + 30, 16 * 60 + 30, "tag_study", "🧠", "#D94E28", "Practice drills & spaced repetition"),
            TemplateBlockDto("Evening Wind-Down & Reading", 21 * 60, 22 * 60, "tag_personal", "📖", "#D97706", "Light reading, prepare tomorrow's blocks")
        )

        val weekend = listOf(
            TemplateBlockDto("Slow Morning & Coffee", 8 * 60 + 30, 9 * 60 + 30, "tag_rest", "☕", "#7C3AED", "No rush, journal & plan weekend"),
            TemplateBlockDto("Outdoor Workout", 10 * 60, 11 * 60, "tag_health", "🏋️", "#0F766E", "Strength or long walk"),
            TemplateBlockDto("Creative Side Project", 14 * 60, 16 * 60, "tag_personal", "🎨", "#D97706", "Build, sketch, or explore hobbies"),
            TemplateBlockDto("Weekly Review & Prep", 18 * 60, 19 * 60, "tag_work", "🎯", "#2563EB", "Review analytics & set next week's routine")
        )

        val examPrep = listOf(
            TemplateBlockDto("Active Recall Block 1", 6 * 60 + 30, 8 * 60 + 30, "tag_study", "📚", "#D94E28", "High-weight chapters & flashcards"),
            TemplateBlockDto("Breakfast & Stretch", 8 * 60 + 30, 9 * 60 + 15, "tag_health", "🧘", "#0F766E", "Hydrate and reset focus"),
            TemplateBlockDto("Mock Test Simulation", 9 * 60 + 30, 12 * 60, "tag_study", "📝", "#D94E28", "Timed exam conditions"),
            TemplateBlockDto("Lunch & Power Nap", 12 * 60 + 30, 14 * 60, "tag_rest", "😴", "#7C3AED", "25m nap + healthy lunch"),
            TemplateBlockDto("Error Analysis & Weak Topics", 14 * 60 + 30, 17 * 60, "tag_study", "🔬", "#D94E28", "Review missed mock questions"),
            TemplateBlockDto("Evening Walk", 17 * 60 + 30, 18 * 60 + 15, "tag_health", "🚶", "#0F766E", "Fresh air without screens"),
            TemplateBlockDto("Light Formula Revision", 20 * 60, 21 * 60 + 15, "tag_study", "🧠", "#D94E28", "Quick review before sleep")
        )

        val now = System.currentTimeMillis()
        return listOf(
            DayTemplateEntity(
                id = "tpl_weekday_study",
                name = "Weekday Study",
                description = "Balanced deep study blocks, movement, work, and recovery.",
                emoji = "📚",
                blocksJson = encodeTemplateBlocks(normalizeTemplateBlocksWithEmptyTime(weekdayStudy)),
                createdAt = now
            ),
            DayTemplateEntity(
                id = "tpl_exam_prep",
                name = "Exam Prep Sprint",
                description = "Structured active recall, timed mock test, and error analysis.",
                emoji = "🎯",
                blocksJson = encodeTemplateBlocks(normalizeTemplateBlocksWithEmptyTime(examPrep)),
                createdAt = now - 1000
            ),
            DayTemplateEntity(
                id = "tpl_weekend",
                name = "Weekend Recharge",
                description = "Restorative pace with workout, creative time, and weekly prep.",
                emoji = "🌿",
                blocksJson = encodeTemplateBlocks(normalizeTemplateBlocksWithEmptyTime(weekend)),
                createdAt = now - 2000
            )
        )
    }
}
