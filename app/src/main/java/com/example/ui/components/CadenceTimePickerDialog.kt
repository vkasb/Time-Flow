package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonoTimeStyle
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CadenceTimePickerDialog(
    initialMinutes: Int,
    is24Hour: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val clampedInitial = initialMinutes.coerceIn(0, 1439)
    var seedMinutes by remember(clampedInitial) { mutableIntStateOf(clampedInitial) }
    var resetCounter by remember { mutableIntStateOf(0) }
    var useKeyboardInput by remember { mutableStateOf(true) }

    // Direct typing state synced cleanly with dial state
    var typedHourText by remember(clampedInitial, is24Hour) {
        mutableStateOf(formatHourForInput(clampedInitial / 60, is24Hour))
    }
    var typedMinuteText by remember(clampedInitial) {
        mutableStateOf((clampedInitial % 60).toString().padStart(2, '0'))
    }
    var typedIsPm by remember(clampedInitial) {
        mutableStateOf((clampedInitial / 60) >= 12)
    }

    fun applyMinutesToFields(mins: Int) {
        val c = mins.coerceIn(0, 1439)
        val h24 = c / 60
        val m = c % 60
        seedMinutes = c
        typedHourText = formatHourForInput(h24, is24Hour)
        typedMinuteText = m.toString().padStart(2, '0')
        typedIsPm = h24 >= 12
        resetCounter++
    }

    fun computeTypedMinutes(): Int {
        val parsedMinute = (typedMinuteText.toIntOrNull() ?: (seedMinutes % 60)).coerceIn(0, 59)
        val h24 = if (is24Hour) {
            (typedHourText.toIntOrNull() ?: (seedMinutes / 60)).coerceIn(0, 23)
        } else {
            val raw12 = (typedHourText.toIntOrNull() ?: 12).coerceIn(1, 12)
            when {
                raw12 == 12 && !typedIsPm -> 0
                raw12 == 12 && typedIsPm -> 12
                typedIsPm -> raw12 + 12
                else -> raw12
            }
        }
        return (h24 * 60 + parsedMinute).coerceIn(0, 1439)
    }

    key(resetCounter) {
        val dialState = rememberTimePickerState(
            initialHour = (seedMinutes / 60).coerceIn(0, 23),
            initialMinute = (seedMinutes % 60).coerceIn(0, 59),
            is24Hour = is24Hour
        )

        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Prominent mode switch: Type Time vs Clock Dial
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = useKeyboardInput,
                            onClick = {
                                if (!useKeyboardInput) {
                                    applyMinutesToFields(dialState.hour * 60 + dialState.minute)
                                    useKeyboardInput = true
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Keyboard,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Type Time",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("time_picker_mode_type")
                        )
                        FilterChip(
                            selected = !useKeyboardInput,
                            onClick = {
                                if (useKeyboardInput) {
                                    applyMinutesToFields(computeTypedMinutes())
                                    useKeyboardInput = false
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Clock Dial",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("time_picker_mode_dial")
                        )
                    }

                    if (useKeyboardInput) {
                        Text(
                            text = if (is24Hour) "Type Hour (0-23) and Minute (0-59)"
                            else "Type Hour (1-12), Minute (0-59) & choose AM / PM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = typedHourText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(2)
                                    typedHourText = digits
                                },
                                label = { Text("Hour") },
                                singleLine = true,
                                textStyle = MonoTimeStyle.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("time_picker_hour_input")
                            )

                            Text(
                                text = ":",
                                style = MonoTimeStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )

                            OutlinedTextField(
                                value = typedMinuteText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(2)
                                    typedMinuteText = digits
                                },
                                label = { Text("Min") },
                                singleLine = true,
                                textStyle = MonoTimeStyle.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("time_picker_minute_input")
                            )

                            if (!is24Hour) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = !typedIsPm,
                                        onClick = { typedIsPm = false },
                                        label = { Text("AM", fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("time_picker_am_chip")
                                    )
                                    FilterChip(
                                        selected = typedIsPm,
                                        onClick = { typedIsPm = true },
                                        label = { Text("PM", fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("time_picker_pm_chip")
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            TimePicker(state = dialState)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val now = Calendar.getInstance()
                            val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
                            applyMinutesToFields(nowMins)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("time_picker_current_time_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Set Current Time",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalMinutes = if (useKeyboardInput) {
                            computeTypedMinutes()
                        } else {
                            dialState.hour * 60 + dialState.minute
                        }
                        onConfirm(finalMinutes)
                    },
                    modifier = Modifier.testTag("time_picker_ok_button")
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(end = 2.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun formatHourForInput(hour24: Int, is24Hour: Boolean): String {
    val h24 = hour24.coerceIn(0, 23)
    return if (is24Hour) {
        h24.toString().padStart(2, '0')
    } else {
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        h12.toString().padStart(2, '0')
    }
}
