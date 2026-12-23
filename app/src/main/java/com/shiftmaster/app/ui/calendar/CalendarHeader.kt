package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftmaster.app.R
import com.shiftmaster.app.ui.CalendarViewMode
import java.time.LocalDate
import java.time.YearMonth

/** 달력 첫 줄(48dp): 이전·다음과 연월, 검색·붓·오늘·더보기. [paintMode]가 `null`이면 붓을 숨긴다. */
@Composable
internal fun CalendarHeader(
    title: String,
    pickerMonth: YearMonth,
    prevDescription: String,
    nextDescription: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPickMonth: (YearMonth) -> Unit,
    onSearch: () -> Unit,
    paintMode: Boolean?,
    onTogglePaint: () -> Unit,
    onToday: () -> Unit,
    onPresets: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderButton(prevDescription, onPrevious, size = 32) { Icon(Icons.Filled.ChevronLeft, null) }
        Box {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = stringResource(R.string.header_pick_month)) { picking = true }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            MonthPicker(picking, pickerMonth, onDismiss = { picking = false }) {
                picking = false
                onPickMonth(it)
            }
        }
        HeaderButton(nextDescription, onNext, size = 32) { Icon(Icons.Filled.ChevronRight, null) }
        Spacer(Modifier.weight(1f))
        HeaderButton(stringResource(R.string.search_title), onSearch) { Icon(Icons.Filled.Search, null) }
        if (paintMode != null) {
            HeaderButton(stringResource(R.string.calendar_paint), onTogglePaint, selected = paintMode) {
                Icon(
                    Icons.Filled.Brush,
                    null,
                    tint = if (paintMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        HeaderButton(stringResource(R.string.calendar_today), onToday) {
            Box(
                Modifier
                    .size(22.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(LocalDate.now().dayOfMonth.toString(), fontSize = 11.sp, lineHeight = 12.sp)
            }
        }
        Box {
            HeaderButton(stringResource(R.string.header_more), { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.preset_title)) },
                    onClick = {
                        menu = false
                        onPresets()
                    },
                )
            }
        }
    }
}

@Composable
private fun HeaderButton(
    description: String,
    onClick: () -> Unit,
    size: Int = 40,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 제목을 눌렀을 때의 연·월 선택. */
@Composable
private fun MonthPicker(expanded: Boolean, current: YearMonth, onDismiss: () -> Unit, onPick: (YearMonth) -> Unit) {
    var year by remember(expanded) { mutableStateOf(current.year) }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderButton(stringResource(R.string.calendar_prev_year), { year-- }) {
                    Icon(Icons.Filled.ChevronLeft, null)
                }
                Text(year.toString(), style = MaterialTheme.typography.titleMedium)
                HeaderButton(stringResource(R.string.calendar_next_year), { year++ }) {
                    Icon(Icons.Filled.ChevronRight, null)
                }
            }
            (1..12).chunked(4).forEach { row ->
                Row {
                    row.forEach { month ->
                        val isCurrent = year == current.year && month == current.monthValue
                        Box(
                            Modifier
                                .width(48.dp)
                                .height(40.dp)
                                .clip(CircleShape)
                                .clickable { onPick(YearMonth.of(year, month)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.calendar_mini_month, month),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 둘째 줄(28dp): 주·월·연 작은 칩과 근무 시간 합계. */
@Composable
internal fun ViewModeRow(
    viewMode: CalendarViewMode,
    onViewModeChange: (CalendarViewMode) -> Unit,
    total: String,
    totalDescription: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(
            CalendarViewMode.WEEK to R.string.calendar_view_week,
            CalendarViewMode.MONTH to R.string.calendar_view_month,
            CalendarViewMode.YEAR to R.string.calendar_view_year,
        ).forEach { (mode, label) ->
            val active = mode == viewMode
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .clickable(role = Role.Tab) { onViewModeChange(mode) }
                    .semantics { selected = active }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = total,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { contentDescription = totalDescription },
        )
    }
}
