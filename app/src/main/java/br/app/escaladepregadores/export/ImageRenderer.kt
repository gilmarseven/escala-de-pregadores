package br.app.escaladepregadores.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import br.app.escaladepregadores.data.Br
import java.io.File

/** Carrega o logotipo salvo na pasta interna, reduzido para no máximo [maxSize] px. */
object LogoLoader {
    fun load(context: Context, fileName: String?, maxSize: Int = 512): Bitmap? {
        if (fileName.isNullOrBlank()) return null
        val f = File(context.filesDir, fileName)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSize && bounds.outHeight / (sample * 2) >= maxSize) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

internal fun layout(text: CharSequence, paint: TextPaint, width: Int, spacing: Float = 1.08f): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(10))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, spacing)
        .setIncludePad(false)
        .build()

internal fun StaticLayout.drawAt(canvas: Canvas, x: Float, y: Float) {
    canvas.save()
    canvas.translate(x, y)
    draw(canvas)
    canvas.restore()
}

/**
 * Gera UMA imagem PNG (1080 px de largura) com toda a escala do período.
 * Layout compacto em linhas: horário | programação | pregador.
 */
class ImageRenderer(private val context: Context) {

    companion object {
        const val WIDTH = 1080
        private const val PAD = 40f
        private const val INNER = 22f
    }

    private val navy = Color.parseColor("#1F3A5F")
    private val gold = Color.parseColor("#E8A33D")
    private val paper = Color.parseColor("#F7F4EE")
    private val band = Color.parseColor("#E3E9F1")
    private val rule = Color.parseColor("#E6E9EE")
    private val ink = Color.parseColor("#16202C")
    private val muted = Color.parseColor("#4A5868")
    private val confColor = Color.parseColor("#8A5A12")

