package com.bestphoto.cleaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.bestphoto.cleaner.analysis.JpgBatchFilter
import com.bestphoto.cleaner.analysis.JpgItemResult
import com.bestphoto.cleaner.analysis.JpgItemStatus
import com.bestphoto.cleaner.analysis.JpgOptimizeRules
import com.bestphoto.cleaner.analysis.JpgPreset
import com.bestphoto.cleaner.analysis.OptimizedOriginalPair
import com.bestphoto.cleaner.data.GalleryPhoto
import android.os.Build

/**
 * 🗜 v1.8.2 JPG 용량 최적화 시트 (완전 오프라인 · 해상도는 크게 변하지 않고 가볍게 변환)
 *
 * ① 선택한 사진만 변환(선택 바·뷰어·즐겨찾기에서 열림) / ② 대용량 일괄 추천(조건 필터 + 다중 선택·전체 선택)을
 * 한 시트에서 처리한다. 화질·해상도 프리셋 3종과 원본 처리 방식(원본 유지 / 변환 성공분만 OS 30일 휴지통)을
 * 사용자가 직접 고르고, 진행률·중단·완료 리포트(변환 완료 N장 · 건너뜀 M장 · 실패 K장 · 총 절감 X GB (YY%))를 보여 준다.
 * 큰 글꼴 배율에서도 버튼·칩·문구가 잘리지 않도록 FlowRow 와 maxLines=2 를 사용한다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JpgOptimizeSheet(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    onDismiss: () -> Unit
) {
    val j = state.jpgOptimize ?: return
    val byId = remember(state.allPhotos) { state.allPhotos.associateBy { it.id } }
    val candidates: List<GalleryPhoto> = remember(
        state.allPhotos, state.favoriteIds, state.excludedBuckets,
        j.mode, j.candidateIds, j.filter, j.protectFavorites
    ) {
        when (j.mode) {
            JpgOptimizeMode.SELECTED -> j.candidateIds.mapNotNull { byId[it] }
            JpgOptimizeMode.BATCH -> JpgOptimizeRules.batchCandidates(
                photos = state.allPhotos,
                filter = j.filter,
                favoriteIds = state.favoriteIds,
                protectFavorites = j.protectFavorites,
                excludedBuckets = state.excludedBuckets
            )
        }
    }
    val filterCounts = remember(state.allPhotos, state.favoriteIds, state.excludedBuckets, j.protectFavorites) {
        JpgBatchFilter.entries.associateWith { f ->
            JpgOptimizeRules.batchCandidates(state.allPhotos, f, state.favoriteIds, j.protectFavorites, state.excludedBuckets).size
        }
    }
    val selectedPhotos = remember(candidates, j.selectedIds) { candidates.filter { it.id in j.selectedIds } }
    val selectedBytes = remember(selectedPhotos) { selectedPhotos.sumOf { it.sizeBytes } }
    val allSelected = candidates.isNotEmpty() && candidates.all { it.id in j.selectedIds }

    Dialog(
        onDismissRequest = { if (!j.running) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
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
                // 헤더
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "🗜 JPG 용량 최적화",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            when (j.mode) {
                                JpgOptimizeMode.SELECTED -> "① 선택한 사진만 변환 · ${j.sourceLabel}"
                                JpgOptimizeMode.BATCH -> "② 대용량 일괄 추천 변환 · 즐겨찾기 보호 ${if (j.protectFavorites) "ON" else "OFF"}"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { if (j.running) viewModel.cancelJpgOptimize() else onDismiss() }) {
                        Text("✕", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }

                val report = j.report
                when {
                    j.showAlreadyTrash && j.alreadyPairs.isNotEmpty() -> JpgAlreadyTrashContent(
                        j = j,
                        viewModel = viewModel
                    )

                    j.finished && report != null -> JpgResultContent(
                        state = state,
                        j = j,
                        report = report,
                        viewModel = viewModel,
                        onDismiss = onDismiss
                    )

                    j.running -> JpgRunningContent(j = j, onCancel = viewModel::cancelJpgOptimize)

                    else -> JpgConfigContent(
                        state = state,
                        j = j,
                        candidates = candidates,
                        filterCounts = filterCounts,
                        selectedPhotos = selectedPhotos,
                        selectedBytes = selectedBytes,
                        allSelected = allSelected,
                        viewModel = viewModel,
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.JpgConfigContent(
    state: UiState,
    j: JpgOptimizeState,
    candidates: List<GalleryPhoto>,
    filterCounts: Map<JpgBatchFilter, Int>,
    selectedPhotos: List<GalleryPhoto>,
    selectedBytes: Long,
    allSelected: Boolean,
    viewModel: PhotoCleanerViewModel,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── ①/② 변환 대상 ──────────────────────────────────────────
            JpgSectionCard(title = "📸 변환할 사진") {
                if (j.mode == JpgOptimizeMode.BATCH) {
                    Text(
                        "조건을 고르면 후보를 모아요. 사진을 탭해 고르거나 빼고, 전체 선택으로 한 번에 담을 수 있어요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        JpgBatchFilter.entries.forEach { f ->
                            FilterChip(
                                selected = j.filter == f,
                                onClick = { viewModel.setJpgFilter(f) },
                                label = {
                                    Text(
                                        "${f.label} ${filterCounts[f] ?: 0}",
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        FilterChip(
                            selected = j.protectFavorites,
                            onClick = { viewModel.setJpgProtectFavorites(!j.protectFavorites) },
                            label = {
                                Text(
                                    if (j.protectFavorites) "⭐ 즐겨찾기 보호 ON" else "⭐ 즐겨찾기 보호 OFF",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (allSelected) viewModel.clearJpgSelection()
                            else viewModel.selectJpgMany(candidates.map { it.id })
                        },
                        enabled = candidates.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (allSelected) "선택 해제" else "후보 전체 선택",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text(
                        "고른 사진 ${candidates.size}장 중 선택된 사진만 변환해요. 빼고 싶은 사진은 탭해서 해제하세요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
                Text(
                    "후보 ${candidates.size}장 · 선택 ${selectedPhotos.size}장 · 선택 용량 ${formatBytes(selectedBytes)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (candidates.isEmpty()) {
                    Text(
                        if (j.mode == JpgOptimizeMode.BATCH) "조건에 맞는 사진이 없어요. 다른 조건을 골라 보세요."
                        else "변환할 사진이 없어요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                } else {
                    val shown = candidates.take(60)
                    shown.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            row.forEach { p ->
                                JpgCandidateTile(
                                    photo = p,
                                    selected = p.id in j.selectedIds,
                                    onClick = { viewModel.toggleJpgSelection(p.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (candidates.size > shown.size) {
                        Text(
                            "… 외 ${candidates.size - shown.size}장 더 있어요 (전체 선택으로 모두 담을 수 있어요)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }

            // ── 화질·해상도 프리셋 ─────────────────────────────────────
            JpgSectionCard(title = "🎚 화질·해상도 프리셋") {
                JpgPreset.entries.forEach { p ->
                    JpgOptionRow(
                        selected = j.preset == p,
                        title = p.title + if (p == JpgPreset.KEEP85) " · 기본 추천" else "",
                        desc = p.desc,
                        onClick = { viewModel.setJpgPreset(p) }
                    )
                }
            }

            // ── 원본 처리 방식 (♻️ 30일 휴지통 설정 기억) ────────────────────
            val trashSupported = JpgOptimizeRules.supportsTrash(Build.VERSION.SDK_INT)
            JpgSectionCard(title = "🗂 원본 처리 방식 · ♻️ 설정 기억됨") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (j.trashOriginals) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                        .then(
                            if (trashSupported && !j.running) Modifier.clickable { viewModel.setJpgTrashOriginals(!j.trashOriginals) }
                            else Modifier
                        )
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "♻️ JPG 변환 후 원본을 30일 휴지통으로 보내기 (기억됨)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = if (j.trashOriginals) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            lineHeight = 19.sp
                        )
                        Text(
                            if (!trashSupported) "원본 30일 휴지통 이동은 Android 11 이상에서만 지원해요. 이 기기에서는 원본을 그대로 두고 변환본만 저장해요."
                            else if (j.trashOriginals) "켜짐 — 변환 성공 + 용량이 3% 이상 줄어든 사진만 원본을 OS 30일 휴지통으로 보내요. 실패·건너뜀 사진은 원본을 그대로 둬요."
                            else "꺼짐 — 원본은 그대로 두고 새 JPG만 ${JpgOptimizeRules.folderLabel()}에 저장해요.",
                            fontSize = 12.sp,
                            color = if (j.trashOriginals) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = j.trashOriginals && trashSupported,
                        onCheckedChange = { viewModel.setJpgTrashOriginals(it) },
                        enabled = trashSupported && !j.running
                    )
                }
                if (j.trashOriginals && trashSupported) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "⚠️ 변환이 끝나면 성공한 사진만 모아 안드로이드 휴지통 확인창을 한 번 띄워요. 승인하면 원본이 30일 휴지통으로 가고, 30일 안에 ♻️ 휴지통 복원으로 되돌릴 수 있어요.\n" +
                                JpgOptimizeRules.trashHonestNotice(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            JpgOptimizeRules.trashHonestNotice(),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // ── 🔎 v1.8.4 이미 최적화된 원본 정리 (방금 용량이 늘어난 기기 바로 구제) ──────────
            val alreadyFound = remember(state.allPhotos, state.favoriteIds) {
                JpgOptimizeRules.findAlreadyOptimizedOriginals(
                    allPhotos = state.allPhotos,
                    favoriteIds = state.favoriteIds,
                    protectFavorites = true
                )
            }
            val alreadyOriginalBytes = remember(alreadyFound) { alreadyFound.sumOf { it.original.sizeBytes } }
            JpgSectionCard(title = "🔎 이미 최적화된 원본 정리") {
                Text(
                    "이전에 JPG 최적화로 만든 변환본(${JpgOptimizeRules.folderLabel()})과 짝이 맞는 원본이 아직 남아 있으면 변환본과 원본이 둘 다 있어 용량이 더 커요. 짝을 찾은 원본을 확인한 뒤에만 OS 30일 휴지통으로 보내요.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                if (alreadyFound.isEmpty()) {
                    Text(
                        "찾은 짝이 없어요. 변환본이 없거나 이미 원본이 정리됐어요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                } else {
                    Text(
                        "짝을 찾은 원본 ${alreadyFound.size}장 · 원본 ${formatBytes(alreadyOriginalBytes)} (변환본보다 큰 원본만)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        lineHeight = 18.sp
                    )
                    OutlinedButton(
                        onClick = viewModel::openAlreadyOptimizedTrash,
                        enabled = !j.running,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Text(
                            "🔎 이미 최적화된 원본 찾아 휴지통 (${alreadyFound.size}장 · ${JpgOptimizeRules.formatSaved(alreadyOriginalBytes)})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // 하단 시작 버튼
        Button(
            onClick = viewModel::startJpgOptimize,
            enabled = selectedPhotos.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                "🗜 선택한 ${selectedPhotos.size}장 변환 시작 · 원본 ${formatBytes(selectedBytes)}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("닫기", fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun ColumnScope.JpgRunningContent(j: JpgOptimizeState, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "🗜 JPG 최적화 중…",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { if (j.total > 0) j.done.toFloat() / j.total else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    JpgOptimizeRules.progressText(j.done, j.total, j.savedBytes),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "프리셋: ${j.preset.label}\n원본: ${if (j.trashOriginals) "♻️ 변환 성공분만 30일 휴지통" else "🛡️ 원본 유지 · 변환본 새 저장"}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
        }
        Button(
            onClick = onCancel,
            enabled = !j.cancelRequested,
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
                if (j.cancelRequested) "⏹ 중단하는 중…" else "⏹ 중단",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        }
        Text(
            "한 장씩 순차로 변환하고 끝난 사진은 바로 메모리에서 내려요. 앱을 닫거나 화면을 나가도 원본은 그대로예요.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun ColumnScope.JpgResultContent(
    state: UiState,
    j: JpgOptimizeState,
    report: com.bestphoto.cleaner.analysis.JpgOptimizeReport,
    viewModel: PhotoCleanerViewModel,
    onDismiss: () -> Unit
) {
    val existingIds = remember(state.allPhotos) { state.allPhotos.mapTo(HashSet()) { it.id } }
    val pendingTrash = remember(report, existingIds, j.trashApproved) {
        JpgOptimizeRules.pendingTrashOriginals(report.items, existingIds, j.trashApproved)
    }
    val pendingBytes = remember(pendingTrash, report) {
        val ids = pendingTrash.toSet()
        report.items.filter { it.id in ids }.sumOf { it.originalBytes }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (j.cancelled) "⏹ 중단됨 — 여기까지 변환한 결과" else "✅ JPG 최적화 완료",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        JpgOptimizeRules.summaryText(report),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        lineHeight = 20.sp
                    )
                    Text(
                        "📁 새 JPG 저장 위치: ${JpgOptimizeRules.folderLabel()}\n프리셋: ${j.preset.label}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )
                    if (j.trashOriginals) {
                        val status = when {
                            j.trashApproved == true -> "♻️ 원본 ${j.trashCount}장을 30일 휴지통으로 옮겼어요. ♻️ 휴지통 복원 버튼으로 30일 안에 되돌릴 수 있어요."
                            j.trashApproved == false -> "🛡️ 원본 휴지통 이동을 취소했어요. 원본은 그대로 있어요."
                            j.trashRequested && j.trashApproved == null -> "♻️ 원본 ${j.trashCount}장을 30일 휴지통으로 옮길지 시스템 확인창에서 승인해 주세요."
                            j.cancelled -> "⏹ 중단해서 원본은 휴지통으로 보내지 않았어요. 원본은 그대로예요."
                            else -> "🛡️ 이번에는 휴지통으로 보낼 성공 사진이 없어서 원본을 그대로 뒀어요."
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                status,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        Text(
                            "🛡️ 원본은 전혀 건드리지 않았어요. 새 JPG만 ${JpgOptimizeRules.folderLabel()}에 저장했어요.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp
                        )
                    }
                    if (pendingTrash.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "⚠️ 아직 휴지통으로 안 보낸 성공 원본 ${pendingTrash.size}장(${formatBytes(pendingBytes)})이 남아 있어요. " +
                                    JpgOptimizeRules.trashHonestNotice(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (report.items.isNotEmpty()) {
                JpgSectionCard(title = "📋 사진별 결과 (${report.items.size}장)") {
                    report.items.forEach { item -> JpgResultRow(item) }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        if (pendingTrash.isNotEmpty() && j.trashApproved != true) {
            Button(
                onClick = viewModel::trashPendingJpgOriginals,
                enabled = !j.running && JpgOptimizeRules.supportsTrash(Build.VERSION.SDK_INT),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    "♻️ 변환된 원본 ${pendingTrash.size}장 지금 휴지통으로 보내기",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("닫기", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 2, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** 🔎 v1.8.4 이미 최적화된 원본 확인 목록 — 유저가 고른 원본만 OS 30일 휴지통으로 보낸다 */
