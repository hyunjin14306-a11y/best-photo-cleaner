package com.bestphoto.cleaner.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.data.AlbumSummary
import com.bestphoto.cleaner.data.DatePeriod
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.Timeline
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PhotoCleanerApp(viewModel: PhotoCleanerViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = remember { PhotoCleanerViewModel.requiredMediaPermission() }
    var deniedOnce by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onPermissionGranted()
        } else {
            deniedOnce = true
            viewModel.onPermissionDenied()
        }
    }

    // 설정 화면에서 권한을 켜고 돌아오면 자동으로 다시 확인하고, 화면을 벗어날 때 세션을 저장한다
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.syncPermission()
            if (event == Lifecycle.Event.ON_STOP) viewModel.persistSession()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 시스템 삭제 확인창(API 30+ 및 Android 10 복구 권한) / Android 9 이하 쓰기 권한
    val deleteSenderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onSystemDeleteResult(result.resultCode == Activity.RESULT_OK)
    }
    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onWritePermissionResult(granted)
    }

    val pendingPlan = state.pendingPlan
    LaunchedEffect(pendingPlan) {
        when (val plan = pendingPlan) {
            is DeletePlan.LaunchSystem -> {
                try {
                    deleteSenderLauncher.launch(IntentSenderRequest.Builder(plan.sender).build())
                    viewModel.consumePlan()
                } catch (t: Throwable) {
                    viewModel.onDeleteLaunchFailed(t.message)
                }
            }

            is DeletePlan.NeedWritePermission -> {
                writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                viewModel.consumePlan()
            }

            else -> Unit
        }
    }

    if (!state.hasPermission) {
        PermissionScreen(
            deniedOnce = deniedOnce,
            onRequestPermission = { permissionLauncher.launch(permission) },
            onOpenSettings = { openAppSettings(context) }
        )
    } else {
        HomeScreen(state = state, viewModel = viewModel)
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

// ── 권한 안내 화면 ──────────────────────────────────────────────────────

@Composable
private fun PermissionScreen(
    deniedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text("📸", fontSize = 36.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "베스트 사진 정리기",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "아기·가족·여행 사진 중 가장 잘 나온 베스트 컷만 남기고\n나머지는 실제로 정리해요.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(16.dp))

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PermissionBullet("🖼️", "갤러리 전체 자동 로딩", "사진 접근 권한으로 전체 사진을 100장 제한 없이 불러와요.")
                    PermissionBullet("😊", "눈 뜸 · 웃는 표정 판별", "ML Kit 얼굴 감지로 눈 감은 컷은 감점, 활짝 웃은 컷은 가산점을 줘요.")
                    PermissionBullet("🔒", "100% 오프라인", "네트워크 권한이 없는 앱이라 사진이 기기 밖으로 나갈 수 없어요.")
                    PermissionBullet("🗑️", "안전한 삭제", "남길 사진은 직접 바꿀 수 있고, 삭제는 안드로이드 시스템 확인창을 한 번 더 거쳐요.")
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        if (deniedOnce) {
            Text(
                "권한이 거부됐어요. 다시 요청하거나 설정에서 직접 허용해 주세요.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = onRequestPermission,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("사진 접근 권한 허용", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (deniedOnce) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("설정에서 권한 허용하기", fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "사진 접근 권한은 갤러리 읽기 전용으로만 쓰이며, 사진 위치 정보(ACCESS_MEDIA_LOCATION)는 요청하지 않아요.\n분석 결과 캐시도 앱 내부 저장소에만 저장되고 외부로 나가지 않아요.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 15.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PermissionBullet(emoji: String, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(emoji, fontSize = 18.sp, modifier = Modifier.width(28.dp))
        Column {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
        }
    }
}

// ── 메인 화면 (2탭: 베스트 컷 정리 / 날짜별 타임라인) ─────────────────────

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(state: UiState, viewModel: PhotoCleanerViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showTimelineDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var compareKey by rememberSaveable { mutableStateOf<Long?>(null) }
    var compareStartId by rememberSaveable { mutableStateOf<Long?>(null) }
    var previewPhotoId by rememberSaveable { mutableStateOf<Long?>(null) }

    val deletePhotos = remember(state.groups, state.keptIds) {
        state.groups
            .filter { it.photos.size > 1 }
            .flatMap { g -> g.photos.filter { it.photo.id !in state.keptIds }.map { it.photo } }
    }
    val deleteBytes = remember(deletePhotos) { deletePhotos.sumOf { it.sizeBytes } }
    val multiGroups = state.groups.filter { it.photos.size > 1 }
    val singleGroups = state.groups.filter { it.photos.size == 1 }
    val keptCount = remember(state.groups, state.keptIds) {
        multiGroups.sumOf { g -> g.photos.count { it.photo.id in state.keptIds } }
    }
    val timelineSelectedPhotos = remember(state.allPhotos, state.timelineSelectedIds) {
        state.allPhotos.filter { it.id in state.timelineSelectedIds }
    }
    val timelineSelectedBytes = remember(timelineSelectedPhotos) {
        timelineSelectedPhotos.sumOf { it.sizeBytes }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "베스트 사진 정리기",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(onClick = viewModel::openSelfCheck) {
                        Text("🧪", fontSize = 20.sp)
                    }
                    IconButton(onClick = viewModel::loadGallery) {
                        Icon(Icons.Filled.Refresh, contentDescription = "갤러리 새로고침")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            when (state.tab) {
                HomeTab.BEST -> {
                    if (state.phase == Phase.RESULT && deletePhotos.isNotEmpty()) {
                        DeleteBottomBar("선택한 ${deletePhotos.size}장 삭제 · ${formatBytes(deleteBytes)}") {
                            showDeleteConfirm = true
                        }
                    }
                }

                HomeTab.TIMELINE -> {
                    if (timelineSelectedPhotos.isNotEmpty()) {
                        DeleteBottomBar(
                            "선택한 ${timelineSelectedPhotos.size}장 삭제 · ${formatBytes(timelineSelectedBytes)}"
                        ) { showTimelineDeleteConfirm = true }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            HomeTabSwitcher(selected = state.tab, onSelect = viewModel::setTab)
            when (state.tab) {
                HomeTab.BEST -> BestTabContent(
                    state = state,
                    viewModel = viewModel,
                    multiGroups = multiGroups,
                    singleGroups = singleGroups,
                    keptCount = keptCount,
                    deleteCount = deletePhotos.size,
                    deleteBytes = deleteBytes,
                    onOpenCompare = { groupKey, photoId ->
                        compareKey = groupKey
                        compareStartId = photoId
                    }
                )

                HomeTab.TIMELINE -> TimelineScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenPreview = { previewPhotoId = it }
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("사진 ${deletePhotos.size}장을 삭제할까요?") },
            text = {
                Text(
                    "지울 사진 ${deletePhotos.size}장(약 ${formatBytes(deleteBytes)})을 휴지통으로 보내거나 삭제해요.\n" +
                        "다음에 뜨는 안드로이드 시스템 확인창에서 최종 승인하면 정리돼요.\n\n" +
                        "남길 사진 ${keptCount}장은 그대로 유지돼요."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.startDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("삭제하기") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("취소") }
            }
        )
    }

    if (showTimelineDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showTimelineDeleteConfirm = false },
            title = { Text("선택한 사진 ${timelineSelectedPhotos.size}장을 삭제할까요?") },
            text = {
                Text(
                    "날짜별 타임라인에서 체크한 사진 ${timelineSelectedPhotos.size}장(약 ${formatBytes(timelineSelectedBytes)})을 " +
                        "휴지통으로 보내거나 삭제해요.\n" +
                        "다음에 뜨는 안드로이드 시스템 확인창에서 최종 승인하면 정리돼요.\n\n" +
                        "체크하지 않은 사진은 그대로 유지돼요."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTimelineDeleteConfirm = false
                        viewModel.startTimelineDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("삭제하기") }
            },
            dismissButton = {
                TextButton(onClick = { showTimelineDeleteConfirm = false }) { Text("취소") }
            }
        )
    }

    val compareGroup = compareKey?.let { key ->
        state.groups.firstOrNull { it.photos.first().photo.id == key }
    }
    if (compareGroup != null) {
        CompareDialog(
            group = compareGroup,
            startPhotoId = compareStartId ?: compareGroup.photos.first().photo.id,
            keptIds = state.keptIds,
            mode = state.mode,
            onDismiss = { compareKey = null; compareStartId = null },
            onToggle = viewModel::toggleKeep,
            onKeepOnly = { photoId, ids -> viewModel.keepOnly(photoId, ids) }
        )
    }

    val previewId = previewPhotoId
    if (previewId != null) {
        val ordered = remember(state.filteredPhotos) { Timeline.sortedPhotos(state.filteredPhotos) }
        if (ordered.any { it.id == previewId }) {
            TimelinePreviewDialog(
                photos = ordered,
                startPhotoId = previewId,
                selectedIds = state.timelineSelectedIds,
                onDismiss = { previewPhotoId = null },
                onToggleSelect = viewModel::toggleTimelineSelection
            )
        } else {
            LaunchedEffect(previewId) { previewPhotoId = null }
        }
    }

    if (state.showSelfCheck) {
        SelfCheckDialog(state = state, onClose = viewModel::closeSelfCheck)
    }
}

@Composable
private fun HomeTabSwitcher(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HomeTab.entries.forEach { tab ->
                val sel = tab == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onSelect(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tab.label,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteBottomBar(text: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(
                    text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 사진 총 용량과 정리 시 절약 가능 용량을 보여 주는 상단 요약 카드 */
@Composable
private fun StorageSummaryCard(
    totalCount: Int,
    totalBytes: Long,
    savingTitle: String,
    savingValue: String,
    savingSubtitle: String,
    savingRatio: Float?,
    savingPlaceholder: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("💾", fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "용량 현황",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "지금 ${totalCount}장",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    maxLines = 1
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "사진 총 용량",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        formatBytes(totalBytes),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        savingTitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        savingValue,
                        fontSize = if (savingPlaceholder) 14.sp else 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (savingRatio != null && savingRatio > 0f) {
                LinearProgressIndicator(
                    progress = { savingRatio.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
                )
            }
            Text(
                savingSubtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                lineHeight = 15.sp
            )
        }
    }
}

// ── 베스트 컷 정리 탭 ─────────────────────────────────────────────────

@Composable
private fun BestTabContent(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    multiGroups: List<PhotoGroupUi>,
    singleGroups: List<PhotoGroupUi>,
    keptCount: Int,
    deleteCount: Int,
    deleteBytes: Long,
    onOpenCompare: (Long, Long) -> Unit
) {
    val totalBytes = remember(state.filteredPhotos) { state.filteredPhotos.sumOf { it.sizeBytes } }
    val savingAvailable = state.phase == Phase.RESULT
    val savingRatio = if (savingAvailable && totalBytes > 0L) deleteBytes.toFloat() / totalBytes.toFloat() else null
    val pct = if (savingAvailable && totalBytes > 0L) (deleteBytes * 100.0 / totalBytes).roundToInt() else 0
    val savingValue = when {
        !savingAvailable -> "분석 후 계산"
        deleteCount <= 0 -> "0 B"
        else -> formatBytes(deleteBytes)
    }
    val savingSubtitle = when {
        !savingAvailable -> "사진을 분석하면 줄일 수 있는 용량을 계산해 드려요."
        deleteCount <= 0 -> "지금은 정리할 사진이 없어요. 모든 컷을 남겨요."
        else -> "지울 사진 ${deleteCount}장 · 전체의 ${pct}%를 아낄 수 있어요. 남길 사진 ${keptCount}장."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "storage") {
            StorageSummaryCard(
                totalCount = state.filteredPhotos.size,
                totalBytes = totalBytes,
                savingTitle = "정리 시 절약 가능",
                savingValue = savingValue,
                savingSubtitle = savingSubtitle,
                savingRatio = savingRatio,
                savingPlaceholder = !savingAvailable
            )
        }

        item(key = "controls") {
            ControlsCard(state, viewModel)
        }

        if (state.phase == Phase.NEEDS_SCAN) {
            item(key = "scan") {
                ScanCard(state, onScan = viewModel::startAnalysis)
            }
        }

        if (state.phase == Phase.ANALYZING) {
            item(key = "analyzing") {
                AnalyzingCard(state)
            }
        }

        if (state.phase == Phase.RESULT) {
            item(key = "summary") {
                SummaryCard(
                    state = state,
                    multiCount = multiGroups.size,
                    singleCount = singleGroups.size,
                    keptCount = keptCount,
                    deleteCount = deleteCount,
                    deleteBytes = deleteBytes
                )
            }

            itemsIndexed(
                items = multiGroups,
                key = { _, g -> "g-${g.photos.first().photo.id}" }
            ) { index, group ->
                GroupCard(
                    index = index,
                    group = group,
                    state = state,
                    onOpen = { photoId ->
                        onOpenCompare(group.photos.first().photo.id, photoId)
                    },
                    onToggle = viewModel::toggleKeep
                )
            }

            if (singleGroups.isNotEmpty()) {
                item(key = "single-header") {
                    Column(Modifier.padding(top = 4.dp)) {
                        Text(
                            "낱장 사진",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            "${singleGroups.size}장 · 비슷한 컷이 없어 정리 대상에서 빼요",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(
                    items = singleGroups.chunked(3),
                    key = { row -> "s-${row.first().photos.first().photo.id}" }
                ) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { g ->
                            val sp = g.photos[0]
                            PhotoTile(
                                scored = sp,
                                kept = true,
                                showState = false,
                                onClick = {
                                    onOpenCompare(g.photos.first().photo.id, sp.photo.id)
                                },
                                onToggle = null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ── 날짜별 타임라인 탭 (베베메모 스타일) ─────────────────────────────────

@Composable
private fun TimelineScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    onOpenPreview: (Long) -> Unit
) {
    val built = remember(state.filteredPhotos) { Timeline.build(state.filteredPhotos) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    // 그리드 0번 항목은 용량 카드 → 타임라인 항목 인덱스는 +1
    val storageOffset = 1

    var activeMonth by remember { mutableStateOf("") }
    LaunchedEffect(built) {
        if (built.months.isNotEmpty() && built.months.none { it.monthKey == activeMonth }) {
            activeMonth = built.months.first().monthKey
        }
    }
    LaunchedEffect(gridState, built) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { idx ->
            val entryIdx = idx - storageOffset
            val key = when {
                entryIdx < 0 -> built.months.firstOrNull()?.monthKey
                else -> built.monthAt.getOrNull(entryIdx)
            }
            if (key != null && key != Timeline.UNKNOWN_KEY) activeMonth = key
        }
    }

    val totalBytes = remember(state.filteredPhotos) { state.filteredPhotos.sumOf { it.sizeBytes } }
    val selectedInTimeline = remember(state.filteredPhotos, state.timelineSelectedIds) {
        state.filteredPhotos.filter { it.id in state.timelineSelectedIds }
    }
    val selectedBytes = remember(selectedInTimeline) { selectedInTimeline.sumOf { it.sizeBytes } }
    val hasSelection = selectedInTimeline.isNotEmpty()
    val pct = if (hasSelection && totalBytes > 0L) (selectedBytes * 100.0 / totalBytes).roundToInt() else 0

    Column(modifier = Modifier.fillMaxSize()) {
        // 월별 빠른 점프 바
        if (built.months.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(built.months, key = { it.monthKey }) { m ->
                    FilterChip(
                        selected = activeMonth == m.monthKey,
                        onClick = {
                            activeMonth = m.monthKey
                            scope.launch { gridState.animateScrollToItem(m.firstIndex + storageOffset) }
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

        if (state.filteredPhotos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📅", fontSize = 34.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.loadingGallery) "갤러리 불러오는 중…" else "표시할 사진이 없어요",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "앨범이나 날짜 범위 필터를 바꾸면 다른 날짜의 사진도 볼 수 있어요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                item(key = "timeline-storage", span = { GridItemSpan(maxLineSpan) }) {
                    StorageSummaryCard(
                        totalCount = state.filteredPhotos.size,
                        totalBytes = totalBytes,
                        savingTitle = "정리 선택 시 절약",
                        savingValue = if (hasSelection) formatBytes(selectedBytes) else "—",
                        savingSubtitle = if (hasSelection)
                            "체크한 ${selectedInTimeline.size}장 · 전체의 ${pct}%를 아낄 수 있어요."
                        else "사진 우측 상단 ✓를 눌러 정리할 사진만 골라 보세요.",
                        savingRatio = if (hasSelection && totalBytes > 0L) selectedBytes.toFloat() / totalBytes else null,
                        savingPlaceholder = !hasSelection,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                }
                built.entries.forEachIndexed { idx, entry ->
                    when (entry) {
                        is Timeline.Entry.Header -> item(
                            key = "h-${entry.dateKey}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            TimelineDayHeader(
                                header = entry,
                                selectedIds = state.timelineSelectedIds,
                                onToggleDay = { viewModel.toggleDaySelection(entry.photoIds) }
                            )
                        }

                        is Timeline.Entry.Photo -> item(key = "p-${entry.photo.id}") {
                            TimelinePhotoTile(
                                photo = entry.photo,
                                selected = entry.photo.id in state.timelineSelectedIds,
                                onToggle = { viewModel.toggleTimelineSelection(entry.photo.id) },
                                onOpen = { onOpenPreview(entry.photo.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineDayHeader(
    header: Timeline.Entry.Header,
    selectedIds: Set<Long>,
    onToggleDay: () -> Unit
) {
    val allSelected = header.photoIds.isNotEmpty() && header.photoIds.all { it in selectedIds }
    val selectedInDay = header.photoIds.count { it in selectedIds }
    val chipShape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                header.title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                when {
                    allSelected -> "${header.count}장 · 모두 선택됨"
                    selectedInDay > 0 -> "${header.count}장 · ${selectedInDay}장 선택"
                    else -> "${header.count}장"
                },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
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
                .padding(horizontal = 10.dp, vertical = 6.dp),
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
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TimelinePhotoTile(
    photo: GalleryPhoto,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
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
                    detectTapGestures(
                        onTap = { onOpen() },
                        onLongPress = { onOpen() }
                    )
                }
        )

        // 확대(전체화면 미리보기) 아이콘
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .pointerInput(photo.id) {
                    detectTapGestures(onTap = { onOpen() })
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = "확대",
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
        }

        // 선택(정리 대상) 표시
        if (selected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.26f))
                    .border(2.5.dp, MaterialTheme.colorScheme.primary, shape)
            )
        }

        // 베베메모 스타일 원형 체크(✓) 버튼 — 우측 상단
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Black.copy(alpha = 0.40f)
                    )
                    .then(
                        if (selected) Modifier
                        else Modifier.border(1.6.dp, Color.White, CircleShape)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = if (selected) "선택 해제" else "정리 대상으로 선택",
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

// ── 전체 화면 타임라인 미리보기 (두 번 탭 확대 · 정리 대상 토글) ──────────────

@Composable
private fun TimelinePreviewDialog(
    photos: List<GalleryPhoto>,
    startPhotoId: Long,
    selectedIds: Set<Long>,
    onDismiss: () -> Unit,
    onToggleSelect: (Long) -> Unit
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
                    Spacer(Modifier.width(48.dp))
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

                val current = photos.getOrNull(pagerState.currentPage) ?: photos.first()
                val selected = current.id in selectedIds
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        formatDate(current.dateTakenMs),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${formatBytes(current.sizeBytes)} · ${current.bucketName} · 두 번 탭하면 확대",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selected) {
                        OutlinedButton(
                            onClick = { onToggleSelect(current.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("정리 대상에서 빼기", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    } else {
                        Button(
                            onClick = { onToggleSelect(current.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("이 사진 정리 대상에 추가", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

// ── 베스트 컷 탭 구성 요소 ──────────────────────────────────────────────

@Composable
private fun ControlsCard(state: UiState, viewModel: PhotoCleanerViewModel) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "촬영 모드",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShootMode.entries.forEach { mode ->
                    ModeButton(
                        mode = mode,
                        selected = state.mode == mode,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setMode(mode) }
                    )
                }
            }
            Text(
                state.mode.weightsText(),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )

            Spacer(Modifier.height(2.dp))
            Text(
                "비슷한 사진 묶기 민감도",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Sensitivity.entries.forEach { sens ->
                    FilterChip(
                        selected = state.sensitivity == sens,
                        onClick = { viewModel.setSensitivity(sens) },
                        label = { Text(sens.label, fontSize = 13.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                state.sensitivity.desc,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "앨범 · 날짜 범위",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${state.filteredPhotos.size}장 / 전체 ${state.allPhotos.size}장",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AlbumDropdown(state, viewModel)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DatePeriod.entries.forEach { period ->
                    FilterChip(
                        selected = state.periodDays == period.days,
                        onClick = { viewModel.setPeriodDays(period.days) },
                        label = { Text(period.label, fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeButton(
    mode: ShootMode,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .height(62.dp)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(mode.icon, fontSize = 19.sp)
        Text(
            mode.label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun AlbumDropdown(state: UiState, viewModel: PhotoCleanerViewModel) {
    val albums = remember(state.allPhotos) {
        state.allPhotos
            .groupBy { it.bucketId }
            .map { (id, list) -> AlbumSummary(id, list.first().bucketName, list.size) }
            .sortedByDescending { it.count }
    }
    var expanded by remember { mutableStateOf(false) }
    val selectedName = state.albumId
        ?.let { id -> albums.firstOrNull { it.bucketId == id }?.name }
        ?: "전체 앨범"

    Box {
        FilterChip(
            selected = state.albumId != null,
            onClick = { expanded = true },
            label = {
                Text(
                    "앨범: $selectedName ▾",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            DropdownMenuItem(
                text = { Text("전체 앨범 (${state.allPhotos.size}장)") },
                onClick = {
                    expanded = false
                    viewModel.setAlbum(null)
                }
            )
            albums.forEach { album ->
                DropdownMenuItem(
                    text = {
                        Text(
                            "${album.name} (${album.count}장)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        expanded = false
                        viewModel.setAlbum(album.bucketId)
                    }
                )
            }
        }
    }
}

@Composable
private fun ScanCard(state: UiState, onScan: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                state.loadingGallery -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(modifier = Modifier.width(80.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("갤러리 불러오는 중…", fontSize = 14.sp)
                    }
                }

                state.allPhotos.isEmpty() -> {
                    Text("갤러리에서 사진을 찾지 못했어요.", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "사진 접근 권한을 확인한 뒤 오른쪽 위 새로고침을 눌러 주세요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                state.filteredPhotos.isEmpty() -> {
                    Text("선택한 앨범·기간에 사진이 없어요.", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "앨범이나 날짜 범위 필터를 바꿔 보세요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                else -> {
                    val cached = state.cachedCount.coerceAtMost(state.filteredPhotos.size)
                    val missing = (state.filteredPhotos.size - cached).coerceAtLeast(0)
                    Text(
                        when {
                            cached > 0 && missing > 0 -> "캐시 ${cached}장 복원 · 남은 ${missing}장 이어서 분석"
                            cached > 0 -> "캐시 ${cached}장 복원 완료"
                            else -> "${state.filteredPhotos.size}장을 분석할 수 있어요"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (cached > 0 && missing > 0)
                            "이전에 분석해 둔 ${cached}장은 기기 안 캐시에서 그대로 불러오고, ${missing}장만 새로 분석해요."
                        else if (cached > 0)
                            "이전에 분석해 둔 ${cached}장이 기기 안 캐시에 있어요. 다시 분석하지 않고 바로 결과를 불러와요."
                        else
                            "기기 안에서만 사진을 분석해 비슷한 연사·중복 컷을 묶고, 모드에 맞는 베스트 컷을 골라요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = onScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            when {
                                cached <= 0 -> "사진 분석해서 베스트 컷 찾기"
                                missing <= 0 -> "결과 바로 보기"
                                else -> "남은 ${missing}장 이어서 분석하기"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyzingCard(state: UiState) {
    val total = state.progressTotal.coerceAtLeast(1)
    val progress = (state.progressDone.toFloat() / total).coerceIn(0f, 1f)
    val restored = state.restoredCount.coerceAtLeast(0)
    val remaining = (state.progressTotal - restored).coerceAtLeast(0)
    val headline = when {
        restored > 0 && remaining > 0 -> "캐시 ${restored}장 복원 · 남은 ${remaining}장 이어서 분석"
        restored > 0 && restored >= state.progressTotal -> "캐시 ${restored}장 복원 중…"
        else -> "사진 분석 중… ${state.progressDone} / ${state.progressTotal}"
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                headline,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
            )
            Text(
                "${state.progressDone} / ${state.progressTotal}장 · " +
                    (if (restored > 0) "캐시된 사진은 다시 분석하지 않아요. "
                    else "") +
                    "얼굴·표정(ML Kit)과 선명도·노출·색감·구도를 기기 안에서 계산해요.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
            Text(
                "앱을 나갔다 와도 분석한 사진은 캐시에 저장돼 이어서 진행해요. (기기 내부 저장소 전용)",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun SummaryCard(
    state: UiState,
    multiCount: Int,
    singleCount: Int,
    keptCount: Int,
    deleteCount: Int,
    deleteBytes: Long
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("정리 결과", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatPill("분석 ${state.analyzedCount}장", Modifier.weight(1f))
                StatPill("그룹 ${multiCount}개", Modifier.weight(1f))
                StatPill("낱장 ${singleCount}장", Modifier.weight(1f))
            }
            Text(
                "남길 사진 ${keptCount}장 · 지울 사진 ${deleteCount}장(약 ${formatBytes(deleteBytes)})",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "사진을 누르면 전체 화면으로 크게 비교할 수 있어요. 타일 오른쪽 아래 배지(남김/지움)를 눌러 남길 사진을 직접 바꿀 수 있고, 아래 삭제 버튼 → 안드로이드 시스템 확인창 순서로 실제 정리돼요.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun StatPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GroupCard(
    index: Int,
    group: PhotoGroupUi,
    state: UiState,
    onOpen: (Long) -> Unit,
    onToggle: (Long) -> Unit
) {
    val keptCount = group.photos.count { it.photo.id in state.keptIds }
    val delCount = group.photos.size - keptCount
    val best = group.photos.firstOrNull { it.photo.id in state.keptIds } ?: group.photos.first()

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("그룹 ${index + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Spacer(Modifier.width(6.dp))
                Text(
                    "${group.photos.size}장",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                val pillBg = if (keptCount > 0) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.errorContainer
                val pillFg = if (keptCount > 0) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onErrorContainer
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (keptCount == 0) "전체 지움" else "${keptCount}장 남김 · ${delCount}장 지움",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                PhotoScoring.reasonLine(best.features, state.mode, group.bestSharp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(8.dp))

            group.photos.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { sp ->
                        PhotoTile(
                            scored = sp,
                            kept = sp.photo.id in state.keptIds,
                            showState = true,
                            onClick = { onOpen(sp.photo.id) },
                            onToggle = { onToggle(sp.photo.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun PhotoTile(
    scored: ScoredPhoto,
    kept: Boolean,
    showState: Boolean,
    onClick: () -> Unit,
    onToggle: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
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
        if (showState && kept) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.5.dp, MaterialTheme.colorScheme.secondary, shape)
            )
        }
        // 점수 배지
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                "${scored.score.roundToInt()}점",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        // 남김/지움 토글 배지
        if (showState && onToggle != null) {
            val bg = if (kept) MaterialTheme.colorScheme.secondary else Color.Black.copy(alpha = 0.72f)
            val fg = if (kept) MaterialTheme.colorScheme.onSecondary else Color.White
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    if (kept) "✓ 남김" else "지움",
                    color = fg,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ── 전체 화면 비교 다이얼로그 ───────────────────────────────────────────

@Composable
private fun CompareDialog(
    group: PhotoGroupUi,
    startPhotoId: Long,
    keptIds: Set<Long>,
    mode: ShootMode,
    onDismiss: () -> Unit,
    onToggle: (Long) -> Unit,
    onKeepOnly: (Long, Set<Long>) -> Unit
) {
    val startIndex = group.photos.indexOfFirst { it.photo.id == startPhotoId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startIndex) { group.photos.size }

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
                        "${pagerState.currentPage + 1} / ${group.photos.size}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(48.dp))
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

                val current = group.photos.getOrNull(pagerState.currentPage) ?: group.photos.first()
                val kept = current.photo.id in keptIds
                val groupIds = remember(group) { group.photos.map { it.photo.id }.toSet() }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${current.score.roundToInt()}점", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            PhotoScoring.badges(current.features, mode, group.bestSharp).joinToString(" · "),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PhotoScoring.metrics(current.features, mode).forEach { m ->
                        MetricBar(m)
                    }
                    Text(
                        "${formatDate(current.photo.dateTakenMs)} · ${formatBytes(current.photo.sizeBytes)} · " +
                            "${current.photo.bucketName} · 두 번 탭하면 확대",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (group.photos.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (kept) {
                                OutlinedButton(
                                    onClick = { onToggle(current.photo.id) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("지울 사진으로 바꾸기", fontSize = 13.sp, maxLines = 1) }
                            } else {
                                Button(
                                    onClick = { onToggle(current.photo.id) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("남길 사진으로 지정", fontSize = 13.sp, maxLines = 1) }
                            }
                            OutlinedButton(
                                onClick = { onKeepOnly(current.photo.id, groupIds) },
                                modifier = Modifier.weight(1f),
                                enabled = !(kept && keptIds.count { it in groupIds } <= 1)
                            ) { Text("이 사진만 남기기", fontSize = 13.sp, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(uri: Uri, contentDescription: String?) {
    var zoomed by remember(uri) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(uri) {
                detectTapGestures(onDoubleTap = { zoomed = !zoomed })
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
                    val s = if (zoomed) 2.5f else 1f
                    scaleX = s
                    scaleY = s
                }
        )
    }
}

@Composable
private fun MetricBar(metric: PhotoScoring.Metric) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            metric.label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(80.dp)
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

// ── 자가 점검 다이얼로그 ───────────────────────────────────────────────

@Composable
private fun SelfCheckDialog(state: UiState, onClose: () -> Unit) {
    val passed = state.selfCheck.count { it.passed }
    val total = state.selfCheck.size
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("닫기") } },
        title = { Text("🧪 자가 점검") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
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

// ── 포맷 도우미 ────────────────────────────────────────────────────────

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

private fun formatDate(ms: Long): String {
    if (ms <= 0L) return "날짜 정보 없음"
    return SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(ms))
}
