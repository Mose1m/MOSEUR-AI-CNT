package com.example.live

import android.content.Context
import com.example.audio.AudioSessionRouter
import com.example.audio.PcmPlayer
import com.example.data.JarvisConstants
import com.example.data.JarvisPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays a short live sample of MOSEUR's single deep dark male voice (Charon).
 */
class VoicePreviewPlayer(
    private val context: Context,
    private val prefs: JarvisPreferences
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentClient: GeminiLiveClient? = null
    private var currentPlayer: PcmPlayer? = null
    private var currentRouter: AudioSessionRouter? = null
    private var timeoutJob: Job? = null

    fun playPreview(
        onState: (playing: Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        stop()

        val apiKey = prefs.getApiKey()
        if (apiKey.isNullOrBlank()) {
            onError("add your api key in settings")
            onState(false)
            return
        }

        onState(true)
        val router = AudioSessionRouter(context).also { it.acquire() }
        val player = PcmPlayer(onLevel = {}, onPlaybackStateChanged = {}).also { it.start() }
        val client = GeminiLiveClient()

        currentRouter = router
        currentPlayer = player
        currentClient = client

        timeoutJob = scope.launch {
            delay(12_000L)
            stop()
            onState(false)
        }

        val user = prefs.getUserName().ifBlank { "boss" }
        val title = prefs.getUserTitle().ifBlank { "" }
        client.connect(
            apiKey = apiKey,
            voiceName = JarvisConstants.DEFAULT_VOICE,
            systemInstruction = "You are ${JarvisConstants.ASSISTANT_NAME}. Speak with a calm, dark, deep male voice.",
            includeTools = false,
            listener = object : GeminiLiveClient.Listener {
                override fun onSetupComplete() {
                    val greet = if (title.isNotBlank()) "$user $title" else user
                    client.sendClientUserText(
                        "Say only: Hello $greet, I am MOSEUR. How may I assist you?"
                    )
                }

                override fun onAudioChunk(pcmBytes: ByteArray) {
                    player.enqueue(pcmBytes)
                }

                override fun onInterrupted() {
                    player.interrupt()
                }

                override fun onTurnComplete() {
                    scope.launch {
                        player.awaitDrain(6_000L)
                        stop()
                        onState(false)
                    }
                }

                override fun onInputTranscription(text: String) {}
                override fun onToolCalls(calls: List<GeminiLiveClient.FunctionCallItem>) {}
                override fun onGoAway() {}

                override fun onClosed(code: Int, reason: String) {
                    stop()
                    onState(false)
                }

                override fun onFailure(errorSummary: String, isTransient: Boolean) {
                    stop()
                    onError(errorSummary)
                    onState(false)
                }
            }
        )
    }

    fun stop() {
        timeoutJob?.cancel()
        timeoutJob = null
        runCatching { currentClient?.close(1000, "preview_done") }
        currentClient = null
        runCatching { currentPlayer?.stop() }
        currentPlayer = null
        runCatching { currentRouter?.release() }
        currentRouter = null
    }
}
