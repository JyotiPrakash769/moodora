package app.moodora.android.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Reads text aloud with the phone's own voices; nothing leaves the device. */
class Speaker(context: Context) {
    private val _speaking = MutableStateFlow(false)
    val speaking = _speaking.asStateFlow()
    private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) { _speaking.value = true }
            override fun onDone(id: String) { if (id == "last") _speaking.value = false }
            @Deprecated("Required override") override fun onError(id: String) { _speaking.value = false }
            override fun onStop(id: String, interrupted: Boolean) { _speaking.value = false }
        })
    }

    fun speak(lines: List<String>): Boolean {
        if (!ready || lines.isEmpty()) return false
        tts.setSpeechRate(0.98f)
        lines.forEachIndexed { i, line ->
            tts.speak(line, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null,
                if (i == lines.lastIndex) "last" else "line$i")
        }
        return true
    }

    fun stop() { tts.stop(); _speaking.value = false }

    fun shutdown() { tts.stop(); tts.shutdown() }
}
