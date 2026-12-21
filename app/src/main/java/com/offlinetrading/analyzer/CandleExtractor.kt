
package com.offlinetrading.analyzer

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

data class ExtractedCandle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val bullish: Boolean,
    val confidence: Double
)

object CandleExtractor {

    private data class Component(
        val color: Int,
        val left: Int,
        val right: Int,
        val top: Int,
        val bottom: Int,
        val pixels: Int,
        val rows: IntArray
    )

    private const val MAX_IMAGE_SIZE = 1200
    private const val MAX_CANDLES = 300

    fun extract(bitmap: Bitmap): List<ExtractedCandle> {

        if (bitmap.width < 100 || bitmap.height < 100) {
            return emptyList()
        }

        // Uly suratlary kiçeldýäris.
        val scale = min(
            1.0,
            MAX_IMAGE_SIZE.toDouble() /
                max(bitmap.width, bitmap.height).toDouble()
        )

        val image = if (scale < 1.0) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        try {
            val width = image.width
            val height = image.height
            val total = width * height

            val pixels = IntArray(total)
            image.getPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )

            val visited = BooleanArray(total)
            val queue = IntArray(total)

            val components = mutableListOf<Component>()

            for (start in pixels.indices) {

                if (visited[start]) continue

                val color = candleColor(pixels[start])
                if (color == 0) continue

                var head = 0
                var tail = 0

                queue[tail++] = start
                visited[start] = true

                var left = width
                var right = 0
                var top = height
                var bottom = 0
                var pixelCount = 0

                val rowCounts = IntArray(height)

                while (head < tail) {

                    val index = queue[head++]

                    val x = index % width
                    val y = index / width

                    pixelCount++

                    left = min(left, x)
                    right = max(right, x)
                    top = min(top, y)
                    bottom = max(bottom, y)

                    rowCounts[y]++

                    // 8 ugur boýunça goňşy pikselleri barlaýarys.
                    for (dy in -1..1) {
                        for (dx in -1..1) {

                            if (dx == 0 && dy == 0) continue

                            val nx = x + dx
                            val ny = y + dy

                            if (
                                nx !in 0 until width ||
                                ny !in 0 until height
                            ) continue

                            val next = ny * width + nx

                            if (visited[next]) continue

                            if (candleColor(pixels[next]) == color) {
                                visited[next] = true
                                queue[tail++] = next
                            }
                        }
                    }
                }

                val componentWidth = right - left + 1
                val componentHeight = bottom - top + 1

                // Örän kiçi we örän uly şekilleri taşlaýarys.
                val minHeight = max(8, (height * 0.008).toInt())
                val maxWidth = max(24, (width * 0.035).toInt())
                val minPixels = max(8, (height * 0.004).toInt())

                if (componentHeight < minHeight) continue
                if (componentWidth > maxWidth) continue
                if (pixelCount < minPixels) continue

                // Suratdaky ähli paneli ýa-da çyzygy şem hasaplamaýarys.
                if (componentHeight > height * 0.65) continue

                components.add(
                    Component(
                        color = color,
                        left = left,
                        right = right,
                        top = top,
                        bottom = bottom,
                        pixels = pixelCount,
                        rows = rowCounts
                    )
                )
            }

            return components
                .sortedBy { (it.left + it.right) / 2 }
                .take(MAX_CANDLES)
                .mapNotNull { component ->
                    buildCandle(component, height)
                }

        } finally {
            if (image !== bitmap) {
                image.recycle()
            }
        }
    }

    /**
     * 1 = ýaşyl şem
     * 2 = gyzyl şem
     * 0 = beýleki reňkler
     */
    private fun candleColor(pixel: Int): Int {

        val alpha = (pixel ushr 24) and 0xFF
        if (alpha < 180) return 0

        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF

        val isGreen =
            green > 80 &&
            green > red * 1.25 &&
            green > blue * 1.10

        if (isGreen) return 1

        val isRed =
            red > 100 &&
            red > green * 1.25 &&
            red > blue * 1.15

        if (isRed) return 2

        return 0
    }

    private fun buildCandle(
        component: Component,
        imageHeight: Int
    ): ExtractedCandle? {

        val width = component.right - component.left + 1
        val height = component.bottom - component.top + 1

        if (height <= 0 || width <= 0) return null

        val maxRowCount = (component.top..component.bottom)
            .maxOfOrNull { component.rows[it] } ?: 0

        if (maxRowCount <= 0) return null

        // Şemiň esasy göwresini tapmaga synanyşýarys.
        val bodyThreshold = max(
            2,
            (maxRowCount * 0.45).toInt()
        )

        val bodyRows = (component.top..component.bottom)
            .filter { component.rows[it] >= bodyThreshold }

        val bodyTop: Int
        val bodyBottom: Int

        if (bodyRows.isNotEmpty()) {
            bodyTop = bodyRows.first()
            bodyBottom = bodyRows.last()
        } else {
            // Göwre anyk görünmese, takmynan baha berýäris.
            bodyTop = component.top + (height * 0.2).toInt()
            bodyBottom = component.bottom - (height * 0.2).toInt()
        }

        val bullish = component.color == 1

        // Bular hakyky bazar bahasy däl,
        // suratdaky dik koordinatalardyr.
        val high = (imageHeight - component.top).toDouble()
        val low = (imageHeight - component.bottom).toDouble()

        val topValue = (imageHeight - bodyTop).toDouble()
        val bottomValue = (imageHeight - bodyBottom).toDouble()

        val open: Double
        val close: Double

        if (bullish) {
            open = bottomValue
            close = topValue
        } else {
            open = topValue
            close = bottomValue
        }

        if (high <= low) return null

        // Bu diňe şekiliň tapylyş hiliniň çaklamasy.
        // Signal üstünlik ähtimallygy däldir.
        val density = component.pixels.toDouble() /
            (width * height).coerceAtLeast(1)

        val widthQuality = min(1.0, width / 8.0)
        val heightQuality = min(1.0, height / 30.0)
        val densityQuality = min(1.0, density * 3.0)

        val confidence = (
            0.40 +
            widthQuality * 0.15 +
            heightQuality * 0.20 +
            densityQuality * 0.20
        ).coerceIn(0.0, 0.95)

        return ExtractedCandle(
            open = open,
            high = high,
            low = low,
            close = close,
            bullish = bullish,
            confidence = confidence
        )
    }
}
