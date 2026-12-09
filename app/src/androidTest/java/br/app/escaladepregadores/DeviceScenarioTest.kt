package br.app.escaladepregadores

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import br.app.escaladepregadores.data.ChurchConfig
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import br.app.escaladepregadores.data.ServiceType
import br.app.escaladepregadores.export.ExportBuilder
import br.app.escaladepregadores.export.ImageRenderer
import br.app.escaladepregadores.export.PdfPreview
import br.app.escaladepregadores.export.SchedulePdfRenderer
import br.app.escaladepregadores.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * Cenário pedido: mês aberto, pregador no sábado de manhã, programação só naquele
 * sábado à tarde, conferência de sexta a domingo, troca do pregador da manhã,
 * geração da foto e do PDF, e reabertura do app com tudo salvo.
 * Os arquivos ficam na pasta interna files/verificacao para conferência visual.
 */
@RunWith(AndroidJUnit4::class)
class DeviceScenarioTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val out = File(ctx.filesDir, "verificacao").apply { deleteRecursively(); mkdirs() }

    private fun save(bmp: Bitmap, name: String) {
        FileOutputStream(File(out, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun makeLogo(): String {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(31, 58, 95))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 163, 61) }
        c.drawRect(135f, 50f, 165f, 250f, p)
        c.drawRect(80f, 105f, 220f, 135f, p)
        val name = "logo_teste.png"
        FileOutputStream(File(ctx.filesDir, name)).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    @Test
    fun scenario() {
        val app = ctx.applicationContext as EscalaApp
        val repo = app.repository
        // Começa do zero
        repo.update { br.app.escaladepregadores.data.AppData() }

        val month = YearMonth.now()
        val sat = month.atDay(8).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
        val fri = sat.minusDays(1)
        val sun = sat.plusDays(1)

        repo.update {
            ScheduleLogic.setChurch(it, ChurchConfig(name = "Igreja Batista Esperança", logoFile = makeLogo()), month.atDay(1))
        }
        // 1. Abrir o mês (duas vezes, como ao ir e voltar)
        repo.updateSilently { ScheduleLogic.ensureMonth(it, month) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, month.plusMonths(1)) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, month) }

        var joao = 0L; var pedro = 0L; var maria = 0L; var ana = 0L
        repo.update { d -> ScheduleLogic.addPreacher(d, "Pr. João Silva", "(11) 98888-7777").also { joao = it.second }.first }
        repo.update { d -> ScheduleLogic.addPreacher(d, "Pr. Pedro Lima", "").also { pedro = it.second }.first }
        repo.update { d -> ScheduleLogic.addPreacher(d, "Irmã Maria Souza", "").also { maria = it.second }.first }
        repo.update { d -> ScheduleLogic.addPreacher(d, "Pr. Ana Ribeiro", "").also { ana = it.second }.first }

        // 2. Pregador no sábado de manhã
        val morning = repo.current.services.first { it.date == sat.toString() && it.type == ServiceType.SABADO_MANHA }
        repo.update { ScheduleLogic.assignPreacher(it, morning.id, joao) }
        // 3. Programação apenas naquele sábado à tarde
        repo.update { ScheduleLogic.addAfternoon(it, sat, "Encontro de jovens", "15:30", maria, "") }
        // 4. Conferência de sexta a domingo
        val cands = ScheduleLogic.conferenceCandidates(repo.current, fri, sun)
        repo.update {
            ScheduleLogic.addConference(
                it, "Conferência de Família",
                cands.filter { c -> c.existingServiceId == null }.map { c -> c.date },
                cands.mapNotNull { c -> c.existingServiceId },
            )
        }
        val friService = repo.current.services.first { it.date == fri.toString() && it.type == ServiceType.SEXTA }
        repo.update { ScheduleLogic.assignPreacher(it, friService.id, ana) }
        repo.update { ScheduleLogic.updateService(it, it.service(friService.id)!!.copy(theme = "Família no altar")) }
        // 5. Trocar o pregador da manhã
        repo.update { ScheduleLogic.assignPreacher(it, morning.id, pedro) }

        // Reabrir: novo repositório lendo o arquivo salvo
        val reopened = ScheduleRepository(File(ctx.filesDir, EscalaApp.DATA_FILE))
        assertEquals(repo.current, reopened.current)

        // 6. Foto e PDF a partir da mesma agenda salva
        val schedule = ExportBuilder.month(reopened.current, month)
        val lines = schedule.days.flatMap { it.lines }
        assertEquals(lines.size, lines.map { it.serviceId }.toSet().size)
        val satDay = schedule.days.first { it.date == sat }
        assertEquals(listOf("Pr. Pedro Lima", "Irmã Maria Souza"), satDay.lines.map { it.person })
        assertFalse(lines.any { it.person == "Pr. João Silva" })
        assertEquals(1, schedule.days.count { it.date == fri })

        val images = ImageRenderer(ctx).render(schedule)
        assertEquals(1, images.size)
        images.forEachIndexed { i, b -> save(b, "foto_mes_${i + 1}.png") }
        val week = ExportBuilder.weeksOf(month).first { !sat.isBefore(it.start) && !sat.isAfter(it.end) }
        ImageRenderer(ctx).render(ExportBuilder.week(reopened.current, week)).forEachIndexed { i, b ->
            save(b, "foto_semana_${i + 1}.png")
        }

        val pdf = File(out, "agenda_mes.pdf")
        val pages = SchedulePdfRenderer(ctx).write(schedule, pdf)
        assertEquals(1, pages)
        PdfPreview.render(pdf, 1240).forEachIndexed { i, b -> save(b, "pdf_pagina_${i + 1}.png") }

        // Mês longo forçado (muitas programações) para conferir a divisão das imagens
        var big = reopened.current
        ScheduleLogic.servicesOfMonth(big, month).forEach { s ->
            big = ScheduleLogic.updateService(big, s.copy(preacherId = pedro, theme = "Tema de exemplo com um texto um pouco mais longo para testar a quebra de linha"))
        }
        val bigImages = ImageRenderer(ctx).render(ExportBuilder.month(big, month))
        assertEquals(1, bigImages.size)
        bigImages.forEachIndexed { i, b -> save(b, "foto_mes_longo_${i + 1}.png") }
        val bigPdf = File(out, "agenda_mes_longo.pdf")
        assertEquals(1, SchedulePdfRenderer(ctx).write(ExportBuilder.month(big, month), bigPdf))
        PdfPreview.render(bigPdf, 1240).forEachIndexed { i, b -> save(b, "pdf_longo_pagina_${i + 1}.png") }
        // Os dois períodos do sábado ficam na mesma imagem: conferido pela divisão por dia.

        File(out, "resumo.txt").writeText(
            buildString {
                appendLine("Mês: $month | sábado: $sat | sexta: $fri | domingo: $sun")
                appendLine("Imagens do mês: ${images.size} | imagens mês longo: ${bigImages.size} | páginas PDF: $pages")
                schedule.days.forEach { d ->
                    d.lines.forEach { l -> appendLine("${d.title} | ${l.time} | ${l.label} | ${l.person} | ${l.conference ?: ""}") }
                }
            },
        )

        // 7. Telas do aplicativo com a escala salva
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shot(name: String) {
            Thread.sleep(1500)
            ui.takeScreenshot()?.let { save(it, name) }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            device.wait(Until.hasObject(By.textContains("Compartilhar")), 10_000)
            shot("tela_agenda.png")
            runCatching {
                device.findObject(By.textContains("como foto"))?.click()
                device.wait(Until.hasObject(By.text("Salvar no celular")), 10_000)
                shot("tela_compartilhar.png")
                device.pressBack()
                device.wait(Until.hasObject(By.textContains("Imprimir")), 5_000)
                device.findObject(By.textContains("Imprimir"))?.click()
                device.wait(Until.hasObject(By.text("Salvar PDF")), 10_000)
                shot("tela_imprimir.png")
                device.pressBack()
                device.wait(Until.hasObject(By.textContains("Compartilhar")), 5_000)
                device.findObject(By.textContains("Pr. Pedro Lima"))?.click()
                device.wait(Until.hasObject(By.text("Situação")), 5_000)
                shot("tela_culto.png")
                device.pressBack()
                device.findObject(By.desc("Pregadores"))?.click()
                device.wait(Until.hasObject(By.text("Novo pregador")), 5_000)
                shot("tela_pregadores.png")
            }.onFailure { File(out, "ui_erro.txt").writeText(it.stackTraceToString()) }
        }
        assertTrue(BitmapFactory.decodeFile(File(out, "foto_mes_1.png").path) != null)
    }
}
