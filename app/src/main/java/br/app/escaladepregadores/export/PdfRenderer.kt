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
 * Gera o PDF A4 da escala em UMA página: preto e branco, logotipo (quando houver)
 * e data da última atualização. Se o mês tiver muitos cultos, o texto da tabela
 * diminui um pouco até caber, sem ficar menor que o mínimo legível.
 */
class SchedulePdfRenderer(private val context: Context) {

    companion object {
        // A4 em pontos (1/72 pol.)
        const val PAGE_W = 595
        const val PAGE_H = 842
        private const val M = 36f
        private const val MIN_SCALE = 0.62f
    }

    private fun paint(size: Float, style: Int = Typeface.NORMAL, color: Int = Color.BLACK) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, style)
        }

    /** Fontes da tabela, proporcionais a [s]. */
    private class Fonts(owner: SchedulePdfRenderer, s: Float) {
        val day = owner.paint(12f * s, Typeface.BOLD)
        val date = owner.paint(11f * s)
        val time = owner.paint(12.5f * s, Typeface.BOLD)
        val label = owner.paint(12f * s)
        val conf = owner.paint(9.5f * s, Typeface.ITALIC)
        val person = owner.paint(13f * s, Typeface.BOLD)
        val theme = owner.paint(10f * s, Typeface.ITALIC)
        val pad = 10f * s
    }

    private val churchP = paint(21f, Typeface.BOLD)
    private val titleP = paint(14f)
    private val headP = paint(10f, Typeface.BOLD, Color.WHITE)
    private val footP = paint(9f)

    // Colunas: Data | Horário | Programação | Pregador / responsável
    private val colX = floatArrayOf(M, M + 112f, M + 168f, M + 330f, PAGE_W - M)

    private class Row(val cells: List<List<StaticLayout>>, val height: Float)
    private class Group(val rows: List<Row>, val height: Float)

    private fun cell(col: Int, vararg parts: Pair<String, TextPaint>): List<StaticLayout> {
        val w = (colX[col + 1] - colX[col] - 10f).toInt()
        return parts.filter { it.first.isNotBlank() }.map { layout(it.first, it.second, w, 1.04f) }
    }

    private fun cellHeight(c: List<StaticLayout>) = c.sumOf { it.height } + 1.5f * (c.size - 1).coerceAtLeast(0)

    private fun group(day: ExportDay, f: Fonts): Group {
        val rows = day.lines.mapIndexed { i, l ->
            val dateCell = if (i == 0) cell(0, day.weekday to f.day, Br.numeric(day.date) to f.date) else emptyList()
            val cells = listOf(
                dateCell,
                cell(1, l.time to f.time),
                cell(2, l.label to f.label, (l.conference ?: "") to f.conf),
                cell(3, l.person to f.person, (if (l.theme.isNotBlank()) "Tema: " + l.theme else "") to f.theme),
            )
            Row(cells, cells.maxOf { cellHeight(it) } + f.pad)
        }
        val dateH = cellHeight(rows.first().cells[0]) + f.pad
        val sum = rows.sumOf { it.height.toDouble() }.toFloat()
        val fixed = if (sum < dateH) rows.mapIndexed { i, r ->
            if (i == rows.lastIndex) Row(r.cells, r.height + (dateH - sum)) else r
        } else rows
        return Group(fixed, maxOf(sum, dateH))
    }

    /** Escreve o PDF (sempre 1 página) e devolve o número de páginas. */
    fun write(schedule: ExportSchedule, out: File): Int {
        val logo = LogoLoader.load(context, schedule.logoFile, 300)
        val headerH = 84f
        val tableHeadH = 20f
        val footerH = 28f
        val bodyTop = M + headerH + tableHeadH
        val available = PAGE_H - M - footerH - bodyTop

        // Escolhe o maior tamanho de letra que faz a escala caber numa página.
        var scale = 1f
        var fonts = Fonts(this, scale)
        var groups = schedule.days.map { group(it, fonts) }
        while (groups.sumOf { it.height.toDouble() } > available && scale > MIN_SCALE) {
            scale = (scale - 0.04f).coerceAtLeast(MIN_SCALE)
            fonts = Fonts(this, scale)
            groups = schedule.days.map { group(it, fonts) }
        }
        val total = groups.sumOf { it.height.toDouble() }.toFloat()
        // Último recurso (mês com muitíssimas programações): comprime só a altura da tabela.
        val squeeze = if (total > available) available / total else 1f

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 0.6f; style = Paint.Style.STROKE }
        val thick = Paint(line).apply { strokeWidth = 1.3f }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val shade = Paint().apply { color = Color.rgb(236, 236, 236); style = Paint.Style.FILL }
        val gray = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        val c: Canvas = page.canvas

        // Cabeçalho
        var textX = M
        if (logo != null) {
            val box = RectF(M, M, M + 64f, M + 64f)
            val s = minOf(box.width() / logo.width, box.height() / logo.height)
            val w = logo.width * s
            val h = logo.height * s
            c.drawBitmap(logo, null, RectF(box.left, box.centerY() - h / 2, box.left + w, box.centerY() + h / 2), gray)
            textX = M + w + 14f
        }
        val hw = (PAGE_W - M - textX).toInt()
        val churchL = layout(schedule.churchName, churchP, hw, 1.0f)
        churchL.drawAt(c, textX, M + 4f)
        layout(schedule.periodTitle, titleP, hw).drawAt(c, textX, M + 8f + churchL.height)
        c.drawLine(M, M + headerH - 10f, PAGE_W - M, M + headerH - 10f, thick)

        // Cabeçalho da tabela
        val th = M + headerH
        c.drawRect(M, th, PAGE_W - M, th + tableHeadH, fill)
        listOf("DATA", "HORÁRIO", "PROGRAMAÇÃO", "PREGADOR / RESPONSÁVEL").forEachIndexed { i, h ->
            c.drawText(h, colX[i] + 5f, th + 14f, headP)
        }

        // Corpo
        var y = bodyTop
        if (groups.isEmpty()) {
            c.drawText("Nenhum culto neste período.", M + 6f, y + 22f, fonts.label)
        }
        c.save()
        c.translate(0f, bodyTop)
        c.scale(1f, squeeze)
        c.translate(0f, -bodyTop)
        groups.forEachIndexed { gi, g ->
            if (gi % 2 == 1) c.drawRect(M, y, PAGE_W - M, y + g.height, shade)
            var ry = y
            g.rows.forEachIndexed { ri, r ->
                r.cells.forEachIndexed { ci, parts ->
                    var cy = ry + fonts.pad / 2f
                    for (l in parts) {
                        l.drawAt(c, colX[ci] + 5f, cy)
                        cy += l.height + 1.5f
                    }
                }
                if (ri < g.rows.lastIndex) c.drawLine(colX[1], ry + r.height, PAGE_W - M, ry + r.height, line)
                ry += r.height
            }
            c.drawLine(M, y + g.height, PAGE_W - M, y + g.height, thick)
            y += g.height
        }
        for (x in colX) c.drawLine(x, th, x, y, line)
        c.drawRect(M, th, PAGE_W - M, y, line)
        c.restore()

        // Rodapé
        val updated = schedule.lastUpdated.takeIf { it > 0 } ?: System.currentTimeMillis()
        c.drawText("Última atualização: " + Br.timestamp(updated), M, PAGE_H - M - 6f, footP)

        doc.finishPage(page)
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return 1
    }
}
