package com.bestphoto.cleaner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.analysis.YearAlbumPicker
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.ViewSize

@Composable
fun RecommendedPhotoCard(
    scored: ScoredPhoto,
    sharpest: Boolean,
    kept: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleKeep: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = scored.photo.uri,
            contentDescription = scored.photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick)
        )
        // 아래쪽 글자 가독성용 어두운 그라데이션
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(110.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                    )
                )
        )
        // 💛 추억 추천 배지
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(SoftYellow)
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                "💛 추억 추천",
                color = Color(0xFF5C4300),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
        RoundToggle(
            label = if (favorite) "⭐" else "☆",
            active = favorite,
            activeColor = MaterialTheme.colorScheme.secondary,
            size = 40.dp,
            onClick = onToggleFavorite,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                PhotoScoring.memoryReasonLine(scored.features, sharpest, isTop = true),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                KeepStatePill(
                    kept = kept,
                    favorite = favorite,
                    compact = false,
                    onClick = onToggleKeep
                )
                Spacer(Modifier.width(8.dp))
                // 🛡 v1.8.5 — 큰 글꼴에서 배지와 안내 문구가 겹치지 않게 남는 폭 안에서 줄바꿈한다
                Text(
                    "사진을 누르면 크게 비교",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    lineHeight = 14.sp,
                    textAlign = TextAlign.End,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun KeepStatePill(kept: Boolean, favorite: Boolean, compact: Boolean, onClick: () -> Unit) {
    val bg = when {
        favorite -> MaterialTheme.colorScheme.secondary
        kept -> GoodGreen
        else -> MaterialTheme.colorScheme.error
    }
    val fg = when {
        favorite -> MaterialTheme.colorScheme.onSecondary
        kept -> Color.White
        else -> MaterialTheme.colorScheme.onError
    }
    val label = when {
        favorite -> if (compact) "⭐" else "⭐ 보호 중"
        kept -> if (compact) "✓ 남김" else "✓ 남길 사진"
        else -> if (compact) "정리" else "정리 대상"
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 11.dp, vertical = if (compact) 4.dp else 6.dp)
    ) {
        Text(
            label,
            color = fg,
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

// ── 🕒 타임라인 탭 ─────────────────────────────────────────────────────

/** 그룹의 '다른 컷'과 '낱장 컷'에 쓰는 큰 사진 타일 */
@Composable
fun MemoryPhotoTile(
    scored: ScoredPhoto,
    kept: Boolean,
    favorite: Boolean,
    columns: Int,
    onClick: () -> Unit,
    onToggleKeep: (() -> Unit)?,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(if (columns == 1) 16.dp else if (columns == 2) 14.dp else 10.dp)
    val btn: Dp = if (columns >= 4) 24.dp else if (columns == 3) 28.dp else 36.dp
    val pad: Dp = if (columns >= 4) 3.dp else if (columns == 3) 4.dp else 7.dp
    Box(
        modifier = modifier
            .then(
                if (columns == 1) Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                else Modifier.aspectRatio(1f)
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = scored.photo.uri,
            contentDescription = scored.photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick)
        )
        if (kept) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.5.dp, MaterialTheme.colorScheme.secondary, shape)
            )
        }
        RoundToggle(
            label = if (favorite) "⭐" else "☆",
            active = favorite,
            activeColor = MaterialTheme.colorScheme.secondary,
            size = btn,
            fontSize = if (columns >= 4) 10 else if (columns == 3) 12 else 15,
            onClick = onToggleFavorite,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(pad)
        )
        if (onToggleKeep != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(pad)
            ) {
                KeepStatePill(kept = kept, favorite = favorite, compact = true, onClick = onToggleKeep)
            }
        }
    }
}

// ── 📅 달력 탭 (월간 달력 + 날짜 탭 → 그 날 사진 큰 그리드) ──────────────────

