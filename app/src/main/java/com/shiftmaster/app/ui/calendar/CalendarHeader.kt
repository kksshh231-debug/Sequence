package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftmaster.app.R
import java.time.LocalDate
import java.time.YearMonth

/** 달력 헤더 한 줄(48dp): 메뉴·연월, 붓·검색·오늘. [paintMode]가 `null`이면 붓을 숨긴다. */
@Composable
internal fun CalendarHeader(
    title: String,
    pickerMonth: YearMonth,
    prevDescription: String,
    nextDescription: String,
    onMenu: () -> Unit,
    onMove: (Long) -> Unit,
    onPickMonth: (YearMonth) -> Unit,
    onSearch: () -> Unit,
    paintMode: Boolean?,
    onTogglePaint: () -> Unit,
    onToday: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp).swipePeriod(onMove).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderButton(stringResource(R.string.header_menu), onMenu) { Icon(Icons.Filled.Menu, null) }
        Box(Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = stringResource(R.string.header_pick_month)) { picking = true }
                    // 화살표가 없으므로 화면 읽기에는 동작으로 제공한다.
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(prevDescription) { onMove(-1); true },
                            CustomAccessibilityAction(nextDescription) { onMove(1); true },
                        )
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Filled.ArrowDropDown, null)
            }
            MonthPicker(picking, pickerMonth, onDismiss = { picking = false }) {
                picking = false
                onPickMonth(it)
            }
        }
        if (paintMode != null) {
            HeaderButton(stringResource(R.string.calendar_paint), onTogglePaint, selected = paintMode) {
                Icon(
                    Icons.Filled.Brush,
                    null,
                    tint = if (paintMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        HeaderButton(stringResource(R.string.search_title), onSearch) { Icon(Icons.Filled.Search, null) }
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
