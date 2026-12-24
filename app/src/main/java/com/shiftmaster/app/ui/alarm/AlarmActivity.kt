package com.shiftmaster.app.ui.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shiftmaster.app.R
import com.shiftmaster.app.alarm.AlarmPayload
import com.shiftmaster.app.alarm.AlarmService
import com.shiftmaster.app.data.AppSettings
import com.shiftmaster.app.ui.theme.ShiftMasterTheme
import com.shiftmaster.app.util.TimeUtils

/**
 * Pantalla que aparece a pantalla completa cuando suena la alarma, incluso con el dispositivo
 * bloqueado. Permite detener el sonido o posponerlo unos minutos.
 */
class AlarmActivity : ComponentActivity() {

    private var payloadState by mutableStateOf<AlarmPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge()

        val payload = AlarmPayload.fromIntent(intent)
        if (payload == null) {
            finish()
            return
        }
        payloadState = payload

        setContent {
            ShiftMasterTheme(themeMode = AppSettings(this).themeMode) {
                payloadState?.let { current ->
                    AlarmScreen(
                        payload = current,
                        onStop = { dispatch(current, AlarmService.ACTION_STOP) },
                        onSnooze = { dispatch(current, AlarmService.ACTION_SNOOZE) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AlarmPayload.fromIntent(intent)?.let { payloadState = it }
    }

    private fun dispatch(payload: AlarmPayload, action: String) {
        val serviceIntent = AlarmService.newIntent(this, payload).apply { this.action = action }
        runCatching { startService(serviceIntent) }
        finish()
    }

    private fun showOverLockScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }
}

@Composable
private fun AlarmScreen(
    payload: AlarmPayload,
    onStop: () -> Unit,
    onSnooze: () -> Unit,
) {
    val accent = Color(payload.colorArgb)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.Alarm,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(80.dp),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.alarm_ringing),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = payload.shiftName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${TimeUtils.formatMinuteOfDay(payload.startMinute)}–" +
                    TimeUtils.formatMinuteOfDay(payload.endMinute),
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(48.dp))
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(
                    text = stringResource(R.string.alarm_stop),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (payload.snoozeMinutes > 0) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Text(
                        text = stringResource(R.string.alarm_snooze, payload.snoozeMinutes),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
