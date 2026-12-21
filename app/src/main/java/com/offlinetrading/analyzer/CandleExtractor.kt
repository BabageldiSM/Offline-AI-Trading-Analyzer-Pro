
package com.offlinetrading.analyzer

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.ceil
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

    private data class Column(
        val x: Int,
        val bullishRows: MutableList<Int> = mutableListOf(),
        val bearishRows: MutableList<Int> = mutableListOf()
    )

    private data class CandleGroup(
        val startX: Int,
        val endX: Int,
        val rows: List<Int>,
        val bullish: Boolean
    )

    fun extract(bitmap: Bitmap): List<ExtractedCandle> {

        if (bitmap.width < 100 || bitmap.height < 100) {
            return emptyList()
        }

        val width = bitmap.width
        val height = bitmap.height

        val pixels = IntArray(width * height)

        bitmap.getPixels(
            pixels,
            0,
            width,
            0,
            0,
            width,
            height
        )

        val columns = Array(width) { Column(it) }

        // 1. Ýaşyl we gyzyl şem reňklerini tapmak.
        for (y in 0 until height) {
            for (x in 0 until width) {

                val color = pixels[y * width + x]

                when {
                    isBullish(color) ->
                        columns[x].bullishRows.add(y)

                    isBearish(color) ->
                        columns[x].bearishRows.add(y)
                }
            }
        }

        // 2. Her reňkdäki aýratyn şem toparlaryny döretmek.
        val groups = mutableListOf<CandleGroup>()

        groups.addAll(
            createGroups(
                columns,
                bullish = true,
                width = width
            )
        )

        groups.addAll(
            createGroups(
                columns,
                bullish = false,
                width = width
            )
        )

        // Grafikdäki çepden saga tertip.
        val sortedGroups = groups.sortedBy { it.startX }

        val result = mutableListOf<ExtractedCandle>()

        for (group in sortedGroups) {

            val candle = buildCandle(group, height)
                ?: continue

            result.add(candle)
        }

        return result
    }

    private fun createGroups(
        columns: Array<Column>,
        bullish: Boolean,
        width: Int
    ): List<CandleGroup> {

        val groups = mutableListOf<CandleGroup>()

        val maxGap = max(2, width / 400)

        var startX = -1
        var lastX = -1

        val currentRows = mutableListOf<Int>()

        fun finishGroup() {

            if (startX >= 0 && currentRows.isNotEmpty()) {

                groups.add(
                    CandleGroup(
                        startX = startX,
                        endX = lastX,
                        rows = currentRows.toList(),
                        bullish = bullish
                    )
                )
            }

            startX = -1
            lastX = -1
            currentRows.clear()
        }

        for (column in columns) {

            val rows = if (bullish) {
                column.bullishRows
            } else {
                column.bearishRows
            }

            if (rows.isEmpty()) continue

            if (startX < 0) {

                startX = column.x
                lastX = column.x
                currentRows.addAll(rows)

            } else if (column.x - lastX <= maxGap) {

                lastX = column.x
                currentRows.addAll(rows)

            } else {

                finishGroup()

                startX = column.x
                lastX = column.x
                currentRows.addAll(rows)
            }
        }

        finishGroup()

        return groups
    }

    private fun buildCandle(
        group: CandleGroup,
        imageHeight: Int
    ): ExtractedCandle? {

        val rows = group.rows

        if (rows.size < 5) return null

        val topY = rows.minOrNull() ?: return null
        val bottomY = rows.maxOrNull() ?: return null

        val totalHeight = bottomY - topY

        // Gaty kiçi reňkli bölekleri şem hasaplama.
        if (totalHeight < 5) return null

        val groupWidth = group.endX - group.startX + 1

        if (groupWidth > imageHeight / 3) return null

        // Her setirdäki reňkli piksel sany.
        val rowCounts = rows.groupingBy { it }
            .eachCount()

        val bodyThreshold = max(
            2,
            ceil(groupWidth * 0.40).toInt()
        )

        val bodyRows = rowCounts
            .filter { it.value >= bodyThreshold }
            .keys

        val bodyTop: Int
        val bodyBottom: Int

        if (bodyRows.isNotEmpty()) {

            bodyTop = bodyRows.minOrNull() ?: topY
            bodyBottom = bodyRows.maxOrNull() ?: bottomY

        } else {

            // Inçe şemler üçin ätiýaçlyk çaklama.
            val span = bottomY - topY

            bodyTop = topY + (span * 0.20).toInt()
            bodyBottom = bottomY - (span * 0.20).toInt()
        }

        if (bodyBottom - bodyTop < 2) return null

        val high = imageHeight - topY.toDouble()
        val low = imageHeight - bottomY.toDouble()

        val open: Double
        val close: Double

        if (group.bullish) {

            open = imageHeight - bodyBottom.toDouble()
            close = imageHeight - bodyTop.toDouble()

        } else {

            open = imageHeight - bodyTop.toDouble()
            close = imageHeight - bodyBottom.toDouble()
        }

        val normalizedHigh = max(
            high,
            max(open, close)
        )

        val normalizedLow = min(
            low,
            min(open, close)
        )

        val bodyHeight = bodyBottom - bodyTop

        // Bu diňe şekiliň hiline baha bermek üçin.
        // Statistik signal takyklygy däldir.
        val quality = (
            0.45 +
            min(0.25, groupWidth / 30.0) +
            min(0.25, bodyHeight / 100.0)
        ).coerceIn(0.0, 0.95)

        return ExtractedCandle(
            open = open,
            high = normalizedHigh,
            low = normalizedLow,
            close = close,
            bullish = group.bullish,
            confidence = quality
        )
    }

    private fun isBullish(color: Int): Boolean {

        val alpha = Color.alpha(color)
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)

        if (alpha < 180) return false

        return green > 80 &&
                green > red * 1.25 &&
                green > blue * 1.10
    }

    private fun isBearish(color: Int): Boolean {

        val alpha = Color.alpha(color)
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)

        if (alpha < 180) return false

        return red > 100 &&
                red > green * 1.25 &&
                red > blue * 1.15
    }
}