    private fun paint(size: Float, color: Int, style: Int = Typeface.NORMAL) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, style)
        }

    private val churchPaint = paint(50f, Color.WHITE, Typeface.BOLD)
    private val periodPaint = paint(34f, Color.parseColor("#F3D9A8"))
    private val dayPaint = paint(33f, navy, Typeface.BOLD)
    private val timePaint = paint(34f, navy, Typeface.BOLD)
    private val labelPaint = paint(28f, muted)
    private val confPaint = paint(24f, confColor, Typeface.ITALIC)
    private val personPaint = paint(35f, ink, Typeface.BOLD)
    private val themePaint = paint(26f, muted, Typeface.ITALIC)
    private val footPaint = paint(26f, muted)
    private val emptyPaint = paint(36f, muted, Typeface.ITALIC)

    // Colunas dentro do cartão do dia
    private val timeX = PAD + INNER
    private val timeW = 115
    private val labelX = timeX + timeW + 10f
    private val labelW = 300
    private val personX = labelX + labelW + 18f
    private val personW = (WIDTH - PAD - INNER - personX).toInt()

    private class LineBlock(
        val time: StaticLayout,
        val label: List<StaticLayout>,
        val person: List<StaticLayout>,
        val height: Float,
    )

    private class DayBlock(val title: StaticLayout, val lines: List<LineBlock>, val bandH: Float, val height: Float)

    private fun stackH(list: List<StaticLayout>) = list.sumOf { it.height } + 4f * (list.size - 1).coerceAtLeast(0)

    private fun measureDay(day: ExportDay): DayBlock {
        val title = layout(day.title, dayPaint, (WIDTH - 2 * (PAD + INNER)).toInt())
        val lines = day.lines.map { l ->
            val label = buildList {
                add(layout(l.label, labelPaint, labelW))
                if (l.conference != null) add(layout(l.conference, confPaint, labelW))
            }
            val person = buildList {
                add(layout(l.person, personPaint, personW))
                if (l.theme.isNotBlank()) add(layout("Tema: " + l.theme, themePaint, personW))
            }
            val time = layout(l.time, timePaint, timeW)
            val h = maxOf(time.height.toFloat(), stackH(label), stackH(person)) + 22f
            LineBlock(time, label, person, h)
        }
        val bandH = title.height + 22f
        val h = bandH + lines.sumOf { it.height.toDouble() }.toFloat() + 8f
        return DayBlock(title, lines, bandH, h)
    }

    /** Sempre devolve uma única imagem com o período inteiro. */
    fun render(schedule: ExportSchedule): List<Bitmap> = listOf(renderSingle(schedule))

    fun renderSingle(schedule: ExportSchedule): Bitmap {
        val logo = LogoLoader.load(context, schedule.logoFile, 256)
        val logoSize = 120f
        val headerTextX = if (logo != null) PAD + logoSize + 28f else PAD
        val headerTextW = (WIDTH - headerTextX - PAD).toInt()
        val churchL = layout(schedule.churchName, churchPaint, headerTextW, 1.0f)
        val periodL = layout(schedule.periodTitle, periodPaint, headerTextW)
        val headerTextH = churchL.height + 8f + periodL.height
        val headerH = maxOf(headerTextH, if (logo != null) logoSize else 0f) + 2 * 34f + 8f
        val footerH = 78f
        val gap = 14f

        val blocks = schedule.days.map { measureDay(it) }
        val contentH = if (blocks.isEmpty()) 140f else blocks.sumOf { (it.height + gap).toDouble() }.toFloat()
        val height = (headerH + 24f + contentH + footerH).toInt()

        val bmp = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(paper)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        // Cabeçalho
        fill.color = navy
        c.drawRect(0f, 0f, WIDTH.toFloat(), headerH, fill)
        fill.color = gold
        c.drawRect(0f, headerH - 8f, WIDTH.toFloat(), headerH, fill)
        if (logo != null) {
            val top = (headerH - 8f - logoSize) / 2f
            val r = RectF(PAD, top, PAD + logoSize, top + logoSize)
            fill.color = Color.WHITE
            c.drawRoundRect(r, 20f, 20f, fill)
            val inner = RectF(r.left + 8, r.top + 8, r.right - 8, r.bottom - 8)
            c.drawBitmap(logo, null, fit(logo, inner), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val ty = (headerH - 8f - headerTextH) / 2f
        churchL.drawAt(c, headerTextX, ty)
        periodL.drawAt(c, headerTextX, ty + churchL.height + 8f)

        // Dias
        var y = headerH + 24f
        if (blocks.isEmpty()) {
            layout("Nenhum culto neste período.", emptyPaint, (WIDTH - 2 * PAD).toInt()).drawAt(c, PAD, y + 30f)
        }
        for (b in blocks) {
            fill.color = Color.WHITE
            c.drawRoundRect(RectF(PAD, y, WIDTH - PAD, y + b.height), 20f, 20f, fill)
            fill.color = band
            c.drawRoundRect(RectF(PAD, y, WIDTH - PAD, y + b.bandH), 20f, 20f, fill)
            c.drawRect(PAD, y + b.bandH - 20f, WIDTH - PAD, y + b.bandH, fill)
            b.title.drawAt(c, PAD + INNER, y + 11f)
            var ly = y + b.bandH
            b.lines.forEachIndexed { i, line ->
                if (i > 0) {
                    fill.color = rule
                    c.drawRect(PAD + INNER, ly, WIDTH - PAD - INNER, ly + 2f, fill)
                }
                val top = ly + 11f
                line.time.drawAt(c, timeX, top)
                var yy = top + 4f
                for (t in line.label) { t.drawAt(c, labelX, yy); yy += t.height + 4f }
                yy = top
                for (t in line.person) { t.drawAt(c, personX, yy); yy += t.height + 4f }
                ly += line.height
            }
            y += b.height + gap
        }

        // Rodapé
        val foot = "Atualizado em " + Br.timestamp(schedule.lastUpdated.takeIf { it > 0 } ?: System.currentTimeMillis())
        layout(foot, footPaint, (WIDTH - 2 * PAD).toInt()).drawAt(c, PAD, height - footerH + 22f)
        return bmp
    }

    private fun fit(bmp: Bitmap, box: RectF): RectF {
        val scale = minOf(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        return RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)
    }
}
