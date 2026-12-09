package br.app.escaladepregadores.export

import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.data.ScheduleLogic
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

data class ExportLine(
    val serviceId: Long,
    val time: String,
    val label: String,
    val person: String,
    val theme: String,
    val conference: String?,
)

data class ExportDay(
    val date: LocalDate,
    val weekday: String,
    val title: String,
    val lines: List<ExportLine>,
)

/** Visão única da escala usada pela foto e pelo PDF: ambos saem do mesmo dado salvo. */
data class ExportSchedule(
    val churchName: String,
    val periodTitle: String,
    val days: List<ExportDay>,
    val lastUpdated: Long,
    val logoFile: String?,
)

data class WeekOption(val start: LocalDate, val end: LocalDate) {
    val title: String get() = "Semana de ${Br.short(start)} a ${Br.short(end)}"
}

object ExportBuilder {

    const val NO_PERSON = "A definir"

    fun build(data: AppData, from: LocalDate, to: LocalDate, periodTitle: String): ExportSchedule {
        val services = ScheduleLogic.servicesBetween(data, from, to)
        val days = services.groupBy { it.date }.toSortedMap().map { (iso, list) ->
            val d = LocalDate.parse(iso)
            ExportDay(
                date = d,
                weekday = Br.weekday(d.dayOfWeek),
                title = Br.fullDay(d),
                lines = list.map { s ->
                    ExportLine(
                        serviceId = s.id,
                        time = s.time,
                        label = data.label(s),
                        person = data.personName(s).ifBlank { NO_PERSON },
                        theme = s.theme.trim(),
                        conference = data.conference(s.conferenceId)?.name,
                    )
                },
            )
        }
        return ExportSchedule(
            churchName = data.church?.name?.ifBlank { null } ?: "Nossa igreja",
            periodTitle = periodTitle,
            days = days,
            lastUpdated = data.lastUpdated,
            logoFile = data.church?.logoFile,
        )
    }

    fun month(data: AppData, ym: YearMonth): ExportSchedule =
        build(data, ym.atDay(1), ym.atEndOfMonth(), "Escala de " + Br.monthTitle(ym))

    fun week(data: AppData, w: WeekOption): ExportSchedule =
        build(data, w.start, w.end, "Escala da " + w.title.replaceFirstChar { it.lowercase() })

    /** Semanas de segunda a domingo que tocam o mês. */
    fun weeksOf(ym: YearMonth): List<WeekOption> {
        val result = mutableListOf<WeekOption>()
        var start = ym.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        while (!start.isAfter(ym.atEndOfMonth())) {
            result += WeekOption(start, start.plusDays(6))
            start = start.plusWeeks(1)
        }
        return result
    }
}