@Composable
fun TimelinePhotoCell(
    photo: GalleryPhoto,
    selected: Boolean,
    favorite: Boolean,
    important: Boolean,
    memo: String,
    viewSize: ViewSize,
    onToggleSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val feed = viewSize == ViewSize.FEED
    val dense = viewSize.columns >= 3
    val shape = RoundedCornerShape(if (feed) 18.dp else if (viewSize == ViewSize.TWO) 14.dp else 10.dp)
    val btn: Dp = if (feed) 38.dp else if (viewSize == ViewSize.TWO) 34.dp else if (viewSize == ViewSize.THREE) 28.dp else 24.dp
    val pad: Dp = if (feed) 8.dp else if (viewSize == ViewSize.TWO) 6.dp else 3.dp
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .then(
                    if (feed) Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                    else Modifier.aspectRatio(1f)
                )
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(photo.id) {
                        detectTapGestures(onTap = { onOpen() })
                    }
            )

            if (selected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                        .border(3.dp, MaterialTheme.colorScheme.primary, shape)
                )
            }
            if (favorite) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(2.5.dp, MaterialTheme.colorScheme.secondary, shape)
                )
            }

            // ⭐ 즐겨찾기 토글 — 왼쪽 위
            RoundToggle(
                label = if (favorite) "⭐" else "☆",
                active = favorite,
                activeColor = MaterialTheme.colorScheme.secondary,
                size = btn,
                fontSize = if (dense) 12 else 15,
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(pad)
            )

            // ✓ 정리 대상 토글 — 오른쪽 위
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(pad),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundToggle(
                    label = if (selected) "✓" else "",
                    active = selected,
                    activeColor = MaterialTheme.colorScheme.primary,
                    size = btn,
                    fontSize = if (dense) 13 else 15,
                    onClick = onToggleSelect
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(pad)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = if (dense) 6.dp else 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        if (dense) "정리" else "정리 대상",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = if (dense) 9.sp else 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            // v1.4.0 — ⭐ 중요 순간 · 💬 성장 메모 배지 (오른쪽 아래)
            if (important || memo.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(pad),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (important) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SoftYellow)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                if (dense) "⭐" else "⭐ 중요",
                                color = Color(0xFF5C4300),
                                fontSize = if (dense) 8.sp else 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (memo.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "💬",
                                color = Color.White,
                                fontSize = if (dense) 8.sp else 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        if (feed) {
            Spacer(Modifier.height(6.dp))
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    formatDate(photo.dateTakenMs),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "${formatBytes(photo.sizeBytes)} · ${photo.bucketName}" +
                        if (favorite) " · ⭐ 즐겨찾기(보호 중)" else "",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (memo.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "💬 $memo",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (important) {
                    Text(
                        "⭐ 중요 순간",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF8A6500),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ── 📅 달력 탭 (월간 달력 + 날짜 탭 → 그 날 사진 큰 그리드) ──────────────────

// ── 전체 화면 타임라인 미리보기 (두 번 탭 확대 · 정리 대상 토글 · ⭐ · 💬 메모) ──────────

@Composable
fun FavoriteTile(
    photo: GalleryPhoto,
    columns: Int,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val feed = columns == 1
    val shape = RoundedCornerShape(if (feed) 18.dp else if (columns == 2) 14.dp else 10.dp)
    val btn: Dp = if (feed) 38.dp else if (columns == 2) 34.dp else if (columns >= 4) 24.dp else 28.dp
    val pad: Dp = if (feed) 8.dp else if (columns == 2) 6.dp else 3.dp
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .then(if (feed) Modifier.fillMaxWidth().aspectRatio(4f / 3f) else Modifier.aspectRatio(1f))
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onClick)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.5.dp, MaterialTheme.colorScheme.secondary, shape)
            )
            RoundToggle(
                label = "⭐",
                active = true,
                activeColor = MaterialTheme.colorScheme.secondary,
                size = btn,
                fontSize = if (columns >= 4) 10 else if (columns == 3) 12 else 15,
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(pad)
            )
        }
        if (feed) {
            Spacer(Modifier.height(6.dp))
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(
                    formatDate(photo.dateTakenMs),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "${formatBytes(photo.sizeBytes)} · ${photo.bucketName} · ⭐ 즐겨찾기(보호 중)",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** v1.4.0 나란히 비교 타일 — 큰 사진 + 추천 이유 배지 + 남김/즐겨찾기 직접 선택 */
@Composable
fun SideBySideTile(
    scored: ScoredPhoto,
    isTop: Boolean,
    sharpest: Boolean,
    kept: Boolean,
    favorite: Boolean,
    onOpenZoom: () -> Unit,
    onToggleKeep: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = scored.photo.uri,
                contentDescription = scored.photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onOpenZoom)
            )
            if (kept) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(
                            2.5.dp,
                            if (favorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            shape
                        )
                )
            }
            if (isTop) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SoftYellow)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("💛 추천", color = Color(0xFF5C4300), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
            RoundToggle(
                label = if (favorite) "⭐" else "☆",
                active = favorite,
                activeColor = MaterialTheme.colorScheme.secondary,
                size = 32.dp,
                fontSize = 13,
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
            ) {
                KeepStatePill(kept = kept, favorite = favorite, compact = true, onClick = onToggleKeep)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text("🔍 크게", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        // 베스트 컷 추천 이유 배지
        Text(
            PhotoScoring.memoryBadges(scored.features, sharpest, isTop).joinToString(" · "),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${formatBytes(scored.photo.sizeBytes)} · ${scored.photo.bucketName}",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PickTile(
    photo: GalleryPhoto,
    included: Boolean,
    reasons: List<YearAlbumPicker.Reason>,
    added: Boolean,
    columns: Int,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(if (columns == 1) 16.dp else if (columns == 2) 12.dp else 8.dp)
    val btn: Dp = if (columns >= 4) 22.dp else if (columns == 3) 26.dp else 34.dp
    val pad: Dp = if (columns >= 4) 2.dp else if (columns == 3) 3.dp else 5.dp
    Box(
        modifier = Modifier
            .aspectRatio(if (columns == 1) 4f / 3f else 1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(if (included) Modifier else Modifier.graphicsLayer { alpha = 0.3f })
                .clickable(onClick = onClick)
        )
        if (included) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.dp, MaterialTheme.colorScheme.primary, shape)
            )
        }
        RoundToggle(
            label = if (included) "✓" else "",
            active = included,
            activeColor = MaterialTheme.colorScheme.primary,
            size = btn,
            fontSize = if (columns >= 3) 11 else 14,
            onClick = onClick,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(pad)
        )
        val badge = if (added) "➕" else reasons.joinToString("") { it.emoji }
        if (badge.isNotEmpty() && included) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(pad)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    badge,
                    color = Color.White,
                    fontSize = if (columns >= 3) 9.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
