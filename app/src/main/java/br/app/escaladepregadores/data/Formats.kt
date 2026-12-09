package br.app.escaladepregadores.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Formatação em português do Brasil, sem depender dos dados de localidade do aparelho. */
object Br {
    private val MONTHS = listOf(
        "janeiro", "fevereiro", "março", "abril", "maio", "junho",
        "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
    )

    fun weekday(d: DayOfWeek): String = when (d) {
        DayOfWeek.MONDAY -> "Segunda-feira"
        DayOfWeek.TUESDAY -> "Terça-feira"
        DayOfWeek.WEDNESDAY -> "Quarta-feira"
        DayOfWeek.THURSDAY -> "Quinta-feira"
        DayOfWeek.FRIDAY -> "Sexta-feira"
        DayOfWeek.SATURDAY -> "Sábado"
        DayOfWeek.SUNDAY -> "Domingo"
    }

    fun monthName(month: Int): String = MONTHS[month - 1]

    fun monthTitle(ym: YearMonth): String =
        monthName(ym.monthValue).replaceFirstChar { it.uppercase() } + " de " + ym.year

    /** "12 de dezembro" */
    fun dayMonth(d: LocalDate): String = "${d.dayOfMonth} de ${monthName(d.monthValue)}"

    /** "Sábado, 12 de dezembro" */
    fun fullDay(d: LocalDate): String = weekday(d.dayOfWeek) + ", " + dayMonth(d)

    /** "12/12" */
    fun short(d: LocalDate): String = "%02d/%02d".format(d.dayOfMonth, d.monthValue)

    /** "12/12/2026" */
    fun numeric(d: LocalDate): String = "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)

    fun timestamp(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val dt = Instant.ofEpochMilli(millis).atZone(zone)
        return numeric(dt.toLocalDate()) + " às " + "%02d:%02d".format(dt.hour, dt.minute)
    }

    /** Converte "9:5", "09h05", "0905" etc. em "09:05"; retorna null se inválido. */
    fun normalizeTime(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val (h, m) = when {
            raw.contains(':') || raw.contains('h', ignoreCase = true) -> {
                val parts = raw.split(':', 'h', 'H').map { p -> p.filter { it.isDigit() } }
                (parts.getOrNull(0)?.toIntOrNull() ?: return null) to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
            }
            digits.length in 1..2 -> digits.toInt() to 0
            digits.length in 3..4 -> digits.dropLast(2).toInt() to digits.takeLast(2).toInt()
            else -> return null
        }
        if (h !in 0..23 || m !in 0..59) return null
        return "%02d:%02d".format(h, m)
    }
}
