package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.LedgerLineItemDto
import com.example.data.LedgerPartyEntity
import com.example.data.LedgerTransactionUiModel
import com.example.data.LedgerTxType
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

enum class InterestPeriodUnit(val label: String, val yearsFactor: Double) {
    YEARS("Years", 1.0),
    MONTHS("Months", 1.0 / 12.0),
    DAYS("Days", 1.0 / 365.0)
}

enum class CompoundingFrequency(val label: String, val periodsPerYear: Int) {
    MONTHLY("Monthly (12/yr)", 12),
    QUARTERLY("Quarterly (4/yr)", 4),
    HALF_YEARLY("Half-Yearly (2/yr)", 2),
    YEARLY("Yearly (1/yr)", 1)
}

data class InterestResult(
    val principal: Double,
    val interest: Double,
    val totalAmount: Double,
    val effectiveYears: Double
)

data class ReceiptDocument(
    val receiptNumber: String,
    val title: String,
    val subtitle: String,
    val partyName: String,
    val partyPhone: String,
    val dateText: String,
    val txTypeLabel: String,
    val items: List<LedgerLineItemDto>,
    val totalAmount: Double,
    val runningBalanceText: String,
    val notes: String
)

object CurrencyUtils {
    fun formatRupees(amount: Double, includeSign: Boolean = false): String {
        val absVal = abs(amount)
        val hasFraction = (absVal % 1.0) > 0.004
        val formatted = if (hasFraction) {
            val rounded = Math.round(absVal * 100.0)
            val intPart = rounded / 100
            val fracPart = (rounded % 100).toInt()
            "${formatIndianInteger(intPart)}.${String.format(Locale.US, "%02d", fracPart)}"
        } else {
            formatIndianInteger(Math.round(absVal))
        }
        val sign = when {
            includeSign && amount > 0.004 -> "+"
            amount < -0.004 -> "-"
            else -> ""
        }
        return "${sign}₹$formatted"
    }

    private fun formatIndianInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.takeLast(3)
        val remaining = str.dropLast(3)
        val groups = remaining.reversed().chunked(2).joinToString(",").reversed()
        return "$groups,$lastThree"
    }

    fun formatPlainNumber(value: Double): String {
        val absVal = abs(value)
        return if ((absVal % 1.0) > 0.004) {
            String.format(Locale.US, "%.2f", value)
        } else {
            Math.round(value).toString()
        }
    }
}

object InterestCalculator {
    fun calculateSimpleInterest(
        principal: Double,
        annualRatePercent: Double,
        duration: Double,
        unit: InterestPeriodUnit
    ): InterestResult {
        val p = principal.coerceAtLeast(0.0)
        val r = annualRatePercent.coerceAtLeast(0.0)
        val years = (duration.coerceAtLeast(0.0)) * unit.yearsFactor
        val interest = (p * r * years) / 100.0
        return InterestResult(
            principal = p,
            interest = interest,
            totalAmount = p + interest,
            effectiveYears = years
        )
    }

    fun calculateCompoundInterest(
        principal: Double,
        annualRatePercent: Double,
        duration: Double,
        unit: InterestPeriodUnit,
        frequency: CompoundingFrequency
    ): InterestResult {
        val p = principal.coerceAtLeast(0.0)
        val r = annualRatePercent.coerceAtLeast(0.0) / 100.0
        val years = (duration.coerceAtLeast(0.0)) * unit.yearsFactor
        val n = frequency.periodsPerYear.toDouble()
        val total = if (p == 0.0 || years == 0.0) p else p * (1.0 + r / n).pow(n * years)
        val interest = (total - p).coerceAtLeast(0.0)
        return InterestResult(
            principal = p,
            interest = interest,
            totalAmount = total,
            effectiveYears = years
        )
    }
}

object WhatsAppHelper {

    fun normalizePhoneForWhatsApp(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
    }

    fun buildPartyBalanceMessage(
        party: LedgerPartyEntity,
        netBalance: Double
    ): String {
        return when {
            netBalance > 0.01 -> {
                "Namaste ${party.name}, aapke khate mein ${CurrencyUtils.formatRupees(netBalance)} balance baki hai (Lena Hai). Kripya suvidha anusar payment kar dein. Dhanyavaad!"
            }
            netBalance < -0.01 -> {
                "Namaste ${party.name}, mere khate mein aapka ${CurrencyUtils.formatRupees(abs(netBalance))} jama/dena hai. Kripya confirm karein."
            }
            else -> {
                "Namaste ${party.name}, aapka hisab abhi poori tarah settled (₹0) hai. Dhanyavaad!"
            }
        }
    }

