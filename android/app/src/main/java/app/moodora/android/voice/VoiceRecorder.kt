package app.moodora.android.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Records up to 30 s of 16 kHz mono speech into memory and hands back a WAV for MOODORA's own server
 * to turn into text. Nothing is written to disk and nothing goes to a third-party speech service.
 */
class VoiceRecorder {
    companion object {
        const val RATE = 16_000
        const val MAX_SECONDS = 30
    }

    private val _level = MutableStateFlow(0f)
    /** Loudness 0–1, for the mic button's glow. */
    val level = _level.asStateFlow()

    @Volatile private var recording = false

    /** Caller must hold RECORD_AUDIO. Suspends until [stop] or the time limit; returns WAV bytes. */
    @SuppressLint("MissingPermission")
    suspend fun record(): ByteArray = withContext(Dispatchers.IO) {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE / 5 * 2))
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" }
        val pcm = ByteArrayOutputStream(RATE * 2 * 8)
        val buf = ShortArray(RATE / 10)
        val limit = RATE * MAX_SECONDS
        var total = 0
        recording = true
        try {
            rec.startRecording()
            while (recording && total < limit && coroutineContext.isActive) {
                val n = rec.read(buf, 0, minOf(buf.size, limit - total))
                if (n <= 0) continue
                total += n
                val bytes = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                var sum = 0.0
                for (i in 0 until n) { bytes.putShort(buf[i]); sum += buf[i].toDouble() * buf[i] }
                pcm.write(bytes.array())
                _level.value = (sqrt(sum / n) / 32768.0 * 6).toFloat().coerceIn(0f, 1f)
            }
        } finally {
            recording = false
            _level.value = 0f
            runCatching { rec.stop() }
            rec.release()
        }
        wav(pcm.toByteArray())
    }

    fun stop() { recording = false }

    private fun wav(pcm: ByteArray): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVE".toByteArray()).put("fmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(pcm.size)
        return h.array() + pcm
    }
}
