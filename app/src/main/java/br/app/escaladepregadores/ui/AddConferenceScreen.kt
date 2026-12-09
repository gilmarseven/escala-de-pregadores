package br.app.escaladepregadores.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import br.app.escaladepregadores.data.ServiceType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

private fun key(c: ConferenceCandidate) = "${c.date}|${c.type}|${c.existingServiceId}"

@Composable
fun AddConferenceScreen(repo: ScheduleRepository, data: AppData, month: YearMonth, onBack: () -> Unit) {
    val initialStart = remember {
        val today = LocalDate.now()
        val base = if (YearMonth.from(today) == month) today else month.atDay(1)
        val friday = base.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
        if (YearMonth.from(friday) == month) friday
        else month.atDay(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
    }
    var name by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialStart.plusDays(2)) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    val unchecked = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(start, end) {
        repo.updateSilently { ScheduleLogic.ensureRange(it, start, end) }
    }
    val candidates = ScheduleLogic.conferenceCandidates(data, start, end)
    fun isChecked(c: ConferenceCandidate) = unchecked[key(c)] != true && (c.alreadyInConferenceName == null || unchecked[key(c)] == false)
    val selected = candidates.filter { isChecked(it) }

    Scaffold(topBar = { SimpleTopBar("Adicionar conferência", onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nome da conferência") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text("Dias da conferência", style = MaterialTheme.typography.titleSmall)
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
                    "Marque os cultos que fazem parte da conferência. A sexta-feira é acrescentada à agenda; " +
                        "sábado e domingo usam os cultos que já existem. A programação de sábado à tarde continua opcional.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (candidates.isEmpty()) {
                item { Text("Nenhum culto nesse período.", style = MaterialTheme.typography.bodyLarge) }
            }
            items(candidates, key = { key(it) }) { c ->
                val checked = isChecked(c)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { unchecked[key(c)] = checked },
                ) {
                    Checkbox(checked = checked, onCheckedChange = { unchecked[key(c)] = !it })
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
                        val fridays = selected.filter { it.existingServiceId == null && it.type == ServiceType.SEXTA }.map { it.date }
                        val links = selected.mapNotNull { it.existingServiceId }
                        repo.update { ScheduleLogic.addConference(it, name, fridays, links) }
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Salvar conferência") }
            }
        }
    }

    if (pickStart) {
        DatePickDialog(start, onDismiss = { pickStart = false }) {
            pickStart = false
            start = it
            if (end.isBefore(it)) end = it
            if (end.isAfter(it.plusDays(30))) end = it.plusDays(2)
        }
    }
    if (pickEnd) {
        DatePickDialog(end, onDismiss = { pickEnd = false }) {
            pickEnd = false
            end = if (it.isBefore(start)) start else if (it.isAfter(start.plusDays(30))) start.plusDays(30) else it
        }
    }
}
