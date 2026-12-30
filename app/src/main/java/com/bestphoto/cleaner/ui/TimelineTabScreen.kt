package com.bestphoto.cleaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bestphoto.cleaner.data.FastScrollMath
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.Growth
import com.bestphoto.cleaner.data.PhotoNotesStore
import com.bestphoto.cleaner.data.Timeline
import com.bestphoto.cleaner.data.TimelineUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
private fun CalendarMonthArrow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun CalendarCard(
    calYear: Int,
    calMonth: Int,
    counts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 36.dp,
    yearOptions: List<Int> = emptyList(),
    onJumpMonth: ((Int, Int) -> Unit)? = null
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val cells = remember(calYear, calMonth) { Timeline.calendarCells(calYear, calMonth) }
    val weeks = remember(cells, calYear, calMonth) { Timeline.calendarWeeks(cells, calYear, calMonth) }
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CalendarMonthArrow("◀") { onStepMonth(-1) }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (onJumpMonth != null && yearOptions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { pickerOpen = true }
                        ) {
                            Text(
                                "${calYear}년 ${calMonth}월 ▾",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .width(280.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("연도", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    yearOptions.forEach { y ->
                                        FilterChip(
                                            selected = calYear == y,
                                            onClick = { pickerOpen = false; onJumpMonth(y, calMonth) },
                                            label = { Text("${y}년", fontSize = 12.sp, maxLines = 1) }
                                        )
                                    }
                                }
                                Text("월", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    (1..12).chunked(4).forEach { row ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            row.forEach { m ->
                                                val sel = calMonth == m
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                                        .clickable { pickerOpen = false; onJumpMonth(calYear, m) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        "${m}월",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "${calYear}년 ${calMonth}월",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
                CalendarMonthArrow("▶") { onStepMonth(1) }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
                    Text(
                        d,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (i) {
                            0 -> MaterialTheme.colorScheme.error
                            6 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                weeks.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            val key = date.toString()
                            val count = counts[key] ?: 0
                            val inMonth = date.year == calYear && date.monthValue == calMonth
                            val selected = selectedDateKey == key && inMonth
                            val cellShape = RoundedCornerShape(8.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = cellHeight)
                                    .padding(0.5.dp)
                                    .clip(cellShape)
                                    .background(
                                        when {
                                            selected -> MaterialTheme.colorScheme.primary
                                            count > 0 && inMonth -> MaterialTheme.colorScheme.primaryContainer
                                            else -> Color.Transparent
                                        }
                                    )
                                    .then(
                                        if (!selected && count > 0 && inMonth)
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), cellShape)
                                        else Modifier
                                    )
                                    .clickable {
                                        when {
                                            !inMonth -> onJumpMonth?.invoke(date.year, date.monthValue)
                                            count > 0 -> onSelectDate(if (selected) null else key)
                                            selected -> onSelectDate(null)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "${date.dayOfMonth}",
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = if (count > 0 && inMonth) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = when {
                                            selected -> MaterialTheme.colorScheme.onPrimary
                                            !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            date.dayOfWeek == DayOfWeek.SUNDAY -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1
                                    )
                                    if (count > 0 && inMonth) {
                                        Text(
                                            "● $count",
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Text(" ", fontSize = 9.sp, lineHeight = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (selectedDateKey != null) {
                val label = remember(selectedDateKey) { Timeline.dateTitleFromKey(selectedDateKey) }
                val cnt = counts[selectedDateKey] ?: 0
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "📅 $label · ${cnt}장",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.clickable { onSelectDate(null) }
                        ) {
                            Text(
                                "전체 보기 ✕",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    photos: List<GalleryPhoto>,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    yearTotal: Int,
    excludedCount: Int,
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onOpenSwipe: () -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val unit = state.timelineUnit
    // v1.4.0 💬 메모 검색 — 성장 메모에 검색어가 들어간 사진만 보여 준다
    var memoQuery by rememberSaveable { mutableStateOf("") }
    val memoMatchIds = remember(state.notes, memoQuery) { PhotoNotesStore.searchIds(state.notes, memoQuery) }
    val shownPhotos = remember(photos, memoQuery, memoMatchIds) {
        if (memoQuery.isBlank()) photos else photos.filter { it.id in memoMatchIds }
    }
    // v1.4.0 🕒 일 / 월 / 연 묶기
    val built = remember(shownPhotos, unit) { Timeline.buildGrouped(shownPhotos, unit) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val viewSize = state.viewSize
    val columns = viewSize.columns

    // v1.3.1 통합 스크롤: 탭 · 대시보드/달력 · 도구 · 메모 검색 · 월/연 점프 칩이 모두 그리드 안의 헤더라서
    // 스크롤하면 사진과 함께 위로 말려 올라간다. 📷 사진만 보기면 헤더를 아예 넣지 않는다.
    val headerOffset = if (photoOnly) 0 else 4 + if (built.months.isNotEmpty()) 1 else 0
    var activeMonth by remember { mutableStateOf("") }

    LaunchedEffect(built) {
        if (built.months.isNotEmpty() && built.months.none { it.monthKey == activeMonth }) {
            activeMonth = built.months.first().monthKey
        }
    }
    LaunchedEffect(gridState, built, headerOffset) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { idx ->
            val entryIdx = idx - headerOffset
            val key = when {
                entryIdx < 0 -> built.months.firstOrNull()?.monthKey
                else -> built.monthAt.getOrNull(entryIdx)
            }
            if (key != null && key != Timeline.UNKNOWN_KEY) activeMonth = key
        }
    }
    // '사진만 보기'를 다시 펼치면 맨 위(대시보드·달력)를 바로 보여 준다
    var wasPhotoOnly by remember { mutableStateOf(photoOnly) }
    LaunchedEffect(photoOnly) {
        if (wasPhotoOnly && !photoOnly) scope.launch { gridState.animateScrollToItem(0) }
        wasPhotoOnly = photoOnly
    }

    val totalBytes = remember(photos) { photos.sumOf { it.sizeBytes } }
    val selectedInTimeline = remember(photos, state.timelineSelectedIds, state.favoriteIds) {
        photos.filter { it.id in state.timelineSelectedIds && it.id !in state.favoriteIds }
    }
    val selectedBytes = remember(selectedInTimeline) { selectedInTimeline.sumOf { it.sizeBytes } }
    val hasSelection = selectedInTimeline.isNotEmpty()
    val pct = if (hasSelection && totalBytes > 0L) (selectedBytes * 100.0 / totalBytes).roundToInt() else 0
    val hPad = if (columns == 1) 12.dp else if (columns == 2) 10.dp else 6.dp
    val gap = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp
    val statText = if (hasSelection) "선택 ${selectedInTimeline.size}장 · ${formatBytes(selectedBytes)} (${pct}%)"
    else "${yearTotal}장 · ✓로 정리 선택"

    // v1.4.0 길게 눌러 드래그 다중 선택 — 보이는 셀의 루트 좌표를 기록해 지나가는 셀을 선택한다
    val cellBounds = remember { HashMap<Long, Rect>() }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun registerCell(id: Long, rect: Rect) {
        val stale = cellBounds.filter { it.key != id && it.value == rect }.keys.toList()
        for (k in stale) cellBounds.remove(k)
        cellBounds[id] = rect
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it }
            .pointerInput(built, photos) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // ⚡ v1.8.3 패스트 스크롤 히트 띠(오른쪽 가장자리 14dp)에서 시작한 손가락은 선택 드래그로 보지 않는다
                    if (size.width - down.position.x < FastScrollMath.EDGE_HIT_DP.dp.toPx()) return@awaitEachGesture
                    // 길게 누르기(약 0.5초) 판정 — 그 전에 움직이거나 손을 떼면 일반 탭/스크롤로 넘긴다
                    val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var still = true
                        while (still) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null || !ch.pressed ||
                                (ch.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) still = false
                        }
                        false
                    }
                    if (held != null) return@awaitEachGesture
                    val visited = HashSet<Long>()
                    fun hit(position: Offset) {
                        val rc = rootCoords ?: return
                        val rootPos = rc.localToRoot(position)
                        val id = cellBounds.entries.firstOrNull { it.value.contains(rootPos) }?.key ?: return
                        if (visited.add(id)) viewModel.selectTimelineMany(listOf(id))
                    }
                    hit(down.position)
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        hit(ch.position)
                        ch.consume()
                        if (!ch.pressed) break
                    }
                }
            }
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = hPad, end = maxOf(hPad, FastScrollMath.EDGE_CLEARANCE_DP.dp), top = 2.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 5.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            if (!photoOnly) {
                item(key = "timeline-tabs", span = { GridItemSpan(maxLineSpan) }) {
                    HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
                }
                item(key = "timeline-dashboard", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactDashboardBar(
                            yearFilter = state.yearFilter,
                            years = years,
                            yearCounts = yearCounts,
                            totalCount = yearTotal,
                            statText = statText,
                            excludedCount = excludedCount,
                            onSelectYear = viewModel::setYearFilter,
                            onOpenPick = onOpenPick,
                            onOpenFolderExclude = onOpenFolderExclude,
                            onOpenJpgBatch = { viewModel.openJpgBatch("📅 타임라인 대용량 일괄") }
                        )
                        CalendarCard(
                            calYear = calYear,
                            calMonth = calMonth,
                            counts = dayCounts,
                            selectedDateKey = selectedDateKey,
                            onStepMonth = onStepMonth,
                            onSelectDate = onSelectDate
                        )
                    }
                }
                item(key = "timeline-tools", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ViewSizeToggle(selected = viewSize, onSelect = viewModel::setViewSize)
                        // v1.4.0 — 일 / 월 / 연 묶기 단위 전환
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TimelineUnit.entries.forEach { u ->
                                val sel = unit == u
                                val chipShape = RoundedCornerShape(999.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .clip(chipShape)
                                        .background(
                                            if (sel) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .then(
                                            if (sel) Modifier
                                            else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, chipShape)
                                        )
                                        .clickable { viewModel.setTimelineUnit(u) }
                                        .padding(horizontal = 4.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${u.label} 보기",
                                        fontSize = 12.sp,
                                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (sel) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ActionPill("🃏 큰 사진으로 하나씩", Modifier.weight(1f), onClick = onOpenSwipe)
                        }
                        Text(
                            if (columns == 1) "사진을 누르면 크게 보기 · 길게 누른 채 드래그하면 여러 장 선택"
                            else "☆ 즐겨찾기 · ✓ 정리 대상 · 사진을 누르면 크게 보기 · 길게 누른 채 드래그하면 여러 장 선택",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
                // v1.4.0 — 💬 성장 메모 검색
                item(key = "timeline-search", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = memoQuery,
                            onValueChange = { memoQuery = it.take(30) },
                            placeholder = {
                                Text(
                                    "💬 메모로 사진 찾기",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (memoQuery.isNotEmpty()) {
                                    IconButton(onClick = { memoQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "검색 지우기")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (memoQuery.isNotBlank()) {
                            Text(
                                "💬 '${memoQuery.trim()}' 메모가 있는 사진 ${shownPhotos.size}장",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (built.months.isNotEmpty()) {
                    item(key = "timeline-months", span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(built.months, key = { it.monthKey }) { m ->
                                FilterChip(
                                    selected = activeMonth == m.monthKey,
                                    onClick = {
                                        activeMonth = m.monthKey
                                        scope.launch {
                                            gridState.animateScrollToItem((m.firstIndex + headerOffset).coerceAtLeast(0))
                                        }
                                    },
                                    label = {
                                        Text(
                                            "${m.label} · ${m.count}장",
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (shownPhotos.isEmpty()) {
                item(key = "timeline-empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🕒", fontSize = 34.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when {
                                state.loadingGallery -> "갤러리 불러오는 중…"
                                memoQuery.isNotBlank() -> "💬 '${memoQuery.trim()}' 메모가 있는 사진이 없어요"
                                selectedDateKey != null -> "${Timeline.dateTitleFromKey(selectedDateKey)}에는 사진이 없어요"
                                else -> "표시할 사진이 없어요"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                memoQuery.isNotBlank() -> "검색어를 지우거나 다른 메모 단어로 찾아보세요."
                                selectedDateKey != null -> "달력 아래 '전체 보기 ✕'를 누르면 전체 사진으로 돌아가요."
                                else -> "앨범·연도·제외 폴더 설정을 바꾸면 다른 사진도 볼 수 있어요."
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                built.entries.forEach { entry ->
                    when (entry) {
                        is Timeline.Entry.Header -> item(
                            key = "h-${entry.dateKey}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            TimelineDayHeader(
                                header = entry,
                                ageBadge = Growth.ageLabelAt(state.growth.birthday, entry.latestMs),
                                selectedIds = state.timelineSelectedIds,
                                favoriteIds = state.favoriteIds,
                                onToggleDay = { viewModel.toggleDaySelection(entry.photoIds) }
                            )
                        }

                        is Timeline.Entry.Photo -> item(key = "p-${entry.photo.id}") {
                            val pid = entry.photo.id
                            val note = state.notes[pid]
                            TimelinePhotoCell(
                                photo = entry.photo,
                                selected = pid in state.timelineSelectedIds && pid !in state.favoriteIds,
                                favorite = pid in state.favoriteIds,
                                important = note?.important == true,
                                memo = note?.memo.orEmpty(),
                                viewSize = viewSize,
                                onToggleSelect = { viewModel.toggleTimelineSelection(pid) },
                                onToggleFavorite = { viewModel.toggleFavorite(pid) },
                                onOpen = { onOpenPreview(pid) },
                                modifier = Modifier.onGloballyPositioned { c ->
                                    registerCell(pid, c.boundsInRoot())
                                }
                            )
                        }
                    }
                }
            }
        }
        // ⚡ v1.8.0 패스트 스크롤바 — 그리드 오른쪽 가장자리를 끌면 월 말풍선과 함께 바로 점프
        GridFastScroller(
            state = gridState,
            labelForIndex = label@{ idx ->
                val entryIdx = idx - headerOffset
                if (entryIdx < 0) return@label null
                val mk = built.monthAt.getOrNull(entryIdx) ?: return@label null
                val jump = built.months.firstOrNull { it.monthKey == mk }
                FastScrollMath.friendlyMonth(jump?.label ?: mk.takeIf { it != Timeline.UNKNOWN_KEY })
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun TimelineDayHeader(
    header: Timeline.Entry.Header,
    ageBadge: String?,
    selectedIds: Set<Long>,
    favoriteIds: Set<Long>,
    onToggleDay: () -> Unit
) {
    val selectable = remember(header, favoriteIds) { header.photoIds.filter { it !in favoriteIds } }
    val favInDay = header.photoIds.count { it in favoriteIds }
    val allSelected = selectable.isNotEmpty() && selectable.all { it in selectedIds }
    val selectedInDay = selectable.count { it in selectedIds }
    val chipShape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    header.title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                // v1.4.0 — 생일 설정 시 촬영일 기준 월령 배지
                if (ageBadge != null) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SoftYellow
                    ) {
                        Text(
                            "🍼 $ageBadge",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5C4300),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                buildString {
                    append("${header.count}장")
                    if (favInDay > 0) append(" · ⭐ ${favInDay}")
                    when {
                        allSelected -> append(" · 모두 선택됨")
                        selectedInDay > 0 -> append(" · ${selectedInDay}장 선택")
                    }
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        if (selectable.isEmpty()) {
            Text(
                "⭐ 모두 보호 중",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        } else {
            Row(
                modifier = Modifier
                    .clip(chipShape)
                    .background(
                        if (allSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .then(
                        if (allSelected) Modifier
                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, chipShape)
                    )
                    .clickable(onClick = onToggleDay)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allSelected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    "이날 전체",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (allSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

// ── ⭐ 즐겨찾기 탭 ─────────────────────────────────────────────────────

@Composable
fun CalendarTabScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    excludedCount: Int,
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onJumpMonth: (Int, Int) -> Unit,
    yearOptions: List<Int>,
    onOpenPreview: (List<GalleryPhoto>, Long) -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val photos = state.filteredPhotos
    val byDate = remember(photos) {
        photos.filter { it.dateTakenMs > 0L }.groupBy { Timeline.dateKeyOf(it.dateTakenMs) }
    }
    val dayPhotos = remember(selectedDateKey, byDate) {
        selectedDateKey?.let { byDate[it] }
            ?.sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
            ?: emptyList()
    }
    val monthPhotos = remember(photos, calYear, calMonth) {
        Timeline.photosInMonth(photos, calYear, calMonth)
            .sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
    }
    val shown = if (selectedDateKey != null) dayPhotos else monthPhotos
    val columns = state.viewSize.columns
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val hPad = if (columns == 1) 12.dp else if (columns == 2) 10.dp else 6.dp
    val gap = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp

    var wasPhotoOnly by remember { mutableStateOf(photoOnly) }
    LaunchedEffect(photoOnly) {
        if (wasPhotoOnly && !photoOnly) scope.launch { gridState.animateScrollToItem(0) }
        wasPhotoOnly = photoOnly
    }

    val selectable = remember(shown, state.favoriteIds) { shown.filter { it.id !in state.favoriteIds } }
    val allSel = selectable.isNotEmpty() && selectable.all { it.id in state.timelineSelectedIds }
    val heading = if (selectedDateKey != null) {
        "${Timeline.dateTitleFromKey(selectedDateKey)} · ${shown.size}장"
    } else {
        "${calYear}년 ${calMonth}월 · ${shown.size}장"
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = hPad, end = maxOf(hPad, FastScrollMath.EDGE_CLEARANCE_DP.dp), top = 2.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 5.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        if (!photoOnly) {
            item(key = "cal-tabs", span = { GridItemSpan(maxLineSpan) }) {
                HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
            }
            item(key = "cal-card", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarCard(
                        calYear = calYear,
                        calMonth = calMonth,
                        counts = dayCounts,
                        selectedDateKey = selectedDateKey,
                        onStepMonth = onStepMonth,
                        onSelectDate = onSelectDate,
                        cellHeight = 42.dp,
                        yearOptions = yearOptions,
                        onJumpMonth = onJumpMonth
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (excludedCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
                            border = if (excludedCount > 0) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.clickable(onClick = onOpenFolderExclude)
                        ) {
                            Text(
                                if (excludedCount > 0) "🚫 제외 ${excludedCount}개" else "🚫 폴더 제외",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.clickable { onOpenPick(calYear) }
                        ) {
                            Text(
                                "📚 ${calYear}년 500장 앨범",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            state.yearFilter?.let { "필터 ${it}년" } ?: "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
            item(key = "cal-day-header", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        heading,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (selectable.isNotEmpty()) {
                        val chipShape = RoundedCornerShape(999.dp)
                        Row(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(if (allSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .then(if (allSel) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, chipShape))
                                .clickable { viewModel.toggleDaySelection(shown.map { it.id }) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                when {
                                    allSel && selectedDateKey != null -> "✓ 이날 전체 해제"
                                    allSel -> "✓ 이 달 전체 해제"
                                    selectedDateKey != null -> "이날 전체 선택"
                                    else -> "이 달 전체 선택"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (allSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        if (shown.isEmpty()) {
            item(key = "cal-empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            state.loadingGallery -> "갤러리 불러오는 중…"
                            photos.isEmpty() -> "표시할 사진이 없어요"
                            selectedDateKey != null -> "${Timeline.dateTitleFromKey(selectedDateKey)}에는 사진이 없어요"
                            else -> "${calYear}년 ${calMonth}월에는 사진이 없어요.\n사진이 있는 달로 이동하거나 날짜를 눌러 보세요"
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            gridItems(shown, key = { "cal-${it.id}" }) { photo ->
                val calNote = state.notes[photo.id]
                TimelinePhotoCell(
                    photo = photo,
                    selected = photo.id in state.timelineSelectedIds && photo.id !in state.favoriteIds,
                    favorite = photo.id in state.favoriteIds,
                    important = calNote?.important == true,
                    memo = calNote?.memo.orEmpty(),
                    viewSize = state.viewSize,
                    onToggleSelect = { viewModel.toggleTimelineSelection(photo.id) },
                    onToggleFavorite = { viewModel.toggleFavorite(photo.id) },
                    onOpen = { onOpenPreview(shown, photo.id) }
                )
            }
        }
    }
    GridFastScroller(
        state = gridState,
        labelForIndex = { heading },
        modifier = Modifier.align(Alignment.CenterEnd)
    )
    }
}

@Composable
fun FavoritesScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    favorites: List<GalleryPhoto>,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    yearTotal: Int,
    excludedCount: Int,
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val columns = state.viewSize.columns
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var wasPhotoOnly by remember { mutableStateOf(photoOnly) }
    LaunchedEffect(photoOnly) {
        if (wasPhotoOnly && !photoOnly) scope.launch { gridState.animateScrollToItem(0) }
        wasPhotoOnly = photoOnly
    }
    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (columns == 1) 14.dp else if (columns == 2) 10.dp else 6.dp,
            end = maxOf(if (columns == 1) 14.dp else if (columns == 2) 10.dp else 6.dp, FastScrollMath.EDGE_CLEARANCE_DP.dp),
            top = 4.dp,
            bottom = 24.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 5.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (columns == 1) 12.dp else 8.dp)
    ) {
        if (!photoOnly) {
            item(key = "fav-tabs", span = { GridItemSpan(maxLineSpan) }) {
                HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
            }
            item(key = "fav-header", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactDashboardBar(
                        yearFilter = state.yearFilter,
                        years = years,
                        yearCounts = yearCounts,
                        totalCount = yearTotal,
                        statText = "⭐ ${favorites.size}장 · 전체 ${yearTotal}장 중",
                        excludedCount = excludedCount,
                        onSelectYear = viewModel::setYearFilter,
                        onOpenPick = onOpenPick,
                        onOpenFolderExclude = onOpenFolderExclude,
                        onOpenJpgBatch = { viewModel.openJpgBatch("⭐ 즐겨찾기 화면 대용량 일괄") }
                    )
                    CalendarCard(
                        calYear = calYear,
                        calMonth = calMonth,
                        counts = dayCounts,
                        selectedDateKey = selectedDateKey,
                        onStepMonth = onStepMonth,
                        onSelectDate = onSelectDate
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "⭐ 즐겨찾기 ${favorites.size}장 — 정리 대상에서 자동 보호돼요",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ViewSizeToggle(selected = state.viewSize, onSelect = viewModel::setViewSize)
                            // 🗜 v1.8.2 즐겨찾기 선택 상태에서 바로 JPG 최적화 — 즐겨찾기 사진만 시트에 담는다
                            OutlinedButton(
                                onClick = {
                                    viewModel.openJpgOptimizer(
                                        favorites.map { it.id },
                                        "⭐ 즐겨찾기 ${favorites.size}장"
                                    )
                                },
                                enabled = favorites.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "🗜 즐겨찾기 ${favorites.size}장 JPG 최적화",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
        if (favorites.isEmpty()) {
            item(key = "fav-empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("⭐", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (selectedDateKey != null) "이 날짜에는 즐겨찾기한 사진이 없어요"
                            else "아직 즐겨찾기한 사진이 없어요",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (selectedDateKey != null) "달력 아래 '전체 보기 ✕'를 누르면 전체 즐겨찾기로 돌아가요."
                            else "추천·달력·타임라인에서 사진의 ☆를 누르면\n여기에 모이고, 정리 대상에서 자동으로 보호돼요.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        } else {
            // ✅ v1.8.1 — v1.8.0까지 chunked(columns) Row를 그리드 안에 또 넣어 3열×3=9열로 쪼그라들던 문제 수정
            // (단일 단계: 사진 1장 = 그리드 아이템 1개, 그리드 키 "fr-{id}" 유지 → 패스트 스크롤 날짜 말풍선 그대로)
            gridItems(
                items = favorites,
                key = { photo -> "fr-${photo.id}" }
            ) { photo ->
                FavoriteTile(
                    photo = photo,
                    columns = columns,
                    onClick = { onOpenPreview(photo.id) },
                    onToggleFavorite = { viewModel.toggleFavorite(photo.id) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    val favById = remember(favorites) { favorites.associateBy { it.id } }
    GridFastScroller(
        state = gridState,
        labelForIndex = { idx ->
            val key = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.key as? String
            val id = key?.removePrefix("fr-")?.toLongOrNull()
            id?.let { favById[it] }?.let { Timeline.dateTitleOf(it.dateTakenMs) }
        },
        modifier = Modifier.align(Alignment.CenterEnd)
    )
    }
}
