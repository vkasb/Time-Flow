package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.LedgerTransactionUiModel
import com.example.data.LedgerTxType
import com.example.data.PartyLedgerSummary
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Generates clean multi-page A4 PDF Account Statements for any Ledger Party
 * using Android's native PdfDocument API (zero third-party dependencies).
 */
object LedgerPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    fun generatePartyStatementPdf(
        context: Context,
        summary: PartyLedgerSummary,
        transactions: List<LedgerTransactionUiModel>,
        use24h: Boolean
    ): File {
        val pdf = PdfDocument()
        val party = summary.party

        val headerBgPaint = Paint().apply { color = Color.parseColor("#1D4ED8") }
        val accentRedPaint = Paint().apply { color = Color.parseColor("#E11D48") }
        val cardBgPaint = Paint().apply { color = Color.parseColor("#F4F7FC") }
        val rowAltPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DBEAFE")
            textSize = 10.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.5f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val gavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val gotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E11D48")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val rightHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas

        // Top Header Banner (Page 1)
        canvas.drawRoundRect(
            RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 68f),
            12f,
            12f,
            headerBgPaint
        )
        canvas.drawText("HISAB BOOK · ACCOUNT STATEMENT", MARGIN + 16f, MARGIN + 28f, titlePaint)
        canvas.drawText(
            "Generated on ${DateTimeUtils.formatShortDateWithYear(DateTimeUtils.todayDateKey())}  |  Cadence Finance",
            MARGIN + 16f,
            MARGIN + 48f,
            subtitlePaint
        )

        var y = MARGIN + 88f

        // Party Info + Summary Card
        canvas.drawRoundRect(
            RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 92f),
            10f,
            10f,
            cardBgPaint
        )
        canvas.drawText("PARTY DETAILS", MARGIN + 14f, y + 18f, labelPaint)
        canvas.drawText(party.name.take(36), MARGIN + 14f, y + 36f, sectionPaint)
        val metaLine = listOf(party.category, party.phone).filter { it.isNotBlank() }.joinToString(" · ")
        if (metaLine.isNotBlank()) {
            canvas.drawText(metaLine.take(44), MARGIN + 14f, y + 52f, labelPaint)
        }
        canvas.drawText("Entries: ${transactions.size}", MARGIN + 14f, y + 70f, labelPaint)

        // Right-side Net Balance Summary
        val net = summary.netBalance
        val statusText = when {
            net > 0.01 -> "NET LENA HAI (TO RECEIVE)"
            net < -0.01 -> "NET DENA HAI (TO PAY)"
            else -> "SETTLED ACCOUNT"
        }
        canvas.drawText(statusText, PAGE_WIDTH - MARGIN - 14f, y + 18f, rightHeaderPaint)
        val netAmountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (net > 0.01) Color.parseColor("#E11D48") else Color.parseColor("#1D4ED8")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(CurrencyUtils.formatRupees(abs(net)), PAGE_WIDTH - MARGIN - 14f, y + 42f, netAmountPaint)
        canvas.drawText(
            "Total Diya: ${CurrencyUtils.formatRupees(summary.totalGave)}",
            PAGE_WIDTH - MARGIN - 14f,
            y + 62f,
            gavePaint
        )
        canvas.drawText(
            "Total Liya: ${CurrencyUtils.formatRupees(summary.totalGot)}",
            PAGE_WIDTH - MARGIN - 14f,
            y + 78f,
            gotPaint
        )

        y += 112f

        fun drawTableHeader(atY: Float): Float {
            canvas.drawText("DATE & TIME", MARGIN + 6f, atY, labelPaint)
            canvas.drawText("DESCRIPTION / ITEMS", MARGIN + 118f, atY, labelPaint)
            canvas.drawText("TYPE", PAGE_WIDTH - MARGIN - 108f, atY, rightHeaderPaint)
            canvas.drawText("AMOUNT", PAGE_WIDTH - MARGIN - 6f, atY, rightHeaderPaint)
            canvas.drawLine(MARGIN, atY + 6f, PAGE_WIDTH - MARGIN, atY + 6f, dividerPaint)
            return atY + 22f
        }

        canvas.drawText("TRANSACTION HISTORY", MARGIN, y, sectionPaint)
        y += 18f
        y = drawTableHeader(y)

        if (transactions.isEmpty()) {
            canvas.drawText("No transactions recorded yet.", MARGIN + 6f, y + 6f, labelPaint)
        } else {
            transactions.forEachIndexed { idx, txModel ->
                val tx = txModel.entity
                val hasItems = txModel.items.isNotEmpty()
                val hasNotes = tx.notes.isNotBlank()
                val rowHeight = 24f + (if (hasNotes) 13f else 0f) + (if (hasItems) 13f else 0f)

                if (y + rowHeight > PAGE_HEIGHT - 56f) {
                    canvas.drawText(
                        "Page $pageNumber  ·  Brain City Global School · Cadence Hisab Book",
                        PAGE_WIDTH / 2f,
                        PAGE_HEIGHT - 22f,
                        footerPaint
                    )
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN + 16f
                    canvas.drawText("${party.name} — Statement (Page $pageNumber)", MARGIN, y, sectionPaint)
                    y += 20f
                    y = drawTableHeader(y)
                }

                if (idx % 2 == 1) {
                    canvas.drawRect(
                        MARGIN,
                        y - 12f,
                        PAGE_WIDTH - MARGIN,
                        y + rowHeight - 12f,
                        rowAltPaint
                    )
                }

                val isGave = tx.parsedType() == LedgerTxType.GAVE
                val dateText = DateTimeUtils.formatShortDateWithYear(tx.dateKey)
                val timeText = DateTimeUtils.formatMinutesOfDay(tx.timeMinutes, use24h)
                canvas.drawText(dateText, MARGIN + 6f, y, bodyPaint)
                canvas.drawText(timeText, MARGIN + 6f, y + 12f, labelPaint)

                val descTitle = tx.title.ifBlank { tx.parsedType().shortLabel }.take(34)
                canvas.drawText(descTitle, MARGIN + 118f, y, boldBodyPaint)
                var subY = y + 12f
                if (hasNotes) {
                    canvas.drawText(tx.notes.take(44), MARGIN + 118f, subY, labelPaint)
                    subY += 12f
                }
                if (hasItems) {
                    val itemSummary = txModel.items.joinToString(", ") { "${it.name} x${it.quantity}" }.take(44)
                    canvas.drawText("Items: $itemSummary", MARGIN + 118f, subY, labelPaint)
                }

                val typePaint = if (isGave) gavePaint else gotPaint
                canvas.drawText(if (isGave) "Diya" else "Liya", PAGE_WIDTH - MARGIN - 108f, y, typePaint)
                canvas.drawText(
                    CurrencyUtils.formatRupees(tx.amount),
                    PAGE_WIDTH - MARGIN - 6f,
                    y,
                    typePaint
                )

                canvas.drawLine(MARGIN, y + rowHeight - 11f, PAGE_WIDTH - MARGIN, y + rowHeight - 11f, dividerPaint)
                y += rowHeight
            }
        }

        // Accent bar & footer on final page
        canvas.drawRect(MARGIN, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 34f, accentRedPaint)
        canvas.drawText(
            "Page $pageNumber  ·  Generated offline by Cadence Hisab Book",
            PAGE_WIDTH / 2f,
            PAGE_HEIGHT - 20f,
            footerPaint
        )

        pdf.finishPage(page)

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeName = party.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24).ifBlank { "party" }
        val outFile = File(dir, "statement_${safeName}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { stream ->
            pdf.writeTo(stream)
        }
        pdf.close()
        return outFile
    }

    fun sharePartyStatementPdf(
        context: Context,
        summary: PartyLedgerSummary,
        transactions: List<LedgerTransactionUiModel>,
        use24h: Boolean
    ): Boolean {
        return try {
            val file = generatePartyStatementPdf(context, summary, transactions, use24h)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Account Statement - ${summary.party.name}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Account Statement for ${summary.party.name} (Total Diya: ${CurrencyUtils.formatRupees(summary.totalGave)}, Total Liya: ${CurrencyUtils.formatRupees(summary.totalGot)})"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Share PDF Statement").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        } catch (_: Exception) {
            false
        }
    }
}
