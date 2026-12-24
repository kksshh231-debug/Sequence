package com.shiftmaster.app.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.shiftmaster.app.R
import com.shiftmaster.app.ui.calendar.EventEditor
import com.shiftmaster.app.ui.calendar.WeekCalendarScreen
import com.shiftmaster.app.ui.components.hasNotificationPermission
import com.shiftmaster.app.ui.settings.SettingsScreen
import com.shiftmaster.app.ui.shifts.ShiftEditorScreen
import com.shiftmaster.app.ui.shifts.ShiftListScreen

class MainActivity : ComponentActivity() {

    private val viewModel: ShiftMasterViewModel by viewModels()

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* el usuario decide */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            com.shiftmaster.app.ui.theme.ShiftMasterTheme(themeMode = themeMode) {
                ShiftMasterRoot(viewModel)
            }
        }
        requestNotificationPermissionIfNeeded()
    }

    /**
     * En Android 13+ las notificaciones requieren permiso explícito. Sin él la alarma seguiría
     * sonando, pero no habría aviso visible, por lo que se solicita al abrir la aplicación.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission()
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** Rutas de navegación de la aplicación. */
object Route {
    const val CALENDAR = "calendar"
    const val SHIFTS = "shifts"
    const val SETTINGS = "settings"
    const val EDITOR = "shift_editor"

    fun editor(shiftId: Long): String = "$EDITOR/$shiftId"
}

@Composable
private fun ShiftMasterRoot(viewModel: ShiftMasterViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val titleHistory by viewModel.titleHistory.collectAsStateWithLifecycle()
    val link by viewModel.calendarLink.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        // 편집 화면이 덮고 있을 때는 뒤 화면을 화면 읽기에서도 감춘다.
        modifier = if (editor != null) Modifier.clearAndSetSemantics {} else Modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Route.CALENDAR,
            // 안쪽 화면이 시스템 바 여백을 한 번 더 넣지 않게 소비 처리한다.
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            composable(Route.CALENDAR) {
                WeekCalendarScreen(
                    viewModel = viewModel,
                    onOpenShifts = { navController.navigate(Route.SHIFTS) { launchSingleTop = true } },
                    onOpenSettings = { navController.navigate(Route.SETTINGS) { launchSingleTop = true } },
                )
            }
            composable(Route.SHIFTS) {
                ShiftListScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack(Route.CALENDAR, false) },
                    onNewShift = { navController.navigate(Route.editor(0L)) },
                    onEditShift = { shiftId -> navController.navigate(Route.editor(shiftId)) },
                )
            }
            composable(Route.SETTINGS) {
                SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack(Route.CALENDAR, false) })
            }
            composable(
                route = "${Route.EDITOR}/{shiftId}",
                arguments = listOf(navArgument("shiftId") { type = NavType.LongType }),
            ) { entry ->
                ShiftEditorScreen(
                    shiftId = entry.arguments?.getLong("shiftId") ?: 0L,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }

    // Scaffold 바깥이라 화면 전체를 덮고, 인셋은 편집 화면이 직접 적용한다.
    editor?.let { state ->
        key(state.event, state.systemEventId) {
            EventEditor(
                state = state,
                titleHistory = titleHistory,
                calendars = link.calendars.filter { it.writable && !it.isShiftCalendar },
                canReadCalendars = link.canRead,
                onCalendarsGranted = viewModel::refreshCalendars,
                onDismiss = viewModel::closeEditor,
                onSave = viewModel::saveEditor,
                onDelete = viewModel::deleteEditor,
            )
        }
    }
    }
}
