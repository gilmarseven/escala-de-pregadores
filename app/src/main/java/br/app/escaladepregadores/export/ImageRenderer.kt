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
 * Gera imagens PNG (1080 px de largura) da escala. Meses longos são divididos em várias
 * imagens, sem nunca separar os cultos de um mesmo dia (ex.: sábado manhã e tarde).
 */
class ImageRenderer(private val context: Context) {

    companion object {
        const val WIDTH = 1080
        const val MAX_HEIGHT = 1920
        private const val PAD = 56f
        private const val TIME_COL = 190f
    }

    private val navy = Color.parseColor("#1F3A5F")
    private val gold = Color.parseColor("#E8A33D")
    private val paper = Color.parseColor("#F7F4EE")
    private val band = Color.parseColor("#E3E9F1")
    private val ink = Color.parseColor("#16202C")
    private val muted = Color.parseColor("#4A5868")

    private fun paint(size: Float, color: Int, style: Int = Typeface.NORMAL) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, style)
        }

    private val churchPaint = paint(58f, Color.WHITE, Typeface.BOLD)
    private val periodPaint = paint(38f, Color.parseColor("#F3D9A8"))
    private val dayPaint = paint(40f, navy, Typeface.BOLD)
    private val timePaint = paint(42f, navy, Typeface.BOLD)
    private val labelPaint = paint(33f, muted)
    private val personPaint = paint(44f, ink, Typeface.BOLD)
    private val themePaint = paint(31f, muted, Typeface.ITALIC)
    private val footPaint = paint(28f, muted)
    private val emptyPaint = paint(38f, muted, Typeface.ITALIC)

    private class LineBlock(val time: StaticLayout, val texts: List<StaticLayout>, val height: Float)
    private class DayBlock(val title: StaticLayout, val lines: List<LineBlock>, val height: Float)

    private val textX = PAD + 24f + TIME_COL
    private val textW = (WIDTH - textX - PAD - 24f).toInt()

    private fun measureDay(day: ExportDay): DayBlock {
        val title = layout(day.title, dayPaint, (WIDTH - 2 * PAD - 48).toInt())
        val lines = day.lines.map { l ->
            val label = buildString {
                append(l.label)
                if (l.conference != null) append(" • ").append(l.conference)
            }
            val texts = buildList {
                add(layout(label, labelPaint, textW))
                add(layout(l.person, personPaint, textW))
                if (l.theme.isNotBlank()) add(layout("Tema: " + l.theme, themePaint, textW))
            }
            val time = layout(l.time, timePaint, TIME_COL.toInt())
            val h = maxOf(time.height.toFloat(), texts.sumOf { it.height } + 6f * (texts.size - 1)) + 34f
            LineBlock(time, texts, h)
        }
        val h = title.height + 36f + lines.sumOf { it.height.toDouble() }.toFloat() + 16f
        return DayBlock(title, lines, h)
    }

    fun render(schedule: ExportSchedule): List<Bitmap> {
        val logo = LogoLoader.load(context, schedule.logoFile, 256)
        val logoSize = 150f
        val headerTextX = if (logo != null) PAD + logoSize + 36f else PAD
        val headerTextW = (WIDTH - headerTextX - PAD).toInt()
        val churchL = layout(schedule.churchName, churchPaint, headerTextW, 1.0f)
        val periodL = layout(schedule.periodTitle, periodPaint, headerTextW)
        val headerTextH = churchL.height + 14f + periodL.height
        val headerH = maxOf(headerTextH, if (logo != null) logoSize else 0f) + 2 * PAD + 10f
        val footerH = 110f
        val gap = 22f
        val available = MAX_HEIGHT - headerH - footerH - PAD

        val blocks = schedule.days.map { measureDay(it) }
        val pages = mutableListOf<MutableList<DayBlock>>()
        var used = 0f
        for (b in blocks) {
            if (pages.isEmpty() || (used + b.height > available && pages.last().isNotEmpty())) {
                pages += mutableListOf<DayBlock>()
                used = 0f
            }
            pages.last() += b
            used += b.height + gap
        }
        if (pages.isEmpty()) pages += mutableListOf<DayBlock>()

        return pages.mapIndexed { index, page ->
            val contentH = if (page.isEmpty()) 160f else page.sumOf { (it.height + gap).toDouble() }.toFloat()
            val height = (headerH + PAD * 0.6f + contentH + footerH).toInt()
            val bmp = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(paper)

            // Cabeçalho
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            fill.color = navy
            c.drawRect(0f, 0f, WIDTH.toFloat(), headerH, fill)
            fill.color = gold
            c.drawRect(0f, headerH - 10f, WIDTH.toFloat(), headerH, fill)
            if (logo != null) {
                val top = (headerH - 10f - logoSize) / 2f
                val r = RectF(PAD, top, PAD + logoSize, top + logoSize)
                fill.color = Color.WHITE
                c.drawRoundRect(r, 24f, 24f, fill)
                val inner = RectF(r.left + 10, r.top + 10, r.right - 10, r.bottom - 10)
                c.drawBitmap(logo, null, fit(logo, inner), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val ty = (headerH - 10f - headerTextH) / 2f
            churchL.drawAt(c, headerTextX, ty)
            periodL.drawAt(c, headerTextX, ty + churchL.height + 14f)

            // Dias
            var y = headerH + PAD * 0.6f
            if (page.isEmpty()) {
                layout("Nenhum culto neste período.", emptyPaint, (WIDTH - 2 * PAD).toInt()).drawAt(c, PAD, y + 40f)
            }
            for (b in page) {
                fill.color = Color.WHITE
                c.drawRoundRect(RectF(PAD, y, WIDTH - PAD, y + b.height), 26f, 26f, fill)
                fill.color = band
                val bandH = b.title.height + 36f
                c.drawRoundRect(RectF(PAD, y, WIDTH - PAD, y + bandH), 26f, 26f, fill)
                c.drawRect(PAD, y + bandH - 26f, WIDTH - PAD, y + bandH, fill)
                b.title.drawAt(c, PAD + 24f, y + 18f)
                var ly = y + bandH + 16f
                b.lines.forEachIndexed { i, line ->
                    if (i > 0) {
                        fill.color = band
                        c.drawRect(PAD + 24f, ly - 2f, WIDTH - PAD - 24f, ly, fill)
                    }
                    line.time.drawAt(c, PAD + 24f, ly + 14f)
                    var ty2 = ly + 14f
                    for (t in line.texts) {
                        t.drawAt(c, textX, ty2)
                        ty2 += t.height + 6f
                    }
                    ly += line.height
                }
                y += b.height + gap
            }

            // Rodapé
            val foot = "Atualizado em " + Br.timestamp(schedule.lastUpdated.takeIf { it > 0 } ?: System.currentTimeMillis()) +
                if (pages.size > 1) "   •   Parte ${index + 1} de ${pages.size}" else ""
            layout(foot, footPaint, (WIDTH - 2 * PAD).toInt()).drawAt(c, PAD, height - footerH + 36f)
            bmp
        }
    }

    private fun fit(bmp: Bitmap, box: RectF): RectF {
        val scale = minOf(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        return RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)
    }
}
