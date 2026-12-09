package br.app.escaladepregadores

import android.app.Application
import android.content.Context
import br.app.escaladepregadores.data.ScheduleRepository
import java.io.File

class EscalaApp : Application() {
    val repository: ScheduleRepository by lazy { repositoryFor(this) }

    companion object {
        const val DATA_FILE = "escala.json"

        fun repositoryFor(context: Context): ScheduleRepository =
            ScheduleRepository(File(context.filesDir, DATA_FILE))
    }
}
