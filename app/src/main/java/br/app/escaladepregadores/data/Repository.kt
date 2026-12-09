package br.app.escaladepregadores.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Guarda toda a escala em um arquivo JSON interno do aplicativo.
 * Cada alteração é gravada imediatamente (gravação atômica), então fechar o app
 * a qualquer momento não perde dados.
 */
class ScheduleRepository(
    private val file: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppData> = _state.asStateFlow()

    val current: AppData get() = _state.value

    private fun load(): AppData {
        val candidates = listOf(file, File(file.path + ".bak"))
        for (f in candidates) {
            if (!f.exists()) continue
            val parsed = runCatching { json.decodeFromString(AppData.serializer(), f.readText()) }.getOrNull()
            if (parsed != null) return parsed
        }
        return AppData()
    }

    /** Alteração feita pelo organizador: atualiza a data da "última atualização". */
    @Synchronized
    fun update(transform: (AppData) -> AppData) {
        val before = _state.value
        val after = transform(before)
        if (after == before) return
        commit(after.copy(lastUpdated = clock()))
    }

    /** Alteração automática (ex.: criar os cultos de um mês): não muda a data de atualização. */
    @Synchronized
    fun updateSilently(transform: (AppData) -> AppData) {
        val before = _state.value
        val after = transform(before)
        if (after == before) return
        commit(after)
    }

    private fun commit(data: AppData) {
        write(data)
        _state.value = data
    }

    private fun write(data: AppData) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(AppData.serializer(), data))
        if (file.exists()) {
            file.copyTo(File(file.path + ".bak"), overwrite = true)
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}
