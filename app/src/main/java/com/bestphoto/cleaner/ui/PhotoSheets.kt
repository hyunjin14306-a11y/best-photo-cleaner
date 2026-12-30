package com.bestphoto.cleaner.ui

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bestphoto.cleaner.data.DeleteReviewRules
import com.bestphoto.cleaner.data.TrashRestoreRules
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** 🧐 삭제 전 최종 검토 시트 한 칸 — 사진과 동영상을 공통으로 보여 준다 (v1.8.0) */
data class ReviewItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val isVideo: Boolean
)

// ── ♻️ v1.5.0 OS 휴지통 복원 모달 — 선택 복원 / 전체 복원 ────────────────────

@Composable
fun DeleteReviewDialog(
    origin: PhotoCleanerViewModel.DeleteOrigin,
    items: List<ReviewItem>,
    keptIds: Set<Long>,
    favoriteIds: Set<Long>,
    timelineSelectedIds: Set<Long>,
    onTogglePhoto: (Long) -> Unit,
    onConfirm: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
    extraNotice: String? = null
) {
    val isVideo = origin == PhotoCleanerViewModel.DeleteOrigin.VIDEO
    val unit = if (isVideo) "개" else "장"
    val candidateIds = remember(items) { items.map { it.id } }
    val excludedIds = remember(candidateIds, keptIds, timelineSelectedIds, origin) {
        when (origin) {
            PhotoCleanerViewModel.DeleteOrigin.MEMORY -> candidateIds.filter { it in keptIds }.toSet()
            PhotoCleanerViewModel.DeleteOrigin.TIMELINE,
            PhotoCleanerViewModel.DeleteOrigin.MISSING,
            PhotoCleanerViewModel.DeleteOrigin.VIDEO -> candidateIds.filter { it !in timelineSelectedIds }.toSet()
        }
    }
    val remaining = remember(candidateIds, excludedIds, favoriteIds) {
        DeleteReviewRules.remaining(candidateIds, excludedIds, favoriteIds)
    }
    val remainingBytes = remember(remaining, items) {
        val map = items.associateBy { it.id }
        remaining.sumOf { map[it]?.sizeBytes ?: 0L }
    }
    val removedCount = candidateIds.size - remaining.size

    SheetScaffold(
        onDismiss = onDismiss,
        header = {
            Text(
                if (isVideo) "🧐 동영상 삭제 전 최종 검토" else "🧐 삭제 전 최종 검토",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
    ) {
        Text(
            (if (isVideo) "동영상을 탭하면" else "사진을 탭하면") + " 삭제에서 빼고 '남김'으로 바꿔요. 다시 탭하면 되돌아와요.\n" +
                "남은 것만 안드로이드 30일 휴지통으로 보내고, 다음 단계에서 시스템 확인창이 한 번 더 떠요.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 17.sp
        )
        if (extraNotice != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    extraNotice,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
        Text(
            "삭제 예정 ${remaining.size}$unit · ${formatBytes(remainingBytes)}" +
                if (removedCount > 0) "  ·  제외(남김) ${removedCount}$unit" else "",
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 350.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            gridItems(items, key = { "rv-${it.id}" }) { item ->
                val willDelete = item.id in remaining
                val shape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onTogglePhoto(item.id) }
                ) {
                    if (item.isVideo) {
                        VideoThumb(
                            id = item.id,
                            uri = item.uri,
                            contentDescription = item.displayName,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (willDelete) Modifier else Modifier.graphicsLayer(alpha = 0.35f))
                        )
                    } else {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (willDelete) Modifier else Modifier.graphicsLayer(alpha = 0.35f))
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (willDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            if (willDelete) "✓ 삭제" else "✕ 남김",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (willDelete) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
        Button(
            onClick = { onConfirm(remaining) },
            enabled = DeleteReviewRules.canConfirm(remaining.size),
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
                DeleteReviewRules.confirmLabel(remaining.size).let { if (isVideo) it.replace("장", "개") else it },
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("취소", fontWeight = FontWeight.Bold)
        }
    }
}

// ── ✨ 추억 추천 탭 ─────────────────────────────────────────────────────

@Composable
fun TrashDialog(
    state: UiState,
    onRestore: (List<Long>) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val trash = state.trashPhotos
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val validIds = remember(trash) { trash.map { it.id }.toSet() }
    val selection = remember(selected, validIds) { selected.filterTo(HashSet()) { it in validIds } }
    val now = remember(trash.size, state.trashLoaded) { System.currentTimeMillis() }

    SheetScaffold(
        onDismiss = onDismiss,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "♻️ 휴지통 복원",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRefresh) { Text("↻ 새로고침", fontSize = 12.sp) }
            }
        },
    ) {
        Text(
            "안드로이드 30일 휴지통에 있는 사진·동영상을 골라 원래 갤러리로 되돌려요. 복원은 기기 안에서 바로 이뤄지고 외부로 나가지 않아요.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 17.sp
        )
        when {
            !TrashRestoreRules.canListTrash(Build.VERSION.SDK_INT) -> {
                Text(
                    "♻️ 휴지통 복원은 Android 11 이상에서만 지원돼요.\n삼성 갤러리 → ≡ → 휴지통에서 복구해 주세요.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 18.sp
                )
            }
            state.trashLoading && trash.isEmpty() -> {
                Text("휴지통을 확인하는 중…", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trash.isEmpty() -> {
                Text(
                    "휴지통이 비어 있어요.\n이 앱으로 정리한 사진은 30일 동안 여기에 보여요.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
            else -> {
                Text(
                    "휴지통 ${trash.size}건 · 선택 ${selection.size}건",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    gridItems(trash, key = { "tr-${it.id}" }) { p ->
                        val sel = p.id in selection
                        val days = TrashRestoreRules.daysLeft(p.expiresAtMs, now)
                        val shape = RoundedCornerShape(10.dp)
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(shape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .then(if (sel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                                .clickable { selected = if (sel) selection - p.id else selection + p.id },
                            contentAlignment = Alignment.Center
                        ) {
                            if (p.isVideo) {
                                VideoThumb(
                                    id = p.id,
                                    uri = p.uri,
                                    contentDescription = p.displayName,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("🖼", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AsyncImage(
                                    model = p.uri,
                                    contentDescription = p.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (sel) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        "✓",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (p.expiresAtMs > 0L) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        if (days > 0) "${days}일 남음" else "만료 임박",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selected = if (selection.size == validIds.size && validIds.isNotEmpty()) emptySet() else validIds
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        Text(
                            if (selection.size == validIds.size && validIds.isNotEmpty()) "선택 해제" else "전체 선택",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { onRestore(validIds.toList()) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        Text(
                            "전체 복원 (${trash.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = { onRestore(selection.toList()) },
                    enabled = selection.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        if (selection.isNotEmpty()) "♻️ 선택한 ${selection.size}개 복원" else "♻️ 복원할 항목을 선택하세요",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // OS 정책: 다른 앱(삼성 갤러리 등)에서 삭제한 사진은 이 목록에 보이지 않을 수 있다
        Text(
            "여기서 보이지 않는 사진·동영상은 삼성 갤러리 → ≡ → 휴지통에서 복구할 수 있습니다.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("닫기", fontWeight = FontWeight.Bold)
        }
    }
}
