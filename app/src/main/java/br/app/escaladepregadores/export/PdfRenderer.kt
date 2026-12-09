package br.app.escaladepregadores.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import br.app.escaladepregadores.data.Br
import java.io.File

/**
 * Gera o PDF A4 da escala para o mural: preto e branco, fonte legível,
 * logotipo (quando houver) e data da última atualização.
 */
class SchedulePdfRenderer(private val context: Context) {

    companion object {
        // A4 em pontos (1/72 pol.)
        const val PAGE_W = 595
        const val PAGE_H = 842
        private const val M = 40f
    }

    private fun paint(size: Float, style: Int = Typeface.NORMAL, color: Int = Color.BLACK) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, style)
        }

    private val churchP = paint(22f, Typeface.BOLD)
    private val titleP = paint(15f)
    private val headP = paint(10.5f, Typeface.BOLD, Color.WHITE)
    private val dayP = paint(12f, Typeface.BOLD)
    private val dateP = paint(11f)
    private val timeP = paint(12.5f, Typeface.BOLD)
    private val labelP = paint(12f)
    private val confP = paint(9.5f, Typeface.ITALIC)
    private val personP = paint(13f, Typeface.BOLD)
    private val themeP = paint(10f, Typeface.ITALIC)
    private val footP = paint(9f)

    // Colunas: Data | Horário | Programação | Pregador / responsável
    private val colX = floatArrayOf(M, M + 120f, M + 180f, M + 340f, PAGE_W - M)

    private class Row(val cells: List<List<StaticLayout>>, val height: Float)
    private class Group(val rows: List<Row>, val height: Float)

    private fun cell(col: Int, vararg parts: Pair<String, TextPaint>): List<StaticLayout> {
        val w = (colX[col + 1] - colX[col] - 12f).toInt()
        return parts.filter { it.first.isNotBlank() }.map { layout(it.first, it.second, w, 1.05f) }
    }

    private fun cellHeight(c: List<StaticLayout>) = c.sumOf { it.height } + 2f * (c.size - 1).coerceAtLeast(0)

    private fun group(day: ExportDay): Group {
        val rows = day.lines.mapIndexed { i, l ->
            val dateCell = if (i == 0) cell(0, day.weekday to dayP, Br.numeric(day.date) to dateP) else emptyList()
            val cells = listOf(
                dateCell,
                cell(1, l.time to timeP),
                cell(2, l.label to labelP, (l.conference ?: "") to confP),
                cell(3, l.person to personP, (if (l.theme.isNotBlank()) "Tema: " + l.theme else "") to themeP),
            )
            Row(cells, cells.maxOf { cellHeight(it) } + 12f)
        }
        // A coluna da data ocupa o grupo inteiro: garante altura suficiente para ela.
        val dateH = cellHeight(rows.first().cells[0]) + 12f
        val sum = rows.sumOf { it.height.toDouble() }.toFloat()
        val fixed = if (sum < dateH) rows.mapIndexed { i, r ->
            if (i == rows.lastIndex) Row(r.cells, r.height + (dateH - sum)) else r
        } else rows
        return Group(fixed, maxOf(sum, dateH))
    }

    fun write(schedule: ExportSchedule, out: File): Int {
        val logo = LogoLoader.load(context, schedule.logoFile, 300)
        val groups = schedule.days.map { group(it) }
        val doc = PdfDocument()
        val headerH = 92f
        val tableHeadH = 22f
        val footerH = 36f
        val bodyTop = M + headerH + tableHeadH
        val bodyBottom = PAGE_H - M - footerH

        // Paginação: um dia nunca é dividido entre páginas.
        val pages = mutableListOf<MutableList<Group>>()
        var used = 0f
        for (g in groups) {
            if (pages.isEmpty() || (used + g.height > bodyBottom - bodyTop && pages.last().isNotEmpty())) {
                pages += mutableListOf<Group>()
                used = 0f
            }
            pages.last() += g
            used += g.height
        }
        if (pages.isEmpty()) pages += mutableListOf<Group>()

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 0.6f; style = Paint.Style.STROKE }
        val thick = Paint(line).apply { strokeWidth = 1.4f }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val shade = Paint().apply { color = Color.rgb(235, 235, 235); style = Paint.Style.FILL }
        val gray = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }

        pages.forEachIndexed { pi, page ->
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pi + 1).create()
            val p = doc.startPage(info)
            val c: Canvas = p.canvas

            // Cabeçalho
            var textX = M
            if (logo != null) {
                val box = RectF(M, M, M + 70f, M + 70f)
                val s = minOf(box.width() / logo.width, box.height() / logo.height)
                val w = logo.width * s
                val h = logo.height * s
                c.drawBitmap(logo, null, RectF(box.left, box.centerY() - h / 2, box.left + w, box.centerY() + h / 2), gray)
                textX = M + w + 16f
            }
            val hw = (PAGE_W - M - textX).toInt()
            val churchL = layout(schedule.churchName, churchP, hw, 1.0f)
            churchL.drawAt(c, textX, M + 6f)
            layout(schedule.periodTitle, titleP, hw).drawAt(c, textX, M + 10f + churchL.height)
            c.drawLine(M, M + headerH - 10f, PAGE_W - M, M + headerH - 10f, thick)

            // Cabeçalho da tabela
            val th = M + headerH
            c.drawRect(M, th, PAGE_W - M, th + tableHeadH, fill)
            val heads = listOf("DATA", "HORÁRIO", "PROGRAMAÇÃO", "PREGADOR / RESPONSÁVEL")
            heads.forEachIndexed { i, h -> c.drawText(h, colX[i] + 6f, th + 15f, headP) }

            // Linhas
            var y = bodyTop
            if (page.isEmpty()) {
                c.drawText("Nenhum culto neste período.", M + 6f, y + 24f, labelP)
            }
            page.forEachIndexed { gi, g ->
                if (gi % 2 == 1) c.drawRect(M, y, PAGE_W - M, y + g.height, shade)
                var ry = y
                g.rows.forEachIndexed { ri, r ->
                    r.cells.forEachIndexed { ci, parts ->
                        var cy = ry + 6f
                        for (l in parts) {
                            l.drawAt(c, colX[ci] + 6f, cy)
                            cy += l.height + 2f
                        }
                    }
                    if (ri < g.rows.lastIndex) c.drawLine(colX[1], ry + r.height, PAGE_W - M, ry + r.height, line)
                    ry += r.height
                }
                c.drawLine(M, y + g.height, PAGE_W - M, y + g.height, thick)
                y += g.height
            }
            // Bordas verticais
            for (x in colX) c.drawLine(x, th, x, y, line)
            c.drawRect(M, th, PAGE_W - M, y, line)

            // Rodapé
            val updated = schedule.lastUpdated.takeIf { it > 0 } ?: System.currentTimeMillis()
            c.drawText("Última atualização: " + Br.timestamp(updated), M, PAGE_H - M - 8f, footP)
            val pg = "Página ${pi + 1} de ${pages.size}"
            c.drawText(pg, PAGE_W - M - footP.measureText(pg), PAGE_H - M - 8f, footP)

            doc.finishPage(p)
        }
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return pages.size
    }
}
