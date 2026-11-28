package com.example.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LedgerLineItemDto
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.CompoundingFrequency
import com.example.util.CurrencyUtils
import com.example.util.DateTimeUtils
import com.example.util.InterestCalculator
import com.example.util.InterestPeriodUnit
import com.example.util.ReceiptDocument
import com.example.util.WhatsAppHelper
import java.util.Locale

@Composable
fun FinancialToolsScreen(
    onUseAmountInLedger: (amount: Double, suggestedTitle: String) -> Unit,
    onOpenReceipt: (ReceiptDocument) -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTool by remember { mutableIntStateOf(0) } // 0 = Calculator, 1 = SI / CI

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "tools_header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "FINANCIAL CALCULATORS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Hisab Tools",
                    style = MaterialTheme.typography.displayMedium
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("tools_mode_switcher")
                ) {
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        selected = selectedTool == 0,
                        onClick = { selectedTool = 0 },
                        icon = { Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    ) {
                        Text("Calculator", style = MaterialTheme.typography.labelLarge)
                    }
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        selected = selectedTool == 1,
                        onClick = { selectedTool = 1 },
                        icon = { Icon(Icons.Default.Percent, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    ) {
                        Text("Interest (SI/CI)", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item(key = "tool_body") {
            if (selectedTool == 0) {
                StandardCalculatorSection(
                    onUseAmountInLedger = onUseAmountInLedger,
                    onFeedback = onFeedback
                )
            } else {
                InterestCalculatorSection(
                    onUseAmountInLedger = onUseAmountInLedger,
                    onOpenReceipt = onOpenReceipt,
                    onFeedback = onFeedback
                )
            }
        }
    }
}

@Composable
private fun StandardCalculatorSection(
    onUseAmountInLedger: (Double, String) -> Unit,
    onFeedback: (String) -> Unit
) {
    var expression by remember { mutableStateOf("") }
    var lastCommittedResult by remember { mutableStateOf<Double?>(null) }
    val history = remember { mutableStateListOf<String>() }

    val livePreview = remember(expression) {
        evaluateExpression(expression)
    }
    val displayNumber = livePreview ?: lastCommittedResult ?: 0.0

    fun appendToken(token: String) {
        val operators = setOf("+", "-", "×", "÷", "%")
        if (token in operators) {
            if (expression.isEmpty()) {
                if (lastCommittedResult != null) {
                    expression = CurrencyUtils.formatPlainNumber(lastCommittedResult!!) + token
                }
                return
            }
            val lastChar = expression.last().toString()
            expression = if (lastChar in operators) {
                expression.dropLast(1) + token
            } else {
                expression + token
            }
        } else if (token == ".") {
            val currentSegment = expression.takeLastWhile { it.isDigit() || it == '.' }
            if (!currentSegment.contains(".")) {
                expression += if (currentSegment.isEmpty()) "0." else "."
            }
        } else {
            expression += token
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = expression.ifBlank { "0" },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "= ${CurrencyUtils.formatRupees(displayNumber)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_result_text")
                )
            }
        }

        if (history.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                history.forEach { item ->
                    AssistChip(
                        onClick = {
                            val rhs = item.substringAfter("=").trim()
                            expression = rhs
                        },
                        label = { Text(item) }
                    )
                }
            }
        }

        val rows = listOf(
            listOf("C", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "+"),
            listOf("00", "0", ".", "=")
        )

        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { key ->
                    val isEquals = key == "="
                    val isOperator = key in setOf("+", "-", "×", "÷", "%")
                    val isClear = key == "C" || key == "⌫"
                    Surface(
                        onClick = {
                            when (key) {
                                "C" -> {
                                    expression = ""
                                    lastCommittedResult = null
                                }
                                "⌫" -> {
                                    if (expression.isNotEmpty()) expression = expression.dropLast(1)
                                }
                                "=" -> {
                                    val evaluated = evaluateExpression(expression)
                                    if (evaluated != null) {
                                        val formatted = CurrencyUtils.formatPlainNumber(evaluated)
                                        history.add(0, "$expression = $formatted")
                                        if (history.size > 6) history.removeAt(history.lastIndex)
                                        lastCommittedResult = evaluated
                                        expression = formatted
                                    } else if (expression.isNotBlank()) {
                                        onFeedback("Invalid expression")
                                    }
                                }
                                else -> appendToken(key)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = when {
                            isEquals -> MaterialTheme.colorScheme.primary
                            isOperator -> MaterialTheme.colorScheme.secondaryContainer
                            isClear -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        },
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .testTag("calc_key_$key")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == "⌫") {
                                Icon(
                                    Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Backspace",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    text = key,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = when {
                                        isEquals -> MaterialTheme.colorScheme.onPrimary
                                        isOperator -> MaterialTheme.colorScheme.onSecondaryContainer
                                        isClear -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                if (displayNumber > 0.0) {
                    onUseAmountInLedger(displayNumber, "Calculated Entry")
                } else {
                    onFeedback("Calculate an amount greater than 0 first")
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("calc_use_in_ledger")
        ) {
            Icon(Icons.Default.AddCircleOutline, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Use ${CurrencyUtils.formatRupees(displayNumber)} in Ledger Entry")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterestCalculatorSection(
    onUseAmountInLedger: (Double, String) -> Unit,
    onOpenReceipt: (ReceiptDocument) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var isCompound by remember { mutableStateOf(false) }
    var principalText by remember { mutableStateOf("10000") }
    var rateText by remember { mutableStateOf("12") }
    var durationText by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf(InterestPeriodUnit.YEARS) }
    var frequency by remember { mutableStateOf(CompoundingFrequency.YEARLY) }

    val principal = principalText.toDoubleOrNull() ?: 0.0
    val rate = rateText.toDoubleOrNull() ?: 0.0
    val duration = durationText.toDoubleOrNull() ?: 0.0

    val result = remember(isCompound, principal, rate, duration, unit, frequency) {
        if (isCompound) {
            InterestCalculator.calculateCompoundInterest(principal, rate, duration, unit, frequency)
        } else {
            InterestCalculator.calculateSimpleInterest(principal, rate, duration, unit)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                selected = !isCompound,
                onClick = { isCompound = false }
            ) {
                Text("Simple Interest (SI)")
            }
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                selected = isCompound,
                onClick = { isCompound = true }
            ) {
                Text("Compound (CI)")
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { raw ->
                        val f = raw.filter { it.isDigit() || it == '.' }
                        if (f.count { it == '.' } <= 1) principalText = f
                    },
                    label = { Text("Principal Amount (Mool Dhan ₹)") },
                    prefix = { Text("₹ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("interest_principal_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { raw ->
                            val f = raw.filter { it.isDigit() || it == '.' }
                            if (f.count { it == '.' } <= 1) rateText = f
                        },
                        label = { Text("Rate (% / yr)") },
                        suffix = { Text("%") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("interest_rate_input")
                    )
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { raw ->
                            val f = raw.filter { it.isDigit() || it == '.' }
                            if (f.count { it == '.' } <= 1) durationText = f
                        },
                        label = { Text("Time") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("interest_time_input")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InterestPeriodUnit.entries.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u.label) }
                        )
                    }
                }

                if (isCompound) {
                    Text("Compounding Frequency", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompoundingFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = frequency == freq,
                                onClick = { frequency = freq },
                                label = { Text(freq.label) }
                            )
                        }
                    }
                }
            }
        }

        // Result Card with Pie Chart Split
        val principalColor = MaterialTheme.colorScheme.secondary
        val interestColor = MaterialTheme.colorScheme.primary
        val trackColor = MaterialTheme.colorScheme.surfaceVariant

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(modifier = Modifier.size(110.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val total = result.totalAmount
                            if (total <= 0.0) {
                                drawArc(trackColor, 0f, 360f, useCenter = true)
                            } else {
                                val pSweep = ((result.principal / total) * 360.0).toFloat()
                                val iSweep = 360f - pSweep
                                drawArc(principalColor, -90f, pSweep, useCenter = true)
                                drawArc(interestColor, -90f + pSweep, iSweep, useCenter = true)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isCompound) "COMPOUND INTEREST" else "SIMPLE INTEREST",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Total: ${CurrencyUtils.formatRupees(result.totalAmount)}",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.testTag("interest_total_text")
                        )
                        Text(
                            text = "Principal: ${CurrencyUtils.formatRupees(result.principal)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Byaaj (Interest): ${CurrencyUtils.formatRupees(result.interest)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (result.totalAmount <= 0.0) {
                                onFeedback("Enter principal & rate first")
                                return@OutlinedButton
                            }
                            val modeTitle = if (isCompound) "Compound Interest (${frequency.label})" else "Simple Interest"
                            val doc = ReceiptDocument(
                                receiptNumber = "INT-${System.currentTimeMillis().toString().takeLast(6)}",
                                title = "INTEREST RECEIPT",
                                subtitle = modeTitle,
                                partyName = "Interest Calculation",
                                partyPhone = "",
                                dateText = DateTimeUtils.formatFullDate(DateTimeUtils.todayDateKey()),
                                txTypeLabel = "$rate% p.a. for $duration ${unit.label}",
                                items = listOf(
                                    LedgerLineItemDto("Principal (Mool Dhan)", 1.0, result.principal),
                                    LedgerLineItemDto("Interest (Byaaj)", 1.0, result.interest)
                                ),
                                totalAmount = result.totalAmount,
                                runningBalanceText = "Total Payable / Receivable: ${CurrencyUtils.formatRupees(result.totalAmount)}",
                                notes = "Calculated via Cadence Hisab Tools"
                            )
                            onOpenReceipt(doc)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("interest_receipt_button")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Receipt")
                    }

                    OutlinedButton(
                        onClick = {
                            val kind = if (isCompound) "Compound Interest (${frequency.label})" else "Simple Interest"
                            val msg = "📊 *$kind Calculation*\n" +
                                "Principal: ${CurrencyUtils.formatRupees(result.principal)}\n" +
                                "Rate: $rate% p.a. | Time: $duration ${unit.label}\n" +
                                "Interest (Byaaj): ${CurrencyUtils.formatRupees(result.interest)}\n" +
                                "*Total Amount: ${CurrencyUtils.formatRupees(result.totalAmount)}*"
                            val ok = WhatsAppHelper.openWhatsAppOrShare(context, "", msg)
                            if (!ok) onFeedback("Could not open WhatsApp or share")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }

                Button(
                    onClick = {
                        if (result.totalAmount > 0.0) {
                            val title = if (isCompound) "CI Loan (${rate}% / $duration ${unit.label})"
                            else "SI Loan (${rate}% / $duration ${unit.label})"
                            onUseAmountInLedger(result.totalAmount, title)
                        } else {
                            onFeedback("Enter a valid principal first")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save ${CurrencyUtils.formatRupees(result.totalAmount)} to Ledger")
                }
            }
        }
    }
}

