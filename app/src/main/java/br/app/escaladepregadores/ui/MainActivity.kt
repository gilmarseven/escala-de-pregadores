package br.app.escaladepregadores.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import br.app.escaladepregadores.EscalaApp
import br.app.escaladepregadores.data.ScheduleLogic
import br.app.escaladepregadores.data.ScheduleRepository
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as EscalaApp).repository
        setContent {
            EscalaTheme { AppRoot(repo) }
        }
    }
}

val Navy = Color(0xFF1F3A5F)
val Gold = Color(0xFFE8A33D)

@Composable
fun EscalaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Navy,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDCE6F3),
            onPrimaryContainer = Color(0xFF0E2340),
            secondary = Color(0xFF8A5A12),
            secondaryContainer = Color(0xFFFBE7C6),
            onSecondaryContainer = Color(0xFF3A2500),
            background = Color(0xFFF8F7F4),
            surface = Color(0xFFF8F7F4),
            surfaceVariant = Color(0xFFE8ECF1),
        ),
        content = content,
    )
}

sealed interface Screen {
    data object Schedule : Screen
    data object Preachers : Screen
    data object Settings : Screen
    data class EditService(val id: Long) : Screen
    data object AddConference : Screen
    data object SharePhoto : Screen
    data object Print : Screen
}

@Composable
fun AppRoot(repo: ScheduleRepository) {
    val data by repo.state.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.Schedule) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }

    LaunchedEffect(month) {
        repo.updateSilently { ScheduleLogic.ensureMonth(it, month) }
    }

    if (data.church == null) {
        SettingsScreen(repo = repo, data = data, firstRun = true, onDone = { screen = Screen.Schedule })
        return
    }

    BackHandler(enabled = screen != Screen.Schedule) { screen = Screen.Schedule }

    when (val s = screen) {
        Screen.Schedule -> ScheduleScreen(
            repo = repo,
            data = data,
            month = month,
            onMonthChange = { month = it },
            navigate = { screen = it },
        )
        Screen.Preachers -> PreachersScreen(repo, data, onBack = { screen = Screen.Schedule })
        Screen.Settings -> SettingsScreen(repo, data, firstRun = false, onDone = { screen = Screen.Schedule })
        is Screen.EditService -> ServiceEditorScreen(repo, data, s.id, onBack = { screen = Screen.Schedule })
        Screen.AddConference -> AddConferenceScreen(repo, data, month, onBack = { screen = Screen.Schedule })
        Screen.SharePhoto -> SharePhotoScreen(data, month, onBack = { screen = Screen.Schedule })
        Screen.Print -> PrintScreen(data, month, onBack = { screen = Screen.Schedule })
    }
}
