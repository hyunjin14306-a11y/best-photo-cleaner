package com.bestphoto.cleaner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
private val BUBBLE_HALF = 30.dp

/**
 * ⚡ v1.8.0 패스트 스크롤바 (v1.8.3 길게 누르기 가드) — LazyColumn 용.
 *
 * v1.8.3 변경:
 *  - 목록 오른쪽 가장자리 **14dp 띠**를 **380ms 이상 길게 누르고**(손가락이 터치 슬롭 안) 있을 때만 활성화한다.
 *    짧게 탭하거나 누르다 옆으로 살짝 밀면 아무것도 소비하지 않고 끝난다 — 버튼 탭을 가로채지 않는다.
 *  - 활성화되면 햅틱([HapticFeedbackType.LongPress]) + 손잡이 굵어짐·진한 색·안내 말풍선(`길게 누르기 활성화 — 위아래로 끌어 이동`).
 *  - 히트 띠가 36dp → 14dp로 좁아져 `정리`/`남김` 버튼(가장자리에서 16dp 이상 안쪽)과 겹치지 않는다.
 *  - 목록이 한 화면보다 길 때만 나타난다.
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

/** ⚡ v1.8.0 패스트 스크롤바 (v1.8.3 길게 누르기 가드) — LazyVerticalGrid 용 */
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
    val haptic = LocalHapticFeedback.current
    var heightPx by remember { mutableIntStateOf(0) }
    // armed = 길게 눌러 활성화된 상태(손을 떼면 false)
    var armed by remember { mutableStateOf(false) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    val padPx = with(density) { TRACK_PAD.roundToPx() }
    val minThumbPx = with(density) { MIN_THUMB.roundToPx() }.toFloat()
    val trackH = (heightPx - padPx * 2).coerceAtLeast(1).toFloat()
    val idx = if (armed && dragIndex >= 0) dragIndex.coerceIn(0, totalItems - 1)
    else firstVisibleIndex.coerceIn(0, totalItems - 1)
    val thumbPx = FastScrollMath.thumbLengthPx(trackH, visibleItems, totalItems, minThumbPx)
    val frac = if (armed && dragIndex >= 0) FastScrollMath.fraction(dragIndex, totalItems)
    else FastScrollMath.fraction(idx, totalItems)
    val thumbTop = FastScrollMath.thumbTopPx(trackH, thumbPx, frac)
    val bubble = FastScrollMath.bubbleLabel(labelForIndex(idx), idx, totalItems)
    val halfBubble = with(density) { BUBBLE_HALF.toPx() }
    val bubbleTop = (padPx + thumbTop + thumbPx / 2f - halfBubble)
        .coerceIn(0f, (heightPx - halfBubble * 2).coerceAtLeast(0f))
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val thumbW = FastScrollMath.thumbWidthDp(armed).dp

    // 루트는 전체 폭이지만 pointerInput 이 없다 → 터치를 가로채지 않고, 오른쪽 가장자리 14dp 띠만 터치를 받는다.
    // (덕분에 말풍선도 14dp 상자에 갇히지 않고 왼쪽으로 넓게 펼쳐진다.)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .onSizeChanged { heightPx = it.height }
    ) {
        // ── 터치 전용: 오른쪽 가장자리 히트 띠 (v1.8.3: 14dp + 길게 누르기 380ms) ──
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(FastScrollMath.EDGE_HIT_DP.dp)
                .pointerInput(totalItems, heightPx) {
                    if (heightPx <= 0) return@pointerInput
                    val top = TRACK_PAD.toPx()
                    val usable = (heightPx - top * 2).coerceAtLeast(1f)
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // ① 길게 누르기 전 — 이 시간 안에 손을 떼거나 슬롭을 넘게 움직이면 활성화하지 않고 끝낸다.
                        //    (짧은 탭·살짝 밀림은 아무것도 소비하지 않는다)
                        //    withTimeoutOrNull: 시간이 다 되면 null(→ 활성화), 그 전에 손을 떼거나 움직이면 true(→ 취소)
                        val canceledEarly = withTimeoutOrNull(FastScrollMath.LONG_PRESS_MS) {
                            var canceled = false
                            while (!canceled) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                if (ch == null || !ch.pressed ||
                                    (ch.position - down.position).getDistance() > slop
                                ) canceled = true
                            }
                            true
                        }
                        if (canceledEarly != null) return@awaitEachGesture
                        // ② 길게 누르기 성공 — 햅틱 + 손잡이 강조 + 말풍선, 누른 위치로 이동
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val start = FastScrollMath.indexAt(down.position.y, top, usable, totalItems)
                        armed = true
                        dragIndex = start
                        onJump(start)
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                ch.consume()
                                if (!ch.pressed) break
                                val next = FastScrollMath.indexAt(ch.position.y, top, usable, totalItems)
                                if (next != dragIndex) {
                                    dragIndex = next
                                    onJump(next)
                                }
                            }
                        } finally {
                            armed = false
                            dragIndex = -1
                        }
                    }
                }
        )
        // 가는 트랙 (시각 전용)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 5.dp)
                .width(3.dp)
                .fillMaxHeight()
                .padding(vertical = TRACK_PAD)
                .clip(RoundedCornerShape(999.dp))
                .background(onSurface.copy(alpha = if (armed) 0.24f else 0.10f))
        )
        // 손잡이 (시각 전용, 터치는 위 14dp 띠) — 활성화되면 11dp로 굵어지고 진해지며 흰 테두리가 생긴다
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 3.dp)
                .offset { IntOffset(0, (padPx + thumbTop).roundToInt()) }
                .width(thumbW)
                .height(with(density) { thumbPx.toDp() })
                .clip(RoundedCornerShape(999.dp))
                .background(if (armed) primary else primary.copy(alpha = 0.55f))
                .then(
                    if (armed) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(999.dp))
                    else Modifier
                )
        )
        // 활성화 중 안내 + 위치 말풍선 (날짜·섹션 라벨 + `34 / 120`)
        if (armed) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xE620232B),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 20.dp)
                    .offset { IntOffset(0, bubbleTop.roundToInt()) }
                    .widthIn(max = 240.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        FastScrollMath.armedHint(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD54F),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                    Text(
                        bubble,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
}
