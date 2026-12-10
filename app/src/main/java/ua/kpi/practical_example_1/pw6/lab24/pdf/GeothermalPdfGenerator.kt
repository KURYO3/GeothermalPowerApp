package ua.kpi.practical_example_1.pw6.lab24.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import ua.kpi.practical_example_1.pw6.lab24.model.ReportMeasurementPoint
import ua.kpi.practical_example_1.pw6.lab24.model.ReportRequestConfig
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

// PdfDocument і Canvas формують звіт формату A4.
// Висота рядків таблиці залежить від кількості точок, довгі назви переносяться.
class GeothermalPdfGenerator {

    companion object {
        private const val PAGE_WIDTH = 595
        private const val PAGE_HEIGHT = 842
        private const val MARGIN = 40f
        private const val TOTAL_PAGES = 3
        private const val FOOTER_LINE_Y = PAGE_HEIGHT - 46f
    }

    fun generateReport(config: ReportRequestConfig, outputFile: File) {
        val points = buildMeasurements(config)
        val generatedAt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())

        val pdf = PdfDocument()
        try {
            val page1 = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
            drawPageOneTable(page1.canvas, config, points, generatedAt)
            drawFooter(page1.canvas, 1, generatedAt)
            pdf.finishPage(page1)

            val page2 = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 2).create())
            drawPageTwoCharts(page2.canvas, config, points)
            drawFooter(page2.canvas, 2, generatedAt)
            pdf.finishPage(page2)

            val page3 = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 3).create())
            drawPageThreeAnalytics(page3.canvas, config, points, generatedAt)
            drawFooter(page3.canvas, 3, generatedAt)
            pdf.finishPage(page3)

            FileOutputStream(outputFile).use { stream ->
                pdf.writeTo(stream)
            }
        } finally {
            pdf.close()
        }
    }

    // Переносить текст по словах, а довгі слова ділить посимвольно.
    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int = 3): List<String> {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return listOf("")

        val result = mutableListOf<String>()
        val words = normalized.split(" ")
        var currentLine = ""

        for (word in words) {
            val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(candidate) <= maxWidth) {
                currentLine = candidate
            } else {
                if (currentLine.isNotEmpty()) {
                    result.add(currentLine)
                    currentLine = ""
                    if (result.size >= maxLines) break
                }
                if (paint.measureText(word) <= maxWidth) {
                    currentLine = word
                } else {
                    var remaining = word
                    while (remaining.isNotEmpty() && result.size < maxLines) {
                        val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                        val chunk = remaining.substring(0, count)
                        remaining = remaining.substring(count)
                        if (remaining.isEmpty()) {
                            currentLine = chunk
                        } else {
                            result.add(chunk)
                        }
                    }
                }
            }
        }
        if (currentLine.isNotEmpty() && result.size < maxLines) {
            result.add(currentLine)
        }

        // Якщо текст обрізаний по maxLines — додаємо три крапки на останньому рядку
        val joined = result.joinToString(" ")
        if (joined.length < normalized.length && result.isNotEmpty()) {
            var last = result.last()
            while (last.length > 1 && paint.measureText("$last…") > maxWidth) {
                last = last.dropLast(1)
            }
            result[result.lastIndex] = "$last…"
        }
        return result
    }

    private fun buildMeasurements(config: ReportRequestConfig): List<ReportMeasurementPoint> {
        val count = config.pointsCount.coerceIn(4, 18)
        val minPower = (config.maxPowerKw * 0.42).toInt().coerceAtLeast(50)
        val maxPower = config.maxPowerKw.coerceAtLeast(minPower + 20)
        val minTemp = config.minTempC.coerceIn(80, 220)
        val maxTemp = (minTemp + 45).coerceAtMost(265)

        return (0 until count).map { idx ->
            val hour = (8 + idx) % 24
            val power = Random.nextInt(minPower, maxPower + 1).toDouble()
            val temp = Random.nextInt(minTemp, maxTemp + 1) + Random.nextInt(0, 10) / 10.0
            val pressure = ((12.0 + (temp - 100.0) * 0.11) + Random.nextDouble(-1.2, 1.2))
                .coerceIn(7.0, 34.0)
            val roundedPressure = (pressure * 10.0).roundToInt() / 10.0
            val status = when {
                temp >= 230.0 || roundedPressure >= 29.0 -> "Критично"
                temp >= 210.0 || power < minPower * 1.15 -> "Увага"
                else -> "Норма"
            }
            ReportMeasurementPoint(
                timeLabel = String.format(Locale.US, "%02d:00", hour),
                powerKw = power,
                temperatureC = temp,
                pressureBar = roundedPressure,
                status = status
            )
        }
    }

    private fun drawPageOneTable(
        canvas: Canvas,
        config: ReportRequestConfig,
        points: List<ReportMeasurementPoint>,
        generatedAt: String
    ) {
        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        val bannerTextWidth = contentWidth - 32f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Попередньо розбиваємо довгі назви для точного розрахунку висоти банера
        paint.textSize = 11f
        paint.isFakeBoldText = false
        val stationLines = wrapText("Об'єкт: ${config.stationName}", paint, bannerTextWidth, maxLines = 2)
        val operatorLines = wrapText("Оператор: ${config.operatorName}", paint, bannerTextWidth, maxLines = 2)

        val bannerTop = 34f
        val bannerHeight = 56f + (stationLines.size + operatorLines.size) * 15f + 22f
        val bannerBottom = bannerTop + bannerHeight

        paint.color = Color.rgb(31, 42, 48)
        canvas.drawRoundRect(MARGIN, bannerTop, PAGE_WIDTH - MARGIN, bannerBottom, 10f, 10f, paint)

        paint.color = Color.WHITE
        paint.textSize = 16.5f
        paint.isFakeBoldText = true
        canvas.drawText("АНАЛІТИЧНИЙ ЗВІТ ГЕОТЕРМАЛЬНОЇ ЕЛЕКТРОСТАНЦІЇ", MARGIN + 16f, bannerTop + 28f, paint)

        paint.isFakeBoldText = false
        paint.textSize = 11f
        paint.color = Color.rgb(215, 230, 230)
        var cursorY = bannerTop + 48f
        stationLines.forEach { line ->
            canvas.drawText(line, MARGIN + 16f, cursorY, paint)
            cursorY += 15f
        }
        operatorLines.forEach { line ->
            canvas.drawText(line, MARGIN + 16f, cursorY, paint)
            cursorY += 15f
        }
        canvas.drawText(
            "Сформовано: $generatedAt  |  Контрольних точок: ${points.size}",
            MARGIN + 16f,
            cursorY + 3f,
            paint
        )

        // Секція пояснення
        var y = bannerBottom + 24f
        paint.color = Color.rgb(33, 33, 33)
        paint.textSize = 12.5f
        paint.isFakeBoldText = true
        canvas.drawText("1. Стан геотермального контуру та основні показники", MARGIN, y, paint)

        paint.isFakeBoldText = false
        paint.textSize = 10.2f
        paint.color = Color.rgb(70, 70, 70)
        y += 16f
        val introText = "Звіт містить модельовані показники свердловини й турбогенератора. Максимальна потужність — ${config.maxPowerKw} кВт, базова температура — від ${config.minTempC} °C."
        wrapText(introText, paint, contentWidth, maxLines = 3).forEach { line ->
            canvas.drawText(line, MARGIN, y, paint)
            y += 14f
        }

        // Динамічна висота рядків, щоб таблиця на 18 точок гарантовано поміщалась над колонтитулом
        val tableTop = y + 8f
        val availableForTable = (FOOTER_LINE_Y - 14f) - tableTop
        val totalRows = points.size + 1
        val rowHeight = (availableForTable / totalRows).coerceIn(20f, 27f)
        val textBaselineOffset = rowHeight * 0.66f

        val colX = floatArrayOf(MARGIN, 115f, 235f, 355f, 455f, PAGE_WIDTH - MARGIN)
        val headers = listOf("Час", "Потужність (кВт)", "Темп. (°C)", "Тиск (бар)", "Стан")

        paint.color = Color.rgb(15, 118, 110)
        canvas.drawRect(colX.first(), tableTop, colX.last(), tableTop + rowHeight, paint)
        paint.color = Color.WHITE
        paint.textSize = 10f
        paint.isFakeBoldText = true
        headers.forEachIndexed { idx, title ->
            canvas.drawText(title, colX[idx] + 8f, tableTop + textBaselineOffset, paint)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(205, 212, 216)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        paint.isFakeBoldText = false

        points.forEachIndexed { rowIdx, point ->
            val yTop = tableTop + rowHeight * (rowIdx + 1)
            val yBottom = yTop + rowHeight

            paint.style = Paint.Style.FILL
            paint.color = if (rowIdx % 2 == 0) Color.WHITE else Color.rgb(245, 248, 248)
            canvas.drawRect(colX.first(), yTop, colX.last(), yBottom, paint)
            canvas.drawRect(colX.first(), yTop, colX.last(), yBottom, borderPaint)

            val cells = listOf(
                point.timeLabel,
                String.format(Locale.US, "%.0f", point.powerKw),
                String.format(Locale.US, "%.1f", point.temperatureC),
                String.format(Locale.US, "%.1f", point.pressureBar),
                point.status
            )

            cells.forEachIndexed { cIdx, text ->
                paint.color = if (cIdx == 4) {
                    when (point.status) {
                        "Критично" -> Color.rgb(198, 40, 40)
                        "Увага" -> Color.rgb(230, 126, 34)
                        else -> Color.rgb(46, 125, 50)
                    }
                } else Color.rgb(33, 33, 33)
                paint.isFakeBoldText = (cIdx == 4)
                canvas.drawText(text, colX[cIdx] + 8f, yTop + textBaselineOffset, paint)
            }
        }

        val tableBottom = tableTop + rowHeight * totalRows
        colX.forEach { x ->
            canvas.drawLine(x, tableTop, x, tableBottom, borderPaint)
        }
    }

    private fun drawPageTwoCharts(
        canvas: Canvas,
        config: ReportRequestConfig,
        points: List<ReportMeasurementPoint>
    ) {
        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(31, 42, 48)
        paint.textSize = 14f
        paint.isFakeBoldText = true

        val titleLines = wrapText(
            "2. Графічна візуалізація параметрів (${config.stationName})",
            paint,
            contentWidth,
            maxLines = 2
        )
        var titleY = 56f
        titleLines.forEach { line ->
            canvas.drawText(line, MARGIN, titleY, paint)
            titleY += 18f
        }

        val chart1Top = (titleY + 26f).coerceAtLeast(100f)
        drawLinePowerChart(canvas, points, top = chart1Top, height = 270f)
        drawBarTempChart(canvas, points, top = chart1Top + 345f, height = 265f)
    }

    private fun drawLinePowerChart(
        canvas: Canvas,
        points: List<ReportMeasurementPoint>,
        top: Float,
        height: Float
    ) {
        val left = MARGIN + 46f
        val right = PAGE_WIDTH - MARGIN - 12f
        val bottom = top + height
        val chartW = right - left

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(15, 118, 110)
        paint.textSize = 12f
        paint.isFakeBoldText = true
        canvas.drawText("2.1. Динаміка електричної потужності (кВт)", MARGIN, top - 12f, paint)

        val maxVal = (points.maxOfOrNull { it.powerKw } ?: 1000.0) * 1.15
        val avgVal = points.map { it.powerKw }.average()

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 226, 230)
            strokeWidth = 1f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 95, 100)
            textSize = 9.2f
        }

        for (i in 0..4) {
            val y = bottom - (height * i / 4f)
            canvas.drawLine(left, y, right, y, gridPaint)
            val axisVal = (maxVal * i / 4.0).roundToInt()
            canvas.drawText("$axisVal", MARGIN, y + 3f, labelPaint)
        }

        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(60, 70, 75)
            strokeWidth = 1.6f
        }
        canvas.drawLine(left, top, left, bottom, axisPaint)
        canvas.drawLine(left, bottom, right, bottom, axisPaint)

        val avgY = bottom - ((avgVal / maxVal) * height).toFloat()
        val avgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(200, 75, 36)
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        canvas.drawLine(left, avgY, right, avgY, avgPaint)
        labelPaint.color = Color.rgb(200, 75, 36)
        canvas.drawText("Середнє: ${avgVal.roundToInt()} кВт", right - 115f, avgY - 6f, labelPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 118, 110)
            strokeWidth = 2.6f
            style = Paint.Style.STROKE
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(200, 75, 36)
            style = Paint.Style.FILL
        }

        val path = Path()
        val stepX = if (points.size > 1) chartW / (points.size - 1) else chartW
        labelPaint.color = Color.rgb(60, 65, 70)

        points.forEachIndexed { idx, p ->
            val x = left + idx * stepX
            val y = bottom - ((p.powerKw / maxVal) * height).toFloat()
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, linePaint)

        val labelStride = when {
            points.size > 14 -> 3
            points.size > 10 -> 2
            else -> 1
        }
        points.forEachIndexed { idx, p ->
            val x = left + idx * stepX
            val y = bottom - ((p.powerKw / maxVal) * height).toFloat()
            canvas.drawCircle(x, y, 3.8f, dotPaint)
            if (idx % labelStride == 0 || idx == points.lastIndex) {
                canvas.drawText("${p.powerKw.roundToInt()}", x - 12f, y - 8f, labelPaint)
                canvas.drawText(p.timeLabel, x - 12f, bottom + 15f, labelPaint)
            }
        }
    }

    private fun drawBarTempChart(
        canvas: Canvas,
        points: List<ReportMeasurementPoint>,
        top: Float,
        height: Float
    ) {
        val left = MARGIN + 46f
        val right = PAGE_WIDTH - MARGIN - 12f
        val bottom = top + height
        val chartW = right - left

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(200, 75, 36)
        paint.textSize = 12f
        paint.isFakeBoldText = true
        canvas.drawText("2.2. Стовпчикова діаграма температури теплоносія (°C)", MARGIN, top - 12f, paint)

        val maxTemp = ((points.maxOfOrNull { it.temperatureC } ?: 220.0) * 1.15).coerceAtLeast(250.0)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 226, 230)
            strokeWidth = 1f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(80, 85, 90)
            textSize = 9.2f
        }
        for (i in 0..4) {
            val y = bottom - (height * i / 4f)
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText("${(maxTemp * i / 4.0).roundToInt()}°", MARGIN, y + 3f, labelPaint)
        }

        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(60, 70, 75)
            strokeWidth = 1.6f
        }
        canvas.drawLine(left, top, left, bottom, axisPaint)
        canvas.drawLine(left, bottom, right, bottom, axisPaint)

        val gap = 6f
        val barW = ((chartW - gap * (points.size + 1)) / points.size).coerceAtLeast(8f)
        val labelStride = when {
            points.size > 14 -> 3
            points.size > 10 -> 2
            else -> 1
        }
        points.forEachIndexed { idx, p ->
            val barH = ((p.temperatureC / maxTemp) * height).toFloat()
            val xLeft = left + gap + idx * (barW + gap)
            val yTop = bottom - barH
            paint.style = Paint.Style.FILL
            paint.color = when {
                p.temperatureC >= 230.0 -> Color.rgb(198, 40, 40)
                p.temperatureC >= 210.0 -> Color.rgb(230, 126, 34)
                else -> Color.rgb(21, 101, 192)
            }
            canvas.drawRoundRect(xLeft, yTop, xLeft + barW, bottom, 4f, 4f, paint)
            if (idx % labelStride == 0 || idx == points.lastIndex) {
                canvas.drawText(p.timeLabel, xLeft, bottom + 15f, labelPaint)
            }
        }
    }

    private fun drawPageThreeAnalytics(
        canvas: Canvas,
        config: ReportRequestConfig,
        points: List<ReportMeasurementPoint>,
        generatedAt: String
    ) {
        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        val avgPower = points.map { it.powerKw }.average()
        val maxPower = points.maxOf { it.powerKw }
        val minPower = points.minOf { it.powerKw }
        val avgTemp = points.map { it.temperatureC }.average()
        val totalEnergyKwh = points.sumOf { it.powerKw }
        val criticalCount = points.count { it.status == "Критично" }
        val warningCount = points.count { it.status == "Увага" }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(31, 42, 48)
        paint.textSize = 15f
        paint.isFakeBoldText = true
        canvas.drawText("3. Зведена аналітика та інженерні рекомендації", MARGIN, 60f, paint)

        paint.color = Color.rgb(244, 248, 247)
        canvas.drawRoundRect(MARGIN, 84f, PAGE_WIDTH - MARGIN, 290f, 10f, 10f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.rgb(15, 118, 110)
        paint.strokeWidth = 1.5f
        canvas.drawRoundRect(MARGIN, 84f, PAGE_WIDTH - MARGIN, 290f, 10f, 10f, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(31, 42, 48)
        paint.textSize = 12f
        paint.isFakeBoldText = true
        canvas.drawText("Підсумкові показники станції", MARGIN + 16f, 110f, paint)

        paint.isFakeBoldText = false
        paint.textSize = 11.5f
        val metrics = listOf(
            "• Кількість модельованих точок: ${points.size}",
            "• Середня електрична потужність: ${avgPower.roundToInt()} кВт",
            "• Пікова / мінімальна потужність: ${maxPower.roundToInt()} кВт / ${minPower.roundToInt()} кВт",
            "• Орієнтовний сумарний відпуск енергії: ${totalEnergyKwh.roundToInt()} кВт·год",
            "• Середня температура теплоносія: ${String.format(Locale.US, "%.1f", avgTemp)} °C",
            "• Зафіксовано подій «Критично» / «Увага»: $criticalCount / $warningCount"
        )
        metrics.forEachIndexed { idx, line ->
            canvas.drawText(line, MARGIN + 16f, 138f + idx * 24f, paint)
        }

        paint.isFakeBoldText = true
        paint.textSize = 13f
        paint.color = Color.rgb(31, 42, 48)
        canvas.drawText("Висновок та рекомендації диспетчеру", MARGIN, 330f, paint)

        paint.isFakeBoldText = false
        paint.textSize = 11.2f
        paint.color = Color.rgb(55, 55, 55)
        val rawRecs = listOf(
            if (criticalCount > 0) {
                "1. Виявлено $criticalCount критичних відхилень температури/тиску — рекомендовано перевірити запобіжні клапани гирла свердловини та зменшити відбір флюїду на 10–15%."
            } else {
                "1. Критичних перевищень температури та тиску за період спостереження не виявлено."
            },
            "2. Для підтримки стабільного ККД бінарного циклу утримуйте температуру теплоносія у робочому коридорі 165–220 °C та контролюйте зворотне закачування у пласт.",
            "3. Планове технічне обслуговування теплообмінника рекомендовано виконати у години мінімального навантаження енергомережі."
        )

        var recY = 356f
        rawRecs.forEach { rec ->
            wrapText(rec, paint, contentWidth, maxLines = 3).forEach { line ->
                canvas.drawText(line, MARGIN, recY, paint)
                recY += 18f
            }
            recY += 6f
        }

        // Блок підпису з перенесенням довгих назв
        val sigLineY = (recY + 26f).coerceAtLeast(545f)
        paint.color = Color.rgb(120, 125, 130)
        canvas.drawLine(MARGIN, sigLineY, PAGE_WIDTH - MARGIN, sigLineY, paint)

        paint.color = Color.rgb(50, 50, 50)
        paint.textSize = 11f
        var sigY = sigLineY + 24f
        wrapText("Відповідальний оператор: ${config.operatorName}", paint, contentWidth, maxLines = 2).forEach {
            canvas.drawText(it, MARGIN, sigY, paint)
            sigY += 17f
        }
        wrapText("Об'єкт: ${config.stationName}", paint, contentWidth, maxLines = 2).forEach {
            canvas.drawText(it, MARGIN, sigY, paint)
            sigY += 17f
        }
        canvas.drawText("Дата формування документа: $generatedAt", MARGIN, sigY, paint)
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, generatedAt: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(180, 185, 190)
        canvas.drawLine(MARGIN, FOOTER_LINE_Y, PAGE_WIDTH - MARGIN, FOOTER_LINE_Y, paint)

        paint.color = Color.rgb(110, 115, 120)
        paint.textSize = 9.5f
        canvas.drawText("Звіт GeoPower • $generatedAt", MARGIN, PAGE_HEIGHT - 28f, paint)
        canvas.drawText("Сторінка $pageNumber з $TOTAL_PAGES", PAGE_WIDTH - MARGIN - 76f, PAGE_HEIGHT - 28f, paint)
    }
}