package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes a crisp two-stage cash register ("cha-ching!") sound effect using
 * low-latency PCM AudioTrack output so no external audio asset is needed.
 */
object CashRegisterSoundPlayer {

    private const val SAMPLE_RATE = 44_100
    private const val DURATION_SECONDS = 0.68

    @Volatile
    private var isPlaying = false

    fun playCashRegisterChime(@Suppress("UNUSED_PARAMETER") context: Context) {
        if (isPlaying) return
        isPlaying = true
        thread(isDaemon = true, name = "dtra-cash-register-audio") {
            var track: AudioTrack? = null
            try {
                val samples = synthesizeChaChingPcm()
                val byteSize = samples.size * 2
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) return@thread

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(maxOf(byteSize, minBuf))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) return@thread
                val written = track.write(samples, 0, samples.size)
                if (written <= 0) return@thread
                runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
                track.play()
                Thread.sleep((DURATION_SECONDS * 1000).toLong() + 120L)
            } catch (_: Throwable) {
                // Non-fatal on headless/Robolectric or restricted audio devices
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
                isPlaying = false
            }
        }
    }

    internal fun synthesizeChaChingPcm(): ShortArray {
        val totalSamples = (SAMPLE_RATE * DURATION_SECONDS).toInt()
        val pcm = ShortArray(totalSamples)
        val rng = Random(42)

        // Stage 1 ("Cha-"): 0.00s - 0.085s mechanical drawer latch clack + metallic impulse
        // Stage 2 ("-Ching!"): 0.095s - 0.68s bright dual brass/steel cash drawer bell chord
        val bellStartSec = 0.095

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            var sample = 0.0

            // Stage 1: Drawer slide & latch burst
            if (t < 0.09) {
                val clickEnv = exp(-t * 48.0) * (0.6 + 0.4 * sin(2.0 * PI * 36.0 * t))
                val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.35
                val latchTone = 0.45 * sin(2.0 * PI * 580.0 * t) +
                    0.35 * sin(2.0 * PI * 1340.0 * t)
                sample += (noise + latchTone) * clickEnv
            }

            // Stage 2: Twin register bell shimmer ("CHING!")
            if (t >= bellStartSec) {
                val tb = t - bellStartSec
                val attack = (1.0 - exp(-tb * 420.0))
                val decayMain = exp(-tb * 6.2)
                val decayHigh = exp(-tb * 9.5)

                // Bright cash-register bell harmonics (C7, E7, G7 + metallic inharmonic overtones)
                val primaryBell = (
                    0.42 * sin(2.0 * PI * 2093.0 * tb) +
                        0.32 * sin(2.0 * PI * 2637.02 * tb) +
                        0.26 * sin(2.0 * PI * 3135.96 * tb)
                    ) * decayMain

                val shimmerOvertones = (
                    0.18 * sin(2.0 * PI * 4186.01 * tb) +
                        0.12 * sin(2.0 * PI * 5274.04 * tb) +
                        0.08 * sin(2.0 * PI * 6271.93 * tb)
                    ) * decayHigh

                sample += attack * (primaryBell + shimmerOvertones)
            }

            // Soft fade out on final 20ms to avoid tail click
            val remaining = DURATION_SECONDS - t
            val tailFade = if (remaining < 0.02) (remaining / 0.02).coerceIn(0.0, 1.0) else 1.0
            val scaled = (sample * tailFade * 0.85 * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = scaled.toShort()
        }
        return pcm
    }
}
