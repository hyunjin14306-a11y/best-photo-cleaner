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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.bestphoto.cleaner.analysis.MemoryRecommendation
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.analysis.YearAlbumPicker
import com.bestphoto.cleaner.data.AlbumSummary
import com.bestphoto.cleaner.data.DatePeriod
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.GroupBasis
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.Timeline
import com.bestphoto.cleaner.data.ViewSize
import com.bestphoto.cleaner.data.YearAlbumExporter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class SwipeOrigin { MEMORY, TIMELINE }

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
                "비슷한 사진 중 '귀엽고 추억이 될 만한 컷'을\n추천해 드리고, 정리는 내가 직접 골라요.",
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
                    PermissionBullet("💛", "귀엽고 추억이 될 만한 컷 추천", "얼굴 크기·환한 미소·또렷한 눈·정면 응시·따뜻한 색감으로 추억 추천 컷을 골라요. 임의로 지우지 않아요.")
                    PermissionBullet("🔒", "100% 오프라인", "네트워크 권한이 없는 앱이라 사진이 기기 밖으로 나갈 수 없어요.")
                    PermissionBullet("⭐", "즐겨찾기 자동 보호", "별을 누른 사진은 정리 대상에서 빠지고, 삭제는 안드로이드 시스템 확인창을 한 번 더 거쳐요.")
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
            "사진 접근 권한은 갤러리 읽기 전용으로만 쓰이며, 사진 위치 정보(ACCESS_MEDIA_LOCATION)는 요청하지 않아요.\n분석 결과·즐겨찾기·세션 정보도 앱 내부 저장소에만 저장되고 외부로 나가지 않아요.",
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

