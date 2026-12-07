package com.example.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.CadenceTheme
import com.example.ui.theme.ThemeMode
import com.example.util.AlertEngine
import com.example.util.DateTimeUtils
import kotlinx.coroutines.delay

/**
 * Full-screen lock-screen alarm overlay with Stop Alarm and Snooze 5 min actions.
 */
class AlarmActivity : ComponentActivity() {

    private var alertId: String = ""
    private var alarmTitle: String = "Scheduled Block"
    private var alarmSubtitle: String = "Time to Start"
    private var alarmBody: String = ""
    private var alarmEmoji: String = "⏰"
    private var customToneUri: String = ""
    private var isLedgerReminder: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()
        readExtras(intent)
        if (alertId.isNotBlank() && ActiveAlertStore.isAlertAcknowledged(applicationContext, alertId)) {
            finish()
            return
        }
        renderAlarmContent()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
        if (alertId.isNotBlank() && ActiveAlertStore.isAlertAcknowledged(applicationContext, alertId)) {
            finish()
            return
        }
        renderAlarmContent()
    }

    private fun readExtras(src: Intent?) {
        alertId = src?.getStringExtra(EXTRA_ALERT_ID).orEmpty()
        alarmTitle = src?.getStringExtra(EXTRA_ALARM_TITLE).orEmpty().ifBlank { "Scheduled Block" }
        alarmSubtitle = src?.getStringExtra(EXTRA_ALARM_SUBTITLE).orEmpty().ifBlank { "Time to Start" }
        alarmBody = src?.getStringExtra(EXTRA_ALARM_BODY).orEmpty()
        alarmEmoji = src?.getStringExtra(EXTRA_ALARM_EMOJI).orEmpty().ifBlank { "⏰" }
        customToneUri = src?.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_TONE_URI).orEmpty()
        isLedgerReminder = src?.getBooleanExtra(EXTRA_IS_LEDGER, false) ?: false
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun renderAlarmContent() {
        val alertEngine = AlertEngine.getInstance(applicationContext)
        setContent {
            CadenceTheme(themeMode = ThemeMode.DARK) {
                val stopTick by alertEngine.alarmDismissSignal.collectAsStateWithLifecycle()
                val initialTick = remember { stopTick }
                LaunchedEffect(stopTick) {
                    if (stopTick != initialTick) {
                        finish()
                    }
                }
                AlarmFullScreenView(
                    title = alarmTitle,
                    subtitle = alarmSubtitle,
                    body = alarmBody,
                    emoji = alarmEmoji,
                    onStop = {
                        stopAlarmAndClose()
                    },
                    onSnoozeFiveMin = {
                        snoozeAndClose(5)
                    }
                )
            }
        }
    }

    private fun stopAlarmAndClose() {
        ActiveAlertStore.acknowledgeAlert(applicationContext, alertId)
        try {
            startService(AlarmAudioService.createReadAndStopIntent(applicationContext, alertId))
        } catch (_: Exception) {
        }
        AlertEngine.getInstance(applicationContext).stopActivePlayback()
        finish()
    }

    private fun snoozeAndClose(minutes: Int) {
        ActiveAlertStore.acknowledgeAlert(applicationContext, alertId)
        RoutineAlarmScheduler.scheduleSnooze(
            context = applicationContext,
            title = alarmTitle,
            emoji = alarmEmoji,
            customToneUri = customToneUri,
            isLedgerReminder = isLedgerReminder,
            customBody = alarmBody.ifBlank { null },
            minutes = minutes
        )
        try {
            startService(AlarmAudioService.createReadAndStopIntent(applicationContext, alertId))
        } catch (_: Exception) {
        }
        AlertEngine.getInstance(applicationContext).stopActivePlayback()
        finish()
    }

    companion object {
        const val EXTRA_ALERT_ID = "extra_alarm_screen_alert_id"
        const val EXTRA_ALARM_TITLE = "extra_alarm_screen_title"
        const val EXTRA_ALARM_SUBTITLE = "extra_alarm_screen_subtitle"
        const val EXTRA_ALARM_BODY = "extra_alarm_screen_body"
        const val EXTRA_ALARM_EMOJI = "extra_alarm_screen_emoji"
        const val EXTRA_IS_LEDGER = "extra_alarm_screen_is_ledger"

        fun createIntent(
            context: Context,
            alertId: String = "",
            title: String,
            subtitle: String,
            body: String,
            emoji: String,
            customToneUri: String,
            isLedgerReminder: Boolean
        ): Intent {
            return Intent(context, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_ALERT_ID, alertId)
                putExtra(EXTRA_ALARM_TITLE, title)
                putExtra(EXTRA_ALARM_SUBTITLE, subtitle)
                putExtra(EXTRA_ALARM_BODY, body)
                putExtra(EXTRA_ALARM_EMOJI, emoji)
                putExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_TONE_URI, customToneUri)
                putExtra(EXTRA_IS_LEDGER, isLedgerReminder)
            }
        }
    }
}

@Composable
private fun AlarmFullScreenView(
    title: String,
    subtitle: String,
    body: String,
    emoji: String,
    onStop: () -> Unit,
    onSnoozeFiveMin: () -> Unit
) {
    // Require explicit "Read & Stop Alarm" or "Snooze" tap; block accidental back dismissal
    BackHandler(enabled = true) {}

    var currentTimeText by remember {
        mutableStateOf(DateTimeUtils.formatMinutesOfDay(DateTimeUtils.currentMinutesOfDay(), use24h = false))
    }
    LaunchedEffect(Unit) {
        while (true) {
            currentTimeText = DateTimeUtils.formatMinutesOfDay(DateTimeUtils.currentMinutesOfDay(), use24h = false)
            delay(5_000L)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            MaterialTheme.colorScheme.background
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Clock & Status Badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 18.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = subtitle.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
                Text(
                    text = currentTimeText,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Center Pulsing Emoji & Title
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(132.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Text(text = emoji, fontSize = 44.sp)
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                if (body.isNotBlank() && body != title) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            // Bottom Big Stop & Snooze Buttons
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Button(
                    onClick = onStop,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("alarm_screen_stop_button")
                ) {
                    Icon(Icons.Default.AlarmOff, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Read & Stop Alarm",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onSnoozeFiveMin,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("alarm_screen_snooze_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Snooze,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Snooze 5 min",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }
}