    fun buildReminderMessage(
        partyName: String,
        title: String,
        amount: Double,
        description: String
    ): String {
        val sb = StringBuilder()
        sb.append("Namaste")
        if (partyName.isNotBlank()) sb.append(" $partyName")
        sb.append(", reminder: $title")
        if (amount > 0.01) sb.append(" (${CurrencyUtils.formatRupees(amount)})")
        if (description.isNotBlank()) sb.append(". Note: $description")
        sb.append(". Dhanyavaad!")
        return sb.toString()
    }

    fun openWhatsAppOrShare(
        context: Context,
        phone: String,
        message: String
    ): Boolean {
        val cleanDigits = normalizePhoneForWhatsApp(phone)
        if (cleanDigits.length >= 8) {
            try {
                val uri = Uri.parse("https://wa.me/$cleanDigits?text=${Uri.encode(message)}")
                val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(waIntent)
                return true
            } catch (_: Exception) {
                // Fall through to share sheet
            }
        }
        return try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "Send via WhatsApp / Message").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}

object ReceiptGenerator {

    fun buildTransactionReceipt(
        party: LedgerPartyEntity,
        txModel: LedgerTransactionUiModel,
        use24h: Boolean
    ): ReceiptDocument {
        val tx = txModel.entity
        val balText = when {
            txModel.runningBalanceAfter > 0.01 -> "Net Lena Hai: ${CurrencyUtils.formatRupees(txModel.runningBalanceAfter)}"
            txModel.runningBalanceAfter < -0.01 -> "Net Dena Hai: ${CurrencyUtils.formatRupees(abs(txModel.runningBalanceAfter))}"
            else -> "Account Settled (₹0)"
        }
        return ReceiptDocument(
            receiptNumber = "RCP-${tx.id.take(6).uppercase(Locale.US)}",
            title = "PAYMENT RECEIPT",
            subtitle = "Cadence Hisab Ledger",
            partyName = party.name,
            partyPhone = party.phone,
            dateText = "${DateTimeUtils.formatDateHeader(tx.dateKey)} · ${DateTimeUtils.formatMinutesOfDay(tx.timeMinutes, use24h)}",
            txTypeLabel = if (tx.parsedType() == LedgerTxType.GAVE) "Udhar Diya (You Gave)" else "Jama / Liya (You Got)",
            items = txModel.items,
            totalAmount = tx.amount,
            runningBalanceText = balText,
            notes = listOf(tx.title, tx.notes).filter { it.isNotBlank() }.joinToString(" — ")
        )
    }

    fun buildPartyStatementReceipt(
        party: LedgerPartyEntity,
        totalGave: Double,
        totalGot: Double,
        txCount: Int
    ): ReceiptDocument {
        val net = totalGave - totalGot
        val balText = when {
            net > 0.01 -> "Total Lena Hai: ${CurrencyUtils.formatRupees(net)}"
            net < -0.01 -> "Total Dena Hai: ${CurrencyUtils.formatRupees(abs(net))}"
            else -> "Account Settled (₹0)"
        }
        return ReceiptDocument(
            receiptNumber = "STM-${party.id.take(6).uppercase(Locale.US)}",
            title = "ACCOUNT STATEMENT",
            subtitle = "Cadence Hisab Ledger ($txCount entries)",
            partyName = party.name,
            partyPhone = party.phone,
            dateText = DateTimeUtils.formatFullDate(DateTimeUtils.todayDateKey()),
            txTypeLabel = "Summary Statement",
            items = listOf(
                LedgerLineItemDto("Total Udhar Diya (Gave)", 1.0, totalGave),
                LedgerLineItemDto("Total Jama / Liya (Got)", 1.0, totalGot)
            ),
            totalAmount = abs(net),
            runningBalanceText = balText,
            notes = party.notes
        )
    }

