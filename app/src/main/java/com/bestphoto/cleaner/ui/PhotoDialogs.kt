package com.bestphoto.cleaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.MemoryRecommendation
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.analysis.TasteLearner
import com.bestphoto.cleaner.analysis.TasteProfile
import com.bestphoto.cleaner.analysis.YearAlbumPicker
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.Growth
import com.bestphoto.cleaner.data.GrowthProfile
import com.bestphoto.cleaner.data.PhotoNote
import com.bestphoto.cleaner.data.PhotoNotesStore
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.SwipeAction
import com.bestphoto.cleaner.data.SwipeOrigin
import com.bestphoto.cleaner.data.YearAlbumExporter
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

// ── 그룹 카드 (추천 컷 크게 + 나머지 비교) ────────────────────────────────

/** 👶 성장 프로필 편집 시트 — 애칭·생일(선택)을 직접 입력해 기기 로컬에 저장 */
@Composable
fun ProfileEditDialog(
    growth: GrowthProfile,
    onSave: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var nickname by remember(growth) { mutableStateOf(growth.nickname) }
    var birthdayDigits by remember(growth) {
        mutableStateOf(growth.birthday?.filter { it.isDigit() }?.take(8) ?: "")
    }
    var error by remember { mutableStateOf<String?>(null) }
    val formatted = remember(birthdayDigits) { Growth.formatBirthdayDigits(birthdayDigits) }
    val previewAge = remember(formatted) { Growth.ageLabel(Growth.parseDate(formatted), LocalDate.now()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("👶 성장 프로필") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "입력한 정보는 이 기기 앱 내부에만 저장되고 외부로 나가지 않아요. 비워 두어도 괜찮아요.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { if (it.length <= 24) nickname = it },
                    label = { Text("애칭") },
                    placeholder = { Text(GrowthProfile.DEFAULT_NICKNAME) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formatted,
                    onValueChange = { v ->
                        birthdayDigits = Growth.formatBirthdayDigits(v)
                        error = null
                    },
                    label = { Text("생일 (선택)") },
                    placeholder = { Text("예: 20240510") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = {
                        Text(
                            error ?: when {
                                birthdayDigits.isBlank() -> "비워 두면 월령 배지를 표시하지 않아요."
                                previewAge != null -> "오늘 기준 $previewAge"
                                else -> "8자리 숫자로 입력해 주세요. (예: 20240510)"
                            },
                            fontSize = 11.sp
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val b = formatted.trim()
                if (b.isEmpty()) {
                    onSave(nickname, null)
                } else {
                    val parsed = Growth.parseDate(b)
                    when {
                        parsed == null -> error = "날짜 형식을 확인해 주세요. (예: 20240510)"
                        parsed.isAfter(LocalDate.now()) -> error = "미래 날짜는 생일로 설정할 수 없어요."
                        else -> onSave(nickname, parsed.toString())
                    }
                }
            }) {
                Text("저장", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}

// ── 🃏 스와이프 정리 모드 ────────────────────────────────────────────────

@Composable
fun TimelinePreviewDialog(
    photos: List<GalleryPhoto>,
    startPhotoId: Long,
    selectedIds: Set<Long>,
    favoriteIds: Set<Long>,
    notes: Map<Long, PhotoNote>,
    birthday: String?,
    allowSelect: Boolean,
    onDismiss: () -> Unit,
    onToggleSelect: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onSaveNote: (Long, String) -> Unit,
    onToggleImportant: (Long) -> Unit
) {
    if (photos.isEmpty()) return
    val startIndex = photos.indexOfFirst { it.id == startPhotoId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startIndex) { photos.size }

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
                val current = photos.getOrNull(pagerState.currentPage) ?: photos.first()
                val favorite = current.id in favoriteIds
                val selected = current.id in selectedIds
                val note = notes[current.id] ?: PhotoNote.EMPTY
                var memoDraft by remember(current.id) { mutableStateOf(note.memo) }
                val ageBadge = remember(current.id, birthday) { Growth.ageLabelAt(birthday, current.dateTakenMs) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기")
                    }
                    Text(
                        "${pagerState.currentPage + 1} / ${photos.size}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    RoundToggle(
                        label = if (favorite) "⭐" else "☆",
                        active = favorite,
                        activeColor = MaterialTheme.colorScheme.secondary,
                        size = 40.dp,
                        fontSize = 17,
                        onClick = { onToggleFavorite(current.id) },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    val p = photos[page]
                    ZoomablePhoto(uri = p.uri, contentDescription = p.displayName)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    formatDate(current.dateTakenMs),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (ageBadge != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(shape = RoundedCornerShape(999.dp), color = SoftYellow) {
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
                                "${formatBytes(current.sizeBytes)} · ${current.bucketName} · 두 번 탭하면 확대",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        // v1.4.0 — ⭐ 중요 순간 배지 토글
                        val impShape = RoundedCornerShape(999.dp)
                        Surface(
                            shape = impShape,
                            color = if (note.important) SoftYellow else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (note.important) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .clip(impShape)
                                .clickable { onToggleImportant(current.id) }
                        ) {
                            Text(
                                if (note.important) "⭐ 중요 순간 ✓" else "☆ 중요 순간",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (note.important) Color(0xFF5C4300) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // v1.4.0 — 💬 짧은 성장 메모 (저장하면 타임라인 메모 검색에 잡힌다)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = memoDraft,
                            onValueChange = { memoDraft = it.take(PhotoNotesStore.MAX_MEMO_LENGTH) },
                            placeholder = {
                                Text(
                                    "💬 이 순간의 짧은 성장 메모",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        val changed = memoDraft.trim() != note.memo
                        Button(
                            onClick = { onSaveNote(current.id, memoDraft) },
                            enabled = changed,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                "저장",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (favorite) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "⭐ 즐겨찾기 사진 — 정리 대상에서 보호돼요. 별을 해제하면 정리 대상으로 고를 수 있어요.",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    } else if (allowSelect) {
                        if (selected) {
                            OutlinedButton(
                                onClick = { onToggleSelect(current.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("정리 대상에서 빼기", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        } else {
                            Button(
                                onClick = { onToggleSelect(current.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("이 사진 정리 대상에 추가", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SwipeReviewDialog(
    origin: SwipeOrigin,
    photos: List<GalleryPhoto>,
    state: UiState,
    onApply: (Long, SwipeOrigin, SwipeAction) -> Boolean,
    onUndo: () -> Long?,
    onDismiss: () -> Unit
) {
    var index by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { 84.dp.toPx() }
    val undoStack = state.swipeUndo
    val canUndo = undoStack.isNotEmpty()

    fun performUndo() {
        val undoneId = onUndo() ?: return
        val pos = photos.indexOfFirst { it.id == undoneId }
        if (pos >= 0) index = pos
        offsetX = 0f
        offsetY = 0f
        hint = "↩ 마지막 결정을 되돌렸어요."
    }

    fun decide(photo: GalleryPhoto) {
        val ax = abs(offsetX)
        val ay = abs(offsetY)
        val wasFavorite = photo.id in state.favoriteIds
        if (offsetY < -thresholdPx && ay > ax) {
            // 위: ⭐ 즐겨찾기 토글
            if (onApply(photo.id, origin, SwipeAction.FAVORITE)) {
                hint = if (wasFavorite) "즐겨찾기를 해제했어요." else "⭐ 즐겨찾기에 추가했어요. 정리 대상에서 보호돼요."
                index++
            }
        } else if (offsetX > thresholdPx) {
            // 오른쪽: 남김
            if (onApply(photo.id, origin, SwipeAction.KEEP)) {
                hint = "🙆 남길 사진으로 표시했어요."
                index++
            }
        } else if (offsetX < -thresholdPx) {
            // 왼쪽: 정리
            if (onApply(photo.id, origin, SwipeAction.DELETE)) {
                hint = "🗑 정리 대상으로 표시했어요."
                index++
            } else {
                hint = "⭐ 즐겨찾기 사진은 보호 중이에요. 별을 해제하면 정리할 수 있어요."
            }
        }
        offsetX = 0f
        offsetY = 0f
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
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (origin == SwipeOrigin.MEMORY) "🃏 큰 사진으로 하나씩 고르기" else "🃏 타임라인 큰 사진으로 고르기",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (photos.isEmpty()) "사진이 없어요" else "${(index + 1).coerceAtMost(photos.size)} / ${photos.size}장",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // v1.4.0 — ↩ 실행 취소(Undo) 스택
                    val undoShape = RoundedCornerShape(999.dp)
                    Surface(
                        shape = undoShape,
                        color = if (canUndo) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .clip(undoShape)
                            .clickable(enabled = canUndo) { performUndo() }
                    ) {
                        Text(
                            if (canUndo) "↩ 취소 (${undoStack.size})" else "↩ 취소",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (canUndo) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                val photo = photos.getOrNull(index)
                if (photo == null) {
                    // 완료 화면
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("🎉", fontSize = 44.sp)
                            Text(
                                "다 골랐어요!",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val summary = if (origin == SwipeOrigin.MEMORY) {
                                val del = state.groups.filter { it.photos.size > 1 }.sumOf { g ->
                                    MemoryRecommendation.deleteCandidateCount(g.photoIds, state.keptIds, state.favoriteIds)
                                }
                                "지금 정리 대상 ${del}장 · ⭐ 즐겨찾기 ${state.favoriteIds.size}장(보호)"
                            } else {
                                "지금 정리 대상 ${state.timelineSelectedIds.size}장 · ⭐ 즐겨찾기 ${state.favoriteIds.size}장(보호)"
                            }
                            Text(
                                summary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "정리 대상은 각 화면 아래 삭제 버튼을 누르면 안드로이드 30일 휴지통으로 안전하게 옮겨요. 마음이 바뀌면 위의 ↩ 취소로 되돌릴 수 있어요.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("확인", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                } else {
                    val favorite = photo.id in state.favoriteIds

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        // 카드 (드래그하면 따라 움직인다)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 6.dp)
                                .graphicsLayer {
                                    translationX = offsetX
                                    translationY = offsetY
                                    rotationZ = (offsetX / 28f).coerceIn(-10f, 10f)
                                }
                                .pointerInput(photo.id) {
                                    detectDragGestures(
                                        onDrag = { change, drag ->
                                            change.consume()
                                            offsetX += drag.x
                                            offsetY += drag.y
                                        },
                                        onDragEnd = {
                                            decide(photo)
                                        },
                                        onDragCancel = {
                                            offsetX = 0f
                                            offsetY = 0f
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = photo.uri,
                                contentDescription = photo.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF1B1512))
                            )
                            if (favorite) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.secondary)
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text("⭐ 즐겨찾기 보호 중", color = MaterialTheme.colorScheme.onSecondary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }

                        // 드래그 방향 스탬프
                        val stampAlpha = (maxOf(abs(offsetX), abs(offsetY)) / thresholdPx).coerceIn(0f, 1f)
                        if (stampAlpha > 0.15f) {
                            when {
                                offsetY < -abs(offsetX) -> StampBadge("⭐ 즐겨찾기", SoftYellow, Color(0xFF5C4300), stampAlpha, Modifier.align(Alignment.BottomCenter))
                                offsetX > abs(offsetY) -> StampBadge("🙆 남김", GoodGreenBg, GoodGreen, stampAlpha, Modifier.align(Alignment.TopStart))
                                offsetX < -abs(offsetY) -> StampBadge("🗑 정리", BadRedBg, BadRed, stampAlpha, Modifier.align(Alignment.TopEnd))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            formatDate(photo.dateTakenMs) + " · " + formatBytes(photo.sizeBytes) + " · " + photo.bucketName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            hint ?: "카드를 왼쪽(정리) · 오른쪽(남김) · 위로(⭐ 즐겨찾기) 밀거나 아래 버튼을 누르세요",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (onApply(photo.id, origin, SwipeAction.DELETE)) {
                                    hint = "🗑 정리 대상으로 표시했어요."
                                    index++
                                } else {
                                    hint = "⭐ 즐겨찾기 사진은 보호 중이에요. 별을 해제하면 정리할 수 있어요."
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (favorite) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.error,
                                contentColor = if (favorite) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("🗑 정리", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val wasFavorite = favorite
                                if (onApply(photo.id, origin, SwipeAction.FAVORITE)) {
                                    hint = if (wasFavorite) "즐겨찾기를 해제했어요." else "⭐ 즐겨찾기에 추가했어요. 정리 대상에서 보호돼요."
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text(if (favorite) "⭐ 해제" else "⭐ 즐겨찾기", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                if (onApply(photo.id, origin, SwipeAction.KEEP)) {
                                    hint = "🙆 남길 사진으로 표시했어요."
                                    index++
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("🙆 남김", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TextButton(onClick = { index = (index + 1).coerceAtMost(photos.size); hint = null }) {
                            Text("건너뛰기 ›", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// ── ✨ 추억 추천 탭 구성 요소 ────────────────────────────────────────────

@Composable
private fun StampBadge(text: String, bg: Color, fg: Color, alpha: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(14.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(text, color = fg, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
fun CompareDialog(
    group: PhotoGroupUi,
    startPhotoId: Long,
    keptIds: Set<Long>,
    favoriteIds: Set<Long>,
    mode: ShootMode,
    initialSideBySide: Boolean,
    onDismiss: () -> Unit,
    onToggle: (Long) -> Unit,
    onKeepOnly: (Long, Set<Long>) -> Unit,
    onToggleFavorite: (Long) -> Unit
) {
    val startIndex = group.photos.indexOfFirst { it.photo.id == startPhotoId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startIndex) { group.photos.size }
    val scope = rememberCoroutineScope()
    val groupIds = remember(group) { group.photoIds }
    var sideBySide by remember { mutableStateOf(initialSideBySide) }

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
                val current = group.photos.getOrNull(pagerState.currentPage) ?: group.recommended
                val favorite = current.photo.id in favoriteIds
                val kept = current.photo.id in keptIds || favorite
                val isTop = current.photo.id == group.recommended.photo.id

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기")
                    }
                    Text(
                        if (sideBySide) "비슷한 사진 ${group.photos.size}장" else "${pagerState.currentPage + 1} / ${group.photos.size}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // v1.4.0 — 나란히 비교 ↔ 하나씩 크게 보기
                    val toggleShape = RoundedCornerShape(999.dp)
                    Surface(
                        shape = toggleShape,
                        color = if (sideBySide) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(toggleShape)
                            .clickable { sideBySide = !sideBySide }
                    ) {
                        Text(
                            if (sideBySide) "🔍 하나씩" else "⚖ 나란히",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (sideBySide) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    if (!sideBySide) {
                        RoundToggle(
                            label = if (favorite) "⭐" else "☆",
                            active = favorite,
                            activeColor = MaterialTheme.colorScheme.secondary,
                            size = 40.dp,
                            fontSize = 17,
                            onClick = { onToggleFavorite(current.photo.id) },
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }

                if (sideBySide) {
                    val sidePhotos = if (group.photos.size <= 4) group.photos else group.photos.take(4)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (group.photos.size > 4) {
                            Text(
                                "추천 순 상위 4장을 나란히 보여요. 나머지 ${group.photos.size - 4}장은 '하나씩'에서 볼 수 있어요.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp
                            )
                        }
                        sidePhotos.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                row.forEach { sp ->
                                    SideBySideTile(
                                        scored = sp,
                                        isTop = sp.photo.id == group.recommended.photo.id,
                                        sharpest = isSharpest(sp, group.bestSharp, mode),
                                        kept = MemoryRecommendation.isKept(sp.photo.id, keptIds, favoriteIds),
                                        favorite = sp.photo.id in favoriteIds,
                                        onOpenZoom = {
                                            val idx = group.photos.indexOfFirst { it.photo.id == sp.photo.id }
                                            sideBySide = false
                                            scope.launch { pagerState.scrollToPage(idx.coerceAtLeast(0)) }
                                        },
                                        onToggleKeep = { onToggle(sp.photo.id) },
                                        onToggleFavorite = { onToggleFavorite(sp.photo.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                } else {
                    if (group.photos.size > 1) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(group.photos, key = { _, sp -> "cmp-th-${sp.photo.id}" }) { idx, sp ->
                                val sel = idx == pagerState.currentPage
                                val ts = RoundedCornerShape(10.dp)
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(ts)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            if (sel) 2.dp else 1.dp,
                                            if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            ts
                                        )
                                        .clickable { scope.launch { pagerState.scrollToPage(idx) } }
                                ) {
                                    AsyncImage(
                                        model = sp.photo.uri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) { page ->
                        val p = group.photos[page]
                        ZoomablePhoto(uri = p.photo.uri, contentDescription = p.photo.displayName)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isTop) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(SoftYellow)
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text("💛 추억 추천", color = Color(0xFF5C4300), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                PhotoScoring.memoryReasonLine(
                                    current.features,
                                    isSharpest(current, group.bestSharp, mode),
                                    isTop
                                ),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        PhotoScoring.metrics(current.features, mode).forEach { m ->
                            MetricBar(m)
                        }
                        Text(
                            "${formatDate(current.photo.dateTakenMs)} · ${formatBytes(current.photo.sizeBytes)} · " +
                                "${current.photo.bucketName} · 두 번 탭하면 확대",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (group.photos.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (favorite) {
                                    OutlinedButton(
                                        onClick = { onToggleFavorite(current.photo.id) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("⭐ 즐겨찾기 해제", fontSize = 13.sp, maxLines = 1) }
                                } else if (kept) {
                                    OutlinedButton(
                                        onClick = { onToggle(current.photo.id) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("정리 대상으로 바꾸기", fontSize = 13.sp, maxLines = 1) }
                                } else {
                                    Button(
                                        onClick = { onToggle(current.photo.id) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("남길 사진으로 지정", fontSize = 13.sp, maxLines = 1) }
                                }
                                val nonFavKept = groupIds.count { it in keptIds && it !in favoriteIds }
                                OutlinedButton(
                                    onClick = { onKeepOnly(current.photo.id, groupIds) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !(kept && nonFavKept <= 1)
                                ) { Text("이 사진만 남기기", fontSize = 13.sp, maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── 자가 점검 다이얼로그 ───────────────────────────────────────────────

@Composable
private fun MetricBar(metric: PhotoScoring.Metric) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            metric.label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp)
        )
        LinearProgressIndicator(
            progress = { metric.value.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "${(metric.value * 100f).roundToInt()}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(28.dp)
        )
    }
}

// ── 📚 1년 500장 앨범 추천 (즐겨찾기 우선 · 중복 제거 · 월별 균형) ──────────────

@Composable
fun SelfCheckDialog(state: UiState, onClose: () -> Unit) {
    val passed = state.selfCheck.count { it.passed }
    val total = state.selfCheck.size
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("닫기") } },
        title = { Text("🧪 자가 점검") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "$passed / $total 통과",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = if (passed == total) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
                state.selfCheck.forEach { result ->
                    Column {
                        Text(
                            (if (result.passed) "✅ " else "❌ ") + result.name,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            result.detail,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun Pick500Dialog(
    year: Int,
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    onDismiss: () -> Unit
) {
    var limit by rememberSaveable(year) { mutableIntStateOf(YearAlbumPicker.DEFAULT_LIMIT) }
    val ready = state.yearFilter == year && state.phase == Phase.RESULT
    val yearPhotos = remember(state.allPhotos, state.excludedBuckets, year) {
        state.allPhotos.filter {
            YearAlbumExporter.yearOf(it.dateTakenMs) == year && it.bucketName !in state.excludedBuckets
        }
    }
    val photoById = remember(yearPhotos) { yearPhotos.associateBy { it.id } }
    val baseResult = remember(ready, state.groups, state.favoriteIds, limit, year) {
        if (!ready) {
            null
        } else {
            val rows = ArrayList<YearAlbumPicker.Row>(state.analyzedCount)
            for (g in state.groups) {
                val gid = g.photos.first().photo.id
                val size = g.photos.size
                g.photos.forEachIndexed { idx, sp ->
                    rows.add(
                        YearAlbumPicker.Row(
                            photoId = sp.photo.id,
                            dateTakenMs = sp.photo.dateTakenMs,
                            memorable = sp.memorable,
                            isFavorite = sp.photo.id in state.favoriteIds,
                            groupId = gid,
                            isGroupTop = idx == 0,
                            groupSize = size
                        )
                    )
                }
            }
            YearAlbumPicker.pick(YearAlbumPicker.buildCandidates(rows), year, limit)
        }
    }
    var excludedIds by remember(baseResult) { mutableStateOf(emptySet<Long>()) }
    var addedIds by remember(baseResult) { mutableStateOf(emptySet<Long>()) }
    var hint by remember { mutableStateOf<String?>(null) }
    var showAddPhotos by remember { mutableStateOf(false) }

    val pickById = remember(baseResult) {
        baseResult?.picks?.associateBy { it.photoId } ?: emptyMap()
    }
    val selectedIds = remember(pickById, excludedIds, addedIds, photoById) {
        val out = LinkedHashSet<Long>()
        for (id in pickById.keys) if (id !in excludedIds && id in photoById) out.add(id)
        for (id in addedIds) if (id in photoById && id !in out) out.add(id)
        out
    }
    val selectedBytes = remember(selectedIds, photoById) { selectedIds.sumOf { photoById[it]?.sizeBytes ?: 0L } }
    val finalPhotos = remember(selectedIds, photoById) {
        selectedIds.mapNotNull { photoById[it] }
            .sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
    }
    val shownByMonth = remember(pickById, addedIds, photoById) {
        val ids = LinkedHashSet<Long>()
        ids.addAll(pickById.keys)
        ids.addAll(addedIds)
        ids.mapNotNull { photoById[it] }
            .sortedWith(compareBy<GalleryPhoto> { it.dateTakenMs }.thenBy { it.id })
            .groupBy { YearAlbumPicker.monthOf(it.dateTakenMs) }
            .toSortedMap()
    }
    val export = state.export?.takeIf { it.tag == "pick-$year-$limit" }
    val columns = state.viewSize.columns
    val hPad = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp
    val gap = if (columns == 1) 10.dp else if (columns == 2) 7.dp else 4.dp

    fun addPhoto(id: Long) {
        if (id in selectedIds) return
        if (selectedIds.size >= limit) {
            hint = "${limit}장이 꽉 찼어요. 먼저 체크를 풀고 추가해 주세요."
            return
        }
        if (id in pickById) excludedIds = excludedIds - id else addedIds = addedIds + id
        hint = null
    }

    Dialog(
        onDismissRequest = { if (export?.running != true) onDismiss() },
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (export?.running != true) onDismiss() }) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "📚 ${year}년 ${limit}장 앨범 추천",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            when {
                                export?.running == true -> "폴더로 복사 중…"
                                ready && baseResult != null ->
                                    "${baseResult.totalYearPhotos}장 중 ${selectedIds.size}장 선택 · ⭐${baseResult.favoriteIncluded} · 중복제외 ${baseResult.duplicateSkipped}"
                                else -> "${year}년 사진 ${yearPhotos.size}장"
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when {
                    export != null && (export.running || export.finished) -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (export.running) {
                                Text(
                                    "📚 ${year}년 ${limit}장 앨범 폴더로 복사 중…",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val p = if (export.total > 0) export.done.toFloat() / export.total else 0f
                                LinearProgressIndicator(
                                    progress = { p.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                                Text(
                                    "${export.done} / ${export.total}장 복사 중… 원본 사진은 그대로 남아 있어요.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp
                                )
                            } else {
                                Text(
                                    if (export.error != null) "⚠️ ${export.error}" else "✅ ${year}년 ${export.total}장 앨범을 담았어요!",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = if (export.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                    lineHeight = 23.sp
                                )
                                Text(
                                    "📁 ${export.folderLabel}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "복사 ${export.copied}장 · 이미 있어서 건너뜀 ${export.skipped}장" +
                                        if (export.failed > 0) " · 실패 ${export.failed}장" else "",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "폰 갤러리 앱을 열면 '베스트앨범_${year}_${limit}' 앨범이 보여요. 포토북 인쇄나 가족 앨범에 그대로 올리면 돼요.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp
                                )
                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("확인", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    !ready -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("📚", fontSize = 40.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "${year}년 사진을 먼저 분석해야 해요",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${year}년 사진 ${yearPhotos.size}장 중 비슷한 사진을 묶어 중복을 빼고 ${limit}장을 고르려면 먼저 분석이 필요해요. 분석이 끝나면 이 화면에 추천이 자동으로 떠요.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp
                            )
                            Spacer(Modifier.height(14.dp))
                            if (state.phase == Phase.ANALYZING) {
                                val p = if (state.progressTotal > 0) state.progressDone.toFloat() / state.progressTotal else 0f
                                LinearProgressIndicator(
                                    progress = { p.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${state.progressDone} / ${state.progressTotal}장 분석 중…",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Button(
                                    onClick = {
                                        viewModel.setYearFilter(year)
                                        viewModel.startAnalysis()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        "${year}년 사진 분석하고 추천 받기",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            TextButton(onClick = onDismiss) { Text("닫기") }
                        }
                    }

                    baseResult != null -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YearAlbumPicker.LIMITS.forEach { l ->
                                FilterChip(
                                    selected = limit == l,
                                    onClick = { limit = l },
                                    label = {
                                        Text("${l}장", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "선택 ${selectedIds.size}장 · ${formatBytes(selectedBytes)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                        Text(
                            "⭐ 즐겨찾기 우선 · 💛 비슷한 사진은 대표 1장만 · 📅 1~12월 균형 배분 · ✨ 추천 점수 순",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                        )
                        if (hint != null) {
                            Text(
                                hint ?: "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                            )
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(start = hPad, end = hPad, top = 4.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            shownByMonth.forEach { (month, photos) ->
                                item(key = "pk-h-$month", span = { GridItemSpan(maxLineSpan) }) {
                                    val cnt = photos.count { it.id in selectedIds }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (month in 1..12) "${month}월" else "날짜 정보 없음",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "${cnt} / ${photos.size}장 선택",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                gridItems(photos, key = { "pk-p-${it.id}" }) { photo ->
                                    PickTile(
                                        photo = photo,
                                        included = photo.id in selectedIds,
                                        reasons = pickById[photo.id]?.reasons ?: emptyList(),
                                        added = photo.id in addedIds,
                                        columns = columns,
                                        onClick = {
                                            hint = null
                                            if (photo.id in pickById) {
                                                excludedIds = if (photo.id in excludedIds) excludedIds - photo.id
                                                else excludedIds + photo.id
                                            } else {
                                                addedIds = addedIds - photo.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 10.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showAddPhotos = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(50.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Text(
                                        "➕ 다른 사진",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (finalPhotos.isEmpty()) hint = "담을 사진이 없어요."
                                        else viewModel.startPickExport(year, limit, finalPhotos)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Text(
                                        "📚 ${limit}장 앨범 폴더로 저장",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPhotos && ready) {
        AddYearPhotosDialog(
            year = year,
            candidates = yearPhotos.filter { it.id !in selectedIds }
                .sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id }),
            selectedCount = selectedIds.size,
            limit = limit,
            columns = columns,
            onPick = { id -> addPhoto(id) },
            onDismiss = { showAddPhotos = false }
        )
    }
}

// ── 포맷 도우미 ────────────────────────────────────────────────────────

@Composable
private fun AddYearPhotosDialog(
    year: Int,
    candidates: List<GalleryPhoto>,
    selectedCount: Int,
    limit: Int,
    columns: Int,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "➕ ${year}년 다른 사진 추가",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "현재 ${selectedCount} / ${limit}장 · 사진을 누르면 앨범에 추가돼요",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (candidates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "추가할 수 있는 사진이 없어요",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        gridItems(candidates, key = { "add-${it.id}" }) { p ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(if (columns == 1) 4f / 3f else 1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { onPick(p.id) }
                            ) {
                                AsyncImage(
                                    model = p.uri,
                                    contentDescription = p.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("➕", fontSize = 13.sp, color = Color.White)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                                            )
                                        )
                                ) {
                                    Text(
                                        formatDate(p.dateTakenMs).take(10),
                                        fontSize = 10.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 🧠 v1.7.0 내 취향 학습 상세 팝업 — 축별 가중치와 초기화 버튼 */
@Composable
fun TasteDialog(
    profile: TasteProfile,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val weights = if (profile.weights.size == TasteLearner.AXIS_COUNT) profile.weights.toFloatArray()
    else TasteLearner.adjustedWeights(profile, TasteLearner.BASE_WEIGHTS)
    val base = TasteLearner.BASE_WEIGHTS
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "🧠 내 취향 학습",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (profile.active) {
                        "남김 ${profile.keepCount}건 · 정리 ${profile.deleteCount}건 — 총 ${profile.learnedCount}건을 추천 순서에 반영했어요."
                    } else {
                        "남김 ${profile.keepCount}건 · 정리 ${profile.deleteCount}건 — ${TasteLearner.MIN_SAMPLES}건 이상 모이면 추천 순서에 반영돼요."
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TasteLearner.AXIS_LABELS.forEachIndexed { i, label ->
                    val w = weights.getOrElse(i) { 0f }
                    val b = base.getOrElse(i) { 0f }
                    val diffPct = if (b > 0f) Math.round((w / b - 1f) * 100f) else 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            modifier = Modifier.width(84.dp)
                        )
                        Text(
                            "${Math.round(w * 100)}% (기본 ${Math.round(b * 100)}% · ${if (diffPct >= 0) "+" else ""}${diffPct}%)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text(
                    "· 사진을 남기거나 정리할 때마다 그 사진의 밝기·선명도·얼굴/표정·따뜻한 색감·구도/안정 특성을 기기 안에서만 누적해요.\n" +
                        "· 가중치는 기본값의 ±25% 안에서만 조정되고, 학습 결과로 사진을 자동으로 지우지 않아요.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
                OutlinedButton(
                    onClick = onReset,
                    enabled = profile.learnedCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("초기화", fontWeight = FontWeight.Bold)
                }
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
    }
}
