package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.PreferencesRepository
import com.example.util.AlertTone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlertPreferencesTest {

    @Test
    fun chime_selected_tone_and_tts_can_all_be_enabled_and_toggled_independently() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = PreferencesRepository(context)

        // Enable all three stages simultaneously (1. Built-in Chime, 2. Selected Tone, 3. TTS Voice)
        prefsRepo.setAlertTone(AlertTone.TEMPLE_BELL)
        prefsRepo.setSystemRingtone("content://media/external/audio/123", "morning_alarm.mp3")
        prefsRepo.setVoiceAlertEnabled(true)

        val allThree = prefsRepo.getSnapshot()
        assertTrue(allThree.chimeEnabled)
        assertEquals(AlertTone.TEMPLE_BELL, allThree.selectedTone)
        assertTrue(allThree.systemRingtoneEnabled)
        assertEquals("morning_alarm.mp3", allThree.systemRingtoneTitle)
        assertTrue(allThree.voiceAlertEnabled)

        // Turning off Built-in Chime leaves Selected Tone and Voice untouched
        prefsRepo.setChimeEnabled(false)
        val noChime = prefsRepo.getSnapshot()
        assertFalse(noChime.chimeEnabled)
        assertTrue(noChime.systemRingtoneEnabled)
        assertTrue(noChime.voiceAlertEnabled)

        // Turning off Voice leaves Selected Tone untouched
        prefsRepo.setVoiceAlertEnabled(false)
        val toneOnly = prefsRepo.getSnapshot()
        assertFalse(toneOnly.chimeEnabled)
        assertTrue(toneOnly.systemRingtoneEnabled)
        assertFalse(toneOnly.voiceAlertEnabled)

        // Re-enabling Chime does not disable Selected Tone
        prefsRepo.setChimeEnabled(true)
        val chimeAndTone = prefsRepo.getSnapshot()
        assertTrue(chimeAndTone.chimeEnabled)
        assertTrue(chimeAndTone.systemRingtoneEnabled)
        assertFalse(chimeAndTone.voiceAlertEnabled)
    }

    @Test
    fun holiday_mute_date_and_ledger_pin_lock_persist_properly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = PreferencesRepository(context)

        prefsRepo.setMutedDateKey("2026-11-28")
        val muted = prefsRepo.getSnapshot()
        assertTrue(muted.isDateMuted("2026-11-28"))
        assertFalse(muted.isDateMuted("2026-11-29"))

        prefsRepo.setMutedDateKey("")
        assertFalse(prefsRepo.getSnapshot().isDateMuted("2026-11-28"))

        prefsRepo.setLedgerPin("2580")
        val locked = prefsRepo.getSnapshot()
        assertTrue(locked.ledgerLockEnabled)
        assertEquals(PreferencesRepository.hashPin("2580"), locked.ledgerPinHash)

        prefsRepo.clearLedgerPin()
        val unlocked = prefsRepo.getSnapshot()
        assertFalse(unlocked.ledgerLockEnabled)
        assertEquals("", unlocked.ledgerPinHash)
    }
}
