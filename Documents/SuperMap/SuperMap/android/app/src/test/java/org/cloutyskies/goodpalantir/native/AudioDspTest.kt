package org.cloutyskies.goodpalantir.native

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDspTest {

    @Test
    fun statsMeasurePeakRmsAndClipping() {
        val samples = floatArrayOf(0.5f, -0.5f, 1.0f, -1.0f)
        val stats = AudioDsp.stats(samples)
        assertEquals(1.0f, stats.peak, 0.0001f)
        assertEquals(0.7905f, stats.rms, 0.001f)
        assertEquals(2, stats.clippedSamples)
        assertEquals(0f, stats.peakDb, 0.01f)
    }

    @Test
    fun statsOfSilenceIsQuiet() {
        val stats = AudioDsp.stats(FloatArray(64))
        assertEquals(0f, stats.peak, 0f)
        assertEquals(-120f, stats.peakDb, 0f)
        assertEquals(-120f, stats.rmsDb, 0f)
    }

    @Test
    fun fftFindsTheToneFrequency() {
        val size = 256
        val re = FloatArray(size) { index -> kotlin.math.sin(2.0 * Math.PI * 16 * index / size).toFloat() }
        val im = FloatArray(size)
        AudioDsp.fft(re, im)
        var bestBin = 0
        var best = 0f
        for (bin in 1 until size / 2) {
            val mag = kotlin.math.sqrt(re[bin] * re[bin] + im[bin] * im[bin])
            if (mag > best) {
                best = mag
                bestBin = bin
            }
        }
        assertEquals(16, bestBin)
    }

    @Test
    fun waveformColumnsKeepBothExtremes() {
        val samples = floatArrayOf(-1f, 1f, -0.25f, 0.25f)
        val columns = AudioDsp.waveformColumns(samples, 2)
        assertEquals(2, columns.size)
        assertEquals(-1f, columns[0].first, 0.0001f)
        assertEquals(1f, columns[0].second, 0.0001f)
        assertEquals(-0.25f, columns[1].first, 0.0001f)
        assertEquals(0.25f, columns[1].second, 0.0001f)
    }

    @Test
    fun spectrogramStaysInTheDecibelRange() {
        val samples = FloatArray(4096) { index -> kotlin.math.sin(index * 0.05).toFloat() }
        val frames = AudioDsp.spectrogram(samples, 12)
        assertEquals(12, frames.size)
        assertEquals(257, frames[0].size)
        for (frame in frames) {
            for (value in frame) {
                assertTrue("bin $value out of range", value in -80f..0f)
            }
        }
    }

    @Test
    fun statsCsvCarriesTheHeadlineFigures() {
        val stats = AudioDsp.Stats(peak = 0.5f, rms = 0.25f, clippedSamples = 3, peakDb = -6.02f, rmsDb = -12.04f)
        val csv = AudioDsp.statsCsv("voice note.m4a", 90_000, 48_000, 2, 11_025, 90.0, stats)
        assertTrue(csv.contains("duration_seconds,90.00"))
        assertTrue(csv.contains("source_sample_rate_hz,48000"))
        assertTrue(csv.contains("channels,2"))
        assertTrue(csv.contains("peak_dbfs,-6.02"))
        assertTrue(csv.contains("rms_dbfs,-12.04"))
        assertTrue(csv.contains("clipped_samples,3"))
        assertTrue(csv.startsWith("metric,value"))
    }

    @Test
    fun heatColoursRunFromDarkToBright() {
        val quiet = AudioDsp.heat(-80f)
        val loud = AudioDsp.heat(0f)
        assertTrue((quiet and 0xFFFFFF) != (loud and 0xFFFFFF))
        assertEquals(0xFF, (quiet shr 24) and 0xFF)
        assertEquals(0xFF, (loud shr 24) and 0xFF)
    }
}
