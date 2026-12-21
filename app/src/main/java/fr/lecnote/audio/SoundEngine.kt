package fr.lecnote.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Petit moteur audio : un AudioTrack en flux continu alimenté par un thread de mixage.
 * Les sons (piano synthétisé, clics de métronome) sont pré-calculés en PCM float.
 *
 * Le flux écrit en permanence (silence compris) : le compteur d'échantillons écrits reste
 * aligné sur la position de lecture, ce qui permet de programmer des sons à une trame précise
 * et de convertir une trame en instant [System.nanoTime] via [AudioTrack.getTimestamp].
 */
class SoundEngine(context: Context) {

    val sampleRate: Int = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
        .getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48000

    @Volatile var volume: Float = 0.8f

    private class Voice(val data: FloatArray, val startFrame: Long, val gain: Float) {
        var done = false
        @Volatile var cancelled = false
    }

    private val pending = ConcurrentLinkedQueue<Voice>()
    private val future = ConcurrentLinkedQueue<Voice>()
    private val pianoCache = ConcurrentHashMap<Int, FloatArray>()
    private val clickHigh by lazy { click(1760.0) }
    private val clickLow by lazy { click(1175.0) }
    private val woodblock by lazy { click(880.0, length = 0.06) }

    @Volatile private var track: AudioTrack? = null
    @Volatile private var running = false
    @Volatile var framesWritten: Long = 0L
        private set
    private var thread: Thread? = null
    private val ts = AudioTimestamp()
    private val chunk = 192

    @Synchronized
    fun start() {
        if (running) return
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, chunk * 4 * 4))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        framesWritten = 0
        pending.clear()
        running = true
        t.play()
        thread = Thread({ mixLoop(t) }, "lecnote-audio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    @Synchronized
    fun stop() {
        running = false
        thread?.join(500)
        thread = null
        track?.run { stop(); release() }
        track = null
    }

    private fun mixLoop(t: AudioTrack) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buf = FloatArray(chunk)
        val active = ArrayList<Voice>()
        while (running) {
            while (true) active += pending.poll() ?: break
            java.util.Arrays.fill(buf, 0f)
            val base = framesWritten
            val vol = volume
            for (v in active) {
                if (v.cancelled) { v.done = true; continue }
                val offset = (base - v.startFrame)
                for (i in 0 until chunk) {
                    val idx = offset + i
                    if (idx < 0) continue
                    if (idx >= v.data.size) { v.done = true; break }
                    buf[i] += v.data[idx.toInt()] * v.gain * vol
                }
            }
            active.removeAll { it.done }
            for (i in 0 until chunk) buf[i] = softClip(buf[i])
            val n = t.write(buf, 0, chunk, AudioTrack.WRITE_BLOCKING)
            if (n < 0) break
            framesWritten += n
        }
    }

    private fun softClip(x: Float): Float = when {
        x > 1f -> 1f
        x < -1f -> -1f
        else -> x * (1.5f - 0.5f * x * x)
    }

    /** Trame qui sera écrite prochainement, avec une marge de sécurité. */
    fun nowFrame(marginMs: Int = 30): Long = framesWritten + sampleRate * marginMs / 1000

    /** Instant (horloge [System.nanoTime]) où la trame [frame] sort du haut-parleur. */
    fun frameToNanos(frame: Long): Long {
        val t = track
        if (t != null && t.getTimestamp(ts) && ts.framePosition > 0) {
            return ts.nanoTime + ((frame - ts.framePosition) * 1_000_000_000L) / sampleRate
        }
        // Repli : on suppose que ce qui est écrit sort après le tampon.
        val bufferFrames = t?.bufferSizeInFrames ?: 0
        val ahead = frame - (framesWritten - bufferFrames)
        return System.nanoTime() + ahead * 1_000_000_000L / sampleRate
    }

    fun framesForMs(ms: Double): Long = (ms * sampleRate / 1000.0).toLong()

    // ---- Lecture ----

    private fun enqueue(v: Voice) {
        if (future.size > 256) future.removeAll { it.startFrame < framesWritten }
        if (v.startFrame > framesWritten + chunk) future += v
        pending += v
    }

    fun playPiano(midi: Int, atFrame: Long = nowFrame(0), gain: Float = 0.6f) =
        enqueue(Voice(piano(midi), atFrame, gain))

    fun playClick(accent: Boolean, atFrame: Long, gain: Float = 0.6f) =
        enqueue(Voice(if (accent) clickHigh else clickLow, atFrame, gain))

    fun playTap(atFrame: Long = nowFrame(0), gain: Float = 0.7f) =
        enqueue(Voice(woodblock, atFrame, gain))

    /** Annule les sons programmés qui n'ont pas encore commencé. */
    fun cancelScheduled() {
        val now = framesWritten
        while (true) {
            val v = future.poll() ?: break
            if (v.startFrame > now) v.cancelled = true
        }
    }

    fun preload(midiRange: IntRange) {
        Thread {
            for (m in midiRange) piano(m)
        }.start()
    }

    // ---- Synthèse ----

    private fun piano(midi: Int): FloatArray = pianoCache.getOrPut(midi) { synthPiano(midi) }

    private fun synthPiano(midi: Int): FloatArray {
        val f0 = 440.0 * 2.0.pow((midi - 69) / 12.0)
        val dur = (2.2 - (midi - 40) * 0.015).coerceIn(0.9, 2.6)
        val n = (dur * sampleRate).toInt()
        val out = FloatArray(n)
        val b = 0.0003 // inharmonicité
        val baseDecay = 1.2 + (midi - 48) * 0.05
        val nyquist = sampleRate / 2.0
        var maxAmp = 0f
        for (h in 1..10) {
            val fh = h * f0 * sqrt(1 + b * h * h)
            if (fh >= nyquist * 0.9) break
            val amp = 1.0 / h.toDouble().pow(1.4) * (if (h == 1) 1.0 else 0.8)
            val decay = baseDecay.coerceAtLeast(0.6) * (1 + 0.35 * (h - 1))
            val w = 2 * PI * fh / sampleRate
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                out[i] += (amp * exp(-decay * t) * sin(w * i)).toFloat()
            }
        }
        val attack = (0.004 * sampleRate).toInt()
        val release = (0.05 * sampleRate).toInt()
        for (i in 0 until n) {
            var e = 1.0
            if (i < attack) e = i.toDouble() / attack
            if (i > n - release) e = (n - i).toDouble() / release
            out[i] = (out[i] * e).toFloat()
            maxAmp = maxOf(maxAmp, kotlin.math.abs(out[i]))
        }
        if (maxAmp > 0) for (i in 0 until n) out[i] /= maxAmp
        return out
    }

    private fun click(freq: Double, length: Double = 0.03): FloatArray {
        val n = (length * sampleRate).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            (sin(2 * PI * freq * t) * exp(-t * 120) + 0.3 * sin(2 * PI * freq * 2.01 * t) * exp(-t * 200)).toFloat()
        }
    }
}
