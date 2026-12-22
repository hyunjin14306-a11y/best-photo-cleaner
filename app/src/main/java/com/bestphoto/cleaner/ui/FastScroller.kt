package com.bestphoto.cleaner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bestphoto.cleaner.data.FastScrollMath
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val TRACK_PAD = 16.dp
private val MIN_THUMB = 44.dp

/**
 * ⚡ v1.8.0 패스트 스크롤바 — LazyColumn 용.
 * 오른쪽 가장자리 36dp 영역을 누르거나 끌면 바로 그 위치로 점프하고,
 * 끄는 동안 손잡이 옆 말풍선에 [labelForIndex] (날짜·섹션 제목)와 `34 / 120` 위치를 띄운다.
 * 목록이 한 화면보다 길 때만 나타난다.
 */
@Composable
internal fun ListFastScroller(
    state: LazyListState,
    labelForIndex: (Int) -> String? = { null },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    FastScrollerCore(
        totalItems = state.layoutInfo.totalItemsCount,
        visibleItems = state.layoutInfo.visibleItemsInfo.size,
        firstVisibleIndex = state.firstVisibleItemIndex,
        labelForIndex = labelForIndex,
        onJump = { idx -> scope.launch { state.scrollToItem(idx) } },
        modifier = modifier
    )
}

/** ⚡ v1.8.0 패스트 스크롤바 — LazyVerticalGrid 용 */
@Composable
internal fun GridFastScroller(
    state: LazyGridState,
    labelForIndex: (Int) -> String? = { null },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    FastScrollerCore(
        totalItems = state.layoutInfo.totalItemsCount,
        visibleItems = state.layoutInfo.visibleItemsInfo.size,
        firstVisibleIndex = state.firstVisibleItemIndex,
        labelForIndex = labelForIndex,
        onJump = { idx -> scope.launch { state.scrollToItem(idx) } },
        modifier = modifier
    )
}

@Composable
private fun FastScrollerCore(
    totalItems: Int,
    visibleItems: Int,
    firstVisibleIndex: Int,
    labelForIndex: (Int) -> String?,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!FastScrollMath.isScrollable(totalItems, visibleItems)) return
    val density = LocalDensity.current
    var heightPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    val padPx = with(density) { TRACK_PAD.roundToPx() }
    val minThumbPx = with(density) { MIN_THUMB.roundToPx() }.toFloat()
    val trackH = (heightPx - padPx * 2).coerceAtLeast(1).toFloat()
    val idx = if (dragging && dragIndex >= 0) dragIndex.coerceIn(0, totalItems - 1)
    else firstVisibleIndex.coerceIn(0, totalItems - 1)
    val thumbPx = FastScrollMath.thumbLengthPx(trackH, visibleItems, totalItems, minThumbPx)
    val frac = if (dragging && dragIndex >= 0) FastScrollMath.fraction(dragIndex, totalItems)
    else FastScrollMath.fraction(idx, totalItems)
    val thumbTop = FastScrollMath.thumbTopPx(trackH, thumbPx, frac)
    val bubble = FastScrollMath.bubbleLabel(labelForIndex(idx), idx, totalItems)
    val halfBubble = with(density) { 22.dp.toPx() }
    val bubbleTop = (padPx + thumbTop + thumbPx / 2f - halfBubble)
        .coerceIn(0f, (heightPx - halfBubble * 2).coerceAtLeast(0f))
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(36.dp)
            .onSizeChanged { heightPx = it.height }
            .pointerInput(totalItems, heightPx) {
                if (heightPx <= 0) return@pointerInput
                val top = TRACK_PAD.toPx()
                val usable = (heightPx - top * 2).coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = FastScrollMath.indexAt(down.position.y, top, usable, totalItems)
                    dragging = true
                    dragIndex = start
                    onJump(start)
                    down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            ch.consume()
                            break
                        }
                        val next = FastScrollMath.indexAt(ch.position.y, top, usable, totalItems)
                        if (next != dragIndex) {
                            dragIndex = next
                            onJump(next)
                        }
                        ch.consume()
                    }
                    dragging = false
                }
            }
    ) {
        // 가는 트랙
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .width(3.dp)
                .fillMaxHeight()
                .padding(vertical = TRACK_PAD)
                .clip(RoundedCornerShape(999.dp))
                .background(onSurface.copy(alpha = 0.10f))
        )
        // 손잡이 (터치 영역은 위 36dp, 보이는 막대는 7dp)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 4.dp)
                .offset { IntOffset(0, (padPx + thumbTop).roundToInt()) }
                .width(7.dp)
                .height(with(density) { thumbPx.toDp() })
                .clip(RoundedCornerShape(999.dp))
                .background(primary.copy(alpha = if (dragging) 0.95f else 0.55f))
        )
        // 드래그 중 위치 말풍선 (날짜·섹션 라벨 + 34 / 120)
        if (dragging) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xE620232B),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 18.dp)
                    .offset { IntOffset(0, bubbleTop.roundToInt()) }
                    .widthIn(max = 220.dp)
            ) {
                Text(
                    bubble,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
