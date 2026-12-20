package org.cloutyskies.goodpalantir.native

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure DSP helpers for the Forensics audio bench, kept free of Android types for JVM tests. */
object AudioDsp {

    data class Stats(
        val peak: Float,
        val rms: Float,
        val clippedSamples: Int,
        val peakDb: Float,
        val rmsDb: Float,
    )

    fun stats(samples: FloatArray, clipped: Int? = null): Stats {
        if (samples.isEmpty()) return Stats(0f, 0f, 0, -120f, -120f)
        var peak = 0f
        var sumSquares = 0.0
        var clippedCount = 0
        for (sample in samples) {
            val value = abs(sample)
            if (value > peak) peak = value
            sumSquares += value.toDouble() * value.toDouble()
            if (value >= 0.999f) clippedCount += 1
        }
        val rms = sqrt(sumSquares / samples.size).toFloat()
        return Stats(
            peak = peak,
            rms = rms,
            clippedSamples = clipped ?: clippedCount,
            peakDb = db(peak),
            rmsDb = db(rms),
        )
    }

    fun db(value: Float): Float = if (value <= 0.000001f) -120f else 20f * log10(value)

    /** Iterative radix-2 FFT, in place. Sizes must be powers of two. */
    fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        if (n <= 1 || n != im.size || n and (n - 1) != 0) return
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wRe = cos(angle).toFloat()
            val wIm = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var curRe = 1f
                var curIm = 0f
                val half = len / 2
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * curRe - im[i + k + half] * curIm
                    val vIm = re[i + k + half] * curIm + im[i + k + half] * curRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** Buckets a sample range into [min, max] pairs, one per output column. */
    fun waveformColumns(samples: FloatArray, columns: Int): List<Pair<Float, Float>> {
        if (columns <= 0 || samples.isEmpty()) return emptyList()
        return (0 until columns).map { column ->
            val start = (column.toLong() * samples.size / columns).toInt()
            val end = max(start + 1, ((column + 1).toLong() * samples.size / columns).toInt())
            var low = 0f
            var high = 0f
            var index = start
            while (index < end && index < samples.size) {
                val value = samples[index]
                if (value < low) low = value
                if (value > high) high = value
                index += 1
            }
            low to high
        }
    }

    /**
     * Magnitude columns for a spectrogram: [column][bin] in decibels relative to
     * the loudest bin, clamped to [-80, 0]. Columns are sampled evenly across
     * the signal, frames go from low frequency at bin 0 upward.
     */
    fun spectrogram(samples: FloatArray, columns: Int, window: Int = 512): List<FloatArray> {
        val size = max(64, Integer.highestOneBit(max(64, window)))
        val bins = size / 2 + 1
        if (samples.isEmpty() || columns <= 0) return emptyList()
        val hop = max(1, samples.size / columns)
        var loudest = 0.001f
        val frames = ArrayList<FloatArray>(columns)
        val windowWeights = FloatArray(size) { index ->
            (0.5 - 0.5 * cos(2.0 * PI * index / (size - 1))).toFloat()
        }
        for (column in 0 until columns) {
            val start = (column.toLong() * hop).toInt().coerceAtMost(max(0, samples.size - 1))
            val re = FloatArray(size)
            val im = FloatArray(size)
            for (index in 0 until size) {
                val pos = start + index
                re[index] = if (pos < samples.size) samples[pos] * windowWeights[index] else 0f
            }
            fft(re, im)
            val mags = FloatArray(bins)
            for (bin in 0 until bins) {
                val value = sqrt(re[bin] * re[bin] + im[bin] * im[bin]) / size
                mags[bin] = value
                if (value > loudest) loudest = value
            }
            frames.add(mags)
        }
        return frames.map { mags ->
            FloatArray(mags.size) { bin ->
                val dbValue = 20f * log10(max(0.0000001f, mags[bin] / loudest))
                dbValue.coerceIn(-80f, 0f)
            }
        }
    }

    fun statsCsv(name: String, durationMs: Long, sourceRate: Int, channels: Int, pcmRate: Int, analyzedSeconds: Double, stats: Stats): String {
        val rows = listOf(
            "metric" to "value",
            "file" to name.replace(",", " "),
            "duration_seconds" to "%.2f".format(Locale.US, durationMs / 1000.0),
            "source_sample_rate_hz" to sourceRate.toString(),
            "channels" to channels.toString(),
            "analysis_sample_rate_hz" to pcmRate.toString(),
            "analyzed_seconds" to "%.2f".format(Locale.US, analyzedSeconds),
            "peak_linear" to "%.5f".format(Locale.US, stats.peak),
            "peak_dbfs" to "%.2f".format(Locale.US, stats.peakDb),
            "rms_linear" to "%.5f".format(Locale.US, stats.rms),
            "rms_dbfs" to "%.2f".format(Locale.US, stats.rmsDb),
            "clipped_samples" to stats.clippedSamples.toString(),
        )
        return rows.joinToString("\n") { (key, value) -> "$key,$value" } + "\n"
    }

    /** Colour for one spectrogram cell: quiet is near black, loud runs blue to orange to white. */
    fun heat(value: Float): Int {
        val t = ((value + 80f) / 80f).coerceIn(0f, 1f)
        val r: Int
        val g: Int
        val b: Int
        when {
            t < 0.33f -> {
                val k = t / 0.33f
                r = (8 + 10 * k).toInt()
                g = (10 + 40 * k).toInt()
                b = (26 + 160 * k).toInt()
            }
            t < 0.66f -> {
                val k = (t - 0.33f) / 0.33f
                r = (18 + 220 * k).toInt()
                g = (50 + 70 * k).toInt()
                b = (186 - 120 * k).toInt()
            }
            else -> {
                val k = (t - 0.66f) / 0.34f
                r = (238 + 17 * k).toInt()
                g = (120 + 135 * k).toInt()
                b = (66 + 189 * k).toInt()
            }
        }
        return (0xFF shl 24) or (min(255, r) shl 16) or (min(255, g) shl 8) or min(255, b)
    }
}
