package com.bestphoto.cleaner.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.ViewSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

// ── v1.3.1 컴팩트 상단 앱바 (1줄: 제목 · ♻️ 휴지통 · 🧪 자가점검 · 새로고침 · 📷 사진만 보기) ────────

@Composable
internal fun HomeTabSwitcher(selected: HomeTab, onSelect: (HomeTab) -> Unit, modifier: Modifier = Modifier) {
    // v1.8.0 — 탭이 6개(빠진 사진·동영상 추가)가 되어 큰 글꼴에서도 잘리지 않게 3개씩 두 줄로 배치한다
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            HomeTab.entries.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    row.forEach { tab ->
                        val sel = tab == selected
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { onSelect(tab) }
                                .padding(horizontal = 2.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                tab.label,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 12.sp,
                                // v1.8.1 — 큰 글꼴에서 '📦 빠진 사진'이 '...'로 잘리지 않게 두 줄까지 허용
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 1줄짜리 컴팩트 대시보드 바 — 연도 선택 · 장수/정리 요약 · 🚫 폴더 제외 · 📚 500장 앨범 */
@Composable
fun CompactDashboardBar(
    yearFilter: Int?,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    totalCount: Int,
    statText: String,
    excludedCount: Int,
    onSelectYear: (Int?) -> Unit,
    onOpenPick: ((Int) -> Unit)?,
    onOpenFolderExclude: () -> Unit,
    trashCount: Int = 0,
    onOpenTrash: () -> Unit = {},
    onOpenJpgBatch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.clickable { expanded = true }
                    ) {
                        Text(
                            (yearFilter?.let { "${it}년" } ?: "전체") + " ▾",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.heightIn(max = 380.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text("전체 연도 · ${years.sumOf { yearCounts[it] ?: 0 }}장", maxLines = 1) },
                            onClick = { expanded = false; onSelectYear(null) }
                        )
                        years.forEach { y ->
                            DropdownMenuItem(
                                text = { Text("${y}년 · ${yearCounts[y] ?: 0}장", maxLines = 1) },
                                onClick = { expanded = false; onSelectYear(y) }
                            )
                        }
                    }
                }
                Text(
                    statText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (excludedCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = if (excludedCount > 0) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenFolderExclude)
                ) {
                    Text(
                        if (excludedCount > 0) "🚫 제외 ${excludedCount}" else "🚫 폴더 제외",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                // 🗜 v1.8.2 별도 상단 진입 버튼 — 대용량 일괄 추천 JPG 용량 줄이기
                if (onOpenJpgBatch != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenJpgBatch)
                    ) {
                        Text(
                            "🗜 용량 줄이기",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                if (onOpenPick != null && yearFilter != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onOpenPick(yearFilter) }
                    ) {
                        Text(
                            "📚 ${yearFilter}년 500장",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                // ♻️ v1.5.0 휴지통 복원 버튼 — 삭제해 보니 원치 않은 사진이 있어도 여기서 원래 갤러리로 되돌린다
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (trashCount > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = if (trashCount > 0) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenTrash)
                ) {
                    Text(
                        if (trashCount > 0) "♻️ 휴지통 복원 ($trashCount)" else "♻️ 휴지통 복원",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (trashCount > 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.width(2.dp))
            }
        }
    }
}

/** 보기 크기 전환: 큰 1열 피드 / 2열 큰 카드 / 3열 모아보기 / 4열 모아보기 */
@Composable
fun ViewSizeToggle(selected: ViewSize, onSelect: (ViewSize) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ViewSize.entries.forEach { size ->
                val sel = size == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (sel) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .then(if (sel) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(9.dp)) else Modifier)
                        .clickable { onSelect(size) }
                        .padding(horizontal = 2.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        size.shortLabel,
                        fontSize = if (ViewSize.entries.size >= 4) 11.sp else 12.sp,
                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 원형 토글 버튼 (⭐ 즐겨찾기 / ✓ 정리 대상) */
@Composable
fun RoundToggle(
    label: String,
    active: Boolean,
    activeColor: Color,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeTextColor: Color = Color.White,
    fontSize: Int = if (size >= 36.dp) 15 else 12
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) activeColor else Color.Black.copy(alpha = 0.45f))
            .then(
                if (active) Modifier else Modifier.border(1.6.dp, Color.White.copy(alpha = 0.92f), CircleShape)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (label.isNotEmpty()) {
            Text(
                label,
                color = if (active) activeTextColor else Color.White,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

fun isSharpest(scored: ScoredPhoto, bestSharp: Float, mode: ShootMode): Boolean =
    PhotoScoring.sharp(scored.features, mode) >= bestSharp - 0.0005f

@Composable
fun ActionPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 🔍 전체 화면 확대 사진 — 두 번 탭 확대/원래대로 + v1.8.1 핀치 줌(1x~5x) · 확대 중 한 손가락 드래그 이동.
 * 1x일 때 한 손가락 좌우 스와이프는 소비하지 않아 HorizontalPager의 이전/다음 넘기기가 그대로 동작한다.
 */
@Composable
internal fun ZoomablePhoto(uri: Uri, contentDescription: String?) {
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var container by remember(uri) { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { container = it }
            .pointerInput(uri) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else { scale = 2.5f }
                })
            }
            .pointerInput(uri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2 || scale > 1f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            scale = (scale * zoomChange).coerceIn(1f, 5f)
                            offset = if (scale > 1f) {
                                clampZoomOffset(offset + panChange, scale, container)
                            } else {
                                Offset.Zero
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale <= 1.02f) { scale = 1f; offset = Offset.Zero }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = uri,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

/** 확대된 사진이 검은 여백 밖으로 너무 멀리 밀리지 않게 이동 범위를 묶는다 */
private fun clampZoomOffset(offset: Offset, scale: Float, container: IntSize): Offset {
    if (container.width <= 0 || container.height <= 0) return offset
    val maxX = container.width * (scale - 1f) / 2f
    val maxY = container.height * (scale - 1f) / 2f
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

internal fun formatBytes(bytes: Long): String {
    // 🩹 v1.8.8 — 숫자와 단위 사이를 줄바꿈 없는 공백(NBSP)으로 묶어 '10.37\nGB'처럼 갈라지지 않게 한다.
    // (v1.8.7은 하단 CTA 한 곳만 바꿨는데, 카드·시트·다른 버튼 등 모든 formatBytes 표시에 똑같이 적용되도록 원천 수정)
    if (bytes <= 0L) return "0\u00A0B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f\u00A0KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f\u00A0MB", mb)
    return String.format(Locale.US, "%.2f\u00A0GB", mb / 1024.0)
}

internal fun formatDate(ms: Long): String {
    if (ms <= 0L) return "날짜 정보 없음"
    return SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(ms))
}
