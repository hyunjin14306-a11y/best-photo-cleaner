package com.bestphoto.cleaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.MissingItem
import com.bestphoto.cleaner.analysis.MissingPhotos
import com.bestphoto.cleaner.analysis.MissingReason
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.Timeline

/**
 * 📦 v1.8.0 '빠진 사진' 탭 — 추천·정리 대상 그룹에 들어가지 못한 사진을 따로 모아
 * 사용자가 눈으로 확인하고 '정리 대상에 포함'(수동 정리 큐) · 보관 · 즐겨찾기 · 정리를 직접 고른다.
 * 자동 삭제는 하지 않으며, 정리도 기존 '삭제 전 최종 검토' → OS 30일 휴지통 안전장치를 그대로 거친다.
 */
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

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 28.dp),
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
                            "📦 빠진 사진 ${items.size}장 · ${formatBytes(items.sumOf { it.photo.sizeBytes })}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "비슷한 사진이 없거나(단독) · 4장 미만 세션 · 🚫 제외 폴더 · 🔓 그룹 풀기로 추천 대상에서 빠진 사진이에요. " +
                                "사진을 탭해 고르고, 고른 사진만 30일 휴지통으로 정리해요. ⭐ 즐겨찾기는 보호돼요.",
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
                        // 사유 필터 칩 (개수가 있는 사유만 + 전체 + 포함된 사진)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = !includedOnly && reason == null,
                                onClick = { includedOnly = false; reasonKey = null },
                                label = {
                                    Text("전체 ${items.size}", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            )
                            MissingReason.entries.forEach { r ->
                                val c = counts[r] ?: 0
                                if (c <= 0) return@forEach
                                FilterChip(
                                    selected = !includedOnly && reason == r,
                                    onClick = { includedOnly = false; reasonKey = r.key },
                                    label = {
                                        Text("${r.icon} ${r.label} $c", fontSize = 12.sp, maxLines = 1, softWrap = false)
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { toggleAll() },
                                enabled = selectableCount > 0 && shown.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    if (selectedAll) "선택 해제" else "보이는 사진 전체 선택",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                "보이는 ${shown.size}장 · ${formatBytes(shownBytes)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.width(132.dp)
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
            items(
                items = shown.chunked(3),
                key = { row -> "mr-${row.first().photo.id}-${row.size}" }
            ) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    row.forEach { item ->
                        MissingPhotoTile(
                            item = item,
                            selected = item.photo.id in state.missingSelectedIds,
                            favorite = item.photo.id in state.favoriteIds,
                            onClick = { viewModel.toggleMissingSelection(item.photo.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        GridFastScroller(
            state = gridState,
            labelForIndex = { idx ->
                // 헤더(탭·요약·빈 안내) 뒤부터 3장씩 한 줄 — 그 줄 첫 사진의 날짜를 말풍선에 띄운다
                val headerCount = (if (photoOnly) 0 else 1) + 1 + (if (shown.isEmpty()) 1 else 0)
                val row = shown.chunked(3).getOrNull(idx - headerCount)
                row?.firstOrNull()?.let { Timeline.dateTitleOf(it.photo.dateTakenMs) }
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun MissingPhotoTile(
    item: MissingItem,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photo = item.photo
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // 사유 배지 (왼쪽 위)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .then(Modifier)
        ) {
            Text(
                "${item.reason.icon} ${item.reason.label}",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        // 선택 / 포함 / 즐겨찾기 배지 (오른쪽 위)
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            ) {
                Text(
                    if (selected) "✓ 선택" else if (favorite) "⭐ 보호" else "＋ 선택",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            if (item.included) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiary
                ) {
                    Text(
                        "✅ 정리 포함",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onTertiary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
        // 용량 (왼쪽 아래)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
        ) {
            Text(
                formatBytes(photo.sizeBytes),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

/** 📦 빠진 사진 다중 선택 바 — ⭐ 즐겨찾기 · 🙆 보관 · 📌 정리 대상에 포함 · 🧐 최종 검토 */
@Composable
internal fun MissingSelectionBar(
    count: Int,
    bytes: Long,
    onFavorite: () -> Unit,
    onKeep: () -> Unit,
    onInclude: () -> Unit,
    onDelete: () -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onFavorite,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        "⭐ 즐겨찾기",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onKeep,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        "🙆 보관(남김)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onInclude,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "📌 선택한 ${count}장 정리 대상에 포함",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                    "🧐 선택한 ${count}장 최종 검토 · ${formatBytes(bytes)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
