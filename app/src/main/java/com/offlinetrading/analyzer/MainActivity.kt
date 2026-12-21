
package com.offlinetrading.analyzer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private val BG = androidx.compose.ui.graphics.Color(0xFF090D18)
private val CARD = androidx.compose.ui.graphics.Color(0xFF151E30)
private val ACCENT = androidx.compose.ui.graphics.Color(0xFF7957F5)
private val GREEN = androidx.compose.ui.graphics.Color(0xFF20D69A)
private val RED = androidx.compose.ui.graphics.Color(0xFFFF526B)
private val WHITE = androidx.compose.ui.graphics.Color(0xFFF3F5FC)
private val MUTED = androidx.compose.ui.graphics.Color(0xFF929DB2)

data class Candle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val extractionConfidence: Double = 0.0
)

data class AnalysisResult(
    val signal: String,
    val confidence: Int,
    val trend: String,
    val rsi: Double,
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val macd: Double,
    val signalLine: Double,
    val upperBand: Double,
    val lowerBand: Double,
    val stochastic: Double,
    val atr: Double,
    val support: Double,
    val resistance: Double,
    val reasons: List<String>
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = ACCENT,
                    background = BG,
                    surface = CARD
                )
            ) {
                TradingAnalyzerScreen()
            }
        }
    }
}

