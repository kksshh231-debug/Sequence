package com.shiftmaster.app.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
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
            com.shiftmaster.app.ui.theme.ShiftMasterTheme {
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

private data class Tab(val route: String, val labelRes: Int, val icon: ImageVector)

private val TABS = listOf(
    Tab(Route.CALENDAR, R.string.nav_calendar, Icons.Filled.CalendarMonth),
    Tab(Route.SHIFTS, R.string.nav_shifts, Icons.Filled.WorkHistory),
    Tab(Route.SETTINGS, R.string.nav_settings, Icons.Filled.Settings),
)

@Composable
private fun ShiftMasterRoot(viewModel: ShiftMasterViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TABS.any { it.route == currentRoute }

    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val link by viewModel.calendarLink.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        // 편집 화면이 덮고 있을 때는 뒤 화면을 화면 읽기에서도 감춘다.
        modifier = if (editor != null) Modifier.clearAndSetSemantics {} else Modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Route.CALENDAR,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Route.CALENDAR) {
                WeekCalendarScreen(viewModel = viewModel)
            }
            composable(Route.SHIFTS) {
                ShiftListScreen(
                    viewModel = viewModel,
                    onNewShift = { navController.navigate(Route.editor(0L)) },
                    onEditShift = { shiftId -> navController.navigate(Route.editor(shiftId)) },
                )
            }
            composable(Route.SETTINGS) {
                SettingsScreen(viewModel = viewModel)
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

    // Scaffold 바깥이라 하단 탭까지 덮고, 인셋은 편집 화면이 직접 적용한다.
    editor?.let { state ->
        key(state.event, state.systemEventId) {
            EventEditor(
                state = state,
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
