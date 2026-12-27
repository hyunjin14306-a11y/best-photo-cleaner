package com.bestphoto.cleaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.MissingDirectRules
import com.bestphoto.cleaner.analysis.MissingItem
import com.bestphoto.cleaner.analysis.MissingPhotos
import com.bestphoto.cleaner.analysis.MissingReason
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.MissingGridRules
import com.bestphoto.cleaner.data.Timeline
import kotlinx.coroutines.launch

/**
 * 📦 v1.8.0 '빠진 사진' 탭 — 추천·정리 대상 그룹에 들어가지 못한 사진을 따로 모아
 * 사용자가 눈으로 확인하고 '정리 대상에 포함'(수동 정리 큐) · 보관 · 즐겨찾기 · 정리를 직접 고른다.
 * 자동 삭제는 하지 않으며, 정리도 기존 '삭제 전 최종 검토' → OS 30일 휴지통 안전장치를 그대로 거친다.
 *
 * ⚠️ v1.8.0 원인 기록(2026-12-23 스크린샷 회귀):
 *  - `LazyVerticalGrid(GridCells.Fixed(3))` + `items(shown.chunked(3))`(3장 Row) 이중 중첩 → 3×3 = 9열,
 *    타일이 ~33dp로 쪼그라듦.
 *  - 그 작은 타일 위에 `softWrap=false` 배지(사유·＋선택·용량·포함, 999dp 둥근 모서리)를 겹쳐 놓아
 *    배지가 타일보다 커지고 `clip(shape)`에 잘려 사진 중앙을 회색 원으로 덮음(숫자 "3."만 남음).
 *  - `width(132.dp)` 고정 요약 문구와 가로 스크롤 칩 행이 큰 글꼴에서 잘림.
 *
 * ✅ v1.8.1 수정:
 *  - 단일 단계 그리드(사진 1장 = 그리드 아이템 1개), 기본 3열 + 상단 `2열/3열/4열` 보기 전환.
 *  - 타일은 정사각형(라운드 9dp), 정보는 우상단 24dp 체크 원 + 하단 얇은 캡션(사유 아이콘·용량)만.
 *    글자 크기는 dp 고정(toSp)이라 큰 글꼴 배율에서도 배지가 커지지 않는다.
 *  - 사진 탭 = 전체 화면 크게 보기(좌우 스와이프·핀치 줌·정보·정리 버튼). 선택 체크는 우상단 ✓ 또는 길게 누르기.
 *  - 필터 칩·보기 칩은 FlowRow로 줄바꿈, 요약 문구는 전체 너비로 표시해 잘리지 않는다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MissingTabScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    photoOnly: Boolean,
    onOpenReview: (List<GalleryPhoto>) -> Unit
) {
    val gridState = rememberLazyGridState()
    var reasonKey by rememberSaveable { mutableStateOf<String?>(null) }
    var includedOnly by rememberSaveable { mutableStateOf(false) }
    var columns by rememberSaveable { mutableIntStateOf(MissingGridRules.DEFAULT_COLUMNS) }
    var viewerPhotoId by rememberSaveable { mutableStateOf<Long?>(null) }

    val analyzed = state.phase == Phase.RESULT
    val groupedIds = remember(state.groups) {
        state.groups.filter { it.photos.size > 1 }
            .flatMapTo(HashSet()) { g -> g.photos.map { it.photo.id } }
    }
    val nowMs = remember(state.allPhotos.size, state.yearFilter, state.albumId, state.periodDays) {
        System.currentTimeMillis()
    }
    val excludedInScope = remember(
        state.allPhotos, state.excludedBuckets, state.yearFilter, state.albumId, state.periodDays, nowMs
    ) {
        MissingPhotos.scopeExcluded(
            allPhotos = state.allPhotos,
            excludedBuckets = state.excludedBuckets,
            albumId = state.albumId,
            periodDays = state.periodDays,
            yearFilter = state.yearFilter,
            nowMs = nowMs
        )
    }
    val items = remember(
        state.filteredPhotos, excludedInScope, groupedIds, state.ungroupedIds,
        state.missingIncludedIds, analyzed
    ) {
        MissingPhotos.classify(
            visiblePhotos = state.filteredPhotos,
            excludedFolderPhotos = excludedInScope,
            groupedIds = groupedIds,
            ungroupedIds = state.ungroupedIds,
            manualQueueIds = state.missingIncludedIds,
            analyzed = analyzed
        )
    }
    val counts = remember(items) { MissingPhotos.reasonCounts(items) }
    val reason = MissingReason.fromKey(reasonKey)
    val shown = remember(items, reason, includedOnly) {
        MissingPhotos.filterByReason(items, reason, includedOnly)
    }
    val includedPhotos = remember(items) { MissingPhotos.includedPhotos(items) }
    val includedBytes = remember(includedPhotos) { includedPhotos.sumOf { it.sizeBytes } }
    val shownBytes = remember(shown) { shown.sumOf { it.photo.sizeBytes } }
    val selectedAll = shown.isNotEmpty() && shown.all { it.photo.id in state.missingSelectedIds }
    val selectableCount = shown.count { it.photo.id !in state.favoriteIds }
    val excludedBucketsInView = remember(items) {
        items.filter { it.reason == MissingReason.EXCLUDED_FOLDER }.map { it.photo.bucketName }.distinct()
    }

    fun toggleAll() {
        if (selectedAll) viewModel.clearMissingSelection()
        else viewModel.selectMissingMany(shown.filter { it.photo.id !in state.favoriteIds }.map { it.photo.id })
    }

    /** 🗑 v1.8.3 바로 정리 — 수동 정리 큐('정리 대상에 포함')를 거치지 않고 최종 검토 시트로 바로 넘긴다.
     *  ⭐ 즐겨찾기는 제외 · 🚫 제외 폴더 사진도 사용자가 직접 골랐으면 포함(폴더 제외 설정은 그대로) */
    fun openDirectDelete(photos: List<GalleryPhoto>) {
        val targets = MissingDirectRules.deleteTargets(photos.map { it.id }, state.allPhotos, state.favoriteIds)
        if (targets.isEmpty()) {
            viewModel.setMessage("⭐ 즐겨찾기 사진은 보호 중이라 바로 정리할 수 없어요. 별을 해제하면 정리할 수 있어요.")
            return
        }
        // 최종 검토 시트에 '✓ 삭제'로 보이도록 선택 집합에 넣고 연다 (시트에서 탭하면 ✕ 남김으로 바뀜)
        viewModel.selectMissingMany(targets.map { it.id })
        onOpenReview(targets)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(MissingGridRules.normalizeColumns(columns)),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 10.dp, end = MissingGridRules.GRID_END_PADDING_DP.dp, top = 2.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (!photoOnly) {
                item(key = "missing-tabs", span = { GridItemSpan(maxLineSpan) }) {
                    HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
                }
            }
            item(key = "missing-head", span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "📦 빠진 사진 ${MissingGridRules.formatCount(items.size)}장 · ${formatBytes(items.sumOf { it.photo.sizeBytes })}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "비슷한 사진이 없거나(단독) · 4장 미만 세션 · 🚫 제외 폴더 · 🔓 그룹 풀기로 추천 대상에서 빠진 사진이에요. " +
                                "사진 아래 '🗑 정리'를 누르면 바로 최종 검토 → 30일 휴지통, '🙆 남김'은 보관이에요. " +
                                "사진을 탭하면 크게 보고, 우상단 ✓(또는 길게 누르기)로 여러 장을 고를 수도 있어요. ⭐ 즐겨찾기는 보호돼요.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                        if (!analyzed) {
                            if (state.phase == Phase.ANALYZING) {
                                LinearProgressIndicator(
                                    progress = {
                                        if (state.progressTotal > 0) state.progressDone.toFloat() / state.progressTotal else 0f
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    "✨ 추천 분석 중 ${state.progressDone}/${state.progressTotal} — 분석이 끝나면 빠진 사진이 정확히 나뉘어요.",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    "⏳ 아직 추천 분석 전이라 모든 사진이 '분석 전'으로 보여요. 분석을 시작하면 정리 대상과 빠진 사진이 나뉘어요.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                                OutlinedButton(
                                    onClick = viewModel::startAnalysis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        "✨ 추천 분석 시작",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        // 🔲 v1.8.1 보기 열 수 전환 — 2열 / 3열(기본) / 4열, 큰 글꼴에서도 줄바꿈으로 안 잘림
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "🔲 보기",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                MissingGridRules.COLUMN_OPTIONS.forEach { c ->
                                    FilterChip(
                                        selected = columns == c,
                                        onClick = { columns = c },
                                        label = {
                                            Text("${c}열", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                        }
                                    )
                                }
                            }
                        }
                        // 사유 필터 칩 — FlowRow라 큰 글꼴에서도 오른쪽이 잘리지 않고 다음 줄로 넘어간다
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            FilterChip(
                                selected = !includedOnly && reason == null,
                                onClick = { includedOnly = false; reasonKey = null },
                                label = {
                                    Text("전체 ${MissingGridRules.formatCount(items.size)}", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            )
                            MissingReason.entries.forEach { r ->
                                val c = counts[r] ?: 0
                                if (c <= 0) return@forEach
                                FilterChip(
                                    selected = !includedOnly && reason == r,
                                    onClick = { includedOnly = false; reasonKey = r.key },
                                    label = {
                                        Text(
                                            "${r.icon} ${r.label} ${MissingGridRules.formatCount(c)}",
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                            if (includedPhotos.isNotEmpty() || includedOnly) {
                                FilterChip(
                                    selected = includedOnly,
                                    onClick = { includedOnly = !includedOnly; if (includedOnly) reasonKey = null },
                                    label = {
                                        Text("✅ 정리 포함 ${includedPhotos.size}", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                    }
                                )
                            }
                        }
                        // 🚫 제외 폴더 사진을 보는 중이면 폴더별로 제외를 풀 수 있게 한다
                        if (!includedOnly && reason == MissingReason.EXCLUDED_FOLDER && excludedBucketsInView.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                excludedBucketsInView.forEach { bucket ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { viewModel.setExcludedBuckets(state.excludedBuckets - bucket) },
                                        label = {
                                            Text("🔓 '$bucket' 제외 풀기", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                        }
                                    )
                                }
                            }
                        }
                        if (includedPhotos.isNotEmpty()) {
                            Button(
                                onClick = { onOpenReview(includedPhotos) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            ) {
                                Text(
                                    "🧐 정리 포함 ${includedPhotos.size}장 검토 · ${formatBytes(includedBytes)}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        // 전체 선택 + 보이는 사진 요약 — 고정 너비를 없애 큰 글꼴에서도 'GB'까지 전부 보인다
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { toggleAll() },
                                enabled = selectableCount > 0 && shown.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    if (selectedAll) "선택 해제" else "보이는 사진 전체 선택",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                MissingGridRules.visibleSummary(shown.size, formatBytes(shownBytes)),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item(key = "missing-empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        when {
                            state.loadingGallery -> "갤러리 불러오는 중…"
                            items.isEmpty() -> "📦 지금 필터에서는 빠진 사진이 없어요. 모든 사진이 추천·정리 대상 그룹에 들어 있어요."
                            includedOnly -> "📌 정리 대상에 포함한 사진이 아직 없어요. 사진을 골라 아래 '정리 대상에 포함'을 눌러 보세요."
                            else -> "이 사유의 빠진 사진이 없어요."
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp)
                    )
                }
            }
            // ✅ v1.8.1 단일 단계 그리드 — 사진 1장 = 그리드 아이템 1개 (v1.8.0의 chunked(3) Row 이중 중첩 제거)
            items(
                items = shown,
                key = { "mp-${it.photo.id}" }
            ) { item ->
                MissingPhotoTile(
                    item = item,
                    selected = item.photo.id in state.missingSelectedIds,
                    favorite = item.photo.id in state.favoriteIds,
                    kept = item.photo.id in state.keptIds,
                    columns = MissingGridRules.normalizeColumns(columns),
                    onClick = { viewerPhotoId = item.photo.id },
                    onToggleSelect = { viewModel.toggleMissingSelection(item.photo.id) },
                    onDelete = { openDirectDelete(listOf(item.photo)) },
                    onKeep = { viewModel.keepMissingMany(listOf(item.photo.id)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        GridFastScroller(
            state = gridState,
            labelForIndex = { idx ->
                // 헤더(탭·요약·빈 안내) 뒤부터 사진 1장 = 아이템 1개 — 그 사진의 촬영 날짜를 말풍선에 띄운다
                val headerCount = (if (photoOnly) 0 else 1) + 1 + (if (shown.isEmpty()) 1 else 0)
                shown.getOrNull(idx - headerCount)?.let { Timeline.dateTitleOf(it.photo.dateTakenMs) }
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }

    // 📸 사진 탭 = 전체 화면 크게 보기 (좌우 스와이프 · 핀치 줌 · 정보 · 정리 버튼)
    val viewerId = viewerPhotoId
    if (viewerId != null && shown.isNotEmpty()) {
        MissingPhotoViewer(
            items = shown,
            startPhotoId = viewerId,
            excludedBuckets = state.excludedBuckets,
            favoriteIds = state.favoriteIds,
            keptIds = state.keptIds,
            includedIds = state.missingIncludedIds,
            onInclude = { id -> viewModel.includeMissing(listOf(id)) },
            onExcludeIncluded = { id -> viewModel.excludeMissingIncluded(listOf(id)) },
            onFavorite = { id -> viewModel.favoriteMissingMany(listOf(id)) },
            onKeep = { id -> viewModel.keepMissingMany(listOf(id)) },
            onDelete = { photo -> openDirectDelete(listOf(photo)) },
            onUnexcludeBucket = { bucket -> viewModel.setExcludedBuckets(state.excludedBuckets - bucket) },
            onOptimize = { id -> viewModel.openJpgOptimizer(listOf(id), "📦 빠진 사진 크게 보기") },
            onDismiss = { viewerPhotoId = null }
        )
    }
}

/**
 * 빠진 사진 타일 — 정사각형 썸네일(라운드 9dp).
 * 사진 위에는 ① 우상단 24dp 체크 원(터치 영역 34dp) ② 하단 얇은 캡션(사유 아이콘 + 용량)만 둔다.
 * 글자 크기는 dp 고정(toSp)이라 큰 글꼴 배율에서도 배지가 커지지 않아 사진 대부분이 깨끗하게 보인다.
 *
 * 🗑🙆 v1.8.3: 사진 정사각형 **아래**에 32dp 버튼 줄(`🗑 정리` / `🙆 남김`)을 붙였다.
 *  - 사진 위에 겹치지 않아 v1.8.1의 '사진 85% 이상 깨끗하게' 규칙은 그대로다.
 *  - `🗑 정리` = 수동 정리 큐를 거치지 않고 최종 검토 시트 → OS 30일 휴지통 (⭐ 즐겨찾기는 `⭐ 보호`로 막힘)
 *  - `🙆 남김` = 보관(keptIds) — 누르면 `✓ 남김`으로 바뀌고 캡션에도 `🙆`가 붙는다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MissingPhotoTile(
    item: MissingItem,
    selected: Boolean,
    favorite: Boolean,
    kept: Boolean,
    columns: Int,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onDelete: () -> Unit,
    onKeep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photo = item.photo
    val shape = RoundedCornerShape(9.dp)
    val density = LocalDensity.current
    val captionSp = with(density) {
        when (columns) {
            2 -> 11.dp
            3 -> 10.dp
            else -> 9.dp
        }.toSp()
    }
    val checkSp = with(density) { 12.dp.toSp() }
    val actionSp = with(density) { MissingGridRules.ACTION_TEXT_DP.dp.toSp() }
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                .combinedClickable(onClick = onClick, onLongClick = onToggleSelect)
        ) {
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                )
            }
            // 하단 얇은 캡션: 📌(포함) · 🙆(남김) · 사유 아이콘 · 용량 — 예: "📌 🙆 🖼 3.2 MB"
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
            ) {
                Text(
                    buildString {
                        if (item.included) append("📌 ")
                        if (kept) append("🙆 ")
                        append(item.reason.icon)
                        append(' ')
                        append(formatBytes(photo.sizeBytes))
                    },
                    fontSize = captionSp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            // 우상단 체크 원 (24dp) — 터치 영역은 34dp로 넓게 잡고, 길게 누르기로도 토글된다
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleSelect),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(MissingGridRules.CHECK_BADGE_DP.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else Color.Black.copy(alpha = 0.35f)
                        )
                        .then(
                            if (selected) Modifier
                            else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.95f), CircleShape)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (selected) "✓" else if (favorite) "⭐" else "",
                        fontSize = checkSp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(MissingGridRules.ACTION_ROW_GAP_DP.dp))
        // 🗑🙆 v1.8.3 사진 아래 '바로 정리 / 남김' 버튼 줄 — dp 고정 글자라 큰 글꼴 배율에서도 넘치지 않는다
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(MissingGridRules.ACTION_ROW_HEIGHT_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(MissingGridRules.ACTION_BUTTON_GAP_DP.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (favorite) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.errorContainer
                    )
                    .then(if (favorite) Modifier else Modifier.clickable(onClick = onDelete)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    MissingGridRules.actionDeleteLabel(columns, favorite),
                    fontSize = actionSp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (favorite) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (kept) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer
                    )
                    .clickable(onClick = onKeep),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    MissingGridRules.actionKeepLabel(columns, kept),
                    fontSize = actionSp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (kept) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private fun missingReasonNote(r: MissingReason): String = when (r) {
    MissingReason.NOT_ANALYZED -> "아직 추천 분석 전이에요."
    MissingReason.EXCLUDED_FOLDER -> "제외 폴더로 설정돼 추천 대상에서 빠졌어요."
    MissingReason.UNGROUPED -> "'그룹 풀기'로 낱장 처리한 사진이에요."
    MissingReason.NO_GROUP -> "비슷한 사진이 없거나 4장 미만 세션이라 정리 대상 그룹에 들지 못했어요."
}

/**
 * 📸 v1.8.1 빠진 사진 전체 화면 뷰어 — 좌우 스와이프(이전/다음) · 두 번 탭·핀치 줌 ·
 * 파일명·촬영일·폴더·용량·빠진 사유 표시 · 하단에 🗑 이 사진 정리(최종 검토 → 30일 휴지통) · 📌 정리 대상 포함/빼기 ·
 * ⭐ 즐겨찾기 · 🙆 보관(남김) · 🗜 JPG 최적화 · 🚫 제외 폴더 해제 · ◀ 이전 / 다음 ▶ 버튼.
 *
 * 🗑 v1.8.3: '정리 대상에 포함'(수동 큐)을 거치지 않고 바로 `🗑 이 사진 정리`로 정리할 수 있다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissingPhotoViewer(
    items: List<MissingItem>,
    startPhotoId: Long,
    excludedBuckets: Set<String>,
    favoriteIds: Set<Long>,
    keptIds: Set<Long>,
    includedIds: Set<Long>,
    onInclude: (Long) -> Unit,
    onExcludeIncluded: (Long) -> Unit,
    onFavorite: (Long) -> Unit,
    onKeep: (Long) -> Unit,
    onDelete: (GalleryPhoto) -> Unit,
    onUnexcludeBucket: (String) -> Unit,
    onOptimize: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return
    val startIndex = MissingGridRules.viewerStartIndex(items.map { it.photo.id }, startPhotoId)
    val pagerState = rememberPagerState(initialPage = startIndex) { items.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(items.size) {
        val clamped = MissingGridRules.clampViewerPage(pagerState.currentPage, items.size)
        if (items.isNotEmpty() && clamped != pagerState.currentPage) {
            pagerState.scrollToPage(clamped)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                val current = items.getOrNull(pagerState.currentPage) ?: items.first()
                val photo = current.photo
                val favorite = photo.id in favoriteIds
                val kept = photo.id in keptIds
                val included = photo.id in includedIds
                val excludedFolder = current.reason == MissingReason.EXCLUDED_FOLDER || photo.bucketName in excludedBuckets

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Text("✕", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        MissingGridRules.viewerCounter(pagerState.currentPage, items.size),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.size(48.dp))
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    val p = items[page].photo
                    ZoomablePhoto(uri = p.uri, contentDescription = p.displayName)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 330.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        photo.displayName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append(formatDate(photo.dateTakenMs))
                            append(" · ")
                            append(formatBytes(photo.sizeBytes))
                            if (photo.width > 0 && photo.height > 0) append(" · ${photo.width}×${photo.height}")
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "📁 ${photo.bucketName}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            buildString {
                                append("${current.reason.icon} 빠진 사유: ${current.reason.label}")
                                append(" — ")
                                append(missingReasonNote(current.reason))
                                if (included) append(" · 📌 정리 대상에 포함됨")
                                if (kept) append(" · 🙆 남김(보관)")
                                if (favorite) append(" · ⭐ 즐겨찾기 보호 중")
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                            enabled = MissingGridRules.canViewerPrev(pagerState.currentPage),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("◀ 이전", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                            enabled = MissingGridRules.canViewerNext(pagerState.currentPage, items.size),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("다음 ▶", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // 🗑 v1.8.3 바로 정리 — 수동 정리 큐를 거치지 않고 최종 검토 → OS 30일 휴지통 (⭐ 즐겨찾기는 보호 중이라 버튼을 띄우지 않는다)
                        if (!favorite) {
                            Button(
                                onClick = { onDelete(photo) },
                                modifier = Modifier.heightIn(min = 46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            ) {
                                Text(
                                    "🗑 이 사진 정리",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (included) {
                            OutlinedButton(
                                onClick = { onExcludeIncluded(photo.id) },
                                modifier = Modifier.heightIn(min = 46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "📌 정리 대상에서 빼기",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else {
                            Button(
                                onClick = { onInclude(photo.id) },
                                enabled = photo.bucketName !in excludedBuckets && !favorite,
                                modifier = Modifier.heightIn(min = 46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "📌 정리 대상에 포함",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { onFavorite(photo.id) },
                            enabled = !favorite,
                            modifier = Modifier.heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                if (favorite) "⭐ 즐겨찾기 ✓" else "⭐ 즐겨찾기",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = { onKeep(photo.id) },
                            modifier = Modifier.heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "🙆 보관(남김)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        // 🗜 v1.8.2 보고 있는 사진 바로 JPG 용량 최적화
                        OutlinedButton(
                            onClick = { onOptimize(photo.id) },
                            modifier = Modifier.heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "🗜 JPG 최적화",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (excludedFolder && photo.bucketName in excludedBuckets) {
                            OutlinedButton(
                                onClick = { onUnexcludeBucket(photo.bucketName) },
                                modifier = Modifier.heightIn(min = 46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "🔓 '${photo.bucketName}' 제외 해제",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (excludedFolder) {
                        Text(
                            "🚫 제외 폴더로 설정된 사진이에요. '🗑 이 사진 정리'를 누르면 이 사진만 바로 30일 휴지통으로 옮겨요(폴더 제외 설정은 그대로 유지). " +
                                "'🔓 제외 해제'를 누르면 폴더 전체를 다시 정리 대상에 넣을 수 있어요.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }
}

/** 📦 빠진 사진 다중 선택 바 — ⭐ 즐겨찾기 · 🙆 보관 · 📌 정리 대상에 포함(수동 큐) · 🗑 선택한 사진 바로 정리(최종 검토) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MissingSelectionBar(
    count: Int,
    bytes: Long,
    onFavorite: () -> Unit,
    onKeep: () -> Unit,
    onInclude: () -> Unit,
    onDelete: () -> Unit,
    onOptimize: () -> Unit = {},
    excludedFolderCount: Int = 0
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 🚫 제외 폴더 사진이 선택에 섮여 있으면 폴더 설정은 그대로 둔다는 것을 미리 알린다 (v1.8.3)
            MissingDirectRules.excludedNotice(excludedFolderCount)?.let { notice ->
                Text(
                    notice,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 16.sp
                )
            }
            // v1.8.1 — 큰 글꼴에서 버튼 문구가 '...'로 잘리지 않게 FlowRow로 줄바꿈
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onFavorite,
                    modifier = Modifier.heightIn(min = 46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        "⭐ 즐겨찾기",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onKeep,
                    modifier = Modifier.heightIn(min = 46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        "🙆 보관(남김)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                // 🗜 v1.8.2 선택한 사진만 JPG 용량 최적화
                OutlinedButton(
                    onClick = onOptimize,
                    modifier = Modifier.heightIn(min = 46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        "🗜 JPG 최적화",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            OutlinedButton(
                onClick = onInclude,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "📌 선택한 ${count}장 정리 대상에 포함",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onDelete,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(
                    "🗑 선택한 ${count}장 정리 · ${formatBytes(bytes)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