@Composable
private fun ColumnScope.JpgAlreadyTrashContent(
    j: JpgOptimizeState,
    viewModel: PhotoCleanerViewModel
) {
    val pairs = j.alreadyPairs
    val selected = remember(pairs, j.alreadySelectedIds) { pairs.filter { it.original.id in j.alreadySelectedIds } }
    val selectedBytes = remember(selected) { selected.sumOf { it.original.sizeBytes } }
    val allSelected = pairs.isNotEmpty() && pairs.all { it.original.id in j.alreadySelectedIds }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "🔎 이미 최적화된 원본 확인",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "짝을 찾은 원본 ${pairs.size}장 중 선택한 ${selected.size}장 · ${formatBytes(selectedBytes)}. " +
                            "사진을 탭하면 선택에서 빼요. ⭐ 즐겨찾기 원본과 같은 폴더 사진은 찾을 때부터 제외했어요.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        lineHeight = 18.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            JpgOptimizeRules.trashHonestNotice(),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.selectAllAlreadyOriginals(!allSelected) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (allSelected) "선택 해제" else "전체 선택",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            JpgSectionCard(title = "🤝 변환본 ↔ 원본 짝 (${pairs.size}장)") {
                pairs.forEach { pair ->
                    JpgAlreadyPairRow(
                        pair = pair,
                        selected = pair.original.id in j.alreadySelectedIds,
                        onClick = { viewModel.toggleAlreadyOriginal(pair.original.id) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Button(
            onClick = viewModel::trashSelectedAlreadyOriginals,
            enabled = selected.isNotEmpty() && JpgOptimizeRules.supportsTrash(Build.VERSION.SDK_INT),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                "♻️ 선택한 원본 ${selected.size}장 휴지통으로 보내기 · ${formatBytes(selectedBytes)}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        OutlinedButton(
            onClick = viewModel::cancelAlreadyOptimizedTrash,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("← 돌아가기", fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun JpgAlreadyPairRow(pair: OptimizedOriginalPair, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = pair.original.uri,
                contentDescription = pair.original.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "${if (selected) "✓" else "○"} ${pair.original.displayName}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "원본 ${formatBytes(pair.original.sizeBytes)} → 변환본 ${pair.copy.displayName} ${formatBytes(pair.copy.sizeBytes)} " +
                    "(-${JpgOptimizeRules.savingsPercent(pair.original.sizeBytes, pair.copy.sizeBytes)}%)",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun JpgResultRow(item: JpgItemResult) {
    val line = when (item.status) {
        JpgItemStatus.CONVERTED -> "✅ ${item.name} → ${item.newName} · ${formatBytes(item.originalBytes)} → ${formatBytes(item.newBytes)} (-${JpgOptimizeRules.savingsPercent(item.originalBytes, item.newBytes)}%)"
        JpgItemStatus.SKIPPED -> "⏭ ${item.name} · ${formatBytes(item.originalBytes)} — 이미 최적화됨(건너뜀)"
        JpgItemStatus.FAILED -> "⚠️ ${item.name} — ${item.reason.ifBlank { "변환 실패" }}"
    }
    Text(
        line,
        fontSize = 12.sp,
        color = when (item.status) {
            JpgItemStatus.CONVERTED -> MaterialTheme.colorScheme.onSurface
            JpgItemStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
            JpgItemStatus.FAILED -> MaterialTheme.colorScheme.error
        },
        lineHeight = 16.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun JpgSectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            content()
        }
    }
}

@Composable
private fun JpgOptionRow(
    selected: Boolean,
    title: String,
    desc: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            if (selected) "●" else "○",
            fontSize = 15.sp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp, top = 1.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                desc,
                fontSize = 12.sp,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 후보 사진 타일 — 정사각형 썸네일 + 우상단 체크 원 + 하단 얇은 용량 캡션 (dp 고정 글자) */
@Composable
private fun JpgCandidateTile(
    photo: GalleryPhoto,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val density = LocalDensity.current
    val captionSp = with(density) { 10.dp.toSp() }
    val checkSp = with(density) { 12.dp.toSp() }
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
        if (selected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            )
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
        ) {
            Text(
                formatBytes(photo.sizeBytes),
                fontSize = captionSp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.35f)
                )
                .then(
                    if (selected) Modifier
                    else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.95f), CircleShape)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (selected) "✓" else "",
                fontSize = checkSp,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
                maxLines = 1
            )
        }
    }
}