    fun formatReceiptAsText(doc: ReceiptDocument): String {
        val sb = StringBuilder()
        sb.appendLine("🧾 *${doc.title}* (${doc.receiptNumber})")
        sb.appendLine("${doc.subtitle}")
        sb.appendLine("------------------------")
        sb.appendLine("Party: ${doc.partyName}")
        if (doc.partyPhone.isNotBlank()) sb.appendLine("Phone: ${doc.partyPhone}")
        sb.appendLine("Date: ${doc.dateText}")
        sb.appendLine("Type: ${doc.txTypeLabel}")
        if (doc.items.isNotEmpty()) {
            sb.appendLine("Items:")
            doc.items.forEach { item ->
                sb.appendLine(" • ${item.name} (${formatQty(item.quantity)} × ${CurrencyUtils.formatRupees(item.rate)}) = ${CurrencyUtils.formatRupees(item.lineTotal)}")
            }
        }
        sb.appendLine("------------------------")
        sb.appendLine("*Total Amount: ${CurrencyUtils.formatRupees(doc.totalAmount)}*")
        sb.appendLine("${doc.runningBalanceText}")
        if (doc.notes.isNotBlank()) sb.appendLine("Note: ${doc.notes}")
        return sb.toString().trim()
    }

    fun renderReceiptBitmap(doc: ReceiptDocument): Bitmap {
        val width = 900
        val baseHeight = 760
        val extraItemHeight = if (doc.items.isNotEmpty()) (doc.items.size * 58) + 80 else 0
        val extraNoteHeight = if (doc.notes.isNotBlank()) 110 else 0
        val height = (baseHeight + extraItemHeight + extraNoteHeight).coerceAtLeast(820)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#F7F5F0"))

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(40f, 40f, width - 40f, height - 40f, 32f, 32f, cardPaint)

        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D94E28")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(40f, 40f, width - 40f, 210f, 32f, 32f, headerBg)
        canvas.drawRect(40f, 150f, width - 40f, 210f, headerBg)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFE5DC")
            textSize = 26f
        }
        canvas.drawText(doc.title, 82f, 118f, titlePaint)
        canvas.drawText("${doc.subtitle}  ·  ${doc.receiptNumber}", 82f, 166f, subPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#57534E")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18181B")
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18181B")
            textSize = 27f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E7E2D8")
            strokeWidth = 3f
        }

        var y = 278f
        canvas.drawText("PARTY", 82f, y, labelPaint)
        y += 42f
        canvas.drawText(doc.partyName, 82f, y, valuePaint)
        if (doc.partyPhone.isNotBlank()) {
            y += 38f
            canvas.drawText(doc.partyPhone, 82f, y, bodyPaint)
        }

        y += 48f
        canvas.drawText("DATE & TYPE", 82f, y, labelPaint)
        y += 38f
        canvas.drawText(doc.dateText, 82f, y, bodyPaint)
        y += 38f
        canvas.drawText(doc.txTypeLabel, 82f, y, bodyPaint)

        y += 34f
        canvas.drawLine(82f, y, width - 82f, y, linePaint)

        if (doc.items.isNotEmpty()) {
            y += 46f
            canvas.drawText("ITEMS BREAKDOWN", 82f, y, labelPaint)
            doc.items.forEach { item ->
                y += 48f
                val leftText = "${item.name} (${formatQty(item.quantity)} × ${CurrencyUtils.formatRupees(item.rate)})"
                val rightText = CurrencyUtils.formatRupees(item.lineTotal)
                canvas.drawText(leftText.take(36), 82f, y, bodyPaint)
                val rightW = valuePaint.measureText(rightText)
                canvas.drawText(rightText, width - 82f - rightW, y, bodyPaint)
            }
            y += 30f
            canvas.drawLine(82f, y, width - 82f, y, linePaint)
        }

        y += 66f
        canvas.drawText("TOTAL AMOUNT", 82f, y, labelPaint)
        val totalStr = CurrencyUtils.formatRupees(doc.totalAmount)
        val bigTotalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D94E28")
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        y += 64f
        canvas.drawText(totalStr, 82f, y, bigTotalPaint)

        y += 48f
        val balPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(doc.runningBalanceText, 82f, y, balPaint)

        if (doc.notes.isNotBlank()) {
            y += 48f
            canvas.drawText("Notes: ${doc.notes.take(54)}", 82f, y, bodyPaint)
        }

        return bitmap
    }

    fun shareReceiptImage(context: Context, doc: ReceiptDocument): Boolean {
        return try {
            val bitmap = renderReceiptBitmap(doc)
            val cacheDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val outFile = File(cacheDir, "${doc.receiptNumber}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, formatReceiptAsText(doc))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Receipt").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun formatQty(qty: Double): String {
        return if ((qty % 1.0) > 0.004) String.format(Locale.US, "%.2f", qty)
        else Math.round(qty).toString()
    }
}
