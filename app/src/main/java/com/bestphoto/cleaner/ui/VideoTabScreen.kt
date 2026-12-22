package com.bestphoto.cleaner.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bestphoto.cleaner.analysis.VideoCleanup
import com.bestphoto.cleaner.analysis.VideoMinSize
import com.bestphoto.cleaner.analysis.VideoSort
import com.bestphoto.cleaner.data.GalleryVideo
import com.bestphoto.cleaner.data.Timeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * 🎬 v1.8.0 동영상 썸네일 로더 — 기기 안에서만 만든 256px 썸네일을 8MB LRU 캐시로 재사용한다.
 * 인터넷 권한 없이 ContentResolver.loadThumbnail(Android 10+)만 사용한다.
 */
internal object VideoThumbLoader {
    private const val MAX_BYTES = 8 * 1024 * 1024
    private val cache = object : LruCache<Long, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    fun peek(id: Long): Bitmap? = runCatching { cache.get(id) }.getOrNull()

    fun load(context: Context, id: Long, uri: Uri): Bitmap? {
        peek(id)?.let { return it }
        val bmp = runCatching {
            val cr = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cr.loadThumbnail(uri, Size(256, 256), null)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Video.Thumbnails.getThumbnail(cr, abs(id), MediaStore.Video.Thumbnails.MINI_KIND, null)
            }
        }.getOrNull() ?: return null
        runCatching { cache.put(id, bmp) }
        return bmp
    }
}

/** 🎬 동영상·휴지통 동영상 썸네일 (실패하면 🎬 자리 표시) */
@Composable
internal fun VideoThumb(
    id: Long,
    uri: Uri,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = VideoThumbLoader.peek(id), key1 = id, key2 = uri) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { VideoThumbLoader.load(context, id, uri) }
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text("🎬", fontSize = 22.sp)
        }
    }
}

/**
 * 🎬 v1.8.0 '동영상' 탭 — 기기 내 동영상을 용량·재생시간·촬영일·폴더와 함께 보여 주고
 * 용량 큰 순/최신/오래된/긴 영상 순 정렬, 50MB+/200MB+ 칩, 탭 재생, 다중 선택 삭제(30일 휴지통)를 제공한다.
 */
