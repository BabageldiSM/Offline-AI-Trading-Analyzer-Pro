package com.offlinetrading.analyzer

import android.graphics.Bitmap
import android.graphics.Color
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

    private data class PixelInfo(
        val x: Int,
        val y: Int,
        val bullish: Boolean
    )

    private data class CandleColumn(
        val x: Int,
        val pixels: MutableList<PixelInfo> = mutableListOf()
    )

    /**
     * Suratdan ýaşyl we gyzyl şemleri tapýar.
     * Netijeler hakyky bazar bahasy däl, grafikdäki
     * dik koordinatalara görä normalizirlenen bahalardyr.
     */
    fun extract(bitmap: Bitmap): List<ExtractedCandle> {

        if (bitmap.width < 100 || bitmap.height < 100) {
            return emptyList()
        }

        val width = bitmap.width
        val height = bitmap.height

        val columns = mutableListOf<CandleColumn>()

        // Her dik sütündäki şem reňkli nokatlary tapmak.
        for (x in 0 until width) {

            val column = CandleColumn(x)

            for (y in 0 until height) {

                val pixel = bitmap.getPixel(x, y)

                if (isBullish(pixel)) {
                    column.pixels.add(
                        PixelInfo(x, y, true)
                    )
                } else if (isBearish(pixel)) {
                    column.pixels.add(
                        PixelInfo(x, y, false)
                    )
                }
            }

            // Ýeke-täk galp nokatlary aýyrmak.
            if (column.pixels.size >= 2) {
                columns.add(column)
            }
        }

        if (columns.isEmpty()) return emptyList()

        // Ýanaşyk sütunlary bir şem toparyna birleşdirmek.
        val groups = mutableListOf<MutableList<CandleColumn>>()
        var currentGroup = mutableListOf<CandleColumn>()

        for (column in columns) {

            if (currentGroup.isEmpty()) {
                currentGroup.add(column)
                continue
            }

            val previousX = currentGroup.last().x
            val distance = column.x - previousX

            if (distance <= 3) {
                currentGroup.add(column)
            } else {
                if (currentGroup.isNotEmpty()) {
                    groups.add(currentGroup)
                }

                currentGroup = mutableListOf(column)
            }
        }

        if (currentGroup.isNotEmpty()) {
            groups.add(currentGroup)
        }

        val result = mutableListOf<ExtractedCandle>()

        for (group in groups) {

            val allPixels = group.flatMap { it.pixels }

            if (allPixels.size < 4) continue

            val greenCount = allPixels.count { it.bullish }
            val redCount = allPixels.size - greenCount

            if (greenCount == redCount) continue

            val bullish = greenCount > redCount

            val topY = allPixels.minOf { it.y }
            val bottomY = allPixels.maxOf { it.y }

            // Şemiň esasy göwresini tapmak.
            val rowCounts = mutableMapOf<Int, Int>()

            allPixels.forEach { pixel ->
                rowCounts[pixel.y] =
                    (rowCounts[pixel.y] ?: 0) + 1
            }

            val maxRowCount = rowCounts.values.maxOrNull() ?: 1
            val bodyThreshold = max(2, maxRowCount / 3)

            val bodyRows = rowCounts
                .filter { it.value >= bodyThreshold }
                .keys

            if (bodyRows.isEmpty()) continue

            val bodyTop = bodyRows.minOrNull() ?: topY
            val bodyBottom = bodyRows.maxOrNull() ?: bottomY

            if (bodyBottom - bodyTop < 2) continue

            /*
             * Android koordinatasynda Y aşaklygyna ulalýar.
             * Şonuň üçin ýokary baha = kiçi Y.
             */
            val high = height - topY.toDouble()
            val low = height - bottomY.toDouble()

            val open: Double
            val close: Double

            if (bullish) {
                open = height - bodyBottom.toDouble()
                close = height - bodyTop.toDouble()
            } else {
                open = height - bodyTop.toDouble()
                close = height - bodyBottom.toDouble()
            }

            val confidence = min(
                0.95,
                0.50 + (allPixels.size / 100.0)
            )

            result.add(
                ExtractedCandle(
                    open = open,
                    high = max(high, max(open, close)),
                    low = min(low, min(open, close)),
                    close = close,
                    bullish = bullish,
                    confidence = confidence
                )
            )
        }

        return result
    }

    private fun isBullish(color: Int): Boolean {

        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)

        return green > red * 1.25 &&
                green > blue * 1.10 &&
                green > 70
    }

    private fun isBearish(color: Int): Boolean {

        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)

        return red > green * 1.25 &&
                red > blue * 1.15 &&
                red > 90
    }
}
