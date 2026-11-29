package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BlockCompletionEntity
import com.example.data.CadenceDatabase
import com.example.data.CadenceRepository
import com.example.data.DayTemplateEntity
import com.example.data.DayTemplateUiModel
import com.example.data.PreferencesRepository
import com.example.data.TemplateBlockDto
import com.example.data.TimeBlockEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TemplateCascadeTest {

    private lateinit var db: CadenceDatabase
    private lateinit var repository: CadenceRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CadenceRepository(
            dao = db.cadenceDao(),
            ledgerDao = db.ledgerDao(),
            preferencesRepository = PreferencesRepository(context)
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun deleting_template_cascades_only_its_applied_blocks_and_preserves_other_templates_and_standalone_blocks() = runBlocking {
        val dao = db.cadenceDao()

        val tplA = DayTemplateEntity(id = "tpl_a", name = "Template A", emoji = "📘")
        val tplB = DayTemplateEntity(id = "tpl_b", name = "Template B", emoji = "📕")
        dao.upsertTemplates(listOf(tplA, tplB))

        val modelA = DayTemplateUiModel(
            entity = tplA,
            blocks = listOf(
                TemplateBlockDto("A Morning", 420, 480, "tag_study", "📚", "#1D4ED8"),
                TemplateBlockDto("A Evening", 1080, 1140, "tag_work", "💻", "#E11D48")
            )
        )
        val modelB = DayTemplateUiModel(
            entity = tplB,
            blocks = listOf(
                TemplateBlockDto("B Afternoon", 780, 840, "tag_health", "🏃", "#059669")
            )
        )

        repository.applyTemplateToDate(modelA, "2026-11-28", replaceExistingOneTime = false)
        repository.applyTemplateToDate(modelB, "2026-11-28", replaceExistingOneTime = false)

        val standalone = TimeBlockEntity(
            id = "standalone_1",
            title = "Independent Single Block",
            startMinutes = 540,
            endMinutes = 600,
            tagId = "tag_personal",
            emoji = "🌿",
            colorHex = "#1D4ED8",
            dateKey = "2026-11-28",
            sourceTemplateId = null
        )
        repository.saveBlock(standalone)

        val beforeBlocks = dao.getAllBlocksSnapshot()
        assertEquals(4, beforeBlocks.size)

        // Mark one block from Template A as completed
        val aBlockId = beforeBlocks.first { it.sourceTemplateId == "tpl_a" }.id
        dao.upsertCompletion(
            BlockCompletionEntity(
                id = BlockCompletionEntity.makeId(aBlockId, "2026-11-28"),
                blockId = aBlockId,
                dateKey = "2026-11-28"
            )
        )

        // Delete Template A
        repository.deleteTemplate("tpl_a")

        val afterTemplates = dao.getTemplatesSnapshot()
        val afterBlocks = dao.getAllBlocksSnapshot()
        val afterCompletions = dao.getAllCompletionsSnapshot()

        assertEquals(listOf("tpl_b"), afterTemplates.map { it.id })
        assertEquals(2, afterBlocks.size)
        assertTrue(afterBlocks.none { it.sourceTemplateId == "tpl_a" })
        assertTrue(afterBlocks.any { it.sourceTemplateId == "tpl_b" && it.title == "B Afternoon" })
        assertTrue(afterBlocks.any { it.id == "standalone_1" && it.sourceTemplateId == null })
        assertTrue(afterCompletions.isEmpty())
    }

    @Test
    fun template_auto_fills_empty_time_slots_and_skips_them_when_applied() = runBlocking {
        repository.saveCustomTemplate(
            existingId = "tpl_empty_test",
            name = "School Routine",
            description = "Morning & afternoon slots",
            emoji = "🏫",
            blocks = listOf(
                TemplateBlockDto("Morning Assembly", 480, 510, "tag_study", "📚", "#1D4ED8"),
                TemplateBlockDto("Math Period", 600, 660, "tag_study", "📐", "#E11D48")
            )
        )

        val savedTemplate = db.cadenceDao().getTemplatesSnapshot().first { it.id == "tpl_empty_test" }
        val blocks = repository.normalizeTemplateBlocksWithEmptyTime(
            listOf(
                TemplateBlockDto("Morning Assembly", 480, 510, "tag_study", "📚", "#1D4ED8"),
                TemplateBlockDto("Math Period", 600, 660, "tag_study", "📐", "#E11D48")
            )
        )

        // Should produce 5 segments covering full 0..1440 day:
        // [0..480 Empty Time], [480..510 Assembly], [510..600 Empty Time], [600..660 Math], [660..1440 Empty Time]
        assertEquals(5, blocks.size)
        assertTrue(blocks[0].isEmptyTime())
        assertEquals(0, blocks[0].startMinutes)
        assertEquals(480, blocks[0].endMinutes)
        assertEquals("Empty Time", blocks[0].title)
        assertEquals(false, blocks[0].reminderEnabled)

        assertEquals("Morning Assembly", blocks[1].title)

        assertTrue(blocks[2].isEmptyTime())
        assertEquals(510, blocks[2].startMinutes)
        assertEquals(600, blocks[2].endMinutes)

        assertEquals("Math Period", blocks[3].title)

        assertTrue(blocks[4].isEmptyTime())
        assertEquals(660, blocks[4].startMinutes)
        assertEquals(1440, blocks[4].endMinutes)

        val model = DayTemplateUiModel(entity = savedTemplate, blocks = blocks)
        assertEquals(2, model.activeBlocksCount)
        assertEquals(3, model.emptySlotsCount)
        assertEquals(90, model.totalMinutes)

        repository.applyTemplateToDate(model, "2026-11-29", replaceExistingOneTime = true)
        val applied = db.cadenceDao().getAllBlocksSnapshot().filter { it.sourceTemplateId == "tpl_empty_test" }
        assertEquals(2, applied.size)
        assertTrue(applied.none { it.tagId == TemplateBlockDto.EMPTY_TIME_TAG_ID })
    }

    @Test
    fun template_live_sync_updates_applied_blocks_and_preserves_schedule_and_custom_tone() = runBlocking {
        val tplId = "tpl_sync_test"
        repository.saveCustomTemplate(
            existingId = tplId,
            name = "School Winter",
            description = "Bell schedule",
            emoji = "🔔",
            blocks = listOf(
                TemplateBlockDto(
                    title = "Period 1",
                    startMinutes = 540,
                    endMinutes = 580,
                    tagId = "tag_study",
                    emoji = "📚",
                    colorHex = "#1D4ED8",
                    customToneUri = "content://media/audio/bell1",
                    customToneTitle = "school_bell.mp3"
                )
            )
        )
        val savedEntity = db.cadenceDao().getTemplatesSnapshot().first { it.id == tplId }
        val initialModel = DayTemplateUiModel(
            entity = savedEntity,
            blocks = repository.normalizeTemplateBlocksWithEmptyTime(
                listOf(
                    TemplateBlockDto(
                        title = "Period 1",
                        startMinutes = 540,
                        endMinutes = 580,
                        tagId = "tag_study",
                        emoji = "📚",
                        colorHex = "#1D4ED8",
                        customToneUri = "content://media/audio/bell1",
                        customToneTitle = "school_bell.mp3"
                    )
                )
            )
        )
        repository.applyTemplateToWeekdays(initialModel, setOf(1, 2, 3, 4, 5), "2026-11-30")

        // Edit template: rename Period 1 and add Period 2 with a custom tone
        val updatedBlocks = repository.normalizeTemplateBlocksWithEmptyTime(
            listOf(
                TemplateBlockDto(
                    title = "Period 1 (Updated)",
                    startMinutes = 545,
                    endMinutes = 585,
                    tagId = "tag_study",
                    emoji = "📚",
                    colorHex = "#1D4ED8",
                    customToneUri = "content://media/audio/bell1",
                    customToneTitle = "school_bell.mp3"
                ),
                TemplateBlockDto(
                    title = "Period 2",
                    startMinutes = 585,
                    endMinutes = 625,
                    tagId = "tag_work",
                    emoji = "🧪",
                    colorHex = "#E11D48",
                    customToneUri = "content://media/audio/bell2",
                    customToneTitle = "lab_bell.mp3"
                )
            )
        )
        val updatedModel = DayTemplateUiModel(entity = savedEntity, blocks = updatedBlocks)
        val syncedCount = repository.syncTemplateToSchedule(updatedModel)

        assertEquals(2, syncedCount)
        val synced = db.cadenceDao().getAllBlocksSnapshot().filter { it.sourceTemplateId == tplId }
        assertEquals(2, synced.size)
        assertTrue(synced.all { it.repeatType == "WEEKLY" && it.weeklyDaysCsv == "1,2,3,4,5" && it.dateKey == "2026-11-30" })
        val p1 = synced.first { it.title == "Period 1 (Updated)" }
        val p2 = synced.first { it.title == "Period 2" }
        assertEquals(545, p1.startMinutes)
        assertEquals("content://media/audio/bell1", p1.customToneUri)
        assertEquals("school_bell.mp3", p1.customToneTitle)
        assertEquals("content://media/audio/bell2", p2.customToneUri)
        assertEquals("lab_bell.mp3", p2.customToneTitle)
    }
}
