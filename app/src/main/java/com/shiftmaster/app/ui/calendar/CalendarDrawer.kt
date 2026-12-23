package com.shiftmaster.app.ui.calendar

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiftmaster.app.R
import com.shiftmaster.app.ui.CalendarLink
import com.shiftmaster.app.ui.CalendarViewMode

/** `≡`로 여는 왼쪽 서랍: 설정, 합계, 보기 전환, 근무 도구, 표시할 캘린더. */
@Composable
internal fun CalendarDrawer(
    total: String,
    viewMode: CalendarViewMode,
    onViewMode: (CalendarViewMode) -> Unit,
    onSettings: () -> Unit,
    onShifts: () -> Unit,
    onPresets: () -> Unit,
    showPersonal: Boolean,
    onShowPersonal: (Boolean) -> Unit,
    link: CalendarLink,
    onToggleCalendar: (Long, Boolean) -> Unit,
    onPermissionResult: (Boolean) -> Unit,
) {
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        onPermissionResult,
    )
    ModalDrawerSheet(
        modifier = Modifier.width(300.dp),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = total,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, stringResource(R.string.nav_settings))
                }
            }
            listOf(
                CalendarViewMode.YEAR to R.string.drawer_year,
                CalendarViewMode.MONTH to R.string.drawer_month,
                CalendarViewMode.WEEK to R.string.drawer_week,
            ).forEach { (mode, label) ->
                val active = mode == viewMode
                DrawerRow(
                    modifier = Modifier
                        .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .selectable(selected = active, role = Role.Tab) { onViewMode(mode) },
                ) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            DrawerRow(Modifier.clickable(onClick = onShifts)) { Text(stringResource(R.string.nav_shifts)) }
            DrawerRow(Modifier.clickable(onClick = onPresets)) { Text(stringResource(R.string.preset_title)) }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            CalendarCheck(
                name = stringResource(R.string.drawer_personal),
                account = null,
                color = MaterialTheme.colorScheme.primary,
                checked = showPersonal,
                onChange = onShowPersonal,
            )
            if (link.canRead) {
                link.calendars.forEach { calendar ->
                    CalendarCheck(
                        name = calendar.displayName,
                        account = calendar.accountName,
                        color = Color(calendar.color),
                        checked = link.enabled && calendar.id in link.selected,
                        onChange = { onToggleCalendar(calendar.id, it) },
                    )
                }
            } else {
                DrawerRow(Modifier.clickable { permission.launch(Manifest.permission.READ_CALENDAR) }) {
                    Text(stringResource(R.string.drawer_link), color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerRow(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(modifier)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) { content() }
}

/** 캘린더 색의 원형 체크. */
@Composable
private fun CalendarCheck(name: String, account: String?, color: Color, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .background(if (checked) color else Color.Transparent, CircleShape)
                .border(2.dp, color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                val mark = if (color.luminance() > 0.5f) Color.Black else Color.White
                Icon(Icons.Filled.Check, null, tint = mark, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (account != null && account != name) {
                Text(
                    account,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
