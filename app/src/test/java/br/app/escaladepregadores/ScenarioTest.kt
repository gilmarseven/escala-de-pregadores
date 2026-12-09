package br.app.escaladepregadores

import br.app.escaladepregadores.data.ChurchConfig
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import br.app.escaladepregadores.data.ServiceType
import br.app.escaladepregadores.data.Status
import br.app.escaladepregadores.export.ExportBuilder
import br.app.escaladepregadores.export.WhatsApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth

class ScenarioTest {

    private val dec = YearMonth.of(2026, 12)

    private fun newRepo(dir: File) = ScheduleRepository(File(dir, "escala.json"))

    @Test
    fun monthGenerationFollowsRulesAndNeverDuplicates() {
        val dir = Files.createTempDirectory("escala").toFile()
        val repo = newRepo(dir)
        repo.update { ScheduleLogic.setChurch(it, ChurchConfig(name = "Igreja Teste"), LocalDate.of(2026, 12, 1)) }
        repeat(3) { repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) } }
        // Ir para outro mês e voltar
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec.plusMonths(1)) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) }

        val s = ScheduleLogic.servicesOfMonth(repo.current, dec)
        assertEquals(5, s.count { it.type == ServiceType.QUARTA })      // 2, 9, 16, 23, 30
        assertEquals(4, s.count { it.type == ServiceType.SABADO_MANHA }) // 5, 12, 19, 26
        assertEquals(4, s.count { it.type == ServiceType.DOMINGO })      // 6, 13, 20, 27
        assertEquals(0, s.count { it.type == ServiceType.SEXTA })
        assertEquals(0, s.count { it.type == ServiceType.SABADO_TARDE })
        assertEquals(s.size, s.map { it.date to it.type }.toSet().size)
        assertEquals(s.map { it.date }, s.map { it.date }.sorted())
    }

    @Test
    fun fullScenarioSurvivesRestart() {
        val dir = Files.createTempDirectory("escala").toFile()
        val repo = newRepo(dir)
        repo.update { ScheduleLogic.setChurch(it, ChurchConfig(name = "Igreja Teste"), LocalDate.of(2026, 12, 1)) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) }

        // Pregadores
        var joao = 0L
        var pedro = 0L
        var maria = 0L
        repo.update { d -> ScheduleLogic.addPreacher(d, "Pr. João Silva", "(11) 98888-7777").also { joao = it.second }.first }
        repo.update { d -> ScheduleLogic.addPreacher(d, "Pr. Pedro Lima", "").also { pedro = it.second }.first }
        repo.update { d -> ScheduleLogic.addPreacher(d, "Irmã Maria Souza", "").also { maria = it.second }.first }

        // Sábado de manhã 12/12 com João
        val sat = LocalDate.of(2026, 12, 12)
        val morning = repo.current.services.first { it.date == sat.toString() && it.type == ServiceType.SABADO_MANHA }
        repo.update { ScheduleLogic.assignPreacher(it, morning.id, joao) }
        assertEquals(Status.AGUARDANDO, repo.current.service(morning.id)!!.status)

        // Programação à tarde só nesse sábado
        repo.update { ScheduleLogic.addAfternoon(it, sat, "Encontro de jovens", "15:30", maria, "") }
        // Tentar de novo não duplica
        repo.update { ScheduleLogic.addAfternoon(it, sat, "Duplicada", "16:00", null, "") }

        // Conferência de sexta (11) a domingo (13)
        val fri = LocalDate.of(2026, 12, 11)
        val sun = LocalDate.of(2026, 12, 13)
        val cands = ScheduleLogic.conferenceCandidates(repo.current, fri, sun)
        val newFridays = cands.filter { it.existingServiceId == null }.map { it.date }
        assertEquals(listOf(fri), newFridays)
        val links = cands.mapNotNull { it.existingServiceId }
        repo.update { ScheduleLogic.addConference(it, "Conferência de Família", newFridays, links) }

        // Trocar o pregador da manhã
        repo.update { ScheduleLogic.updateService(it, it.service(morning.id)!!.copy(status = Status.CONFIRMADO)) }
        repo.update { ScheduleLogic.assignPreacher(it, morning.id, pedro) }
        assertEquals(Status.AGUARDANDO, repo.current.service(morning.id)!!.status)

        // Horário individual
        val sunday = repo.current.services.first { it.date == sun.toString() && it.type == ServiceType.DOMINGO }
        repo.update { ScheduleLogic.setServiceTime(it, sunday.id, "10:00") }

        // "Fechar e reabrir": novo repositório lendo o mesmo arquivo
        val reopened = newRepo(dir)
        assertEquals(repo.current, reopened.current)
        reopened.updateSilently { ScheduleLogic.ensureMonth(it, dec) }
        assertEquals(repo.current.services.size, reopened.current.services.size)

        val export = ExportBuilder.month(reopened.current, dec)
        val allLines = export.days.flatMap { it.lines }
        // Cada culto aparece uma única vez
        assertEquals(allLines.size, allLines.map { it.serviceId }.toSet().size)
        assertEquals(ScheduleLogic.servicesOfMonth(reopened.current, dec).size, allLines.size)

        val day12 = export.days.first { it.date == sat }
        assertEquals(listOf("Culto da manhã", "Encontro de jovens"), day12.lines.map { it.label })
        assertEquals("Pr. Pedro Lima", day12.lines[0].person)
        assertEquals("Irmã Maria Souza", day12.lines[1].person)
        assertEquals("15:30", day12.lines[1].time)
        assertFalse(allLines.any { it.person == "Pr. João Silva" })

        // Sexta da conferência incluída, sábado e domingo vinculados
        val day11 = export.days.first { it.date == fri }
        assertEquals("Sexta-feira", day11.weekday)
        assertEquals("Conferência de Família", day11.lines.single().conference)
        assertEquals("Conferência de Família", day12.lines[0].conference)
        assertEquals("10:00", export.days.first { it.date == sun }.lines.single().time)

        // Nenhum outro sábado ganhou programação da tarde; nenhuma outra sexta
        assertEquals(1, allLines.count { it.label == "Encontro de jovens" })
        assertEquals(1, export.days.count { it.weekday == "Sexta-feira" })
        assertTrue(export.lastUpdated > 0)

        // Semana usa os mesmos dados
        val week = ExportBuilder.weeksOf(dec).first { !sat.isBefore(it.start) && !sat.isAfter(it.end) }
        val wExport = ExportBuilder.week(reopened.current, week)
        assertEquals(day12, wExport.days.first { it.date == sat })
    }

    @Test
    fun deletingConferenceRemovesOnlyItsFriday() {
        val dir = Files.createTempDirectory("escala").toFile()
        val repo = newRepo(dir)
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) }
        val fri = LocalDate.of(2026, 12, 18)
        val cands = ScheduleLogic.conferenceCandidates(repo.current, fri, fri.plusDays(2))
        repo.update {
            ScheduleLogic.addConference(it, "Retiro", cands.filter { c -> c.existingServiceId == null }.map { c -> c.date },
                cands.mapNotNull { c -> c.existingServiceId })
        }
        val confId = repo.current.conferences.single().id
        val before = repo.current.services.size
        repo.update { ScheduleLogic.deleteConference(it, confId) }
        assertEquals(before - 1, repo.current.services.size)
        assertTrue(repo.current.services.none { it.conferenceId != null })
    }

    @Test
    fun specialProgramsLikeWeekOfPrayerAndYouthSabbath() {
        val dir = Files.createTempDirectory("escala").toFile()
        val repo = newRepo(dir)
        repo.update { ScheduleLogic.setChurch(it, ChurchConfig(name = "X"), LocalDate.of(2026, 12, 1)) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) }
        val before = repo.current.services.size

        // Semana de oração: sábado 19 a sábado 26/12 (8 dias)
        val from = LocalDate.of(2026, 12, 19)
        val to = LocalDate.of(2026, 12, 26)
        val cands = ScheduleLogic.conferenceCandidates(repo.current, from, to)
        val newDays = cands.filter { it.existingServiceId == null }.map { it.date }
        assertEquals(listOf(21, 22, 24, 25), newDays.map { it.dayOfMonth }) // seg, ter, qui, sex
        repo.update { ScheduleLogic.addConference(it, "Semana de oração", newDays, cands.mapNotNull { c -> c.existingServiceId }) }
        assertEquals(before + 4, repo.current.services.size)
        assertEquals(3, repo.current.services.count { it.type == ServiceType.ESPECIAL })
        assertEquals(1, repo.current.services.count { it.type == ServiceType.SEXTA })

        val export = ExportBuilder.month(repo.current, dec)
        val week = export.days.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
        assertEquals(8, week.size) // todos os dias da semana aparecem, cada um uma vez
        assertTrue(week.flatMap { it.lines }.all { it.conference == "Semana de oração" })
        assertEquals("Segunda-feira", week.first { it.date.dayOfMonth == 21 }.weekday)

        // Sábado jovem (um dia só) em outra data
        val sat = LocalDate.of(2026, 12, 5)
        val c2 = ScheduleLogic.conferenceCandidates(repo.current, sat, sat)
        repo.update { ScheduleLogic.addConference(it, "Sábado jovem", emptyList(), c2.mapNotNull { c -> c.existingServiceId }) }
        assertEquals("Sábado jovem", ExportBuilder.month(repo.current, dec).days.first { it.date == sat }.lines.single().conference)

        // Excluir a semana remove só os cultos extras
        val id = repo.current.conferences.first { it.name == "Semana de oração" }.id
        repo.update { ScheduleLogic.deleteConference(it, id) }
        assertEquals(before, repo.current.services.size)
        assertTrue(repo.current.services.none { it.type == ServiceType.ESPECIAL })
    }

    @Test
    fun defaultTimeChangeKeepsCustomTimes() {
        val dir = Files.createTempDirectory("escala").toFile()
        val repo = newRepo(dir)
        val today = LocalDate.of(2026, 12, 1)
        repo.update { ScheduleLogic.setChurch(it, ChurchConfig(name = "X"), today) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) }
        val wed = repo.current.services.filter { it.type == ServiceType.QUARTA }
        repo.update { ScheduleLogic.setServiceTime(it, wed[0].id, "20:15") }
        val cfg = repo.current.church!!
        repo.update { ScheduleLogic.setChurch(it, cfg.copy(times = cfg.times + (ServiceType.QUARTA to "19:00")), today) }
        val after = repo.current.services.filter { it.type == ServiceType.QUARTA }
        assertEquals("20:15", after[0].time)
        assertTrue(after.drop(1).all { it.time == "19:00" })
    }

    @Test
    fun whatsappMessageAndPhone() {
        assertEquals("5511988887777", WhatsApp.normalizePhone("(11) 98888-7777"))
        assertEquals("5511988887777", WhatsApp.normalizePhone("+55 11 98888-7777"))
        assertEquals(null, WhatsApp.normalizePhone("123"))
        val dir = Files.createTempDirectory("escala").toFile()
        val repo = newRepo(dir)
        repo.update { ScheduleLogic.setChurch(it, ChurchConfig(name = "Igreja Esperança"), LocalDate.of(2026, 12, 1)) }
        repo.updateSilently { ScheduleLogic.ensureMonth(it, dec) }
        val s = repo.current.services.first { it.date == "2026-12-12" && it.type == ServiceType.SABADO_MANHA }
        val msg = WhatsApp.message(repo.current, s, "João")
        assertTrue(msg, msg.contains("Igreja Esperança"))
        assertTrue(msg, msg.contains("12 de dezembro de 2026"))
        assertTrue(msg, msg.contains("09:00"))
        assertNotNull(msg)
    }
}
