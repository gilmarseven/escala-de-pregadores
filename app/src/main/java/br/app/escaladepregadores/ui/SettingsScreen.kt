package br.app.escaladepregadores.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.ChurchConfig
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import br.app.escaladepregadores.data.ServiceType
import br.app.escaladepregadores.export.LogoLoader
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

private val timeRows = listOf(
    ServiceType.QUARTA to "Quarta-feira",
    ServiceType.SABADO_MANHA to "Sábado de manhã",
    ServiceType.SABADO_TARDE to "Sábado à tarde (programação)",
    ServiceType.DOMINGO to "Domingo",
    ServiceType.SEXTA to "Cultos extras (sexta e outros dias de programação especial)",
)

@Composable
fun SettingsScreen(repo: ScheduleRepository, data: AppData, firstRun: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val current = data.church ?: ChurchConfig()
    var name by remember { mutableStateOf(current.name) }
    var logoFile by remember { mutableStateOf(current.logoFile) }
    var times by remember { mutableStateOf(current.times) }
    var editingTime by remember { mutableStateOf<ServiceType?>(null) }
    val logo = remember(logoFile) { LogoLoader.load(context, logoFile, 300) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val saved = importLogo(context, uri)
            if (saved != null) logoFile = saved
            else Toast.makeText(context, "Não foi possível abrir a imagem.", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(topBar = {
        SimpleTopBar(if (firstRun) "Bem-vindo!" else "Configurações da igreja", if (firstRun) null else onDone)
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (firstRun) {
                Text(
                    "Vamos configurar a escala de pregadores da sua igreja. Você pode mudar tudo depois.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Nome da igreja") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Logotipo (opcional)", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE8ECF1)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (logo != null) {
                        Image(logo.asImageBitmap(), contentDescription = "Logotipo", contentScale = ContentScale.Fit, modifier = Modifier.size(76.dp))
                    } else {
                        Text("sem logo", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(if (logo == null) "Escolher imagem" else "Trocar imagem") }
                    if (logo != null) {
                        TextButton(onClick = { logoFile = null }) { Text("Remover logotipo") }
                    }
                }
            }

            HorizontalDivider()
            Text("Horários habituais dos cultos", style = MaterialTheme.typography.titleSmall)
            Text(
                "Ao mudar um horário aqui, os próximos cultos desse dia são atualizados. " +
                    "Cultos com horário alterado individualmente não mudam.",
                style = MaterialTheme.typography.bodySmall,
            )
            timeRows.forEach { (type, label) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(onClick = { editingTime = type }) {
                        Text(times[type] ?: current.timeFor(type), fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val old = current.logoFile
                    val cfg = ChurchConfig(name = name.trim(), logoFile = logoFile, times = times)
                    repo.update { ScheduleLogic.setChurch(it, cfg, LocalDate.now()) }
                    if (old != null && old != logoFile) File(context.filesDir, old).delete()
                    onDone()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (firstRun) "Começar" else "Salvar") }
        }
    }

    editingTime?.let { type ->
        TimePickDialog(
            title = timeRows.first { it.first == type }.second,
            initial = times[type] ?: current.timeFor(type),
            onDismiss = { editingTime = null },
        ) { t ->
            times = times + (type to t)
            editingTime = null
        }
    }
}

/** Copia a imagem escolhida para a pasta interna (reduzida), para funcionar offline. */
private fun importLogo(context: Context, uri: Uri): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 600 && bounds.outHeight / (sample * 2) >= 600) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val name = "logo_${System.currentTimeMillis()}.png"
    FileOutputStream(File(context.filesDir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    name
}.getOrNull()
