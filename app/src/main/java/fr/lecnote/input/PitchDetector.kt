package fr.lecnote.input

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Détection de hauteur au micro (algorithme YIN) pour un piano acoustique.
 * Une note est publiée quand une hauteur stable apparaît sur une nouvelle attaque.
 */
class PitchDetector(private val out: MutableSharedFlow<NoteInput>) {
    private val sampleRate = 44100
    private val window = 1024
    private val maxTau = sampleRate / 50          // jusqu'à ~50 Hz (Sol1)
    private val minTau = sampleRate / 2100        // jusqu'à ~2100 Hz (Do7)
    private val frame = window + maxTau
    private val hop = 1024

    @Volatile private var running = false
    private var thread: Thread? = null

    private val _level = MutableStateFlow(0f)
    /** Niveau sonore (0..1) pour l'affichage. */
    val level: StateFlow<Float> = _level

    @SuppressLint("MissingPermission") // vérifiée par l'appelant
    @Synchronized
    fun start() {
        if (running) return
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        fun make(source: Int): AudioRecord? = try {
            AudioRecord(source, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, maxOf(minBuf, frame * 8))
                .let { r -> if (r.state == AudioRecord.STATE_INITIALIZED) r else { r.release(); null } }
        } catch (e: Exception) {
            null
        }
        // Source brute (sans traitement vocal) si possible.
        val rec = make(MediaRecorder.AudioSource.UNPROCESSED) ?: make(MediaRecorder.AudioSource.MIC) ?: return
        running = true
        thread = Thread({ loop(rec) }, "lecnote-mic").apply { start() }
    }

    @Synchronized
    fun stop() {
        running = false
        thread?.join(500)
        thread = null
        _level.value = 0f
    }

    private fun loop(rec: AudioRecord) {
        val buf = FloatArray(frame)
        val hopBuf = FloatArray(hop)
        val diff = FloatArray(maxTau + 1)
        rec.startRecording()
        var filled = 0
        var prevRms = 0f
        var noise = 0.002f
        var candidate = -1
        var candidateCount = 0
        var lastEmitted = -1
        var attack = true
        try {
            while (running) {
                val n = rec.read(hopBuf, 0, hop, AudioRecord.READ_BLOCKING)
                if (n <= 0) continue
                val now = System.nanoTime()
                // Fenêtre glissante
                if (filled + n <= frame) {
                    System.arraycopy(hopBuf, 0, buf, filled, n); filled += n
                } else {
                    val shift = filled + n - frame
                    System.arraycopy(buf, shift, buf, 0, filled - shift)
                    System.arraycopy(hopBuf, 0, buf, filled - shift, n)
                    filled = frame
                }
                if (filled < frame) continue

                var sum = 0.0
                for (i in frame - window until frame) sum += buf[i] * buf[i]
                val rms = sqrt(sum / window).toFloat()
                _level.value = (rms * 12).coerceAtMost(1f)

                val threshold = maxOf(0.008f, noise * 4)
                if (rms < threshold) {
                    noise = noise * 0.95f + rms * 0.05f
                    candidate = -1; candidateCount = 0
                    if (rms < threshold * 0.6f) { lastEmitted = -1; attack = true }
                    prevRms = rms
                    continue
                }
                if (rms > prevRms * 1.7f && prevRms > 0) attack = true
                prevRms = rms

                val f = yin(buf, diff)
                if (f <= 0) { candidate = -1; candidateCount = 0; continue }
                val midi = (69 + 12 * ln(f / 440.0) / ln(2.0)).roundToInt()
                if (midi == candidate) candidateCount++ else { candidate = midi; candidateCount = 1 }
                if (candidateCount >= 2 && (attack || midi != lastEmitted)) {
                    // L'attaque a eu lieu environ deux trames plus tôt.
                    val latency = (2L * hop * 1_000_000_000L) / sampleRate
                    out.tryEmit(NoteInput(midi, now - latency, NoteInput.Source.MIC))
                    lastEmitted = midi
                    attack = false
                }
            }
        } finally {
            rec.stop()
            rec.release()
        }
    }

    /** Fréquence fondamentale (Hz) ou -1. */
    private fun yin(x: FloatArray, d: FloatArray): Double {
        for (tau in 1..maxTau) {
            var s = 0f
            for (i in 0 until window) {
                val v = x[i] - x[i + tau]
                s += v * v
            }
            d[tau] = s
        }
        // Différence cumulée normalisée
        d[0] = 1f
        var running = 0f
        for (tau in 1..maxTau) {
            running += d[tau]
            d[tau] = if (running == 0f) 1f else d[tau] * tau / running
        }
        var tau = minTau
        while (tau < maxTau) {
            if (d[tau] < 0.15f) {
                while (tau + 1 < maxTau && d[tau + 1] < d[tau]) tau++
                break
            }
            tau++
        }
        if (tau >= maxTau || d[tau] >= 0.15f) return -1.0
        // Interpolation parabolique
        val a = d[tau - 1]; val b = d[tau]; val c = d[tau + 1]
        val denom = a + c - 2 * b
        val t = if (denom != 0f) tau + (a - c) / (2 * denom) else tau.toFloat()
        return sampleRate / t.toDouble()
    }
}