// ── 메인 화면 (4탭: ✨ 추천 / 📅 달력 / 🕒 타임라인 / ⭐ 즐겨찾기) ─────────────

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
    var previewFromFavorites by rememberSaveable { mutableStateOf(false) }
    var previewOverride by remember { mutableStateOf<List<GalleryPhoto>?>(null) }
    var swipeOrigin by remember { mutableStateOf<SwipeOrigin?>(null) }
    var showPickYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var showFolderExclude by remember { mutableStateOf(false) }

    // 🚫 제외 폴더 사진은 화면 집계·추천·삭제 어디에도 섞이지 않는다
    val visiblePhotos = remember(state.allPhotos, state.excludedBuckets) {
        state.allPhotos.filter { it.bucketName !in state.excludedBuckets }
    }
    val multiGroups = state.groups.filter { it.photos.size > 1 }
    val singleGroups = state.groups.filter { it.photos.size == 1 }
    val deletePhotos = remember(state.groups, state.keptIds, state.favoriteIds, state.excludedBuckets) {
        state.groups
            .filter { it.photos.size > 1 }
            .flatMap { g ->
                g.photos
                    .filter {
                        it.photo.id !in state.keptIds && it.photo.id !in state.favoriteIds &&
                            it.photo.bucketName !in state.excludedBuckets
                    }
                    .map { it.photo }
            }
    }
    val deleteBytes = remember(deletePhotos) { deletePhotos.sumOf { it.sizeBytes } }
    val keptCount = remember(state.groups, state.keptIds, state.favoriteIds) {
        multiGroups.sumOf { g -> g.photos.count { it.photo.id in state.keptIds || it.photo.id in state.favoriteIds } }
    }
    val timelineSelectedPhotos = remember(state.allPhotos, state.timelineSelectedIds, state.favoriteIds, state.excludedBuckets) {
        state.allPhotos.filter {
            it.id in state.timelineSelectedIds && it.id !in state.favoriteIds && it.bucketName !in state.excludedBuckets
        }
    }
    val timelineSelectedBytes = remember(timelineSelectedPhotos) {
        timelineSelectedPhotos.sumOf { it.sizeBytes }
    }
    val favoritePhotos = remember(visiblePhotos, state.favoriteIds, state.yearFilter) {
        visiblePhotos
            .filter {
                it.id in state.favoriteIds &&
                    (state.yearFilter == null || YearAlbumExporter.yearOf(it.dateTakenMs) == state.yearFilter)
            }
            .sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
    }
    val yearCounts = remember(visiblePhotos) {
        visiblePhotos
            .groupingBy { YearAlbumExporter.yearOf(it.dateTakenMs) }
            .eachCount()
            .filterKeys { it > 0 }
    }
    val years = remember(yearCounts) { yearCounts.keys.sortedDescending() }
    val yearFilter = state.yearFilter
    val yearTotal = if (yearFilter != null) (yearCounts[yearFilter] ?: 0) else visiblePhotos.size
    val excludedCount = state.excludedBuckets.size

    val swipePhotos = remember(swipeOrigin) {
        when (swipeOrigin) {
            SwipeOrigin.MEMORY -> state.groups.filter { it.photos.size > 1 }.flatMap { it.photos }.map { it.photo }
            SwipeOrigin.TIMELINE -> Timeline.sortedPhotos(state.filteredPhotos)
            null -> emptyList()
        }
    }

    val openPreviewFromTimeline: (Long) -> Unit = { id ->
        previewOverride = null
        previewFromFavorites = false
        previewPhotoId = id
    }
    val openPick: (Int) -> Unit = { y -> showPickYear = y }
    val openFolderExclude: () -> Unit = { showFolderExclude = true }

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
                HomeTab.MEMORY -> {
                    if (state.phase == Phase.RESULT && deletePhotos.isNotEmpty()) {
                        DeleteBottomBar("정리할 ${deletePhotos.size}장 삭제 · ${formatBytes(deleteBytes)}") {
                            showDeleteConfirm = true
                        }
                    }
                }

                HomeTab.CALENDAR, HomeTab.TIMELINE -> {
                    if (timelineSelectedPhotos.isNotEmpty()) {
                        DeleteBottomBar(
                            "선택한 ${timelineSelectedPhotos.size}장 삭제 · ${formatBytes(timelineSelectedBytes)}"
                        ) { showTimelineDeleteConfirm = true }
                    }
                }

                HomeTab.FAVORITES -> Unit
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
                HomeTab.MEMORY -> MemoryTabContent(
                    state = state,
                    viewModel = viewModel,
                    years = years,
                    yearCounts = yearCounts,
                    yearTotal = yearTotal,
                    excludedCount = excludedCount,
                    multiCount = multiGroups.size,
                    singleCount = singleGroups.size,
                    keptCount = keptCount,
                    deleteCount = deletePhotos.size,
                    deleteBytes = deleteBytes,
                    onOpenCompare = { groupKey, photoId ->
                        compareKey = groupKey
                        compareStartId = photoId
                    },
                    onOpenSwipe = { swipeOrigin = SwipeOrigin.MEMORY },
                    onOpenPick = openPick,
                    onOpenFolderExclude = openFolderExclude
                )

                HomeTab.CALENDAR -> CalendarTabScreen(
                    state = state,
                    viewModel = viewModel,
                    excludedCount = excludedCount,
                    onOpenPreview = { list, id ->
                        previewOverride = list
                        previewFromFavorites = false
                        previewPhotoId = id
                    },
                    onOpenPick = openPick,
                    onOpenFolderExclude = openFolderExclude
                )

                HomeTab.TIMELINE -> TimelineScreen(
                    state = state,
                    viewModel = viewModel,
                    years = years,
                    yearCounts = yearCounts,
                    yearTotal = yearTotal,
                    excludedCount = excludedCount,
                    onOpenPreview = openPreviewFromTimeline,
                    onOpenSwipe = { swipeOrigin = SwipeOrigin.TIMELINE },
                    onOpenPick = openPick,
                    onOpenFolderExclude = openFolderExclude
                )

                HomeTab.FAVORITES -> FavoritesScreen(
                    state = state,
                    viewModel = viewModel,
                    favorites = favoritePhotos,
                    years = years,
                    yearCounts = yearCounts,
                    yearTotal = yearTotal,
                    excludedCount = excludedCount,
                    onOpenPreview = { id ->
                        previewOverride = null
                        previewFromFavorites = true
                        previewPhotoId = id
                    },
                    onOpenPick = openPick,
                    onOpenFolderExclude = openFolderExclude
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("정리할 사진 ${deletePhotos.size}장을 삭제할까요?") },
            text = {
                Text(
                    "정리 대상으로 남은 ${deletePhotos.size}장(약 ${formatBytes(deleteBytes)})을 휴지통으로 보내거나 삭제해요.\n" +
                        "다음에 뜨는 안드로이드 시스템 확인창에서 최종 승인하면 정리돼요.\n\n" +
                        "남길 사진 ${keptCount}장과 ⭐ 즐겨찾기 ${state.favoriteIds.size}장, 🚫 제외 폴더 사진은 그대로 보호돼요."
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
                    "타임라인·달력에서 체크한 사진 ${timelineSelectedPhotos.size}장(약 ${formatBytes(timelineSelectedBytes)})을 " +
                        "휴지통으로 보내거나 삭제해요.\n" +
                        "다음에 뜨는 안드로이드 시스템 확인창에서 최종 승인하면 정리돼요.\n\n" +
                        "체크하지 않은 사진과 ⭐ 즐겨찾기 사진은 그대로 유지돼요."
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
            favoriteIds = state.favoriteIds,
            mode = state.mode,
            onDismiss = { compareKey = null; compareStartId = null },
            onToggle = viewModel::toggleKeep,
            onKeepOnly = { photoId, ids -> viewModel.keepOnly(photoId, ids) },
            onToggleFavorite = viewModel::toggleFavorite
        )
    }

    val previewId = previewPhotoId
    if (previewId != null) {
        val ordered = remember(state.filteredPhotos, favoritePhotos, previewFromFavorites, previewOverride) {
            when {
                previewOverride != null -> previewOverride!!
                previewFromFavorites -> favoritePhotos
                else -> Timeline.sortedPhotos(state.filteredPhotos)
            }
        }
        if (ordered.any { it.id == previewId }) {
            TimelinePreviewDialog(
                photos = ordered,
                startPhotoId = previewId,
                selectedIds = state.timelineSelectedIds,
                favoriteIds = state.favoriteIds,
                allowSelect = !previewFromFavorites,
                onDismiss = { previewPhotoId = null; previewOverride = null },
                onToggleSelect = viewModel::toggleTimelineSelection,
                onToggleFavorite = viewModel::toggleFavorite
            )
        } else {
            LaunchedEffect(previewId) { previewPhotoId = null; previewOverride = null }
        }
    }

    val swipe = swipeOrigin
    if (swipe != null) {
        SwipeReviewDialog(
            origin = swipe,
            photos = swipePhotos,
            state = state,
            onKeepAction = { id ->
                when (swipe) {
                    SwipeOrigin.MEMORY -> viewModel.markKeep(id)
                    SwipeOrigin.TIMELINE -> viewModel.markTimelineUnselected(id)
                }
            },
            onDeleteAction = { id ->
                when (swipe) {
                    SwipeOrigin.MEMORY -> viewModel.markDelete(id)
                    SwipeOrigin.TIMELINE -> viewModel.markTimelineSelected(id)
                }
            },
            onFavoriteAction = viewModel::toggleFavorite,
            onDismiss = { swipeOrigin = null }
        )
    }

    if (state.showSelfCheck) {
        SelfCheckDialog(state = state, onClose = viewModel::closeSelfCheck)
    }

    val pickYear = showPickYear
    if (pickYear != null) {
        Pick500Dialog(
            year = pickYear,
            state = state,
            viewModel = viewModel,
            onDismiss = {
                viewModel.dismissExport()
                showPickYear = null
            }
        )
    }

    if (showFolderExclude) {
        FolderExcludeDialog(
            allPhotos = state.allPhotos,
            excludedBuckets = state.excludedBuckets,
            onApply = viewModel::setExcludedBuckets,
            onDismiss = { showFolderExclude = false }
        )
    }
}

@Composable
private fun HomeTabSwitcher(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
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
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }
    }
}

