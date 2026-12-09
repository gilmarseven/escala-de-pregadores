package br.app.escaladepregadores.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.data.ConferenceCandidate
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

private fun key(c: ConferenceCandidate) = "${c.date}|${c.type}|${c.existingServiceId}"

/** Sugestão pronta: nome, dia em que começa, quantos dias dura e se já marca os cultos extras. */
private data class Preset(
    val name: String,
    val startDay: DayOfWeek,
    val days: Long,
    val markNewDays: Boolean,
)

private val PRESETS = listOf(
    Preset("Conferência", DayOfWeek.FRIDAY, 3, true),
    Preset("Sábado jovem", DayOfWeek.SATURDAY, 1, false),
    Preset("Sábado da família", DayOfWeek.SATURDAY, 1, false),
    Preset("Domingo de recolta", DayOfWeek.SUNDAY, 1, false),
    Preset("Semana de oração", DayOfWeek.SATURDAY, 8, true),
)

/** Primeiro dia [dow] a partir de hoje (se o mês exibido é o atual) ou do início do mês. */
private fun firstDay(month: YearMonth, dow: DayOfWeek): LocalDate {
    val today = LocalDate.now()
    val base = if (YearMonth.from(today) == month) today else month.atDay(1)
    val d = base.with(TemporalAdjusters.nextOrSame(dow))
    return if (YearMonth.from(d) == month) d else month.atDay(1).with(TemporalAdjusters.nextOrSame(dow))
}

@Composable
fun AddConferenceScreen(repo: ScheduleRepository, data: AppData, month: YearMonth, onBack: () -> Unit) {
    val initialStart = remember { firstDay(month, DayOfWeek.FRIDAY) }
    var name by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialStart.plusDays(2)) }
    var markNewDays by remember { mutableStateOf(true) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    // true = desmarcado pelo usuário; false = marcado pelo usuário; ausente = padrão
    val overrides = remember { mutableStateMapOf<String, Boolean>() }

    // Nomes já usados antes também viram sugestões ("e outros que podem surgir").
    val usedNames = data.conferences.map { it.name }.filter { n -> PRESETS.none { it.name.equals(n, true) } }.distinct()

    LaunchedEffect(start, end) {
        repo.updateSilently { ScheduleLogic.ensureRange(it, start, end) }
    }
    val candidates = ScheduleLogic.conferenceCandidates(data, start, end)
    fun defaultChecked(c: ConferenceCandidate) = when {
        c.alreadyInConferenceName != null -> false
        c.existingServiceId == null -> markNewDays || c.date.dayOfWeek == DayOfWeek.FRIDAY && start != end
        else -> true
    }
    fun isChecked(c: ConferenceCandidate) = overrides[key(c)]?.not() ?: defaultChecked(c)
    val selected = candidates.filter { isChecked(it) }

    fun applyPreset(p: Preset) {
        name = p.name
        val s = firstDay(month, p.startDay)
        start = s
        end = s.plusDays(p.days - 1)
        markNewDays = p.markNewDays
        overrides.clear()
    }

    Scaffold(topBar = { SimpleTopBar("Programação especial", onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text("Escolha uma sugestão ou digite outro nome", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PRESETS.forEach { p ->
                        FilterChip(selected = name == p.name, onClick = { applyPreset(p) }, label = { Text(p.name) })
                    }
                    usedNames.forEach { n ->
                        FilterChip(selected = name == n, onClick = { name = n }, label = { Text(n) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nome (ex.: Sábado jovem, Semana de oração)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text("Dias", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { pickStart = true }, modifier = Modifier.weight(1f)) {
                        Text("De " + Br.weekday(start.dayOfWeek).take(3).lowercase() + " " + Br.short(start))
                    }
                    OutlinedButton(onClick = { pickEnd = true }, modifier = Modifier.weight(1f)) {
                        Text("Até " + Br.weekday(end.dayOfWeek).take(3).lowercase() + " " + Br.short(end))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Marque os cultos que fazem parte da programação. Nos dias sem culto (ex.: sexta ou as noites " +
                        "da Semana de oração), marque \"Acrescentar culto\" para incluir um culto extra. " +
                        "A programação de sábado à tarde continua opcional.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (candidates.isEmpty()) {
                item { Text("Nenhum dia nesse período.", style = MaterialTheme.typography.bodyLarge) }
            }
            items(candidates, key = { key(it) }) { c ->
                val checked = isChecked(c)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { overrides[key(c)] = checked },
                ) {
                    Checkbox(checked = checked, onCheckedChange = { overrides[key(c)] = !it })
                    Column {
                        Text(Br.fullDay(c.date) + " — " + c.time, fontWeight = FontWeight.SemiBold)
                        Text(
                            c.description + (c.alreadyInConferenceName?.let { " (já está em \"$it\")" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = name.isNotBlank() && selected.isNotEmpty(),
                    onClick = {
                        val newDays = selected.filter { it.existingServiceId == null }.map { it.date }
                        val links = selected.mapNotNull { it.existingServiceId }
                        repo.update { ScheduleLogic.addConference(it, name, newDays, links) }
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Salvar programação especial") }
            }
        }
    }

    if (pickStart) {
        DatePickDialog(start, onDismiss = { pickStart = false }) {
            pickStart = false
            start = it
            if (end.isBefore(it)) end = it
            if (end.isAfter(it.plusDays(30))) end = it
        }
    }
    if (pickEnd) {
        DatePickDialog(end, onDismiss = { pickEnd = false }) {
            pickEnd = false
            end = if (it.isBefore(start)) start else if (it.isAfter(start.plusDays(30))) start.plusDays(30) else it
        }
    }
}
