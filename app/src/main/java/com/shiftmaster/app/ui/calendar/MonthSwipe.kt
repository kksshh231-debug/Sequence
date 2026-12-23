package com.shiftmaster.app.ui.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** 좌우로 밀어 이전(-1)·다음(+1) 기간으로. 손가락을 따라 움직이고 새 화면이 반대쪽에서 들어온다. */
@Composable
internal fun Modifier.swipePeriod(onMove: (Long) -> Unit): Modifier {
    val move by rememberUpdatedState(onMove)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    return this
        .pointerInput(Unit) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragCancel = { scope.launch { offset.animateTo(0f) } },
                onDragEnd = {
                    val step = when {
                        total <= -56.dp.toPx() -> 1L
                        total >= 56.dp.toPx() -> -1L
                        else -> 0L
                    }
                    scope.launch {
                        if (step != 0L) {
                            move(step)
                            offset.snapTo(size.width * 0.25f * step)
                        }
                        offset.animateTo(0f)
                    }
                },
            ) { change, amount ->
                change.consume()
                total += amount
                scope.launch { offset.snapTo(total * 0.5f) }
            }
        }
        .graphicsLayer { translationX = offset.value }
}
