package br.app.escaladepregadores.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Item que pode fazer parte de uma programação especial (culto existente ou dia em que um culto será acrescentado). */
data class ConferenceCandidate(
    val date: LocalDate,
    val type: ServiceType,
    val existingServiceId: Long?,
    val time: String,
    val description: String,
    val alreadyInConferenceName: String?,
)

/**
 * Regras da agenda. Todas as funções são puras: recebem o estado e devolvem o novo estado.
 */
object ScheduleLogic {

    private val typeOrder = ServiceType.entries.associateWith { it.ordinal }

    fun sorted(list: List<Service>): List<Service> =
        list.sortedWith(compareBy<Service>({ it.date }, { typeOrder[it.type] }, { it.time }, { it.id }))

    fun date(s: Service): LocalDate = LocalDate.parse(s.date)

    // ---------------------------------------------------------------- meses

    /**
     * Cria os cultos automáticos do mês (quartas, sábados de manhã e domingos).
     * Pode ser chamada quantas vezes quiser: não duplica nada.
     */
    fun ensureMonth(data: AppData, ym: YearMonth): AppData {
        val key = ym.toString()
        if (key in data.generatedMonths) return data
        val church = data.church ?: ChurchConfig()
        var nextId = data.nextId
        val existing = data.services.map { it.date to it.type }.toHashSet()
        val created = mutableListOf<Service>()
        for (day in 1..ym.lengthOfMonth()) {
            val d = ym.atDay(day)
            val type = when (d.dayOfWeek) {
                DayOfWeek.WEDNESDAY -> ServiceType.QUARTA
                DayOfWeek.SATURDAY -> ServiceType.SABADO_MANHA
                DayOfWeek.SUNDAY -> ServiceType.DOMINGO
                else -> null
            } ?: continue
            if ((d.toString() to type) in existing) continue
            created += Service(id = nextId++, date = d.toString(), type = type, time = church.timeFor(type))
        }
        return data.copy(
            services = sorted(data.services + created),
            generatedMonths = data.generatedMonths + key,
            nextId = nextId,
        )
    }

    fun ensureRange(data: AppData, from: LocalDate, to: LocalDate): AppData {
        var d = data
        var ym = YearMonth.from(from)
        val last = YearMonth.from(to)
        while (!ym.isAfter(last)) {
            d = ensureMonth(d, ym)
            ym = ym.plusMonths(1)
        }
        return d
    }

    fun servicesBetween(data: AppData, from: LocalDate, to: LocalDate): List<Service> {
        val a = from.toString()
        val b = to.toString()
        return sorted(data.services.filter { it.date >= a && it.date <= b })
    }

    fun servicesOfMonth(data: AppData, ym: YearMonth): List<Service> =
        servicesBetween(data, ym.atDay(1), ym.atEndOfMonth())

    fun nextService(data: AppData, now: LocalDateTime): Service? =
        sorted(data.services).firstOrNull { s ->
            val t = runCatching { LocalTime.parse(s.time) }.getOrDefault(LocalTime.MIDNIGHT)
            !LocalDateTime.of(date(s), t).isBefore(now.minusHours(2))
        }

    // ---------------------------------------------------------------- igreja

    fun setChurch(data: AppData, church: ChurchConfig, today: LocalDate): AppData {
        val old = data.church
        val todayIso = today.toString()
        val services = data.services.map { s ->
            val newTime = church.timeFor(s.type)
            if (!s.customTime && (old == null || (s.date >= todayIso && old.timeFor(s.type) != newTime))) {
                s.copy(time = newTime)
            } else s
        }
        return data.copy(church = church, services = services)
    }

    // ---------------------------------------------------------------- cultos

    fun updateService(data: AppData, service: Service): AppData =
        data.copy(services = sorted(data.services.map { if (it.id == service.id) service else it }))

    fun setServiceTime(data: AppData, id: Long, time: String): AppData {
        val s = data.service(id) ?: return data
        val default = (data.church ?: ChurchConfig()).timeFor(s.type)
        return updateService(data, s.copy(time = time, customTime = time != default))
    }

    fun addAfternoon(
        data: AppData,
        date: LocalDate,
        title: String,
        time: String,
        preacherId: Long?,
        responsibleText: String,
    ): AppData {
        require(date.dayOfWeek == DayOfWeek.SATURDAY) { "Programação da tarde só existe aos sábados" }
        if (data.services.any { it.date == date.toString() && it.type == ServiceType.SABADO_TARDE }) return data
        val s = Service(
            id = data.nextId,
            date = date.toString(),
            type = ServiceType.SABADO_TARDE,
            time = time,
            customTime = time != (data.church ?: ChurchConfig()).timeFor(ServiceType.SABADO_TARDE),
            title = title.trim(),
            preacherId = preacherId,
            responsibleText = responsibleText.trim(),
            status = if (preacherId != null || responsibleText.isNotBlank()) Status.AGUARDANDO else Status.A_DEFINIR,
        )
        return data.copy(services = sorted(data.services + s), nextId = data.nextId + 1)
    }

