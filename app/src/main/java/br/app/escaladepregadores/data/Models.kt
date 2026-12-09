package br.app.escaladepregadores.data

import kotlinx.serialization.Serializable

/** Tipos de culto/programação da agenda. A ordem define a ordem dentro do mesmo dia. */
@Serializable
enum class ServiceType {
    QUARTA,
    SEXTA,
    SABADO_MANHA,
    SABADO_TARDE,
    DOMINGO,

    /** Culto acrescentado por uma programação especial em outro dia (ex.: Semana de oração). */
    ESPECIAL;

    val defaultLabel: String
        get() = when (this) {
            QUARTA -> "Culto de quarta-feira"
            SEXTA -> "Culto de sexta-feira (programação especial)"
            SABADO_MANHA -> "Culto de sábado de manhã"
            SABADO_TARDE -> "Programação de sábado à tarde"
            DOMINGO -> "Culto de domingo"
            ESPECIAL -> "Culto (programação especial)"
        }
}

@Serializable
enum class Status(val label: String) {
    A_DEFINIR("A definir"),
    AGUARDANDO("Aguardando confirmação"),
    CONFIRMADO("Confirmado"),
}

val DEFAULT_TIMES: Map<ServiceType, String> = mapOf(
    ServiceType.QUARTA to "19:30",
    ServiceType.SEXTA to "19:30",
    ServiceType.SABADO_MANHA to "09:00",
    ServiceType.SABADO_TARDE to "15:00",
    ServiceType.DOMINGO to "18:00",
)

@Serializable
data class ChurchConfig(
    val name: String = "",
    /** Nome do arquivo do logotipo dentro da pasta interna do app, ou null. */
    val logoFile: String? = null,
    val times: Map<ServiceType, String> = DEFAULT_TIMES,
) {
    fun timeFor(type: ServiceType): String {
        // Cultos extras usam o mesmo horário das sextas de programação especial.
        val t = if (type == ServiceType.ESPECIAL) ServiceType.SEXTA else type
        return times[t] ?: DEFAULT_TIMES.getValue(t)
    }
}

@Serializable
data class Preacher(
    val id: Long,
    val name: String,
    /** Fica apenas no cadastro interno; nunca é impresso nem compartilhado. */
    val phone: String = "",
)

@Serializable
data class Service(
    val id: Long,
    /** Data ISO (aaaa-mm-dd). */
    val date: String,
    val type: ServiceType,
    /** Horário HH:mm. */
    val time: String,
    /** true quando o horário deste culto foi alterado individualmente. */
    val customTime: Boolean = false,
    /** Título da programação de sábado à tarde (ou rótulo próprio). */
    val title: String = "",
    val preacherId: Long? = null,
    /** Responsável digitado livremente (usado quando não é um pregador cadastrado). */
    val responsibleText: String = "",
    val theme: String = "",
    val status: Status = Status.A_DEFINIR,
    val conferenceId: Long? = null,
)

@Serializable
data class Conference(
    val id: Long,
    val name: String,
)

@Serializable
data class AppData(
    val version: Int = 1,
    val church: ChurchConfig? = null,
    val preachers: List<Preacher> = emptyList(),
    val services: List<Service> = emptyList(),
    val conferences: List<Conference> = emptyList(),
    /** Meses (aaaa-mm) cujos cultos automáticos já foram criados. */
    val generatedMonths: List<String> = emptyList(),
    val nextId: Long = 1,
    /** Momento da última alteração feita pelo organizador (epoch millis). */
    val lastUpdated: Long = 0,
) {
    fun preacher(id: Long?): Preacher? = if (id == null) null else preachers.firstOrNull { it.id == id }
    fun conference(id: Long?): Conference? = if (id == null) null else conferences.firstOrNull { it.id == id }
    fun service(id: Long): Service? = services.firstOrNull { it.id == id }

    /** Nome que aparece na agenda: pregador cadastrado, responsável digitado ou vazio. */
    fun personName(s: Service): String =
        preacher(s.preacherId)?.name ?: s.responsibleText.trim()

    fun label(s: Service): String = when (s.type) {
        ServiceType.SABADO_TARDE -> s.title.ifBlank { "Programação da tarde" }
        ServiceType.SABADO_MANHA -> "Culto da manhã"
        ServiceType.SEXTA -> "Culto"
        else -> "Culto"
    }
}