private fun evaluateExpression(raw: String): Double? {
    val clean = raw.replace(" ", "")
    if (clean.isEmpty()) return null
    val tokens = mutableListOf<String>()
    var numBuffer = StringBuilder()

    for (ch in clean) {
        if (ch.isDigit() || ch == '.') {
            numBuffer.append(ch)
        } else if (ch in listOf('+', '-', '×', '÷', '%')) {
            if (numBuffer.isNotEmpty()) {
                tokens.add(numBuffer.toString())
                numBuffer.clear()
            } else if (ch == '-' && tokens.isEmpty()) {
                numBuffer.append('-')
                continue
            } else {
                return null
            }
            tokens.add(ch.toString())
        } else {
            return null
        }
    }
    if (numBuffer.isNotEmpty()) {
        tokens.add(numBuffer.toString())
    }
    if (tokens.isEmpty()) return null
    // If trailing operator, evaluate prefix before it smoothly for live preview
    val effectiveTokens = if (tokens.last() in listOf("+", "-", "×", "÷", "%")) {
        tokens.dropLast(1)
    } else tokens
    if (effectiveTokens.isEmpty()) return null

    // Handle % (percentage of preceding or /100), ×, ÷ first
    val values = mutableListOf<Double>()
    val ops = mutableListOf<String>()
    var i = 0
    while (i < effectiveTokens.size) {
        val tok = effectiveTokens[i]
        if (i % 2 == 0) {
            val num = tok.toDoubleOrNull() ?: return null
            values.add(num)
        } else {
            ops.add(tok)
        }
        i++
    }
    if (values.size != ops.size + 1) return null

    // First pass: ×, ÷, %
    val reducedValues = mutableListOf(values[0])
    val reducedOps = mutableListOf<String>()
    for (idx in ops.indices) {
        val op = ops[idx]
        val rhs = values[idx + 1]
        when (op) {
            "×" -> reducedValues[reducedValues.lastIndex] = reducedValues.last() * rhs
            "÷" -> {
                if (rhs == 0.0) return null
                reducedValues[reducedValues.lastIndex] = reducedValues.last() / rhs
            }
            "%" -> reducedValues[reducedValues.lastIndex] = (reducedValues.last() * rhs) / 100.0
            else -> {
                reducedValues.add(rhs)
                reducedOps.add(op)
            }
        }
    }

    // Second pass: +, -
    var acc = reducedValues[0]
    for (idx in reducedOps.indices) {
        val rhs = reducedValues[idx + 1]
        acc = when (reducedOps[idx]) {
            "+" -> acc + rhs
            "-" -> acc - rhs
            else -> acc
        }
    }
    return if (acc.isFinite()) acc else null
}
