package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.notificationSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "honorables_charts_settings"
)

class MessageNotificationManager(context: Context) {

    private val appContext = context.applicationContext
    private val soundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private companion object {
        const val TAG = "MessageNotifManager"
        const val ALERT_COOLDOWN_MS = 500L
        val VIBRATION_PATTERN_MS = longArrayOf(0L, 130L, 70L, 170L)
        val KEY_NOTIFICATION_SOUND_ENABLED = booleanPreferencesKey("notification_sound_enabled")
        val KEY_NOTIFICATION_VIBRATE_ENABLED = booleanPreferencesKey("notification_vibrate_enabled")
    }

    @Volatile
    private var lastAlertAtMs: Long = 0L

    val isSoundEnabledFlow: Flow<Boolean> = appContext.notificationSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            prefs[KEY_NOTIFICATION_SOUND_ENABLED] ?: true
        }

    val isVibrateEnabledFlow: Flow<Boolean> = appContext.notificationSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            prefs[KEY_NOTIFICATION_VIBRATE_ENABLED] ?: true
        }

    suspend fun setSoundEnabled(enabled: Boolean) {
        appContext.notificationSettingsDataStore.edit { prefs ->
            prefs[KEY_NOTIFICATION_SOUND_ENABLED] = enabled
        }
    }

    suspend fun setVibrateEnabled(enabled: Boolean) {
        appContext.notificationSettingsDataStore.edit { prefs ->
            prefs[KEY_NOTIFICATION_VIBRATE_ENABLED] = enabled
        }
    }

    fun notifyIncomingMessage(playSound: Boolean, vibrate: Boolean) {
        if (!playSound && !vibrate) return
        val now = System.currentTimeMillis()
        if (now - lastAlertAtMs < ALERT_COOLDOWN_MS) return
        lastAlertAtMs = now

        if (vibrate) {
            triggerVibration()
        }
        if (playSound) {
            soundScope.launch(Dispatchers.IO) {
                val playedRingtone = tryPlayDefaultNotificationRingtone()
                if (!playedRingtone) {
                    playFallbackTone()
                }
            }
        }
    }

    fun playMessageSound() {
        soundScope.launch(Dispatchers.IO) {
            val playedRingtone = tryPlayDefaultNotificationRingtone()
            if (!playedRingtone) {
                playFallbackTone()
            }
        }
    }

    fun triggerVibration() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator == null || !vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN_MS, -1)
                val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION)
                vibrator.vibrate(effect, attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN_MS, -1)
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(VIBRATION_PATTERN_MS, -1)
            }
        }.onFailure { error ->
            Log.w(TAG, "Vibration playback failed", error)
        }
    }

    private fun tryPlayDefaultNotificationRingtone(): Boolean {
        val notificationUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return false

        var player: MediaPlayer? = null
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(appContext, notificationUri)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    true
                }
                prepare()
                start()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not play default notification ringtone, using fallback tone", e)
            runCatching { player?.release() }
            false
        }
    }

    private suspend fun playFallbackTone() {
        var toneGenerator: ToneGenerator? = null
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
            delay(260L)
        } catch (e: Exception) {
            Log.w(TAG, "Fallback tone playback failed", e)
        } finally {
            runCatching { toneGenerator?.release() }
        }
    }
}
