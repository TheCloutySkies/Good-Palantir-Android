package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ImageInput(
    val bitmap: Bitmap,
    val name: String,
    val bytes: Int,
    val mime: String,
    val raw: ByteArray,
)

/** Native image bench: metadata, clone map, error level analysis, noise and histogram. */
object ImageLab {

    fun load(context: Context, uri: Uri): ImageInput? {
        return try {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            val options = BitmapFactory.Options().apply {
                val longest = max(bounds.outWidth, bounds.outHeight)
                inSampleSize = if (longest > 2400) 2 else 1
            }
            val bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.size, options) ?: return null
            ImageInput(
                bitmap = bitmap,
                name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Image" } ?: "Image",
                bytes = raw.size,
                mime = context.contentResolver.getType(uri) ?: "image/*",
                raw = raw,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun resized(image: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(image.width, image.height)
        if (longest <= maxEdge) return image
        val scale = maxEdge.toFloat() / longest
        val width = max(1, (image.width * scale).roundToInt())
        val height = max(1, (image.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(image, width, height, true)
    }

    private fun pixels(image: Bitmap): IntArray {
        val width = image.width
        val height = image.height
        val pixels = IntArray(width * height)
        image.getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels
    }

    private fun luminance(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
    }

    fun histogram(image: Bitmap): Bitmap {
        val small = resized(image, 480)
        val data = pixels(small)
        val red = IntArray(256)
        val green = IntArray(256)
        val blue = IntArray(256)
        val luma = IntArray(256)
        for (color in data) {
            red[(color shr 16) and 0xFF] += 1
            green[(color shr 8) and 0xFF] += 1
            blue[color and 0xFF] += 1
            luma[luminance(color)] += 1
        }
        val width = 640
        val height = 300
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(12, 14, 18))
        val peak = max(1, max(luma.max(), max(red.max(), max(green.max(), blue.max()))))
        fun curve(values: IntArray, color: Int, fill: Boolean) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                strokeWidth = if (fill) 1f else 1.6f
                style = Paint.Style.STROKE
            }
            var lastX = 0f
            var lastY = height.toFloat()
            for (index in 0 until 256) {
                val x = index / 255f * width
                val y = height - (values[index].toFloat() / peak) * (height - 20f)
                if (fill) canvas.drawLine(lastX, lastY, x, y, paint) else canvas.drawLine(lastX, lastY, x, y, paint)
                lastX = x
                lastY = y
            }
        }
        curve(luma, Color.rgb(220, 220, 220), true)
        curve(red, Color.rgb(255, 90, 90), false)
        curve(green, Color.rgb(90, 230, 120), false)
        curve(blue, Color.rgb(110, 170, 255), false)
        return bitmap
    }

    fun ela(image: Bitmap): Bitmap? {
        return try {
            val small = resized(image, 700)
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 72, out)
            val recompressed = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size()) ?: return null
            val width = small.width
            val height = small.height
            val first = pixels(small)
            val second = pixels(recompressed)
            val result = IntArray(width * height)
            for (index in first.indices) {
                val a = first[index]
                val b = second[index]
                val dr = abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
                val dg = abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
                val db = abs((a and 0xFF) - (b and 0xFF))
                val boosted = { value: Int -> min(255, value * 14) }
                result[index] = (0xFF shl 24) or (boosted(dr) shl 16) or (boosted(dg) shl 8) or boosted(db)
            }
            Bitmap.createBitmap(result, width, height, Bitmap.Config.ARGB_8888)
        } catch (_: Exception) {
            null
        }
    }

    fun noise(image: Bitmap): Bitmap? {
        val small = resized(image, 420)
        val width = small.width
        val height = small.height
        if (width < 3 || height < 3) return null
        val source = pixels(small)
        val luma = IntArray(width * height) { luminance(source[it]) }
        val result = IntArray(width * height)
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                val average = (luma[index - width - 1] + luma[index - width] + luma[index - width + 1] +
                    luma[index - 1] + luma[index] + luma[index + 1] +
                    luma[index + width - 1] + luma[index + width] + luma[index + width + 1]) / 9
                val residual = (luma[index] - average) * 8 + 128
                val value = residual.coerceIn(0, 255)
                result[index] = (0xFF shl 24) or (value shl 16) or (value shl 8) or value
            }
        }
        // Copy the border through so the frame is not black.
        for (x in 0 until width) {
            result[x] = source[x]
            result[(height - 1) * width + x] = source[(height - 1) * width + x]
        }
        for (y in 0 until height) {
            result[y * width] = source[y * width]
            result[y * width + width - 1] = source[y * width + width - 1]
        }
        return Bitmap.createBitmap(result, width, height, Bitmap.Config.ARGB_8888)
    }

    fun cloneMap(image: Bitmap): Bitmap? {
        val small = resized(image, 260)
        val width = small.width
        val height = small.height
        val block = 12
        val columns = width / block
        val rows = height / block
        if (columns < 2 || rows < 2) return small.copy(Bitmap.Config.ARGB_8888, true)
        val source = pixels(small)
        val output = source.copyOf()
        // A four-by-four luminance thumbnail per block is the signature.
        val signatures = Array(rows * columns) { IntArray(16) }
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val signature = signatures[row * columns + column]
                var sample = 0
                for (sy in 0 until 4) {
                    for (sx in 0 until 4) {
                        val x = column * block + sx * block / 4 + block / 8
                        val y = row * block + sy * block / 4 + block / 8
                        signature[sample] = if (x < width && y < height) luminance(source[y * width + x]) else 0
                        sample += 1
                    }
                }
            }
        }
        fun differs(a: IntArray, b: IntArray): Boolean {
            var total = 0
            for (index in 0 until 16) total += abs(a[index] - b[index])
            return total / 16 < 3
        }
        val marked = BooleanArray(rows * columns)
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val index = row * columns + column
                var duplicate = false
                for (otherRow in 0 until rows) {
                    for (otherColumn in 0 until columns) {
                        val other = otherRow * columns + otherColumn
                        if (other == index) continue
                        if (abs(otherRow - row) <= 1 && abs(otherColumn - column) <= 1) continue
                        if (differs(signatures[index], signatures[other])) {
                            duplicate = true
                            break
                        }
                    }
                    if (duplicate) break
                }
                if (duplicate) marked[index] = true
            }
        }
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                if (!marked[row * columns + column]) continue
                for (y in row * block until min(height, (row + 1) * block)) {
                    for (x in column * block until min(width, (column + 1) * block)) {
                        val color = source[y * width + x]
                        val red = min(255, 90 + ((color shr 16) and 0xFF))
                        output[y * width + x] = (0xFF shl 24) or (red shl 16) or (((color shr 8) and 0xFF) / 2 shl 8) or ((color and 0xFF) / 2)
                    }
                }
            }
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    fun metadataRows(raw: ByteArray, image: Bitmap, bytes: Int, mime: String): List<Pair<String, String>> {
        val rows = ArrayList<Pair<String, String>>()
        rows.add("Dimensions" to "${image.width} × ${image.height}")
        rows.add("File size" to ByteCount.format(bytes.toLong()))
        rows.add("MIME type" to mime)
        val markers = jpegScan(raw)
        if (markers.isNotEmpty()) rows.add("JPEG scan" to markers.joinToString(" · "))
        try {
            val exif = ExifInterface(ByteArrayInputStream(raw))
            val tags = listOf(
                ExifInterface.TAG_MAKE to "Camera make",
                ExifInterface.TAG_MODEL to "Camera model",
                ExifInterface.TAG_LENS_MODEL to "Lens",
                ExifInterface.TAG_DATETIME to "Modified",
                ExifInterface.TAG_DATETIME_ORIGINAL to "Taken",
                ExifInterface.TAG_IMAGE_DESCRIPTION to "Description",
                ExifInterface.TAG_SOFTWARE to "Software",
                ExifInterface.TAG_ARTIST to "Artist",
                ExifInterface.TAG_COPYRIGHT to "Copyright",
                ExifInterface.TAG_ORIENTATION to "Orientation",
                ExifInterface.TAG_F_NUMBER to "Aperture",
                ExifInterface.TAG_EXPOSURE_TIME to "Shutter",
                ExifInterface.TAG_ISO_SPEED to "ISO",
                ExifInterface.TAG_FOCAL_LENGTH to "Focal length",
                ExifInterface.TAG_FLASH to "Flash",
                ExifInterface.TAG_WHITE_BALANCE to "White balance",
                ExifInterface.TAG_GPS_LATITUDE to "GPS latitude",
                ExifInterface.TAG_GPS_LONGITUDE to "GPS longitude",
                ExifInterface.TAG_GPS_ALTITUDE to "GPS altitude",
                ExifInterface.TAG_USER_COMMENT to "Comment",
            )
            var found = 0
            for ((tag, label) in tags) {
                val value = exif.getAttribute(tag)?.trim().orEmpty()
                if (value.isNotEmpty()) {
                    rows.add(label to value.take(200))
                    found += 1
                }
            }
            if (found == 0) rows.add("EXIF" to "No EXIF tags were found in this file.")
        } catch (_: Exception) {
            rows.add("EXIF" to "No EXIF tags were found in this file.")
        }
        return rows
    }

    /** Finds the JPEG start and end markers and the SOS offset, mirroring the iPhone JPEG tool. */
    private fun jpegScan(raw: ByteArray): List<String> {
        if (raw.size < 4 || (raw[0].toInt() and 0xFF) != 0xFF || (raw[1].toInt() and 0xFF) != 0xD8) return emptyList()
        val rows = ArrayList<String>()
        rows.add("SOI at 0")
        var index = 2
        while (index + 3 < raw.size) {
            if ((raw[index].toInt() and 0xFF) != 0xFF) {
                index += 1
                continue
            }
            val marker = raw[index + 1].toInt() and 0xFF
            if (marker == 0xDA) {
                rows.add("SOS at $index, image data follows")
                break
            }
            if (marker == 0xD9) {
                rows.add("EOI at $index")
                break
            }
            if (marker == 0xFF || marker in 0xD0..0xD7) {
                index += 2
                continue
            }
            val length = ((raw[index + 2].toInt() and 0xFF) shl 8) or (raw[index + 3].toInt() and 0xFF)
            if (length < 2) break
            index += 2 + length
        }
        return rows
    }

    /** A shareable PDF report with the file details, metadata rows and the current output image. */
    fun buildReport(
        context: Context,
        name: String,
        toolName: String,
        input: Bitmap,
        output: Bitmap?,
        rows: List<Pair<String, String>>,
    ): PdfDocument {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val header = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 17f
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10.5f
        }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 90, 90)
            textSize = 10f
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

        val first = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = first.canvas
        canvas.drawText("Good Palantir — Image Forensics Report", margin, margin + 18f, header)
        canvas.drawText("$name · $toolName · $stamp", margin, margin + 34f, label)
        var y = margin + 52f
        val previewHeight = 210f
        val previewWidth = pageWidth - margin * 2f
        val previewRect = RectF(margin, y, margin + previewWidth, y + previewHeight)
        canvas.drawRect(previewRect, Paint().apply { color = Color.rgb(18, 22, 28) })
        val shown = output ?: input
        val scale = min(previewRect.width() / shown.width, previewRect.height() / shown.height)
        val drawWidth = shown.width * scale
        val drawHeight = shown.height * scale
        val target = RectF(
            previewRect.left + (previewRect.width() - drawWidth) / 2f,
            previewRect.top + (previewRect.height() - drawHeight) / 2f,
            previewRect.left + (previewRect.width() + drawWidth) / 2f,
            previewRect.top + (previewRect.height() + drawHeight) / 2f,
        )
        canvas.drawBitmap(shown, android.graphics.Rect(0, 0, shown.width, shown.height), target, Paint(Paint.FILTER_BITMAP_FLAG))
        y = previewRect.bottom + 18f
        canvas.drawText("Findings and metadata", margin, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13f
        })
        y += 16f
        var pageNumber = 1
        var page = first
        for ((key, value) in rows) {
            if (y > pageHeight - margin - 14f) {
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                y = margin + 20f
            }
            page.canvas.drawText(key, margin, y, label)
            y += 12f
            val line = value.replace('\n', ' ')
            var offset = 0
            while (offset < line.length && y < pageHeight - margin) {
                val chunk = line.substring(offset, min(line.length, offset + 96))
                page.canvas.drawText(chunk, margin, y, body)
                y += 13f
                offset += 96
            }
            y += 6f
        }
        document.finishPage(page)
        return document
    }

    fun shareReport(
        context: Context,
        name: String,
        toolName: String,
        input: Bitmap,
        output: Bitmap?,
        rows: List<Pair<String, String>>,
    ): Boolean {
        return try {
            val document = buildReport(context, name, toolName, input, output, rows)
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(exportsDir(context), "forensics-image-report-$stamp.pdf")
            document.writeTo(file.outputStream())
            document.close()
            shareFile(context, file, "application/pdf", "Image forensics report")
            true
        } catch (_: Exception) {
            false
        }
    }
}

object ByteCount {
    fun format(bytes: Long): String = when {
        bytes >= 1_048_576L -> "%.1f MB".format(Locale.US, bytes / 1_048_576.0)
        bytes >= 1024L -> "${bytes / 1024} KB"
        else -> "$bytes B"
    }
}