@Composable
internal fun VideoTabScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    photoOnly: Boolean,
    onRequestVideoPermission: () -> Unit,
    onOpenReview: (List<GalleryVideo>) -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    LaunchedEffect(state.hasVideoPermission) {
        if (state.hasVideoPermission && !state.videosLoaded) viewModel.loadVideos()
    }

    val visible = remember(state.allVideos, state.videoSort, state.videoMinSize, state.excludedBuckets) {
        VideoCleanup.apply(state.allVideos, state.videoSort, state.videoMinSize, state.excludedBuckets)
    }
    val visibleBytes = remember(visible) { VideoCleanup.totalBytes(visible) }
    val selectedVideos = remember(visible, state.videoSelectedIds) {
        VideoCleanup.selectedVideos(visible, state.videoSelectedIds)
    }
    val selectedBytes = remember(selectedVideos) { VideoCleanup.totalBytes(selectedVideos) }
    val allSelected = visible.isNotEmpty() && visible.all { it.id in state.videoSelectedIds }

    fun play(video: GalleryVideo) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(video.uri, video.mimeType.ifBlank { "video/*" })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            viewModel.setMessage("🎬 이 동영상을 재생할 앱을 찾지 못했어요.")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!photoOnly) {
                item(key = "video-tabs") {
                    HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
                }
            }
            if (!state.hasVideoPermission) {
                item(key = "video-permission") {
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
                                "🎬 동영상 정리를 하려면 동영상 접근 권한이 필요해요",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    "안드로이드 13 이상에서는 '사진 및 동영상' 중 동영상 접근(READ_MEDIA_VIDEO)을 따로 허용해요. " +
                                        "권한은 기기 안 동영상 목록을 읽는 데만 쓰고, 어떤 데이터도 밖으로 보내지 않아요(인터넷 권한 없음)."
                                } else {
                                    "동영상 목록을 읽으려면 저장공간 읽기 권한이 필요해요. 권한은 기기 안에서만 쓰고 외부로 보내지 않아요."
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp
                            )
                            Button(
                                onClick = onRequestVideoPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "🎬 동영상 접근 권한 허용",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                "사진 정리는 이 권한 없이도 그대로 동작해요.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "video-head") {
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
                                "🎬 동영상 ${visible.size}개 · ${formatBytes(visibleBytes)}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "카드를 탭하면 기기 기본 플레이어로 재생하고, '＋ 선택'을 탭하면 여러 개를 골라 30일 휴지통으로 보내요. " +
                                    "용량 칩으로 큰 동영상부터 추려 보세요. 🚫 제외 폴더는 빠져요.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VideoSort.entries.forEach { s ->
                                    FilterChip(
                                        selected = state.videoSort == s,
                                        onClick = { viewModel.setVideoSort(s) },
                                        label = { Text(s.label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VideoMinSize.entries.forEach { m ->
                                    FilterChip(
                                        selected = state.videoMinSize == m,
                                        onClick = { viewModel.setVideoMinSize(m) },
                                        label = { Text(m.label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (allSelected) viewModel.clearVideoSelection()
                                        else viewModel.selectVideoMany(visible.map { it.id })
                                    },
                                    enabled = visible.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        if (allSelected) "선택 해제" else "보이는 동영상 전체 선택",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (selectedVideos.isNotEmpty()) {
                                Text(
                                    "✓ 선택 ${selectedVideos.size}개 · 예상 확보 용량 ${formatBytes(selectedBytes)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "video-empty") {
                        Text(
                            when {
                                !state.videosLoaded -> "동영상 목록을 읽는 중…"
                                state.allVideos.isEmpty() -> "🎬 기기에 동영상이 없어요."
                                else -> "이 조건에 맞는 동영상이 없어요. 용량 칩을 '전체'로 바꾸거나 🚫 폴더 제외를 확인해 보세요."
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                        )
                    }
                }
                items(visible, key = { "vd-${it.id}" }) { video ->
                    VideoRowCard(
                        video = video,
                        selected = video.id in state.videoSelectedIds,
                        onPlay = { play(video) },
                        onToggleSelect = { viewModel.toggleVideoSelection(video.id) }
                    )
                }
            }
        }
        ListFastScroller(
            state = listState,
            labelForIndex = { idx ->
                // 헤더(탭·요약) 뒤부터가 동영상 카드 — 그 카드의 촬영 날짜를 말풍선에 띄운다
                val headerCount = (if (photoOnly) 0 else 1) + 1 + (if (visible.isEmpty()) 1 else 0)
                visible.getOrNull(idx - headerCount)?.let { Timeline.dateTitleOf(it.dateTakenMs) }
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun VideoRowCard(
    video: GalleryVideo,
    selected: Boolean,
    onPlay: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(118.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                VideoThumb(
                    id = video.id,
                    uri = video.uri,
                    contentDescription = video.displayName,
                    modifier = Modifier.fillMaxSize()
                )
                // 재생 아이콘
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.5f)
                ) {
                    Text(
                        "▶",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                // 재생 시간
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        VideoCleanup.formatDuration(video.durationMs),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    "${formatBytes(video.sizeBytes)} · ${VideoCleanup.formatDuration(video.durationMs)}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    Timeline.dateTitleOf(video.dateTakenMs),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "📁 ${video.bucketName}" + if (video.width > 0 && video.height > 0) " · ${video.width}×${video.height}" else "",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.heightIn(min = 2.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable(onClick = onToggleSelect)
                ) {
                    Text(
                        if (selected) "✓ 선택" else "＋ 선택",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/** 🎬 동영상 다중 선택 바 — 예상 확보 용량 합계 실시간 표시 + 최종 검토 */
@Composable
internal fun VideoSelectionBar(
    count: Int,
    bytes: Long,
    onClear: () -> Unit,
    onReview: () -> Unit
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
            Text(
                "🎬 선택 ${count}개 · 예상 확보 용량 ${formatBytes(bytes)}",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        "선택 해제",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onReview,
                    modifier = Modifier
                        .weight(1.6f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        "🧐 최종 검토 후 정리",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
