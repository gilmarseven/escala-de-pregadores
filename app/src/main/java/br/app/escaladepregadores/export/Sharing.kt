package br.app.escaladepregadores.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import br.app.escaladepregadores.data.AppData
import br.app.escaladepregadores.data.Br
import br.app.escaladepregadores.data.Service
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.time.LocalDate

object Sharing {

    private fun authority(context: Context) = context.packageName + ".fileprovider"

    fun safeName(text: String): String =
        text.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().replace(Regex("\\s+"), " ").ifBlank { "Escala" }

    /** Grava as imagens em cache para compartilhar; devolve os arquivos gerados. */
    fun writePngs(context: Context, bitmaps: List<Bitmap>, baseName: String): List<File> {
        val dir = File(context.cacheDir, "compartilhar").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val name = safeName(baseName)
        return bitmaps.mapIndexed { i, b ->
            val f = File(dir, if (bitmaps.size == 1) "$name.png" else "$name - parte ${i + 1}.png")
            FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f
        }
    }

    fun shareImages(context: Context, files: List<File>) {
        if (files.isEmpty()) return
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, authority(context), it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.type = "image/png"
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val clip = ClipData.newRawUri(null, uris[0])
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        intent.clipData = clip
        context.startActivity(Intent.createChooser(intent, "Compartilhar escala").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Salva na galeria (Imagens/Escala de Pregadores). Retorna quantas imagens foram salvas. */
    fun saveToGallery(context: Context, files: List<File>): Int {
        var saved = 0
        for (f in files) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, f.nameWithoutExtension + " " + System.currentTimeMillis() + ".png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Escala de Pregadores")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: continue
                context.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                saved++
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Escala de Pregadores")
                dir.mkdirs()
                val target = File(dir, f.nameWithoutExtension + " " + System.currentTimeMillis() + ".png")
                f.copyTo(target, overwrite = true)
                MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("image/png"), null)
                saved++
            }
        }
        return saved
    }

    fun copyToUri(context: Context, file: File, uri: Uri) {
        context.contentResolver.openOutputStream(uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    fun sharePdf(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, authority(context), file)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(intent, "Enviar PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Abre o sistema de impressão do Android com o PDF já gerado. */
    fun print(context: Context, file: File, jobName: String) {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled(); return
                }
                val info = PrintDocumentInfo.Builder(safeName(jobName) + ".pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, newAttributes != oldAttributes)
            }

            override fun onWrite(
                pages: Array<out PageRange>?, destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?, callback: WriteResultCallback,
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()
        pm.print(jobName, adapter, attrs)
    }
}

object WhatsApp {

    /** Deixa só dígitos e acrescenta o código do Brasil (55) quando o número é nacional. */
    fun normalizePhone(raw: String): String? {
        var d = raw.filter { it.isDigit() }
        if (raw.trim().startsWith("+")) return d.takeIf { it.length >= 8 }
        d = d.trimStart('0')
        return when {
            d.length == 10 || d.length == 11 -> "55$d"
            d.length >= 12 -> d
            else -> null
        }
    }

    fun message(data: AppData, s: Service, preacherName: String): String {
        val church = data.church?.name?.ifBlank { null } ?: "nossa igreja"
        val d = LocalDate.parse(s.date)
        val what = data.label(s).lowercase()
        val conf = data.conference(s.conferenceId)?.name?.let { " (conferência \"$it\")" } ?: ""
        val theme = if (s.theme.isNotBlank()) "\nTema sugerido: ${s.theme.trim()}" else ""
        return "Olá, $preacherName! A paz do Senhor.\n" +
            "Gostaríamos de convidar você para pregar na $church, no $what$conf de " +
            "${Br.weekday(d.dayOfWeek).lowercase()}, ${Br.dayMonth(d)} de ${d.year}, às ${s.time}.$theme\n" +
            "Podemos contar com você? Por favor, confirme quando puder. Deus abençoe!"
    }

    fun inviteIntent(phone: String, text: String): Intent? {
        val n = normalizePhone(phone) ?: return null
        val url = "https://wa.me/$n?text=" + URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        return Intent(Intent.ACTION_VIEW, Uri.parse(url))
    }
}
