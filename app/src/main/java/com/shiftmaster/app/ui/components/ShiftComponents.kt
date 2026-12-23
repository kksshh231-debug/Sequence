package com.shiftmaster.app.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shiftmaster.app.R
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.alarm.AlarmScheduler
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.util.TimeUtils

/** Punto de color identificativo de un turno. */
@Composable
fun ShiftColorDot(colorArgb: Int, size: Dp = 12.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(Color(colorArgb), CircleShape),
    )
}

/**
 * Etiqueta compacta que representa un turno asignado a un día: color, nombre, horario,
 * indicador de alarma e indicador de repetición semanal.
 */
@Composable
fun ShiftChip(
    shift: ShiftType?,
    assignment: ShiftAssignment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showWeekdayHeader: Boolean = false,
    alarmAllowed: Boolean = true,
) {
    val accent = Color(shift?.colorArgb ?: 0xFF64748B.toInt())
    val background = if (accent.luminance() > 0.6f) {
        accent.copy(alpha = 0.28f)
    } else {
        accent.copy(alpha = 0.16f)
    }
    val startMinute = shift?.let { AlarmPlanner.effectiveStartMinute(it, assignment) }
    val endMinute = shift?.let { AlarmPlanner.effectiveEndMinute(it, assignment) }
    val alarmOn = shift != null && alarmAllowed && AlarmPlanner.producesAlarm(shift, assignment)

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = background,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShiftColorDot(colorArgb = shift?.colorArgb ?: 0xFF64748B.toInt(), size = 8.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                text = shift?.name ?: stringResource(R.string.unknown_shift),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (showWeekdayHeader && assignment.patternId != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Repeat,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
            }
            if (alarmOn) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Alarm,
                    contentDescription = stringResource(R.string.editor_alarm_section),
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
            }
            if (startMinute != null && endMinute != null && shift?.isRest != true) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${TimeUtils.formatMinuteOfDay(startMinute)}–${TimeUtils.formatMinuteOfDay(endMinute)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Diálogo de selección de hora basado en el selector de Material 3. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    title: String,
    initialMinuteOfDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinuteOfDay / 60).coerceIn(0, 23),
        initialMinute = (initialMinuteOfDay % 60).coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** Cabecera de sección reutilizable en los ajustes y en el editor. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

/** Fila con etiqueta a la izquierda y contenido a la derecha. */
@Composable
fun LabeledRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        content()
    }
}

/** `true` si la app puede programar alarmas exactas (se revalida al volver del sistema). */
@Composable
fun rememberExactAlarmAllowed(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(AlarmScheduler(context).canScheduleExactAlarms()) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = AlarmScheduler(context).canScheduleExactAlarms()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return allowed
}

/** `true` si la app tiene concedido el permiso de notificaciones. */
@Composable
fun rememberNotificationAllowed(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(context.hasNotificationPermission()) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = context.hasNotificationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return allowed
}

/** Lanzador del permiso de notificaciones (solo tiene efecto en Android 13 o superior). */
@Composable
fun rememberNotificationPermissionRequester(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> onResult(granted) }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onResult(true)
        }
    }
}

/** Comprueba el permiso de notificaciones sin depender de la versión de Android. */
fun Context.hasNotificationPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
