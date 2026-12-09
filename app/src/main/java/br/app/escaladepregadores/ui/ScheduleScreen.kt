package br.app.escaladepregadores.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.data.ChurchConfig
import br.app.escaladepregadores.data.Conference
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import br.app.escaladepregadores.data.Service
import br.app.escaladepregadores.data.ServiceType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

@Composable
fun ScheduleScreen(
    repo: ScheduleRepository,
    data: AppData,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    navigate: (Screen) -> Unit,
) {
    val services = ScheduleLogic.servicesOfMonth(data, month)
    val days = services.groupBy { it.date }.toSortedMap().map { LocalDate.parse(it.key) to it.value }
    val next = remember(data) { ScheduleLogic.nextService(data, LocalDateTime.now()) }
    val monthConfs = services.mapNotNull { data.conference(it.conferenceId) }.distinct()

    var afternoonFor by remember { mutableStateOf<LocalDate?>(null) }
    var manageConf by remember { mutableStateOf<Conference?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(month, next?.id) {
        val idx = days.indexOfFirst { (_, list) -> list.any { it.id == next?.id } }
        if (idx > 0) listState.scrollToItem(idx)
    }

    Scaffold(
        topBar = {
            SimpleTopBar(
                title = data.church?.name?.ifBlank { null } ?: "Escala de Pregadores",
                onBack = null,
            ) {
                IconButton(onClick = { navigate(Screen.Preachers) }) {
                    Icon(Icons.Filled.Person, contentDescription = "Pregadores")
                }
                IconButton(onClick = { navigate(Screen.Settings) }) {
                    Icon(Icons.Filled.Settings, contentDescription = "Configurações da igreja")
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    MonthBar(month, onMonthChange)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { navigate(Screen.SharePhoto) },
                            modifier = Modifier.weight(1f).height(56.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Compartilhar\ncomo foto", textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { navigate(Screen.Print) },
                            modifier = Modifier.weight(1f).height(56.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF2B1B00)),
                        ) {
                            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Imprimir\nagenda", textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { navigate(Screen.AddConference) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Adicionar programação especial")
                    }
                    monthConfs.forEach { c ->
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().clickable { manageConf = c },
                        ) {
                            Text(
                                "★ ${c.name}  (tocar para editar)",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
        HorizontalDivider()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
        ) {
            if (days.isEmpty()) {
                item {
                    Text(
                        "Carregando o mês…",
                        modifier = Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(days, key = { it.first.toString() }) { (date, list) ->
                DayGroup(
                    data = data,
                    date = date,
                    services = list,
                    nextId = next?.id,
                    onOpen = { navigate(Screen.EditService(it.id)) },
                    onAddAfternoon = { afternoonFor = date },
                )
            }
        }
        }
    }

    afternoonFor?.let { date ->
        AddAfternoonDialog(
            date = date,
            defaultTime = (data.church ?: ChurchConfig()).timeFor(ServiceType.SABADO_TARDE),
            onDismiss = { afternoonFor = null },
            onCreate = { title, time ->
                afternoonFor = null
                repo.update { ScheduleLogic.addAfternoon(it, date, title, time, null, "") }
                val created = repo.current.services.firstOrNull {
                    it.date == date.toString() && it.type == ServiceType.SABADO_TARDE
                }
                if (created != null) navigate(Screen.EditService(created.id))
            },
        )
    }

    manageConf?.let { conf ->
        ManageConferenceDialog(
            conference = conf,
            onDismiss = { manageConf = null },
            onRename = { name ->
                manageConf = null
                repo.update { ScheduleLogic.renameConference(it, conf.id, name) }
            },
            onDelete = {
                manageConf = null
                repo.update { ScheduleLogic.deleteConference(it, conf.id) }
            },
        )
    }
}

@Composable
private fun MonthBar(month: YearMonth, onMonthChange: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mês anterior")
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f).clickable { onMonthChange(YearMonth.now()) },
        ) {
            Text(Br.monthTitle(month), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (month != YearMonth.now()) {
                Text("tocar para voltar ao mês atual", style = MaterialTheme.typography.labelSmall)
            }
        }
        IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo mês")
        }
    }
}

@Composable
private fun DayGroup(
    data: AppData,
    date: LocalDate,
    services: List<Service>,
    nextId: Long?,
    onOpen: (Service) -> Unit,
    onAddAfternoon: () -> Unit,
) {
    val isToday = date == LocalDate.now()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            Br.fullDay(date) + if (isToday) "  •  hoje" else "",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        services.forEach { s ->
            ServiceCard(data, s, highlight = s.id == nextId, onClick = { onOpen(s) })
            Spacer(Modifier.height(6.dp))
        }
        if (date.dayOfWeek == DayOfWeek.SATURDAY && services.none { it.type == ServiceType.SABADO_TARDE }) {
            TextButton(onClick = onAddAfternoon) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Adicionar programação à tarde")
            }
        }
    }
}

@Composable
private fun ServiceCard(data: AppData, s: Service, highlight: Boolean, onClick: () -> Unit) {
    val person = data.personName(s)
    val conf = data.conference(s.conferenceId)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer else Color.White,
        ),
        border = if (highlight) BorderStroke(2.dp, Navy) else BorderStroke(1.dp, Color(0xFFE1E5EA)),
    ) {
        Column(Modifier.padding(14.dp)) {
            if (highlight) {
                Text(
                    "PRÓXIMO CULTO",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Navy,
                )
                Spacer(Modifier.height(4.dp))
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    s.time + if (s.customTime) "*" else "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(78.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(data.label(s), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        person.ifBlank { "Sem pregador — tocar para escolher" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (person.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (person.isBlank()) Color(0xFF8A94A0) else Color(0xFF16202C),
                    )
                    if (s.theme.isNotBlank()) {
                        Text("Tema: ${s.theme}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (conf != null) {
                        Text(
                            "★ ${conf.name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    StatusBadge(s.status)
                }
            }
        }
    }
}

@Composable
private fun AddAfternoonDialog(
    date: LocalDate,
    defaultTime: String,
    onDismiss: () -> Unit,
    onCreate: (title: String, time: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf(defaultTime) }
    var pickTime by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Programação à tarde") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Br.fullDay(date), fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Título") }, placeholder = { Text("Ex.: Culto jovem") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { pickTime = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Horário: $time")
                }
                Text(
                    "Depois de criar, escolha o responsável.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = { onCreate(title, time) }) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
    if (pickTime) {
        TimePickDialog("Horário da tarde", time, onDismiss = { pickTime = false }) {
            time = it
            pickTime = false
        }
    }
}

@Composable
private fun ManageConferenceDialog(
    conference: Conference,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(conference.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Excluir programação especial?",
            text = "Os cultos acrescentados por ela (ex.: sexta-feira) saem da agenda. Os cultos habituais continuam, apenas sem o nome da programação.",
            confirm = "Excluir",
            onDismiss = { confirmDelete = false },
            onConfirm = onDelete,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Programação especial") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Nome") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Excluir programação especial", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onRename(name) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
