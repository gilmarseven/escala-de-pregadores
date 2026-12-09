package br.app.escaladepregadores.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.data.Preacher
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import java.time.LocalDate

@Composable
fun PreachersScreen(repo: ScheduleRepository, data: AppData, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<Preacher?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Preacher?>(null) }
    val today = LocalDate.now().toString()

    Scaffold(
        topBar = { SimpleTopBar("Pregadores", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Novo pregador") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
        ) {
            if (data.preachers.isEmpty()) {
                item {
                    Text(
                        "Nenhum pregador cadastrado. Toque em \"Novo pregador\" para começar.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            items(data.preachers, key = { it.id }) { p ->
                val upcoming = data.services
                    .filter { it.preacherId == p.id && it.date >= today }
                    .sortedBy { it.date }
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                ) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                p.phone.ifBlank { "Sem telefone" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (upcoming.isNotEmpty()) {
                                Text(
                                    "Próximas: " + upcoming.take(3).joinToString { Br.short(LocalDate.parse(it.date)) },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        IconButton(onClick = { editing = p }) { Icon(Icons.Filled.Edit, contentDescription = "Editar") }
                        IconButton(onClick = { deleting = p }) { Icon(Icons.Filled.Delete, contentDescription = "Excluir") }
                    }
                }
            }
        }
    }

    if (creating) {
        PreacherFormDialog(null, onDismiss = { creating = false }) { n, ph ->
            creating = false
            repo.update { ScheduleLogic.addPreacher(it, n, ph).first }
        }
    }
    editing?.let { p ->
        PreacherFormDialog(p, onDismiss = { editing = null }) { n, ph ->
            editing = null
            repo.update { ScheduleLogic.updatePreacher(it, p.copy(name = n, phone = ph)) }
        }
    }
    deleting?.let { p ->
        ConfirmDialog(
            title = "Excluir ${p.name}?",
            text = "Os cultos em que ${p.name} estava escalado ficam sem pregador (a definir).",
            confirm = "Excluir",
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                repo.update { ScheduleLogic.deletePreacher(it, p.id) }
            },
        )
    }
}