    /** Só programações opcionais (sábado à tarde e sexta de conferência) podem ser removidas. */
    fun removeService(data: AppData, id: Long): AppData {
        val s = data.service(id) ?: return data
        if (s.type !in setOf(ServiceType.SABADO_TARDE, ServiceType.SEXTA, ServiceType.ESPECIAL)) return data
        return data.copy(services = data.services.filterNot { it.id == id })
    }

    // ---------------------------------------------------------------- conferências

    fun conferenceCandidates(data: AppData, from: LocalDate, to: LocalDate): List<ConferenceCandidate> {
        val result = mutableListOf<ConferenceCandidate>()
        val church = data.church ?: ChurchConfig()
        val existing = servicesBetween(data, from, to)
        var d = from
        while (!d.isAfter(to)) {
            val iso = d.toString()
            if (existing.none { it.date == iso }) {
                val t = extraTypeFor(d)
                result += ConferenceCandidate(
                    date = d, type = t, existingServiceId = null,
                    time = church.timeFor(t),
                    description = "Acrescentar culto neste dia",
                    alreadyInConferenceName = null,
                )
            }
            existing.filter { it.date == iso }.forEach { s ->
                result += ConferenceCandidate(
                    date = d, type = s.type, existingServiceId = s.id, time = s.time,
                    description = data.label(s),
                    alreadyInConferenceName = data.conference(s.conferenceId)?.name,
                )
            }
            d = d.plusDays(1)
        }
        return result
    }

    /**
     * Cria a conferência. [newFridays] são sextas em que um culto será acrescentado;
     * [linkServiceIds] são cultos já existentes que passam a fazer parte dela.
     */
    fun extraTypeFor(d: LocalDate): ServiceType =
        if (d.dayOfWeek == DayOfWeek.FRIDAY) ServiceType.SEXTA else ServiceType.ESPECIAL

    fun addConference(
        data: AppData,
        name: String,
        newDays: List<LocalDate>,
        linkServiceIds: List<Long>,
    ): AppData {
        val church = data.church ?: ChurchConfig()
        var nextId = data.nextId
        val confId = nextId++
        val conf = Conference(confId, name.trim().ifBlank { "Programação especial" })
        val toLink = linkServiceIds.toHashSet()
        val services = data.services.map { if (it.id in toLink) it.copy(conferenceId = confId) else it }.toMutableList()
        for (f in newDays.distinct()) {
            val type = extraTypeFor(f)
            val idx = services.indexOfFirst { it.date == f.toString() && it.type == type }
            if (idx >= 0) {
                services[idx] = services[idx].copy(conferenceId = confId)
            } else {
                services += Service(
                    id = nextId++, date = f.toString(), type = type,
                    time = church.timeFor(type), conferenceId = confId,
                )
            }
        }
        return data.copy(
            services = sorted(services),
            conferences = data.conferences + conf,
            nextId = nextId,
        )
    }

    fun renameConference(data: AppData, id: Long, name: String): AppData =
        data.copy(conferences = data.conferences.map { if (it.id == id) it.copy(name = name.trim()) else it })

    /** Remove a programação especial: os cultos acrescentados por ela saem da agenda; os demais ficam. */
    fun deleteConference(data: AppData, id: Long): AppData {
        val services = data.services
            .filterNot { it.conferenceId == id && (it.type == ServiceType.SEXTA || it.type == ServiceType.ESPECIAL) }
            .map { if (it.conferenceId == id) it.copy(conferenceId = null) else it }
        return data.copy(services = services, conferences = data.conferences.filterNot { it.id == id })
    }

    // ---------------------------------------------------------------- pregadores

    fun addPreacher(data: AppData, name: String, phone: String): Pair<AppData, Long> {
        val p = Preacher(data.nextId, name.trim(), phone.trim())
        return data.copy(preachers = (data.preachers + p).sortedBy { it.name.lowercase() }, nextId = data.nextId + 1) to p.id
    }

    fun updatePreacher(data: AppData, p: Preacher): AppData =
        data.copy(preachers = data.preachers.map { if (it.id == p.id) p.copy(name = p.name.trim(), phone = p.phone.trim()) else it }
            .sortedBy { it.name.lowercase() })

    fun deletePreacher(data: AppData, id: Long): AppData = data.copy(
        preachers = data.preachers.filterNot { it.id == id },
        services = data.services.map {
            if (it.preacherId == id) it.copy(preacherId = null, status = Status.A_DEFINIR) else it
        },
    )

    /** Troca o pregador; se a pessoa mudou, a confirmação anterior deixa de valer. */
    fun assignPreacher(data: AppData, serviceId: Long, preacherId: Long?): AppData {
        val s = data.service(serviceId) ?: return data
        if (s.preacherId == preacherId) return data
        val status = when {
            preacherId == null && s.responsibleText.isBlank() -> Status.A_DEFINIR
            preacherId == null -> s.status
            else -> Status.AGUARDANDO
        }
        return updateService(data, s.copy(preacherId = preacherId, status = status))
    }
}
