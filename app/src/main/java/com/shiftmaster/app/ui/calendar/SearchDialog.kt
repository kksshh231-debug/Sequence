package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shiftmaster.app.R
import com.shiftmaster.app.calendar.SearchHit
import com.shiftmaster.app.util.TimeUtils
import java.time.LocalDate

/** 개인 일정과 외부 캘린더 일정 검색. 결과를 누르면 그 날짜로 간다. */
@Composable
fun SearchDialog(
    query: String,
    hits: List<SearchHit>,
    onQueryChange: (String) -> Unit,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (query.isNotBlank() && hits.isEmpty()) {
                    Text(stringResource(R.string.search_empty), style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(hits) { hit ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(hit.date) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(8.dp).background(
                                    hit.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
                                    CircleShape,
                                ),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(hit.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    listOfNotNull("${hit.date.year}. ${TimeUtils.formatDayMonth(hit.date)}", hit.detail)
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
