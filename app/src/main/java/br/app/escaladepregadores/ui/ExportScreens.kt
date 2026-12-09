package br.app.escaladepregadores.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.export.ExportBuilder
import br.app.escaladepregadores.export.ImageRenderer
import br.app.escaladepregadores.export.PdfPreview
import br.app.escaladepregadores.export.SchedulePdfRenderer
import br.app.escaladepregadores.export.Sharing
import br.app.escaladepregadores.export.WeekOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun SharePhotoScreen(data: AppData, month: YearMonth, onBack: () -> Unit) {
    val context = LocalContext.current
    val weeks = remember(month) { ExportBuilder.weeksOf(month) }
    val defaultWeek = remember(month) {
        val today = LocalDate.now()
        weeks.firstOrNull { !today.isBefore(it.start) && !today.isAfter(it.end) } ?: weeks.first()
    }
    var byMonth by remember { mutableStateOf(true) }
    var week by remember { mutableStateOf(defaultWeek) }
    var images by remember { mutableStateOf<List<Bitmap>?>(null) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }

    val schedule = if (byMonth) ExportBuilder.month(data, month) else ExportBuilder.week(data, week)
    val baseName = schedule.periodTitle

    // A agenda da semana pode tocar o mês vizinho: garante que ele exista.
    LaunchedEffect(week, byMonth) {
        if (!byMonth) {
            val app = context.applicationContext as br.app.escaladepregadores.EscalaApp
            app.repository.updateSilently {
                br.app.escaladepregadores.data.ScheduleLogic.ensureRange(it, week.start, week.end)
            }
        }
    }
    LaunchedEffect(schedule) {
        images = null
        val rendered = withContext(Dispatchers.Default) { ImageRenderer(context).render(schedule) }
        files = withContext(Dispatchers.IO) { Sharing.writePngs(context, rendered, baseName) }
        images = rendered
    }

    fun saveNow() {
        val n = runCatching { Sharing.saveToGallery(context, files) }.getOrDefault(0)
        Toast.makeText(
            context,
            if (n > 0) "$n imagem(ns) salva(s) em Imagens/Escala de Pregadores" else "Não foi possível salvar.",
            Toast.LENGTH_LONG,
        ).show()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) saveNow() else Toast.makeText(context, "Permissão negada.", Toast.LENGTH_SHORT).show()
    }

    Scaffold(topBar = { SimpleTopBar("Compartilhar como foto", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = byMonth, onClick = { byMonth = true })
                    Text("Mês inteiro (${Br.monthTitle(month)})", Modifier.clickable { byMonth = true })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !byMonth, onClick = { byMonth = false })
                    Text("Uma semana", Modifier.clickable { byMonth = false })
                }
                if (!byMonth) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        weeks.forEach { w ->
                            FilterChip(
                                selected = w == week,
                                onClick = { week = w },
                                label = { Text("${Br.short(w.start)}–${Br.short(w.end)}") },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = images != null,
                        onClick = { Sharing.shareImages(context, files) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text("Compartilhar", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        enabled = images != null,
                        onClick = {
                            val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                            if (needsPermission) permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else saveNow()
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text("Salvar no celular") }
                }
                images?.let {
                    if (it.size > 1) {
                        Text(
                            "A agenda foi dividida em ${it.size} imagens para ficar legível.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
            Text(
                "Prévia",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            PreviewList(images)
        }
    }
}

@Composable
private fun PreviewList(images: List<Bitmap>?) {
    if (images == null) {
        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        images.forEach { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Prévia da imagem",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().border(BorderStroke(1.dp, Color(0xFFCCCCCC))),
            )
        }
    }
}

@Composable
fun PrintScreen(data: AppData, month: YearMonth, onBack: () -> Unit) {
    val context = LocalContext.current
    val schedule = ExportBuilder.month(data, month)
    val title = schedule.periodTitle
    var pdf by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf<List<Bitmap>?>(null) }

    LaunchedEffect(schedule) {
        pages = null
        val file = File(File(context.cacheDir, "pdf"), Sharing.safeName(title) + ".pdf")
        withContext(Dispatchers.IO) { SchedulePdfRenderer(context).write(schedule, file) }
        pdf = file
        pages = withContext(Dispatchers.IO) { PdfPreview.render(file, 1000) }
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = pdf
        if (uri != null && f != null) {
            val ok = runCatching { Sharing.copyToUri(context, f, uri) }.isSuccess
            Toast.makeText(context, if (ok) "PDF salvo." else "Não foi possível salvar o PDF.", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(topBar = { SimpleTopBar("Imprimir agenda", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Folha A4, preto e branco, pronta para o mural.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = pdf != null,
                        onClick = { pdf?.let { Sharing.print(context, it, title) } },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text("Imprimir", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        enabled = pdf != null,
                        onClick = { saver.launch(Sharing.safeName(title) + ".pdf") },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text("Salvar PDF") }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    enabled = pdf != null,
                    onClick = { pdf?.let { Sharing.sharePdf(context, it) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Enviar PDF (WhatsApp, e-mail…)") }
            }
            Surface(color = Color(0xFFEDEDED), modifier = Modifier.fillMaxSize()) {
                PreviewList(pages)
            }
        }
    }
}
