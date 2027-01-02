package com.example.wake

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.google.gson.JsonParser
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline wake-word listener using open-vocabulary Vosk on a custom 16 kHz AudioRecord
 * with phonetic matching strictly for "MOSEUR" (e.g. "hey moseur", "hello moseur", "moseur").
 * Must be stopped synchronously via stopSync() before starting a Gemini Live session.
 */
class WakeWordEngine(private val context: Context) {

    private val running = AtomicBoolean(false)
    private val triggered = AtomicBoolean(false)
    private val lock = Any()

    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var recognizer: Recognizer? = null

    fun start(
        onWakeDetected: () -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        synchronized(lock) {
            if (running.get()) return true

            if (!VoskModelLoader.isModelAvailable(context)) {
                return false
            }

            val model: Model = try {
                VoskModelLoader.loadOrGet(context)
            } catch (_: Throwable) {
                onError("wake model failed")
                return false
            }

            val rec = try {
                Recognizer(model, SAMPLE_RATE.toFloat())
            } catch (_: Throwable) {
                onError("wake init failed")
                return false
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                runCatching { rec.close() }
                onError("mic unavailable")
                return false
            }
            val bufferSize = maxOf(minBuf, READ_BYTES * 4)

            val record = openAndStartRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, bufferSize)
                ?: openAndStartRecord(MediaRecorder.AudioSource.MIC, bufferSize)

            if (record == null) {
                runCatching { rec.close() }
                onError("wake mic failed")
                return false
            }

            recognizer = rec
            audioRecord = record
            triggered.set(false)
            running.set(true)

            val thread = Thread({
                val buffer = ByteArray(READ_BYTES)
                while (running.get()) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read <= 0) {
                        if (running.get()) Thread.sleep(10)
                        continue
                    }
                    val isFinal = rec.acceptWaveForm(buffer, read)
                    val heard = if (isFinal) {
                        extractField(rec.result, "text")
                    } else {
                        extractField(rec.partialResult, "partial")
                    }

                    if (heard.isNotEmpty() && matchesMoseurWake(heard)) {
                        if (triggered.compareAndSet(false, true)) {
                            running.set(false)
                            onWakeDetected()
                            break
                        }
                    }
                }
            }, "MoseurWakeWord")
            recordThread = thread
            thread.start()
            return true
        }
    }

    /**
     * Synchronously stops and releases AudioRecord and closes Recognizer before returning.
     */
    fun stopSync() {
        val threadToJoin: Thread?
        synchronized(lock) {
            running.set(false)
            runCatching { audioRecord?.stop() }
            threadToJoin = recordThread
            recordThread = null
        }

        if (threadToJoin != null && threadToJoin != Thread.currentThread()) {
            runCatching { threadToJoin.join(1000) }
        }

        synchronized(lock) {
            runCatching { audioRecord?.release() }
            audioRecord = null
            runCatching { recognizer?.close() }
            recognizer = null
        }
    }

    fun isRunning(): Boolean = running.get()

    @SuppressLint("MissingPermission")
    private fun openAndStartRecord(source: Int, bufferSize: Int): AudioRecord? {
        val candidate = runCatching {
            AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }.getOrNull() ?: return null

        if (candidate.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { candidate.release() }
            return null
        }

        val started = runCatching {
            candidate.startRecording()
            candidate.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }.getOrDefault(false)

        if (!started) {
            runCatching { candidate.stop() }
            runCatching { candidate.release() }
            return null
        }
        return candidate
    }

    private fun extractField(jsonResult: String?, field: String): String {
        if (jsonResult.isNullOrBlank()) return ""
        return runCatching {
            JsonParser.parseString(jsonResult).asJsonObject
                .get(field)?.asString?.trim()?.lowercase().orEmpty()
        }.getOrDefault("")
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val READ_BYTES = 3200 // 100 ms @ 16 kHz mono 16-bit

        private val SINGLE_TOKEN_VARIANTS = setOf(
            "moseur", "moser", "moses", "mouser", "mozer", "mozir",
            "mosir", "moshir", "masur", "monsur", "mousir", "mosur",
            "mosor", "moosir", "mooser", "moseer", "mosiar", "musir",
            "muser", "musor", "mousser", "moshur", "mozor", "moshar",
            "moshier", "mosar", "mosour", "moseure", "moseir", "mosure",
            "mossir", "mosser"
        )

        private val TWO_WORD_VARIANTS = setOf(
            "mo sir", "my sir", "more sir", "most sir", "more sure",
            "mo sure", "mo sour", "mo seer", "moe sir", "mo sor",
            "moh sir", "mo zur", "mo zar", "ma sir", "ma sure",
            "mo ser", "more ser", "mos sir", "mose sir", "mow sir"
        )

        internal fun matchesMoseurWake(rawText: String): Boolean {
            val cleaned = rawText
                .lowercase()
                .replace(Regex("[^a-z\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isEmpty()) return false

            val tokens = cleaned.split(" ")
            for (token in tokens) {
                if (token in SINGLE_TOKEN_VARIANTS) return true
            }

            for (i in 0 until tokens.size - 1) {
                val pair = "${tokens[i]} ${tokens[i + 1]}"
                if (pair in TWO_WORD_VARIANTS) return true
            }

            return false
        }
    }
}
