package br.app.escaladepregadores.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.data.ChurchConfig
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import br.app.escaladepregadores.data.ServiceType
import br.app.escaladepregadores.data.Status
import br.app.escaladepregadores.export.WhatsApp
import java.time.LocalDate

/** Edição de um culto. Toda alteração é salva na hora. */
@Composable
fun ServiceEditorScreen(repo: ScheduleRepository, data: AppData, serviceId: Long, onBack: () -> Unit) {
    val s = data.service(serviceId)
    LaunchedEffect(s == null) { if (s == null) onBack() }
    if (s == null) return

    val context = LocalContext.current
    val date = LocalDate.parse(s.date)
    val preacher = data.preacher(s.preacherId)
    val isAfternoon = s.type == ServiceType.SABADO_TARDE
    val removable = s.type == ServiceType.SABADO_TARDE || s.type == ServiceType.SEXTA || s.type == ServiceType.ESPECIAL
    val defaultTime = (data.church ?: ChurchConfig()).timeFor(s.type)

    var pickPreacher by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var theme by remember(serviceId) { mutableStateOf(s.theme) }
    var title by remember(serviceId) { mutableStateOf(s.title) }
    var responsible by remember(serviceId) { mutableStateOf(s.responsibleText) }

    fun save(transform: (br.app.escaladepregadores.data.Service) -> br.app.escaladepregadores.data.Service) {
        repo.update { d -> d.service(serviceId)?.let { ScheduleLogic.updateService(d, transform(it)) } ?: d }
    }

    Scaffold(topBar = {
        SimpleTopBar(title = if (isAfternoon) "Programação da tarde" else "Culto", onBack = onBack) {
            TextButton(onClick = onBack) { Text("Concluído", color = Color.White) }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(Br.fullDay(date) + " de " + date.year, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(data.label(s), style = MaterialTheme.typography.bodyLarge)
                data.conference(s.conferenceId)?.let {
                    Text("Programação especial: ${it.name}", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Medium)
                }
            }

            if (isAfternoon) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { v -> title = v; save { it.copy(title = v) } },
                    label = { Text("Título da programação") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }

            // Horário
            Column {
                Text("Horário", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.time, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = { pickTime = true }) { Text("Alterar só este") }
                    if (s.customTime) {
                        TextButton(onClick = { repo.update { ScheduleLogic.setServiceTime(it, serviceId, defaultTime) } }) {
                            Text("Voltar ao padrão ($defaultTime)")
                        }
                    }
                }
                if (s.customTime) {
                    Text(
                        "Horário diferente do habitual. Os outros cultos não mudam.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            HorizontalDivider()

            // Pregador
            Column {
                Text(if (isAfternoon) "Responsável" else "Pregador", style = MaterialTheme.typography.labelLarge)
                Text(
                    preacher?.name ?: responsible.ifBlank { "Nenhum escolhido" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { pickPreacher = true }) {
                    Text(if (preacher == null) "Escolher pregador" else "Trocar pregador")
                }
                if (isAfternoon && preacher == null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = responsible,
                        onValueChange = { v ->
                            responsible = v
                            save {
                                it.copy(
                                    responsibleText = v,
                                    status = if (v.isBlank()) Status.A_DEFINIR else if (it.status == Status.A_DEFINIR) Status.AGUARDANDO else it.status,
                                )
                            }
                        },
                        label = { Text("Ou digite o responsável") },
                        placeholder = { Text("Ex.: Ministério de jovens") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    )
                }
                if (preacher != null && preacher.phone.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val intent = WhatsApp.inviteIntent(preacher.phone, WhatsApp.message(data, s, preacher.name))
                            if (intent == null) {
                                Toast.makeText(context, "Telefone inválido. Confira o cadastro do pregador.", Toast.LENGTH_LONG).show()
                            } else {
                                try {
                                    context.startActivity(intent)
                                    if (s.status == Status.A_DEFINIR) save { it.copy(status = Status.AGUARDANDO) }
                                } catch (e: ActivityNotFoundException) {
                                    Toast.makeText(context, "Não foi possível abrir o WhatsApp.", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E8E4E)),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Convidar pelo WhatsApp")
                    }
                    Text(
                        "Abre a mensagem pronta para você revisar e enviar.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            OutlinedTextField(
                value = theme,
                onValueChange = { v -> theme = v; save { it.copy(theme = v) } },
                label = { Text("Tema (opcional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider()

            Column {
                Text("Situação", style = MaterialTheme.typography.labelLarge)
                Status.entries.forEach { st ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { save { it.copy(status = st) } },
                    ) {
                        RadioButton(selected = s.status == st, onClick = { save { it.copy(status = st) } })
                        Text(st.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (removable) {
                HorizontalDivider()
                TextButton(onClick = { confirmRemove = true }) {
                    Text(
                        if (isAfternoon) "Remover programação da tarde" else "Remover este culto",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (pickPreacher) {
        PreacherPickerDialog(
            preachers = data.preachers,
            selectedId = s.preacherId,
            onDismiss = { pickPreacher = false },
            onPick = { id ->
                pickPreacher = false
                repo.update { ScheduleLogic.assignPreacher(it, serviceId, id) }
            },
            onCreate = { name, phone ->
                pickPreacher = false
                repo.update { d ->
                    val (d2, id) = ScheduleLogic.addPreacher(d, name, phone)
                    ScheduleLogic.assignPreacher(d2, serviceId, id)
                }
            },
        )
    }
    if (pickTime) {
        TimePickDialog("Horário deste culto", s.time, onDismiss = { pickTime = false }) { t ->
            pickTime = false
            repo.update { ScheduleLogic.setServiceTime(it, serviceId, t) }
        }
    }
    if (confirmRemove) {
        ConfirmDialog(
            title = "Remover?",
            text = "Esta programação sai da agenda, da foto e do PDF.",
            confirm = "Remover",
            onDismiss = { confirmRemove = false },
            onConfirm = {
                confirmRemove = false
                repo.update { ScheduleLogic.removeService(it, serviceId) }
                onBack()
            },
        )
    }
}
