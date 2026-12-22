package com.bestphoto.cleaner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.AutoCull

/**
 * ✂️ v1.7.0 예산형 Auto-Cull 드라이런 미리보기 시트
 *
 * 상위 N장(3/5/10/20장 · 비율 20%)을 고르면, 지우기 전에
 * ① 남길 사진(베스트 컷 + ⭐ 즐겨찾기 무조건 보호)과 ② 정리 후보·확보 예상 용량을 먼저 보여 준다.
 * 사진을 탭해 포함/제외를 바꿀 수 있고, 확인을 눌러야 OS 30일 휴지통 요청이 뜬다.
 */
@Composable
internal fun AutoCullSheet(
    title: String,
    photos: List<ScoredPhoto>,
    favoriteIds: Set<Long>,
    onConfirm: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val candidates = remember(photos, favoriteIds) {
        photos.map {
            AutoCull.Candidate(
                id = it.photo.id,
                sizeBytes = it.photo.sizeBytes,
                score = it.memorable,
                favorite = it.photo.id in favoriteIds
            )
        }
    }
    var budget by remember { mutableStateOf(AutoCull.Budget.TOP10) }
    var plan by remember(candidates) { mutableStateOf(AutoCull.plan(candidates, budget)) }
    val byId = remember(photos) { photos.associateBy { it.photo.id } }
    val keepPhotos = plan.keepIds.mapNotNull { byId[it] }
    val deletePhotos = plan.deleteIds.mapNotNull { byId[it] }
    val favoriteCount = candidates.count { it.favorite }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "✂️ 상위 N장만 남기기 · 미리보기",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AutoCull.Budget.entries.forEach { b ->
                        FilterChip(
                            selected = budget == b,
                            onClick = {
                                budget = b
                                plan = AutoCull.plan(candidates, b)
                            },
                            label = { Text(b.label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "💛 남길 ${plan.keepIds.size}장 (⭐ 즐겨찾기 ${favoriteCount}장 보호 포함) · 🧹 정리 후보 ${plan.deleteIds.size}장",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2
                        )
                        Text(
                            "확보 예상 ${formatBytes(plan.savedBytes)} · 탭해서 포함/제외를 바꿀 수 있어요",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2
                        )
                    }
                }
                if (candidates.isEmpty()) {
                    Text(
                        "분석된 사진이 없어요. 먼저 ✨ 추천 분석을 해 주세요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item(span = { GridItemSpan(3) }) {
                            Text(
                                "💛 남길 사진 ${keepPhotos.size}장 — 탭하면 정리 후보로 옮겨요 (⭐ 즐겨찾기는 보호)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        gridItems(keepPhotos, key = { "ac-k-${it.photo.id}" }) { sp ->
                            val fav = sp.photo.id in favoriteIds
                            AutoCullTile(
                                scored = sp,
                                label = if (fav) "⭐ 보호" else "✓ 남김",
                                labelBg = if (fav) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                labelFg = if (fav) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary,
                                onClick = { if (!fav) plan = AutoCull.toggle(candidates, plan, sp.photo.id) }
                            )
                        }
                        item(span = { GridItemSpan(3) }) {
                            Text(
                                "🧹 정리 후보 ${deletePhotos.size}장 — 탭하면 남길 사진으로 옮겨요 · ${formatBytes(plan.savedBytes)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        gridItems(deletePhotos, key = { "ac-d-${it.photo.id}" }) { sp ->
                            AutoCullTile(
                                scored = sp,
                                label = "🗑 정리",
                                labelBg = MaterialTheme.colorScheme.error,
                                labelFg = MaterialTheme.colorScheme.onError,
                                onClick = { plan = AutoCull.toggle(candidates, plan, sp.photo.id) }
                            )
                        }
                    }
                }
                Button(
                    onClick = { onConfirm(plan.deleteIds) },
                    enabled = plan.deleteIds.isNotEmpty(),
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
                        if (plan.deleteIds.isNotEmpty()) {
                            "선택한 ${plan.deleteIds.size}장 30일 휴지통으로 보내기 · ${formatBytes(plan.savedBytes)}"
                        } else {
                            "정리할 사진이 없어요"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "확인하면 안드로이드 시스템 휴지통 확인창이 한 번 더 뜨고, ♻️ 휴지통 복원으로 30일 안에 되돌릴 수 있어요.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text("취소", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AutoCullTile(
    scored: ScoredPhoto,
    label: String,
    labelBg: Color,
    labelFg: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = scored.photo.uri,
            contentDescription = scored.photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = labelBg,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            Text(
                label,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = labelFg,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}
