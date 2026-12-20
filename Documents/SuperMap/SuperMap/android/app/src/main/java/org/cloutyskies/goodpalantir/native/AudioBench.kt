package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Result of decoding an audio file for the native bench. */
data class AudioReport(
    val name: String,
    val file: File,
    val durationMs: Long,
    val sourceRate: Int,
    val channels: Int,
    val pcmRate: Int,
    val analyzedSeconds: Double,
    val stats: AudioDsp.Stats,
    val waveform: Bitmap,
    val spectrogram: Bitmap,
    val csv: String,
)

/** Native audio bench: decode, waveform, spectrogram and exports. */
object AudioBench {
    private const val MAX_ANALYZED_SECONDS = 120

    fun decode(context: Context, uri: Uri, name: String): AudioReport? {
        val directory = File(context.cacheDir, "forensics").apply { mkdirs() }
        val safeName = (name.ifBlank { "audio" }).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(directory, safeName)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
        } catch (_: Exception) {
            return null
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
        } catch (_: Exception) {
            return null
        }
        var track = -1
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                track = index
                break
            }
        }
        if (track < 0) {
            extractor.release()
            return null
        }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: run {
            extractor.release()
            return null
        }
        val sourceRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) else 1
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val pcmRate = if (sourceRate > 22050) 11025 else sourceRate
        val downStep = max(1, sourceRate / pcmRate)
        val capSamples = pcmRate * MAX_ANALYZED_SECONDS
        val samples = FloatArray(capSamples)
        var sampleCount = 0
        var clipped = 0
        var totalFrames = 0L

        val codec = try {
            MediaCodec.createDecoderByType(mime)
        } catch (_: Exception) {
            extractor.release()
            return null
        }
        codec.configure(format, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var capReached = false
        var bucketSum = 0f
        var bucketCount = 0
        var frameSum = 0f
        var frameCount = 0
        try {
            while (!outputDone && !capReached) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)
                        if (buffer != null) {
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    if (info.size > 0) {
                        val buffer = codec.getOutputBuffer(outIndex)
                        if (buffer != null) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            buffer.get(bytes)
                            val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer()
                            while (shorts.hasRemaining()) {
                                val value = shorts.get() / 32768f
                                if (abs(value) >= 0.999f) clipped += 1
                                frameSum += value
                                frameCount += 1
                                if (frameCount == channels) {
                                    totalFrames += 1
                                    val mono = frameSum / channels
                                    bucketSum += mono
                                    bucketCount += 1
                                    if (bucketCount == downStep) {
                                        if (sampleCount < capSamples) {
                                            samples[sampleCount++] = bucketSum / bucketCount
                                        } else {
                                            capReached = true
                                            break
                                        }
                                        bucketSum = 0f
                                        bucketCount = 0
                                    }
                                    frameSum = 0f
                                    frameCount = 0
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        } catch (_: Exception) {
            // Keep whatever was decoded before the error.
        }
        try {
            codec.stop()
        } catch (_: Exception) {
        }
        codec.release()
        extractor.release()
        if (sampleCount == 0) return null

        val mono = samples.copyOf(sampleCount)
        val stats = AudioDsp.stats(mono, clipped)
        val analyzedSeconds = mono.size.toDouble() / pcmRate
        val durationMs = if (durationUs > 0) durationUs / 1000 else (totalFrames * 1000) / sourceRate.coerceAtLeast(1)
        val displayName = name.ifBlank { file.name }
        return AudioReport(
            name = displayName,
            file = file,
            durationMs = durationMs,
            sourceRate = sourceRate,
            channels = channels,
            pcmRate = pcmRate,
            analyzedSeconds = analyzedSeconds,
            stats = stats,
            waveform = waveformBitmap(mono),
            spectrogram = spectrogramBitmap(mono),
            csv = AudioDsp.statsCsv(displayName, durationMs, sourceRate, channels, pcmRate, analyzedSeconds, stats),
        )
    }

    fun waveformBitmap(samples: FloatArray, width: Int = 900, height: Int = 200): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(12, 14, 18))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 190, 255)
            strokeWidth = 1.1f
        }
        val middle = height / 2f
        val amplitude = height / 2f - 6f
        AudioDsp.waveformColumns(samples, width).forEachIndexed { index, (low, high) ->
            val top = middle - high * amplitude
            val bottom = middle - low * amplitude
            canvas.drawLine(index.toFloat(), top, index.toFloat(), max(bottom, top + 1f), paint)
        }
        return bitmap
    }

    fun spectrogramBitmap(samples: FloatArray, width: Int = 900, height: Int = 300): Bitmap {
        val frames = AudioDsp.spectrogram(samples, width)
        if (frames.isEmpty()) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val bins = frames[0].size
        val pixels = IntArray(width * height)
        for (x in 0 until min(width, frames.size)) {
            val column = frames[x]
            for (y in 0 until height) {
                val bin = ((height - 1 - y) * bins) / height
                pixels[y * width + x] = AudioDsp.heat(column[min(bins - 1, bin)])
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    fun exportPng(context: Context, bitmap: Bitmap, label: String): File? {
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(exportsDir(context), "forensics-$label-$stamp.png")
            file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            file
        } catch (_: Exception) {
            null
        }
    }

    fun exportCsv(context: Context, csv: String, label: String): File? {
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(exportsDir(context), "forensics-$label-$stamp.csv")
            file.writeText(csv)
            file
        } catch (_: Exception) {
            null
        }
    }
}
