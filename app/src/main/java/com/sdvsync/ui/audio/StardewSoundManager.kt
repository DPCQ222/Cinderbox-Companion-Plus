package com.sdvsync.ui.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StardewSfx {
    CLICK,
    TAB,
    TOGGLE,
    SLOT,
    COIN
}

/**
 * Pure-Kotlin retro 16-bit Stardew-inspired UI sound effect synthesizer.
 * Plays on USAGE_GAME (media volume stream, just like Stardew Valley itself)
 * so phone Do-Not-Disturb / Vibrate does not silence tactile UI clicks.
 * No background music; toggleable on/off in the in-game Menu screen.
 */
object StardewSoundManager {

    private const val PREF_NAME = "stardew_audio_prefs"
    private const val KEY_SFX_ENABLED = "sfx_enabled"
    private const val SAMPLE_RATE = 22050

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "stardew-sfx").apply { isDaemon = true }
    }

    private var appContext: Context? = null
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val pcmCache: Map<StardewSfx, ShortArray> by lazy {
        mapOf(
            StardewSfx.CLICK to synthWoodClick(),
            StardewSfx.TAB to synthPageFlip(),
            StardewSfx.TOGGLE to synthToggleTick(),
            StardewSfx.SLOT to synthSlotTap(),
            StardewSfx.COIN to synthCoinChime()
        )
    }

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_SFX_ENABLED, true)
    }

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_SFX_ENABLED, enabled)
            ?.apply()
        if (enabled) play(StardewSfx.TOGGLE)
    }

    fun play(sfx: StardewSfx) {
        if (!_enabled.value) return
        executor.execute {
            runCatching {
                val samples = pcmCache[sfx] ?: return@runCatching
                val byteSize = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                try {
                    track.write(samples, 0, samples.size)
                    track.play()
                    val durationMs = (samples.size * 1000L) / SAMPLE_RATE + 20L
                    Thread.sleep(durationMs)
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }

    // Warm hollow wooden "tok" matching Stardew's bigDeSelect / smallSelect click
    private fun synthWoodClick(): ShortArray {
        val len = (SAMPLE_RATE * 0.06).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 62.0)
            val freq = 480.0 - 140.0 * (i.toDouble() / len)
            val wave = sin(2.0 * PI * freq * t) * 0.70 + sin(2.0 * PI * freq * 2.1 * t) * 0.30
            (wave * env * 23000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Crisp wooden menu tab / parchment page flip
    private fun synthPageFlip(): ShortArray {
        val len = (SAMPLE_RATE * 0.08).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / len
            val freq = 380.0 + 360.0 * progress
            val env = exp(-t * 40.0)
            val wave = sin(2.0 * PI * freq * t) * 0.75 + sin(2.0 * PI * freq * 1.5 * t) * 0.25
            (wave * env * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Pleasant two-note wooden checkbox pop (C5 -> G5)
    private fun synthToggleTick(): ShortArray {
        val len = (SAMPLE_RATE * 0.10).toInt()
        val half = len / 2
        return ShortArray(len) { i ->
            val freq = if (i < half) 523.25 else 783.99
            val localT = (if (i < half) i else i - half).toDouble() / SAMPLE_RATE
            val env = exp(-localT * 42.0)
            val wave = sin(2.0 * PI * freq * localT) * 0.8 + sin(2.0 * PI * freq * 2.0 * localT) * 0.2
            (wave * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Soft inventory/collection slot wooden tap
    private fun synthSlotTap(): ShortArray {
        val len = (SAMPLE_RATE * 0.045).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 78.0)
            val wave = sin(2.0 * PI * 620.0 * t) * 0.7 + sin(2.0 * PI * 930.0 * t) * 0.3
            (wave * env * 18500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Classic bright Stardew gold coin / sync success chime (B5 -> E6)
    private fun synthCoinChime(): ShortArray {
        val len = (SAMPLE_RATE * 0.28).toInt()
        val split = (SAMPLE_RATE * 0.085).toInt()
        return ShortArray(len) { i ->
            val freq = if (i < split) 987.77 else 1318.51
            val localT = (if (i < split) i else i - split).toDouble() / SAMPLE_RATE
            val env = exp(-localT * 13.0)
            val wave = sin(2.0 * PI * freq * localT) * 0.78 + sin(2.0 * PI * freq * 2.0 * localT) * 0.22
            (wave * env * 24000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
