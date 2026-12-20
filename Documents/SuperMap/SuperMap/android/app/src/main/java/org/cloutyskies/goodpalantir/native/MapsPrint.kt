package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lays the visible map and its records out as a PDF, like the iPhone Print
 * sheet. Page one carries the map snapshot, the area box and the attribution;
 * the pages after it list the records visible in the same view.
 */
object MapsPrint {

    data class PrintOptions(
        val title: String = "Map Print",
        val layout: Int = 0, // 0 = one page, 1 = map plus record pages
        val scaleLabel: String = "Auto fit",
        val basemap: String = "Dark Gray",
        val boxText: String = "",
        val attribution: String = "",
    )

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 28f

    fun visibleLines(data: MapsData): List<String> {
        val rows = mutableListOf<String>()
        for (pin in data.pins) rows.add("Pin · ${pin.title} · ${fmt(pin.lat)}, ${fmt(pin.lon)}")
        for (camera in data.cameras) rows.add("ALPR · ${camera.name} · ${fmt(camera.lat)}, ${fmt(camera.lon)}")
        for (cluster in data.clusters) rows.add("ALPR cluster · ${cluster.count} cameras · ${fmt(cluster.lat)}, ${fmt(cluster.lon)}")
        for (webcam in data.webcams) rows.add("Webcam · ${webcam.name} · ${fmt(webcam.lat)}, ${fmt(webcam.lon)}")
        for (hazard in data.hazards) rows.add("Earthquake M${"%.1f".format(Locale.US, hazard.magnitude)} · ${hazard.title} · ${fmt(hazard.lat)}, ${fmt(hazard.lon)}")
        for (feature in data.features) rows.add("${feature.layer.ifBlank { "Layer" }} · ${feature.title} · ${fmt(feature.lat)}, ${fmt(feature.lon)}")
        for (aircraft in data.aircraft) rows.add("Aircraft · ${aircraft.title} · ${fmt(aircraft.lat)}, ${fmt(aircraft.lon)}")
        return rows
    }

    fun build(context: Context, bitmap: Bitmap?, data: MapsData, options: PrintOptions): PdfDocument {
        val document = PdfDocument()
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(70, 70, 70)
            textSize = 10f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10.5f
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val attribution = options.attribution.ifBlank { data.attribution.ifBlank { options.basemap } }

        // Page one: the map snapshot with the area box and attribution.
        val mapPage = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        )
        val canvas = mapPage.canvas
        canvas.drawText("Good Palantir — ${options.title}", MARGIN, MARGIN + 18f, headerPaint)
        canvas.drawText("${options.basemap} · ${options.scaleLabel} · $stamp", MARGIN, MARGIN + 34f, subPaint)
        val mapRect = RectF(MARGIN, MARGIN + 46f, PAGE_WIDTH - MARGIN, MARGIN + 420f)
        canvas.drawRect(mapRect, Paint().apply {
            color = Color.rgb(18, 22, 28)
            style = Paint.Style.FILL
        })
        if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
            val scale = minOf(mapRect.width() / bitmap.width, mapRect.height() / bitmap.height)
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            val target = RectF(
                mapRect.left + (mapRect.width() - drawWidth) / 2f,
                mapRect.top + (mapRect.height() - drawHeight) / 2f,
                mapRect.left + (mapRect.width() + drawWidth) / 2f,
                mapRect.top + (mapRect.height() + drawHeight) / 2f,
            )
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), target, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawText("Map snapshot unavailable", mapRect.left + 14f, mapRect.top + 22f, Paint().apply {
                color = Color.WHITE
                textSize = 12f
            })
        }
        canvas.drawRect(mapRect, Paint().apply {
            color = Color.rgb(210, 210, 210)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        })
        var y = mapRect.bottom + 20f
        if (options.boxText.isNotBlank()) {
            canvas.drawText("Area: ${options.boxText}", MARGIN, y, subPaint)
            y += 16f
        }
        canvas.drawText("Attribution: $attribution", MARGIN, y, subPaint)
        y += 16f
        canvas.drawText("Visible records: ${visibleLines(data).size}", MARGIN, y, subPaint)
        if (options.layout == 0) {
            y += 22f
            val lines = visibleLines(data).take(26)
            for (line in lines) {
                if (y > PAGE_HEIGHT - MARGIN) break
                canvas.drawText(line.take(96), MARGIN, y, bodyPaint)
                y += 15f
            }
        }
        document.finishPage(mapPage)

        if (options.layout != 0) {
            val all = visibleLines(data)
            var pageNumber = 2
            var index = 0
            while (index < all.size) {
                val page = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                val c = page.canvas
                c.drawText("Visible records (${index + 1}–${minOf(all.size, index + 44)} of ${all.size})", MARGIN, MARGIN + 18f, headerPaint.apply { textSize = 14f })
                var lineY = MARGIN + 44f
                var count = 0
                while (index < all.size && count < 44) {
                    c.drawText("${index + 1}. ${all[index]}".take(104), MARGIN, lineY, bodyPaint)
                    lineY += 17f
                    index += 1
                    count += 1
                }
                c.drawText("Good Palantir · $stamp", MARGIN, PAGE_HEIGHT - MARGIN, subPaint)
                document.finishPage(page)
                pageNumber += 1
            }
        }
        return document
    }

    fun write(document: PdfDocument, file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { out -> document.writeTo(out) }
        document.close()
    }

    fun write(document: PdfDocument, out: OutputStream) {
        document.writeTo(out)
        out.flush()
        document.close()
    }

    fun exportFile(context: Context, document: PdfDocument): File {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(File(context.cacheDir, "exports"), "good-palantir-map-$stamp.pdf")
        write(document, file)
        return file
    }

    private fun fmt(value: Double): String = "%.4f".format(Locale.US, value)
}
