package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CadenceDao {

    // Tags
    @Query("SELECT * FROM tags ORDER BY sortOrder ASC, name ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY sortOrder ASC, name ASC")
    suspend fun getTagsSnapshot(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTags(tags: List<TagEntity>)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTagById(id: String)

    @Query("DELETE FROM tags")
    suspend fun clearTags()

    // Time Blocks
    @Query("SELECT * FROM time_blocks ORDER BY startMinutes ASC, createdAt ASC")
    fun observeAllBlocks(): Flow<List<TimeBlockEntity>>

    @Query("SELECT * FROM time_blocks ORDER BY startMinutes ASC, createdAt ASC")
    suspend fun getAllBlocksSnapshot(): List<TimeBlockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlock(block: TimeBlockEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlocks(blocks: List<TimeBlockEntity>)

    @Query("DELETE FROM time_blocks WHERE id = :id")
    suspend fun deleteBlockById(id: String)

    @Query("DELETE FROM time_blocks")
    suspend fun clearBlocks()

    // Completions
    @Query("SELECT * FROM block_completions")
    fun observeAllCompletions(): Flow<List<BlockCompletionEntity>>

    @Query("SELECT * FROM block_completions")
    suspend fun getAllCompletionsSnapshot(): List<BlockCompletionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompletion(completion: BlockCompletionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompletions(completions: List<BlockCompletionEntity>)

    @Query("DELETE FROM block_completions WHERE id = :id")
    suspend fun deleteCompletionById(id: String)

    @Query("DELETE FROM block_completions WHERE blockId = :blockId")
    suspend fun deleteCompletionsForBlock(blockId: String)

    @Query("DELETE FROM block_completions")
    suspend fun clearCompletions()

    // Day Templates
    @Query("SELECT * FROM day_templates ORDER BY createdAt DESC")
    fun observeTemplates(): Flow<List<DayTemplateEntity>>

    @Query("SELECT * FROM day_templates ORDER BY createdAt DESC")
    suspend fun getTemplatesSnapshot(): List<DayTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: DayTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<DayTemplateEntity>)

    @Query("DELETE FROM day_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: String)

    @Query("DELETE FROM block_completions WHERE blockId IN (SELECT id FROM time_blocks WHERE sourceTemplateId = :templateId)")
    suspend fun deleteCompletionsForTemplate(templateId: String)

    @Query("DELETE FROM time_blocks WHERE sourceTemplateId = :templateId")
    suspend fun deleteBlocksBySourceTemplate(templateId: String)

    @Transaction
    suspend fun deleteTemplateAndCascade(templateId: String) {
        deleteCompletionsForTemplate(templateId)
        deleteBlocksBySourceTemplate(templateId)
        deleteTemplateById(templateId)
    }

    @Query("DELETE FROM day_templates")
    suspend fun clearTemplates()

    // Custom Reminders
    @Query("SELECT * FROM custom_reminders ORDER BY isCompleted ASC, dateKey ASC, timeMinutes ASC, createdAt DESC")
    fun observeCustomReminders(): Flow<List<CustomReminderEntity>>

    @Query("SELECT * FROM custom_reminders ORDER BY isCompleted ASC, dateKey ASC, timeMinutes ASC, createdAt DESC")
    suspend fun getCustomRemindersSnapshot(): List<CustomReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomReminder(reminder: CustomReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomReminders(reminders: List<CustomReminderEntity>)

    @Query("DELETE FROM custom_reminders WHERE id = :id")
    suspend fun deleteCustomReminderById(id: String)

    @Query("DELETE FROM custom_reminders")
    suspend fun clearCustomReminders()

    @Transaction
    suspend fun replaceAllData(
        tags: List<TagEntity>,
        blocks: List<TimeBlockEntity>,
        completions: List<BlockCompletionEntity>,
        templates: List<DayTemplateEntity>,
        customReminders: List<CustomReminderEntity> = emptyList()
    ) {
        clearCompletions()
        clearBlocks()
        clearTemplates()
        clearTags()
        clearCustomReminders()
        if (tags.isNotEmpty()) upsertTags(tags)
        if (blocks.isNotEmpty()) upsertBlocks(blocks)
        if (completions.isNotEmpty()) upsertCompletions(completions)
        if (templates.isNotEmpty()) upsertTemplates(templates)
        if (customReminders.isNotEmpty()) upsertCustomReminders(customReminders)
    }
}
