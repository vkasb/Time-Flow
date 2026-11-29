package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AlertAudioMode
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
    fun tone_and_tts_are_strictly_mutually_exclusive() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = PreferencesRepository(context)

        // Switching to Voice (TTS) disables chime & custom ringtone/audio file
        prefsRepo.setSystemRingtone("content://media/external/audio/123", "morning_alarm.mp3")
        val afterToneFile = prefsRepo.getSnapshot()
        assertEquals(AlertAudioMode.TONE_ONLY, afterToneFile.audioMode)
        assertTrue(afterToneFile.systemRingtoneEnabled)
        assertFalse(afterToneFile.voiceAlertEnabled)
        assertEquals("morning_alarm.mp3", afterToneFile.systemRingtoneTitle)

        // Turning on Voice Alert (TTS) turns off Tone/File
        prefsRepo.setVoiceAlertEnabled(true)
        val afterVoice = prefsRepo.getSnapshot()
        assertEquals(AlertAudioMode.VOICE_ONLY, afterVoice.audioMode)
        assertTrue(afterVoice.voiceAlertEnabled)
        assertFalse(afterVoice.systemRingtoneEnabled)
        assertFalse(afterVoice.chimeEnabled)

        // Selecting a built-in chime switches back to TONE_ONLY and disables TTS
        prefsRepo.setAlertTone(AlertTone.TEMPLE_BELL)
        val afterChime = prefsRepo.getSnapshot()
        assertEquals(AlertAudioMode.TONE_ONLY, afterChime.audioMode)
        assertFalse(afterChime.voiceAlertEnabled)
        assertFalse(afterChime.systemRingtoneEnabled)
        assertTrue(afterChime.chimeEnabled)
        assertEquals(AlertTone.TEMPLE_BELL, afterChime.selectedTone)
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