/** 1줄짜리 컴팩트 대시보드 바 — 연도 선택 · 장수/정리 요약 · 🚫 폴더 제외 · 📚 500장 앨범 */
@Composable
private fun CompactDashboardBar(
    yearFilter: Int?,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    totalCount: Int,
    statText: String,
    excludedCount: Int,
    onSelectYear: (Int?) -> Unit,
    onOpenPick: ((Int) -> Unit)?,
    onOpenFolderExclude: () -> Unit,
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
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
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (excludedCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = if (excludedCount > 0) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.clickable(onClick = onOpenFolderExclude)
            ) {
                Text(
                    if (excludedCount > 0) "🚫 제외 ${excludedCount}" else "🚫 폴더 제외",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            if (onOpenPick != null && yearFilter != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clickable { onOpenPick(yearFilter) }
                ) {
                    Text(
                        "📚 ${yearFilter}년 500장",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/** 🚫 정리 제외 폴더 선택 시트 — EPIK 폴더는 맨 위 원탭 토글 */
private fun isEpikBucket(name: String): Boolean =
    name.replace(" ", "").contains("epik", ignoreCase = true)

@Composable
private fun FolderExcludeDialog(
    allPhotos: List<GalleryPhoto>,
    excludedBuckets: Set<String>,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val buckets = remember(allPhotos) {
        allPhotos.groupBy { it.bucketName }
            .map { (name, list) -> name to list.size }
            .sortedWith(
                compareByDescending<Pair<String, Int>> { isEpikBucket(it.first) }
                    .thenByDescending { it.second }
                    .thenBy { it.first }
            )
    }
    val epikBuckets = remember(buckets) { buckets.filter { isEpikBucket(it.first) } }
    val epikAllExcluded = epikBuckets.isNotEmpty() && epikBuckets.all { it.first in excludedBuckets }

    fun toggleBucket(name: String) {
        val next = if (name in excludedBuckets) excludedBuckets - name else excludedBuckets + name
        onApply(next)
    }

    fun toggleEpik() {
        val names = epikBuckets.map { it.first }
        val next = if (epikAllExcluded) excludedBuckets - names.toSet() else excludedBuckets + names
        onApply(next)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "🚫 정리 제외 폴더",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "선택한 폴더의 사진은 추억 추천·타임라인·500장 앨범·삭제 후보에서 모두 빠지고, 원본은 그대로 보호돼요.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
                if (epikBuckets.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { toggleEpik() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "✨ EPIK 폴더 정리 제외",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    epikBuckets.joinToString(", ") { "${it.first} · ${it.second}장" } +
                                        if (epikAllExcluded) " · 제외됨" else " · 탭 한 번으로 제외",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Checkbox(checked = epikAllExcluded, onCheckedChange = { toggleEpik() })
                        }
                    }
                }
                Text(
                    "폴더 목록 (${buckets.size}개)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    buckets.forEach { (name, count) ->
                        val checked = name in excludedBuckets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { toggleBucket(name) }
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { toggleBucket(name) })
                            Text(
                                name,
                                fontSize = 14.sp,
                                fontWeight = if (checked) FontWeight.ExtraBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${count}장",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("닫기", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** 보기 크기 전환: 큰 1열 피드 / 2열 큰 카드 / 3열 모아보기 */
@Composable
private fun ViewSizeToggle(selected: ViewSize, onSelect: (ViewSize) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ViewSize.entries.forEach { size ->
                val sel = size == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (sel) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .then(if (sel) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(9.dp)) else Modifier)
                        .clickable { onSelect(size) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        size.shortLabel,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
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

// ── ✨ 추억 추천 탭 ─────────────────────────────────────────────────────

private data class MemorySection(
    val key: String,
    val title: String,
    val subtitle: String,
    val multi: List<PhotoGroupUi>,
    val singles: List<ScoredPhoto>
) {
    val totalPhotos: Int get() = multi.sumOf { it.photos.size } + singles.size
}

/** 추억 추천 그룹을 날짜별 또는 폴더(앨범)별 섹션으로 묶는다 (순수 계산) */
private fun buildMemorySections(groups: List<PhotoGroupUi>, basis: GroupBasis): List<MemorySection> {
    class Acc(val title: String) {
        val multi = ArrayList<PhotoGroupUi>()
        val singles = ArrayList<ScoredPhoto>()
        var total = 0
    }
    val map = LinkedHashMap<String, Acc>()
    for (g in groups) {
        val first = g.photos.first().photo
        val key: String
        val title: String
        when (basis) {
            GroupBasis.DATE -> {
                key = Timeline.dateKeyOf(first.dateTakenMs)
                title = Timeline.dateTitleOf(first.dateTakenMs)
            }
            GroupBasis.FOLDER -> {
                key = first.bucketId
                title = "📁 ${first.bucketName}"
            }
        }
        val acc = map.getOrPut(key) { Acc(title) }
        if (g.photos.size > 1) acc.multi.add(g) else acc.singles.add(g.photos.first())
        acc.total += g.photos.size
    }
    val sections = map.map { (key, acc) ->
        val sub = buildString {
            append("사진 ${acc.total}장")
            if (acc.multi.isNotEmpty()) append(" · 비슷한 묶음 ${acc.multi.size}개")
            if (acc.singles.isNotEmpty()) append(" · 낱장 ${acc.singles.size}장")
        }
        MemorySection(key, acc.title, sub, acc.multi, acc.singles)
    }
    return when (basis) {
        GroupBasis.DATE -> sections.sortedWith(
            compareBy<MemorySection> { if (it.key == Timeline.UNKNOWN_KEY) 1 else 0 }
                .thenByDescending { it.key }
        )
        GroupBasis.FOLDER -> sections.sortedByDescending { it.totalPhotos }
    }
}

@Composable
private fun MemoryTabContent(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    yearTotal: Int,
    excludedCount: Int,
    multiCount: Int,
    singleCount: Int,
    keptCount: Int,
    deleteCount: Int,
    deleteBytes: Long,
    onOpenCompare: (Long, Long) -> Unit,
    onOpenSwipe: () -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val statText = when (state.phase) {
        Phase.RESULT -> "${yearTotal}장 · 정리 ${deleteCount}장 (${formatBytes(deleteBytes)})"
        Phase.ANALYZING -> "${yearTotal}장 · 분석 중 ${state.progressDone}/${state.progressTotal}"
        Phase.NEEDS_SCAN -> "${yearTotal}장 · 분석 전"
    }
    val sections = remember(state.groups, state.groupBasis) { buildMemorySections(state.groups, state.groupBasis) }
    val columns = state.viewSize.columns
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "dashboard") {
            CompactDashboardBar(
                yearFilter = state.yearFilter,
                years = years,
                yearCounts = yearCounts,
                totalCount = yearTotal,
                statText = statText,
                excludedCount = excludedCount,
                onSelectYear = viewModel::setYearFilter,
                onOpenPick = onOpenPick,
                onOpenFolderExclude = onOpenFolderExclude
            )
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
                    multiCount = multiCount,
                    singleCount = singleCount,
                    keptCount = keptCount,
                    deleteCount = deleteCount,
                    deleteBytes = deleteBytes
                )
            }

            item(key = "toolbar") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ViewSizeToggle(
                            selected = state.viewSize,
                            onSelect = viewModel::setViewSize,
                            modifier = Modifier.weight(1f)
                        )
                        ActionPill(
                            text = if (settingsOpen) "⚙ 닫기" else "⚙ 설정",
                            modifier = Modifier.width(82.dp),
                            onClick = { settingsOpen = !settingsOpen }
                        )
                    }
                    ActionPill(
                        text = "🃏 큰 사진으로 하나씩 보며 고르기",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenSwipe
                    )
                    if (settingsOpen) {
                        ControlsCard(state, viewModel)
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
                                    "비슷한 사진 묶음 기준",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GroupBasis.entries.forEach { b ->
                                        FilterChip(
                                            selected = state.groupBasis == b,
                                            onClick = { viewModel.setGroupBasis(b) },
                                            label = {
                                                Text(
                                                    "${b.icon} ${b.label}",
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            sections.forEach { section ->
                item(key = "sec-${section.key}") {
                    MemorySectionHeader(section)
                }
                itemsIndexed(
                    items = section.multi,
                    key = { _, g -> "g-${g.photos.first().photo.id}" }
                ) { _, group ->
                    GroupCard(
                        group = group,
                        state = state,
                        columns = columns,
                        onOpen = { photoId -> onOpenCompare(group.photos.first().photo.id, photoId) },
                        onToggleKeep = viewModel::toggleKeep,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onKeepOnly = { photoId, ids -> viewModel.keepOnly(photoId, ids) },
                        onKeepAll = viewModel::keepAllInGroup,
                        onUngroup = viewModel::ungroupPhotos
                    )
                }
                if (section.singles.isNotEmpty()) {
                    item(key = "singles-h-${section.key}") {
                        Text(
                            "낱장 컷 ${section.singles.size}장 — 비슷한 사진이 없어 정리 대상에서 빠져요",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    items(
                        items = section.singles.chunked(columns),
                        key = { row -> "sr-${section.key}-${row.first().photo.id}" }
                    ) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { sp ->
                                MemoryPhotoTile(
                                    scored = sp,
                                    kept = true,
                                    favorite = sp.photo.id in state.favoriteIds,
                                    columns = columns,
                                    onClick = { onOpenCompare(sp.photo.id, sp.photo.id) },
                                    onToggleKeep = null,
                                    onToggleFavorite = { viewModel.toggleFavorite(sp.photo.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemorySectionHeader(section: MemorySection) {
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Text(
            section.title,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            section.subtitle,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ── 그룹 카드 (추천 컷 크게 + 나머지 비교) ────────────────────────────────

@Composable
private fun GroupChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .then(
                if (selected) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

/** 원형 토글 버튼 (⭐ 즐겨찾기 / ✓ 정리 대상) */
@Composable
private fun RoundToggle(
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

@Composable
private fun GroupCard(
    group: PhotoGroupUi,
    state: UiState,
    columns: Int,
    onOpen: (Long) -> Unit,
    onToggleKeep: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onKeepOnly: (Long, Set<Long>) -> Unit,
    onKeepAll: (Set<Long>) -> Unit,
    onUngroup: (Set<Long>) -> Unit
) {
    val ids = remember(group) { group.photoIds }
    val recommended = group.recommended
    val recId = recommended.photo.id
    val choice = MemoryRecommendation.choiceOf(ids, state.keptIds, state.favoriteIds, recId)
    val keptInGroup = group.photos.count { it.photo.id in state.keptIds || it.photo.id in state.favoriteIds }
    val delInGroup = group.photos.size - keptInGroup

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "비슷한 사진 ${group.photos.size}장",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                val pillBg = if (delInGroup > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                val pillFg = if (delInGroup > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (delInGroup > 0) "${keptInGroup}장 남김 · ${delInGroup}장 정리" else "모두 남김",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        maxLines = 1
                    )
                }
            }

            // 그룹별 선택 토글: 💛 추천만 / 🙆 모두 남김 / ✋ 직접
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GroupChoiceChip(
                    label = "💛 추천만",
                    selected = choice == MemoryRecommendation.GroupChoice.RECOMMENDED_ONLY,
                    onClick = { onKeepOnly(recId, ids) },
                    modifier = Modifier.weight(1f)
                )
                GroupChoiceChip(
                    label = "🙆 모두 남김",
                    selected = choice == MemoryRecommendation.GroupChoice.KEEP_ALL,
                    onClick = { onKeepAll(ids) },
                    modifier = Modifier.weight(1f)
                )
                GroupChoiceChip(
                    label = "✋ 직접",
                    selected = choice == MemoryRecommendation.GroupChoice.MANUAL,
                    onClick = { onKeepAll(ids) },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                when (choice) {
                    MemoryRecommendation.GroupChoice.RECOMMENDED_ONLY -> "💛 추억 추천 컷 1장만 남기고 나머지 ${(group.photos.size - 1).coerceAtLeast(0)}장을 정리 대상으로 골랐어요."
                    MemoryRecommendation.GroupChoice.KEEP_ALL -> "이 그룹은 모두 남겨요. 정리하는 사진이 없어요."
                    MemoryRecommendation.GroupChoice.MANUAL -> "직접 고르는 중 — 사진의 '✓ 남김 / 정리' 배지를 눌러 바꿀 수 있어요."
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )

            // 1순위: 💛 추억 추천 컷 — 크게 보기
            RecommendedPhotoCard(
                scored = recommended,
                sharpest = isSharpest(recommended, group.bestSharp, state.mode),
                kept = recId in state.keptIds || recId in state.favoriteIds,
                favorite = recId in state.favoriteIds,
                onClick = { onOpen(recId) },
                onToggleKeep = { onToggleKeep(recId) },
                onToggleFavorite = { onToggleFavorite(recId) }
            )

            if (group.photos.size > 1) {
                val others = group.photos.drop(1)
                Text(
                    "다른 컷 ${others.size}장 — 닮은 사진끼리 비교해 보세요",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                others.chunked(columns).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { sp ->
                            val fid = sp.photo.id
                            MemoryPhotoTile(
                                scored = sp,
                                kept = fid in state.keptIds || fid in state.favoriteIds,
                                favorite = fid in state.favoriteIds,
                                columns = columns,
                                onClick = { onOpen(fid) },
                                onToggleKeep = { onToggleKeep(fid) },
                                onToggleFavorite = { onToggleFavorite(fid) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val unlockShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(unlockShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, unlockShape)
                        .clickable { onUngroup(ids) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🔓 그룹 풀기",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

private fun isSharpest(scored: ScoredPhoto, bestSharp: Float, mode: ShootMode): Boolean =
    PhotoScoring.sharp(scored.features, mode) >= bestSharp - 0.0005f

@Composable
private fun RecommendedPhotoCard(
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
                Spacer(Modifier.weight(1f))
                Text(
                    "사진을 누르면 크게 비교",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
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

/** 그룹의 '다른 컷'과 '낱장 컷'에 쓰는 큰 사진 타일 */
@Composable
private fun MemoryPhotoTile(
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
    val btn: Dp = if (columns == 3) 28.dp else 36.dp
    val pad: Dp = if (columns == 3) 4.dp else 7.dp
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
            fontSize = if (columns == 3) 12 else 15,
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

// ── 🕒 타임라인 탭 ─────────────────────────────────────────────────────

@Composable
private fun TimelineScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    yearTotal: Int,
    excludedCount: Int,
    onOpenPreview: (Long) -> Unit,
    onOpenSwipe: () -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val built = remember(state.filteredPhotos) { Timeline.build(state.filteredPhotos) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val viewSize = state.viewSize
    val columns = viewSize.columns

    // 그리드 0번=대시보드 바, 1번=도구 → 타임라인 항목 인덱스는 +2
    val headerOffset = 2
    var activeMonth by remember { mutableStateOf("") }

    LaunchedEffect(built) {
        if (built.months.isNotEmpty() && built.months.none { it.monthKey == activeMonth }) {
            activeMonth = built.months.first().monthKey
        }
    }
    LaunchedEffect(gridState, built) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { idx ->
            val entryIdx = idx - headerOffset
            val key = when {
                entryIdx < 0 -> built.months.firstOrNull()?.monthKey
                else -> built.monthAt.getOrNull(entryIdx)
            }
            if (key != null && key != Timeline.UNKNOWN_KEY) activeMonth = key
        }
    }

    val totalBytes = remember(state.filteredPhotos) { state.filteredPhotos.sumOf { it.sizeBytes } }
    val selectedInTimeline = remember(state.filteredPhotos, state.timelineSelectedIds, state.favoriteIds) {
        state.filteredPhotos.filter { it.id in state.timelineSelectedIds && it.id !in state.favoriteIds }
    }
    val selectedBytes = remember(selectedInTimeline) { selectedInTimeline.sumOf { it.sizeBytes } }
    val hasSelection = selectedInTimeline.isNotEmpty()
    val pct = if (hasSelection && totalBytes > 0L) (selectedBytes * 100.0 / totalBytes).roundToInt() else 0
    val hPad = if (columns == 1) 12.dp else if (columns == 2) 10.dp else 6.dp
    val gap = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp
    val statText = if (hasSelection) "선택 ${selectedInTimeline.size}장 · ${formatBytes(selectedBytes)} (${pct}%)"
    else "${yearTotal}장 · ✓로 정리 선택"

    Column(modifier = Modifier.fillMaxSize()) {
        // 월별 빠른 점프 바
        if (built.months.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(built.months, key = { it.monthKey }) { m ->
                    FilterChip(
                        selected = activeMonth == m.monthKey,
                        onClick = {
                            activeMonth = m.monthKey
                            scope.launch { gridState.animateScrollToItem(m.firstIndex + headerOffset) }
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
            Spacer(Modifier.height(4.dp))
        }

        if (state.filteredPhotos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🕒", fontSize = 34.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.loadingGallery) "갤러리 불러오는 중…" else "표시할 사진이 없어요",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "앨범·연도·제외 폴더 설정을 바꾸면 다른 사진도 볼 수 있어요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = hPad, end = hPad, top = 2.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(if (columns == 3) 5.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                item(key = "timeline-dashboard", span = { GridItemSpan(maxLineSpan) }) {
                    CompactDashboardBar(
                        yearFilter = state.yearFilter,
                        years = years,
                        yearCounts = yearCounts,
                        totalCount = yearTotal,
                        statText = statText,
                        excludedCount = excludedCount,
                        onSelectYear = viewModel::setYearFilter,
                        onOpenPick = onOpenPick,
                        onOpenFolderExclude = onOpenFolderExclude,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                item(key = "timeline-tools", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ViewSizeToggle(selected = viewSize, onSelect = viewModel::setViewSize)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ActionPill("🃏 큰 사진으로 하나씩", Modifier.weight(1f), onClick = onOpenSwipe)
                        }
                        Text(
                            if (columns == 1) "사진을 누르면 크게 보기 · 왼쪽 위 ☆ 즐겨찾기 · 오른쪽 위 ✓ 정리 대상"
                            else "왼쪽 위 ☆ = ⭐ 즐겨찾기 · 오른쪽 위 ✓ = 정리 대상 · 사진을 누르면 크게 보기",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                }
                built.entries.forEachIndexed { _, entry ->
                    when (entry) {
                        is Timeline.Entry.Header -> item(
                            key = "h-${entry.dateKey}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            TimelineDayHeader(
                                header = entry,
                                selectedIds = state.timelineSelectedIds,
                                favoriteIds = state.favoriteIds,
                                onToggleDay = { viewModel.toggleDaySelection(entry.photoIds) }
                            )
                        }

                        is Timeline.Entry.Photo -> item(key = "p-${entry.photo.id}") {
                            TimelinePhotoCell(
                                photo = entry.photo,
                                selected = entry.photo.id in state.timelineSelectedIds && entry.photo.id !in state.favoriteIds,
                                favorite = entry.photo.id in state.favoriteIds,
                                viewSize = viewSize,
                                onToggleSelect = { viewModel.toggleTimelineSelection(entry.photo.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(entry.photo.id) },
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
private fun ActionPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun TimelineDayHeader(
    header: Timeline.Entry.Header,
    selectedIds: Set<Long>,
    favoriteIds: Set<Long>,
    onToggleDay: () -> Unit
) {
    val selectable = remember(header, favoriteIds) { header.photoIds.filter { it !in favoriteIds } }
    val favInDay = header.photoIds.count { it in favoriteIds }
    val allSelected = selectable.isNotEmpty() && selectable.all { it in selectedIds }
    val selectedInDay = selectable.count { it in selectedIds }
    val chipShape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                header.title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append("${header.count}장")
                    if (favInDay > 0) append(" · ⭐ ${favInDay}")
                    when {
                        allSelected -> append(" · 모두 선택됨")
                        selectedInDay > 0 -> append(" · ${selectedInDay}장 선택")
                    }
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        if (selectable.isEmpty()) {
            Text(
                "⭐ 모두 보호 중",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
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
                    .padding(horizontal = 11.dp, vertical = 7.dp),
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
}

@Composable
private fun TimelinePhotoCell(
    photo: GalleryPhoto,
    selected: Boolean,
    favorite: Boolean,
    viewSize: ViewSize,
    onToggleSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpen: () -> Unit
) {
    val feed = viewSize == ViewSize.FEED
    val shape = RoundedCornerShape(if (feed) 18.dp else if (viewSize == ViewSize.TWO) 14.dp else 10.dp)
    val btn: Dp = if (feed) 38.dp else if (viewSize == ViewSize.TWO) 34.dp else 28.dp
    val pad: Dp = if (feed) 8.dp else if (viewSize == ViewSize.TWO) 6.dp else 3.dp
    Column(modifier = Modifier.fillMaxWidth()) {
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
                        detectTapGestures(
                            onTap = { onOpen() },
                            onLongPress = { onOpen() }
                        )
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
                fontSize = if (viewSize == ViewSize.THREE) 12 else 15,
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
                    fontSize = if (viewSize == ViewSize.THREE) 13 else 15,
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
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        "정리 대상",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = if (viewSize == ViewSize.THREE) 9.sp else 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
        if (feed) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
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
                }
            }
        }
    }
}

// ── 📅 달력 탭 (월간 달력 + 날짜 탭 → 그 날 사진 큰 그리드) ──────────────────

private fun latestDayInMonth(byDate: Map<String, List<GalleryPhoto>>, year: Int, month: Int): String? {
    val prefix = String.format(Locale.US, "%04d-%02d-", year, month)
    return byDate.keys.filter { it.startsWith(prefix) }.maxOrNull()
}

@Composable
private fun CalendarTabScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    excludedCount: Int,
    onOpenPreview: (List<GalleryPhoto>, Long) -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val photos = state.filteredPhotos
    val counts = remember(photos) { Timeline.dayCounts(photos) }
    val byDate = remember(photos) {
        photos.filter { it.dateTakenMs > 0L }.groupBy { Timeline.dateKeyOf(it.dateTakenMs) }
    }
    val latestDate = remember(photos) {
        photos.maxByOrNull { it.dateTakenMs }?.let { p ->
            runCatching { LocalDate.parse(Timeline.dateKeyOf(p.dateTakenMs)) }.getOrNull()
        } ?: LocalDate.now()
    }
    var calYear by rememberSaveable { mutableIntStateOf(latestDate.year) }
    var calMonth by rememberSaveable { mutableIntStateOf(latestDate.monthValue) }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var initialized by rememberSaveable { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    // 처음 열 때는 사진이 있는 가장 최근 날짜로 이동
    LaunchedEffect(photos.isNotEmpty()) {
        if (!initialized && photos.isNotEmpty()) {
            calYear = latestDate.year
            calMonth = latestDate.monthValue
            selectedKey = latestDayInMonth(byDate, calYear, calMonth) ?: latestDate.toString()
            initialized = true
        }
    }
    // 표시 중인 달이 바뀌면 그 달에서 사진이 있는 가장 최근 날짜를 자동 선택
    LaunchedEffect(calYear, calMonth, byDate) {
        val prefix = String.format(Locale.US, "%04d-%02d-", calYear, calMonth)
        val cur = selectedKey
        if (cur == null || !cur.startsWith(prefix)) {
            selectedKey = latestDayInMonth(byDate, calYear, calMonth)
        }
    }

    val cells = remember(calYear, calMonth) { Timeline.calendarCells(calYear, calMonth) }
    val dayPhotos = remember(selectedKey, byDate) {
        selectedKey?.let { byDate[it] }?.sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
            ?: emptyList()
    }
    val yearOptions = remember(state.allPhotos, calYear) {
        (state.allPhotos.map { YearAlbumExporter.yearOf(it.dateTakenMs) } + calYear)
            .filter { it > 0 }.distinct().sortedDescending()
    }

    fun stepMonth(delta: Long) {
        val ym = YearMonth.of(calYear, calMonth).plusMonths(delta)
        calYear = ym.year
        calMonth = ym.monthValue
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // ◀ 2024년 12월 ▾ ▶
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { stepMonth(-1) }) {
                Text("◀", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { showPicker = true }
                ) {
                    Text(
                        "${calYear}년 ${calMonth}월 ▾",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                DropdownMenu(expanded = showPicker, onDismissRequest = { showPicker = false }) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .width(280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("연도", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            yearOptions.forEach { y ->
                                FilterChip(
                                    selected = calYear == y,
                                    onClick = { calYear = y; showPicker = false },
                                    label = { Text("${y}년", fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                        }
                        Text("월", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..12).chunked(4).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    row.forEach { m ->
                                        val sel = calMonth == m
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (sel) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                )
                                                .clickable { calMonth = m; showPicker = false },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "${m}월",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            IconButton(onClick = { stepMonth(1) }) {
                Text("▶", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        // 🚫 폴더 제외 · 📚 500장 앨범 빠른 칩
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (excludedCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
                border = if (excludedCount > 0) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.clickable(onClick = onOpenFolderExclude)
            ) {
                Text(
                    if (excludedCount > 0) "🚫 제외 ${excludedCount}개" else "🚫 폴더 제외",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.clickable { onOpenPick(calYear) }
            ) {
                Text(
                    "📚 ${calYear}년 500장 앨범",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                state.let { if (it.yearFilter != null) "필터 ${it.yearFilter}년" else "" },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(6.dp))

        // 요일 머리글
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
                Text(
                    d,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (i) {
                        0 -> MaterialTheme.colorScheme.error
                        6 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 월간 달력 42칸
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        val key = date.toString()
                        val count = counts[key] ?: 0
                        val inMonth = date.year == calYear && date.monthValue == calMonth
                        val selected = selectedKey == key && inMonth
                        val cellShape = RoundedCornerShape(10.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .padding(1.dp)
                                .clip(cellShape)
                                .background(
                                    when {
                                        selected -> MaterialTheme.colorScheme.primary
                                        count > 0 && inMonth -> MaterialTheme.colorScheme.primaryContainer
                                        else -> Color.Transparent
                                    }
                                )
                                .then(
                                    if (selected) Modifier
                                    else if (count > 0 && inMonth) Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), cellShape)
                                    else Modifier
                                )
                                .clickable {
                                    if (inMonth) {
                                        if (count > 0) selectedKey = key
                                    } else {
                                        calYear = date.year
                                        calMonth = date.monthValue
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${date.dayOfMonth}",
                                    fontSize = 12.sp,
                                    fontWeight = if (count > 0 && inMonth) FontWeight.ExtraBold else FontWeight.Normal,
                                    color = when {
                                        selected -> MaterialTheme.colorScheme.onPrimary
                                        !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        date.dayOfWeek == DayOfWeek.SUNDAY -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (count > 0 && inMonth) {
                                    Text(
                                        "● $count",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                } else {
                                    Text(" ", fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 선택한 날짜의 사진 — 바로 아래에 큰 그리드로 펼침
        val dayKey = selectedKey
        if (dayKey == null || dayPhotos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (photos.isEmpty()) "표시할 사진이 없어요"
                    else "사진이 있는 날짜를 누르면\n그 날의 사진이 여기에 펼쳐져요",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
            }
        } else {
            val dayTitle = remember(dayKey) { Timeline.dateTitleOf(dayPhotos.first().dateTakenMs) }
            val selectable = remember(dayPhotos, state.favoriteIds) {
                dayPhotos.filter { it.id !in state.favoriteIds }
            }
            val allSel = selectable.isNotEmpty() && selectable.all { it.id in state.timelineSelectedIds }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$dayTitle · ${dayPhotos.size}장",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (selectable.isNotEmpty()) {
                    val chipShape = RoundedCornerShape(999.dp)
                    Row(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(if (allSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .then(if (allSel) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, chipShape))
                            .clickable { viewModel.toggleDaySelection(dayPhotos.map { it.id }) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (allSel) "✓ 이날 전체 해제" else "이날 전체 선택",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (allSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            val columns = state.viewSize.columns
            val hPad = if (columns == 1) 12.dp else if (columns == 2) 10.dp else 6.dp
            val gap = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = hPad, end = hPad, top = 2.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (columns == 3) 5.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                gridItems(dayPhotos, key = { "cal-${it.id}" }) { photo ->
                    TimelinePhotoCell(
                        photo = photo,
                        selected = photo.id in state.timelineSelectedIds && photo.id !in state.favoriteIds,
                        favorite = photo.id in state.favoriteIds,
                        viewSize = state.viewSize,
                        onToggleSelect = { viewModel.toggleTimelineSelection(photo.id) },
                        onToggleFavorite = { viewModel.toggleFavorite(photo.id) },
                        onOpen = { onOpenPreview(dayPhotos, photo.id) }
                    )
                }
            }
        }
    }
}

// ── ⭐ 즐겨찾기 탭 ─────────────────────────────────────────────────────

@Composable
private fun FavoritesScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    favorites: List<GalleryPhoto>,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    yearTotal: Int,
    excludedCount: Int,
    onOpenPreview: (Long) -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val columns = state.viewSize.columns
    Column(modifier = Modifier.fillMaxSize()) {
        CompactDashboardBar(
            yearFilter = state.yearFilter,
            years = years,
            yearCounts = yearCounts,
            totalCount = yearTotal,
            statText = "⭐ ${favorites.size}장 · 전체 ${yearTotal}장 중",
            excludedCount = excludedCount,
            onSelectYear = viewModel::setYearFilter,
            onOpenPick = onOpenPick,
            onOpenFolderExclude = onOpenFolderExclude,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
        )
        if (favorites.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("⭐", fontSize = 40.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "아직 즐겨찾기한 사진이 없어요",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "추천·달력·타임라인에서 사진의 ☆를 누르면\n여기에 모이고, 정리 대상에서 자동으로 보호돼요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = if (columns == 1) 14.dp else if (columns == 2) 10.dp else 6.dp,
                    end = if (columns == 1) 14.dp else if (columns == 2) 10.dp else 6.dp,
                    top = 4.dp,
                    bottom = 24.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(if (columns == 3) 5.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (columns == 1) 12.dp else 8.dp)
            ) {
                item(key = "fav-header", span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "⭐ 즐겨찾기 ${favorites.size}장 — 정리 대상에서 자동 보호돼요",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ViewSizeToggle(selected = state.viewSize, onSelect = viewModel::setViewSize)
                        }
                    }
                }
                gridItems(
                    items = favorites.chunked(columns),
                    key = { row -> "fr-${row.first().id}" }
                ) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { photo ->
                            FavoriteTile(
                                photo = photo,
                                columns = columns,
                                onClick = { onOpenPreview(photo.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(photo.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteTile(
    photo: GalleryPhoto,
    columns: Int,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val feed = columns == 1
    val shape = RoundedCornerShape(if (feed) 18.dp else if (columns == 2) 14.dp else 10.dp)
    val btn: Dp = if (feed) 38.dp else if (columns == 2) 34.dp else 28.dp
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
                fontSize = if (columns == 3) 12 else 15,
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

// ── 전체 화면 타임라인 미리보기 (두 번 탭 확대 · 정리 대상 토글 · ⭐) ──────────

@Composable
private fun TimelinePreviewDialog(
    photos: List<GalleryPhoto>,
    startPhotoId: Long,
    selectedIds: Set<Long>,
    favoriteIds: Set<Long>,
    allowSelect: Boolean,
    onDismiss: () -> Unit,
    onToggleSelect: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit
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
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        formatDate(current.dateTakenMs),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${formatBytes(current.sizeBytes)} · ${current.bucketName} · 두 번 탭하면 확대",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("정리 대상에서 빼기", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        } else {
                            Button(
                                onClick = { onToggleSelect(current.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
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

// ── 🃏 스와이프 정리 모드 ────────────────────────────────────────────────

@Composable
private fun SwipeReviewDialog(
    origin: SwipeOrigin,
    photos: List<GalleryPhoto>,
    state: UiState,
    onKeepAction: (Long) -> Unit,
    onDeleteAction: (Long) -> Unit,
    onFavoriteAction: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var index by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { 84.dp.toPx() }

    fun decide(photo: GalleryPhoto, advance: () -> Unit) {
        val favorite = photo.id in state.favoriteIds
        val ax = abs(offsetX)
        val ay = abs(offsetY)
        if (offsetY < -thresholdPx && ay > ax) {
            // 위: ⭐ 즐겨찾기 토글
            onFavoriteAction(photo.id)
            hint = if (favorite) "즐겨찾기를 해제했어요." else "⭐ 즐겨찾기에 추가했어요. 정리 대상에서 보호돼요."
            advance()
        } else if (offsetX > thresholdPx) {
            // 오른쪽: 남김
            onKeepAction(photo.id)
            hint = "🙆 남길 사진으로 표시했어요."
            advance()
        } else if (offsetX < -thresholdPx) {
            // 왼쪽: 정리
            if (favorite) {
                hint = "⭐ 즐겨찾기 사진은 보호 중이에요. 별을 해제하면 정리할 수 있어요."
            } else {
                onDeleteAction(photo.id)
                hint = "🗑 정리 대상으로 표시했어요."
                advance()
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
                                    g.photos.count { it.photo.id !in state.keptIds && it.photo.id !in state.favoriteIds }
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
                                "정리 대상은 각 화면 아래 삭제 버튼을 누르면 안드로이드 확인창을 거쳐 한 번에 정리돼요.",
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
                                            val before = index
                                            decide(photo) { index = before + 1 }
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
                                if (favorite) {
                                    hint = "⭐ 즐겨찾기 사진은 보호 중이에요. 별을 해제하면 정리할 수 있어요."
                                } else {
                                    onDeleteAction(photo.id)
                                    hint = "🗑 정리 대상으로 표시했어요."
                                    index++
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
                                onFavoriteAction(photo.id)
                                hint = if (favorite) "즐겨찾기를 해제했어요." else "⭐ 즐겨찾기에 추가했어요. 정리 대상에서 보호돼요."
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
                                onKeepAction(photo.id)
                                hint = "🙆 남길 사진으로 표시했어요."
                                index++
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

// ── ✨ 추억 추천 탭 구성 요소 ────────────────────────────────────────────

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
                fontSize = 13.sp,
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
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )

            Spacer(Modifier.height(2.dp))
            Text(
                "비슷한 사진 묶기 민감도",
                fontSize = 13.sp,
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
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "앨범 · 날짜 범위",
                    fontSize = 13.sp,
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
            .height(64.dp)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(mode.icon, fontSize = 20.sp)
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
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (cached > 0 && missing > 0)
                            "이전에 분석해 둔 ${cached}장은 기기 안 캐시에서 그대로 불러오고, ${missing}장만 새로 분석해요."
                        else if (cached > 0)
                            "이전에 분석해 둔 ${cached}장이 기기 안 캐시에 있어요. 다시 분석하지 않고 바로 결과를 불러와요."
                        else
                            "기기 안에서만 사진을 분석해 비슷한 연사·중복 컷을 묶고, 그중 '귀엽고 추억이 될 만한 컷'을 추천해 드려요. 지우기는 직접 고를 수 있어요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = onScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            when {
                                cached <= 0 -> "사진 분석해서 추억 컷 추천받기"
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
                fontSize = 16.sp,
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
                    (if (restored > 0) "캐시된 사진은 다시 분석하지 않아요. " else "") +
                    "얼굴 크기·표정(ML Kit)과 선명도·노출·따뜻한 색감·구도를 기기 안에서 계산해요.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
            Text(
                "앱을 나갔다 와도 분석한 사진은 캐시에 저장돼 이어서 진행해요. (기기 내부 저장소 전용)",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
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
            Text("추억 추천 결과", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatPill("분석 ${state.analyzedCount}장", Modifier.weight(1f))
                StatPill("비슷한 묶음 ${multiCount}개", Modifier.weight(1f))
                StatPill("낱장 ${singleCount}장", Modifier.weight(1f))
            }
            Text(
                "남길 사진 ${keptCount}장(⭐ 즐겨찾기 ${state.favoriteIds.size}장 포함) · 정리 대상 ${deleteCount}장(약 ${formatBytes(deleteBytes)})",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 19.sp
            )
            Text(
                "💛 추억 추천 컷은 그룹마다 가장 귀엽고 추억이 될 만한 컷을 골라 크게 보여 준 거예요. 마음에 안 들면 그룹의 '🙆 모두 남김' 또는 '✋ 직접'으로 바꿀 수 있고, 사진을 눌러 크게 비교한 뒤 '이 사진만 남기기'로 직접 고를 수도 있어요. ⭐ 즐겨찾기 사진은 삭제 대상에서 자동으로 빠져요.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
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
            .padding(horizontal = 6.dp, vertical = 8.dp),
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

// ── 전체 화면 비교 다이얼로그 ───────────────────────────────────────────

@Composable
private fun CompareDialog(
    group: PhotoGroupUi,
    startPhotoId: Long,
    keptIds: Set<Long>,
    favoriteIds: Set<Long>,
    mode: ShootMode,
    onDismiss: () -> Unit,
    onToggle: (Long) -> Unit,
    onKeepOnly: (Long, Set<Long>) -> Unit,
    onToggleFavorite: (Long) -> Unit
) {
    val startIndex = group.photos.indexOfFirst { it.photo.id == startPhotoId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startIndex) { group.photos.size }
    val groupIds = remember(group) { group.photoIds }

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
                        "${pagerState.currentPage + 1} / ${group.photos.size}",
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
                        onClick = { onToggleFavorite(current.photo.id) },
                        modifier = Modifier.padding(end = 4.dp)
                    )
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

// ── 📚 1년 500장 앨범 추천 (즐겨찾기 우선 · 중복 제거 · 월별 균형) ──────────────

@Composable
private fun Pick500Dialog(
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

@Composable
private fun PickTile(
    photo: GalleryPhoto,
    included: Boolean,
    reasons: List<YearAlbumPicker.Reason>,
    added: Boolean,
    columns: Int,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(if (columns == 1) 16.dp else if (columns == 2) 12.dp else 8.dp)
    val btn: Dp = if (columns == 3) 26.dp else 34.dp
    val pad: Dp = if (columns == 3) 3.dp else 5.dp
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
            fontSize = if (columns == 3) 11 else 14,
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
                    fontSize = if (columns == 3) 9.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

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
