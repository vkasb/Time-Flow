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
}
