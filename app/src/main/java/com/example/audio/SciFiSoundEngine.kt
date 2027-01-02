package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Synthesizes a cinematic sci-fi "hacking engine start" sound effect using pure PCM + AudioTrack
 * (no external audio files required): deep turbine spin-up, rapid digital telemetry chirps,
 * and a resonant neon lock-in chord.
 */
object SciFiSoundEngine {

    private const val SAMPLE_RATE = 44_100
    private const val DURATION_SEC = 1.55

    @Volatile
    private var activeTrack: AudioTrack? = null

    fun playEngineStart(onFinished: () -> Unit = {}) {
        stop()
        Thread({
            var track: AudioTrack? = null
            try {
                val pcm = synthesizeEngineStartPcm()
                val byteCount = pcm.size * 2

                val candidate = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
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
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(byteCount)
                    .build()

                track = candidate
                activeTrack = candidate
                candidate.write(pcm, 0, pcm.size)
                candidate.play()

                val sleepMs = (DURATION_SEC * 1000).toLong() + 120L
                Thread.sleep(sleepMs)
            } catch (_: Throwable) {
                // Gracefully proceed if audio output is unavailable or muted
            } finally {
                runCatching {
                    track?.stop()
                    track?.release()
                }
                if (activeTrack === track) activeTrack = null
                onFinished()
            }
        }, "MoseurEngineSfx").start()
    }

    fun stop() {
        val current = activeTrack
        activeTrack = null
        runCatching {
            current?.stop()
            current?.release()
        }
    }

    private fun synthesizeEngineStartPcm(): ShortArray {
        val totalSamples = (SAMPLE_RATE * DURATION_SEC).toInt()
        val samples = ShortArray(totalSamples)

        // Rapid staggered digital hacking chirps (startSec, freqHz, durSec, gain)
        val chirps = arrayOf(
            doubleArrayOf(0.06, 980.0, 0.055, 0.24),
            doubleArrayOf(0.14, 1320.0, 0.050, 0.24),
            doubleArrayOf(0.21, 1760.0, 0.048, 0.22),
            doubleArrayOf(0.29, 1180.0, 0.050, 0.20),
            doubleArrayOf(0.36, 2093.0, 0.055, 0.24),
            doubleArrayOf(0.45, 1568.0, 0.045, 0.20),
            doubleArrayOf(0.52, 2349.0, 0.050, 0.22),
            doubleArrayOf(0.61, 2637.0, 0.060, 0.25),
            doubleArrayOf(0.70, 1975.0, 0.050, 0.20),
            doubleArrayOf(0.78, 3136.0, 0.080, 0.22)
        )

        var turbinePhase = 0.0
        var subPhase = 0.0
        var modPhase = 0.0
        var lockPhase1 = 0.0
        var lockPhase2 = 0.0
        var lockPhase3 = 0.0
        var lockPhase4 = 0.0

        val twoPi = 2.0 * PI

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = (t / DURATION_SEC).coerceIn(0.0, 1.0)

            // 1. Deep cyber turbine spin-up (48 Hz -> 195 Hz exponential sweep)
            val turbineFreq = 48.0 * Math.pow(4.1, progress.coerceAtMost(0.82) / 0.82)
            modPhase += twoPi * (14.0 + progress * 42.0) / SAMPLE_RATE
            val fmOffset = sin(modPhase) * (0.28 + 0.35 * progress)
            turbinePhase += twoPi * turbineFreq / SAMPLE_RATE
            subPhase += twoPi * (turbineFreq * 0.5) / SAMPLE_RATE

            val turbineEnv = when {
                t < 0.08 -> t / 0.08
                t < 0.92 -> 1.0
                else -> ((DURATION_SEC - t) / (DURATION_SEC - 0.92)).coerceIn(0.0, 1.0)
            }
            val turbine = (
                sin(turbinePhase + fmOffset) * 0.45 +
                    sin(subPhase) * 0.38
                ) * turbineEnv * 0.55

            // 2. Digital telemetry chirps & terminal lock blips
            var chirpSum = 0.0
            for (c in chirps) {
                val start = c[0]
                val freq = c[1]
                val dur = c[2]
                val gain = c[3]
                val dt = t - start
                if (dt in 0.0..dur) {
                    val norm = dt / dur
                    val env = sin(norm * PI) * exp(-norm * 1.4)
                    val glideFreq = freq * (1.0 + norm * 0.14)
                    chirpSum += sin(twoPi * glideFreq * dt) * env * gain
                }
            }

            // 3. Resonant power-lock sci-fi chord ("ENGINE ONLINE" punch at 0.82s)
            var chord = 0.0
            if (t >= 0.80) {
                val ct = t - 0.80
                val attack = (ct / 0.045).coerceIn(0.0, 1.0)
                val decay = exp(-ct * 2.8)
                val env = attack * decay

                lockPhase1 += twoPi * 110.0 / SAMPLE_RATE   // A2
                lockPhase2 += twoPi * 164.81 / SAMPLE_RATE // E3
                lockPhase3 += twoPi * 220.0 / SAMPLE_RATE  // A3
                lockPhase4 += twoPi * 329.63 / SAMPLE_RATE // E4

                chord = (
                    sin(lockPhase1) * 0.34 +
                        sin(lockPhase2) * 0.26 +
                        sin(lockPhase3) * 0.24 +
                        sin(lockPhase4) * 0.18
                    ) * env * 0.85
            }

            // 4. Filtered startup click-free envelope + soft saturation limiter
            val masterFadeOut = if (t > DURATION_SEC - 0.08) {
                ((DURATION_SEC - t) / 0.08).coerceIn(0.0, 1.0)
            } else {
                1.0
            }
            val mixed = tanh((turbine + chirpSum + chord) * 1.25) * masterFadeOut * 0.88
            samples[i] = (mixed * Short.MAX_VALUE).toInt().coerceIn(
                Short.MIN_VALUE.toInt(),
                Short.MAX_VALUE.toInt()
            ).toShort()
        }

        return samples
    }
}