@Composable
fun TradingAnalyzerScreen() {

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var market by remember { mutableStateOf("OTC") }
    var asset by remember { mutableStateOf("EUR/USD") }
    var timeframe by remember { mutableStateOf("1 MIN") }

    var balance by remember { mutableStateOf("100") }
    var riskPercent by remember { mutableStateOf("1") }
    var payout by remember { mutableStateOf("92") }

    var result by remember {
        mutableStateOf<AnalysisResult?>(null)
    }

    var screenshotInfo by remember {
        mutableStateOf("Grafik suraty saýlanmady")
    }

    var screenshotBitmap by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var screenshotCandles by remember {
        mutableStateOf<List<Candle>>(emptyList())
    }

    var screenshotRatio by remember {
        mutableStateOf("")
    }

    var history by remember {
        mutableStateOf(
            context.getSharedPreferences(
                "trading_history",
                android.content.Context.MODE_PRIVATE
            ).getString("history", "") ?: ""
        )
    }

    var page by remember { mutableStateOf("ANALYZER") }
    var error by remember { mutableStateOf("") }
    var analyzing by remember { mutableStateOf(false) }

    val assets = listOf(
        "EUR/USD",
        "GBP/USD",
        "USD/JPY",
        "AUD/USD",
        "USD/CHF",
        "USD/CAD",
        "EUR/JPY",
        "GBP/JPY",
        "EUR/GBP",
        "NZD/USD",
        "BTC/USD",
        "GOLD"
    )

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->

        if (uri != null) {

            scope.launch {

                analyzing = true
                error = ""
                result = null
                screenshotCandles = emptyList()
                screenshotRatio = ""
                screenshotInfo = "Surat analiz edilýär..."

                try {

                    val bitmap = withContext(Dispatchers.IO) {
                        context.contentResolver
                            .openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it)
                            }
                    }

                    if (bitmap == null) {
                        error = "Suraty açmak başartmady."
                        screenshotInfo = "Surat ýalňyşlygy"
                    } else {

                        screenshotBitmap = bitmap

                        val extracted = withContext(Dispatchers.Default) {
                            CandleExtractor.extract(bitmap)
                        }

                        screenshotCandles = extracted.map {
                            Candle(
                                open = it.open,
                                high = it.high,
                                low = it.low,
                                close = it.close,
                                extractionConfidence = it.confidence
                            )
                        }

                        screenshotInfo =
                            "Surat: ${bitmap.width} × ${bitmap.height}"

                        screenshotRatio =
                            "Tapylan şemleriň sany: ${screenshotCandles.size}"

                        if (screenshotCandles.size < 50) {
                            error =
                                "Azyndan 50 şem gerek. " +
                                "Grafik böleginiň has düşnükli suratyny saýlaň."
                        }
                    }

                } catch (e: Exception) {

                    screenshotInfo = "Suraty analiz etmek başartmady"
                    error = e.message ?: "Näbelli ýalňyşlyk"
                    screenshotCandles = emptyList()

                } finally {
                    analyzing = false
                }
            }
        }
    }

    val currentResult = result

    val riskAmount =
        (balance.toDoubleOrNull() ?: 0.0) *
        (riskPercent.toDoubleOrNull() ?: 0.0) / 100.0

    val potentialProfit =
        riskAmount * (payout.toDoubleOrNull() ?: 0.0) / 100.0

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BG
    ) {

        Column(modifier = Modifier.fillMaxSize()) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CARD)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                Column {
                    Text(
                        "TRADING ANALYZER",
                        color = WHITE,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "OFFLINE AI PRO",
                        color = ACCENT,
                        fontSize = 11.sp
                    )
                }

                Text(
                    "● OFFLINE",
                    color = GREEN,
                    fontSize = 12.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {

                listOf("ANALYZER", "RISK", "HISTORY").forEach { tab ->

                    Button(
                        onClick = { page = tab },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor =
                                if (page == tab) ACCENT else CARD
                        ),
                        contentPadding = PaddingValues(5.dp)
                    ) {
                        Text(tab, fontSize = 10.sp)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                if (page == "ANALYZER") {

                    item {
                        Header("MARKET SETTINGS")

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                            listOf("OTC", "REAL").forEach {
                                SelectButton(
                                    it,
                                    market == it,
                                    Modifier.weight(1f)
                                ) {
                                    market = it
                                    result = null
                                }
                            }
                        }
                    }

                    item {
                        Header("ASSET")

                        var expanded by remember {
                            mutableStateOf(false)
                        }

                        Box {
                            OutlinedButton(
                                onClick = { expanded = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(asset, color = WHITE)
                            }

                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = {
                                    expanded = false
                                }
                            ) {
                                assets.forEach {
                                    DropdownMenuItem(
                                        text = { Text(it) },
                                        onClick = {
                                            asset = it
                                            expanded = false
                                            result = null
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Header("TIMEFRAME")

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            listOf(
                                "1 MIN",
                                "5 MIN",
                                "15 MIN",
                                "30 MIN",
                                "1 HOUR"
                            ).forEach {

                                SelectButton(
                                    it,
                                    timeframe == it,
                                    Modifier.weight(1f)
                                ) {
                                    timeframe = it
                                    result = null
                                }
                            }
                        }
                    }

                    item {
                        Header("AUTOMATIC CHART ANALYZER")

                        Text(
                            "Pocket Option grafikiniň suratyny saýlaň. " +
                            "Programma şemleri awtomatik tanamaga synanyşar.",
                            color = MUTED,
                            fontSize = 12.sp
                        )

                        Button(
                            onClick = {
                                picker.launch("image/*")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !analyzing
                        ) {
                            Text("GRAFIK SURATYNY SAÝLA")
                        }

                        Text(
                            screenshotInfo,
                            color = WHITE,
                            fontSize = 12.sp
                        )

                        if (screenshotRatio.isNotEmpty()) {
                            Text(
                                screenshotRatio,
                                color = GREEN,
                                fontSize = 13.sp
                            )
                        }

                        screenshotBitmap?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Trading chart",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                            )
                        }

                        if (analyzing) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = ACCENT
                            )
                        }

                        Text(
                            "Diňe grafik bölegini saýlamak has gowy netije " +
                            "berip biler. Menýulary we beýleki elementleri " +
                            "surata goşmazlyga çalşyň.",
                            color = MUTED,
                            fontSize = 10.sp
                        )
                    }

                    item {
                        Button(
                            onClick = {

                                error = ""
                                result = null

                                val candles = screenshotCandles

                                val averageQuality =
                                    candles.map {
                                        it.extractionConfidence
                                    }.average()

                                if (candles.size < 50) {

                                    error =
                                        "Analiz üçin azyndan 50 şem gerek."

                                } else if (
                                    averageQuality.isNaN() ||
                                    averageQuality < 0.60
                                ) {

                                    error =
                                        "Suratyň hili pes. " +
                                        "Grafik bölegini täzeden saýlaň."

                                } else {

                                    analyzing = true

                                    try {

                                        val analysis =
                                            calculateAnalysis(candles)

                                        result = analysis

                                        val entry = buildString {
                                            append(asset)
                                            append(" | ")
                                            append(market)
                                            append(" | ")
                                            append(timeframe)
                                            append(" | ")
                                            append(analysis.signal)
                                            append(" | ")
                                            append(analysis.confidence)
                                            append("%")
                                        }

                                        history = entry + "\n" + history

                                        context.getSharedPreferences(
                                            "trading_history",
                                            android.content.Context.MODE_PRIVATE
                                        ).edit()
                                            .putString("history", history)
                                            .apply()

                                    } catch (e: Exception) {

                                        error =
                                            "Analiz ýalňyşlygy: ${e.message}"

                                        result = null

                                    } finally {
                                        analyzing = false
                                    }
                                }
                            },
                            enabled = !analyzing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(55.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ACCENT
                            )
                        ) {
                            Text(
                                if (analyzing) "ANALIZ..." else "GRAFIKDEN ANALIZ ET",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (error.isNotEmpty()) {
                            Text(
                                error,
                                color = RED,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (currentResult != null) {

                        item {
                            Header("TRADING SIGNAL")
                            SignalCard(currentResult)
                        }

                        item {
                            Header("TECHNICAL INDICATORS")

                            Info("RSI 14", "%.2f".format(currentResult.rsi))
                            Info("EMA 9", "%.5f".format(currentResult.ema9))
                            Info("EMA 21", "%.5f".format(currentResult.ema21))
                            Info("EMA 50", "%.5f".format(currentResult.ema50))
                            Info("MACD", "%.5f".format(currentResult.macd))
                            Info("MACD Signal", "%.5f".format(currentResult.signalLine))
                            Info("Bollinger Upper", "%.5f".format(currentResult.upperBand))
                            Info("Bollinger Lower", "%.5f".format(currentResult.lowerBand))
                            Info("Stochastic", "%.2f".format(currentResult.stochastic))
                            Info("ATR", "%.5f".format(currentResult.atr))
                        }

                        item {
                            Header("SUPPORT / RESISTANCE")
                            Info("Support", "%.5f".format(currentResult.support))
                            Info("Resistance", "%.5f".format(currentResult.resistance))
                        }

                        item {
                            Header("SIGNAL REASONS")

                            currentResult.reasons.forEach {
                                Text(
                                    "• $it",
                                    color = WHITE,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }

                        item {
                            Header("EXTRACTED CANDLE CHART")
                            CandleChart(screenshotCandles)
                        }

                        item {
                            Text(
                                "Üns beriň: Bu analiz suratdan çykarylan " +
                                "takmynan koordinatalara esaslanýar. " +
                                "Hakyky bazar bahasy ýa-da kepillendirilen " +
                                "söwda signaly däldir.",
                                color = MUTED,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (page == "RISK") {

                    item {
                        Header("RISK MANAGEMENT")

                        NumberField("BALANCE", balance) {
                            balance = it
                        }

                        NumberField("RISK %", riskPercent) {
                            riskPercent = it
                        }

                        NumberField("PAYOUT %", payout) {
                            payout = it
                        }

                        Spacer(Modifier.height(12.dp))

                        Info("Risk amount", "%.2f".format(riskAmount))
                        Info("Potential profit", "%.2f".format(potentialProfit))
                        Info("Potential loss", "%.2f".format(riskAmount))

                        Text(
                            "Bu hasaplama töwekgelçiligi görkezýär. " +
                            "Hakyky şertnamanyň tölegini özbaşdak barlaň.",
                            color = MUTED,
                            fontSize = 11.sp
                        )
                    }
                }

                if (page == "HISTORY") {

                    item {
                        Header("SIGNAL HISTORY")

                        Text(
                            "Öňki analizleriň sanawy",
                            color = MUTED
                        )
                    }

                    if (history.isBlank()) {

                        item {
                            Text("Taryh boş.", color = MUTED)
                        }

                    } else {

                        items(
                            history.lines().filter {
                                it.isNotBlank()
                            }
                        ) { entry ->

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = CARD
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    entry,
                                    color = WHITE,
                                    modifier = Modifier.padding(12.dp),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                history = ""

                                context.getSharedPreferences(
                                    "trading_history",
                                    android.content.Context.MODE_PRIVATE
                                ).edit()
                                    .remove("history")
                                    .apply()
                            }
                        ) {
                            Text("TARYHY ARASSALA")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Header(text: String) {
    Text(
        text,
        color = WHITE,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.padding(vertical = 7.dp)
    )
}

@Composable
fun Info(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MUTED, fontSize = 12.sp)
        Text(value, color = WHITE, fontSize = 12.sp)
    }
}

@Composable
fun SelectButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) ACCENT else CARD
        )
    ) {
        Text(text, fontSize = 10.sp)
    }
}

@Composable
fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal
        ),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}

@Composable
fun SignalCard(result: AnalysisResult) {

    val color = when (result.signal) {
        "CALL" -> GREEN
        "PUT" -> RED
        else -> MUTED
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = CARD
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                result.signal,
                color = color,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Text(
                "Signal strength: ${result.confidence}%",
                color = WHITE,
                fontSize = 17.sp
            )

            LinearProgressIndicator(
                progress = {
                    result.confidence / 100f
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 15.dp),
                color = color
            )

            Text(
                "Trend: ${result.trend}",
                color = WHITE
            )
        }
    }
}

fun ema(values: List<Double>, period: Int): Double {

    if (values.isEmpty()) return 0.0

    val multiplier = 2.0 / (period + 1)

    var result = values.take(period).average()

    values.drop(period).forEach {
        result = (it - result) * multiplier + result
    }

    return result
}

fun calculateRsi(values: List<Double>): Double {

    if (values.size < 15) return 50.0

    val changes = values.zipWithNext { a, b ->
        b - a
    }

    val gains = changes.takeLast(14).map {
        max(0.0, it)
    }

    val losses = changes.takeLast(14).map {
        max(0.0, -it)
    }

    val avgGain = gains.average()
    val avgLoss = losses.average()

    if (avgGain == 0.0 && avgLoss == 0.0) return 50.0
    if (avgLoss == 0.0) return 100.0

    val rs = avgGain / avgLoss

    return 100.0 - (100.0 / (1.0 + rs))
}

fun calculateAnalysis(candles: List<Candle>): AnalysisResult {

    require(candles.size >= 50) {
        "Azyndan 50 şem gerek."
    }

    require(
        candles.all {
            it.open.isFinite() &&
            it.high.isFinite() &&
            it.low.isFinite() &&
            it.close.isFinite() &&
            it.high >= max(it.open, it.close) &&
            it.low <= min(it.open, it.close) &&
            it.high >= it.low
        }
    ) {
        "Şem maglumatlarynda ýalňyşlyk bar."
    }

    require(
        candles.map { it.extractionConfidence }.average() >= 0.60
    ) {
        "Suratyň analiz hili pes."
    }

    val closes = candles.map { it.close }
    val price = closes.last()

    val ema9 = ema(closes, 9)
    val ema21 = ema(closes, 21)
    val ema50 = ema(closes, 50)

    val rsi = calculateRsi(closes)

    val macdValues = (26..closes.size).map { index ->
        val subset = closes.take(index)
        ema(subset, 12) - ema(subset, 26)
    }

    val macd = ema(closes, 12) - ema(closes, 26)
    val macdSignal = ema(macdValues, 9)

    val recent = closes.takeLast(20)
    val average = recent.average()

    val deviation = sqrt(
        recent.map {
            (it - average) * (it - average)
        }.average()
    )

    val upper = average + 2 * deviation
    val lower = average - 2 * deviation

    val lastCandles = candles.takeLast(14)

    val highest = lastCandles.maxOf { it.high }
    val lowest = lastCandles.minOf { it.low }

    val stochastic =
        if (highest == lowest) {
            50.0
        } else {
            ((price - lowest) / (highest - lowest)) * 100
        }

    val trueRanges = candles.zipWithNext { previous, current ->
        max(
            current.high - current.low,
            max(
                abs(current.high - previous.close),
                abs(current.low - previous.close)
            )
        )
    }

    val atr = trueRanges.takeLast(14).average()

    val support = candles.takeLast(20).minOf { it.low }
    val resistance = candles.takeLast(20).maxOf { it.high }

    var score = 0
    val reasons = mutableListOf<String>()

    if (ema9 > ema21) {
        score++
        reasons.add("EMA 9 EMA 21-den ýokary")
    } else {
        score--
        reasons.add("EMA 9 EMA 21-den pes")
    }

    if (ema21 > ema50) {
        score++
        reasons.add("Orta möhletli trend ýokary")
    } else {
        score--
        reasons.add("Orta möhletli trend aşak")
    }

    if (rsi > 55 && rsi < 70) {
        score++
        reasons.add("RSI bullish momentum görkezýär")
    } else if (rsi < 45 && rsi > 30) {
        score--
        reasons.add("RSI bearish momentum görkezýär")
    } else if (rsi >= 70 || rsi <= 30) {
        reasons.add("RSI aşa satyn alyş ýa-da satuş zolagynda")
    }

    if (macd > macdSignal) {
        score++
        reasons.add("MACD bullish")
    } else {
        score--
        reasons.add("MACD bearish")
    }

    if (price > average) {
        score++
        reasons.add("Bollinger orta çyzygynyň ýokarsynda")
    } else {
        score--
        reasons.add("Bollinger orta çyzygynyň aşagynda")
    }

    if (stochastic > 50) {
        score++
        reasons.add("Stochastic ýokary momentum görkezýär")
    } else {
        score--
        reasons.add("Stochastic aşak momentum görkezýär")
    }

    if (price > ema50) {
        score++
        reasons.add("Bahasy EMA 50-den ýokary")
    } else {
        score--
        reasons.add("Bahasy EMA 50-den pes")
    }

    val signal = when {
        score >= 5 -> "CALL"
        score <= -5 -> "PUT"
        else -> "WAIT"
    }

    val confidence = min(
        95,
        50 + abs(score) * 7
    )

    val trend = when {
        ema9 > ema21 && ema21 > ema50 -> "STRONG UPTREND"
        ema9 < ema21 && ema21 < ema50 -> "STRONG DOWNTREND"
        ema9 > ema21 -> "UPTREND"
        else -> "DOWNTREND"
    }

    return AnalysisResult(
        signal = signal,
        confidence = confidence,
        trend = trend,
        rsi = rsi,
        ema9 = ema9,
        ema21 = ema21,
        ema50 = ema50,
        macd = macd,
        signalLine = macdSignal,
        upperBand = upper,
        lowerBand = lower,
        stochastic = stochastic,
        atr = atr,
        support = support,
        resistance = resistance,
        reasons = reasons
    )
}

@Composable
fun CandleChart(candles: List<Candle>) {

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(CARD, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {

        if (candles.isEmpty()) return@Canvas

        val visible = candles.takeLast(40)

        val highest = visible.maxOf { it.high }
        val lowest = visible.minOf { it.low }

        val range = (highest - lowest)
            .takeIf { it > 0 } ?: 1.0

        val candleWidth = size.width / visible.size

        visible.forEachIndexed { index, candle ->

            val x = index * candleWidth + candleWidth / 2

            val highY = size.height *
                (1 - (candle.high - lowest) / range).toFloat()

            val lowY = size.height *
                (1 - (candle.low - lowest) / range).toFloat()

            val openY = size.height *
                (1 - (candle.open - lowest) / range).toFloat()

            val closeY = size.height *
                (1 - (candle.close - lowest) / range).toFloat()

            val candleColor =
                if (candle.close >= candle.open) {
                    android.graphics.Color.rgb(32, 214, 154)
                } else {
                    android.graphics.Color.rgb(255, 82, 107)
                }

            drawContext.canvas.nativeCanvas.drawLine(
                x,
                highY,
                x,
                lowY,
                android.graphics.Paint().apply {
                    color = candleColor
                    strokeWidth = 2f
                }
            )

            drawContext.canvas.nativeCanvas.drawRect(
                x - candleWidth * 0.3f,
                min(openY, closeY),
                x + candleWidth * 0.3f,
                max(openY, closeY).coerceAtLeast(
                    min(openY, closeY) + 2f
                ),
                android.graphics.Paint().apply {
                    color = candleColor
                }
            )
        }
    }
}
