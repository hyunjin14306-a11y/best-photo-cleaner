package com.bestphoto.cleaner.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.MemoryRecommendation
import com.bestphoto.cleaner.analysis.MissingDirectRules
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.analysis.ReviewHistoryRules
import com.bestphoto.cleaner.analysis.StorageCleanup
import com.bestphoto.cleaner.analysis.TasteLearner
import com.bestphoto.cleaner.analysis.TasteProfile
import com.bestphoto.cleaner.analysis.YearAlbumPicker
import com.bestphoto.cleaner.data.AlbumSummary
import com.bestphoto.cleaner.data.DatePeriod
import com.bestphoto.cleaner.data.DeleteReviewRules
import com.bestphoto.cleaner.data.FastScrollMath
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.GalleryVideo
import com.bestphoto.cleaner.data.Growth
import com.bestphoto.cleaner.data.MissingGridRules
import com.bestphoto.cleaner.data.GrowthProfile
import com.bestphoto.cleaner.data.GroupBasis
import com.bestphoto.cleaner.data.GroupingMode
import com.bestphoto.cleaner.data.OnThisDay
import com.bestphoto.cleaner.data.OnThisDayMoment
import com.bestphoto.cleaner.data.OutingStrength
import com.bestphoto.cleaner.data.PhotoGenre
import com.bestphoto.cleaner.data.PhotoNote
import com.bestphoto.cleaner.data.PhotoNotesStore
import com.bestphoto.cleaner.data.PickCountPref
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.SwipeAction
import com.bestphoto.cleaner.data.SwipeOrigin
import com.bestphoto.cleaner.data.Timeline
import com.bestphoto.cleaner.data.TimelineUnit
import com.bestphoto.cleaner.data.TrashRestoreRules
import com.bestphoto.cleaner.data.ViewSize
import com.bestphoto.cleaner.data.YearAlbumExporter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** ✨ 추천·정리 탭 안의 보기 전환 (v1.7.0 — 나들이 세션 / 오래된 스크린샷 / 대용량) */
private enum class CleanupView(val label: String) {
    RECOMMEND("📸 나들이 세션"),
    SCREENSHOTS("🖼️ 스크린샷"),
    LARGE("📦 대용량")
}

private data class AutoCullRequest(val title: String, val photos: List<ScoredPhoto>)

@Composable
fun PhotoCleanerApp(viewModel: PhotoCleanerViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = remember { PhotoCleanerViewModel.requiredMediaPermission() }
    var deniedOnce by rememberSaveable { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLocationPermissionResult(granted)
    }
    // 🎬 v1.8.0 동영상 접근 권한 (Android 13+ READ_MEDIA_VIDEO / 이하 READ_EXTERNAL_STORAGE)
    val videoPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onVideoPermissionResult(granted) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onPermissionGranted()
            // v1.5.0 — 사진 접근이 허용되면 선택 위치 권한(장소별 묶음용)을 이어서 한 번 더 묻는다.
            // 거부해도 날짜·시간 기준으로 그대로 동작한다.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED
            ) {
                runCatching { locationPermissionLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) }
            }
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

            is DeletePlan.RestoreTrashed -> {
                try {
                    deleteSenderLauncher.launch(IntentSenderRequest.Builder(plan.sender).build())
                    viewModel.consumePlan()
                } catch (t: Throwable) {
                    viewModel.onDeleteLaunchFailed(t.message)
                }
            }

            // 🗜 v1.8.2 JPG 최적화: 변환 성공 + 더 작아진 원본만 30일 휴지통으로 (OS 확인창)
            is DeletePlan.TrashOptimizedOriginals -> {
                try {
                    deleteSenderLauncher.launch(IntentSenderRequest.Builder(plan.sender).build())
                    viewModel.consumePlan()
                } catch (t: Throwable) {
                    viewModel.onDeleteLaunchFailed(t.message)
                }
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
        HomeScreen(
            state = state,
            viewModel = viewModel,
            onRequestLocationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { locationPermissionLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) }
                }
            },
            onRequestVideoPermission = {
                runCatching { videoPermissionLauncher.launch(PhotoCleanerViewModel.requiredVideoPermission()) }
                    .onFailure { viewModel.onVideoPermissionResult(false) }
            }
        )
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
            "사진 접근 권한은 갤러리 읽기 전용이며, 위치 정보(ACCESS_MEDIA_LOCATION)는 날짜·시간·장소별 묶음에만 기기 안에서 쓰이는 선택 권한이에요. 거부해도 날짜·시간별로 정상 동작해요.\n분석 결과·위치·즐겨찾기·세션 정보도 앱 내부 저장소에만 저장되고 외부로 나가지 않아요.",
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
/** 🧐 삭제 전 최종 검토 시트 한 칸 — 사진과 동영상을 공통으로 보여 준다 (v1.8.0) */
private data class ReviewItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val isVideo: Boolean
)

@Composable
private fun HomeScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    onRequestLocationPermission: () -> Unit,
    onRequestVideoPermission: () -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    // 🧐 v1.5.0 — '삭제 전 최종 검토' 시트: 버튼을 누른 시점의 후보 목록을 그대로 가지고 열린다
    var reviewOrigin by remember { mutableStateOf<PhotoCleanerViewModel.DeleteOrigin?>(null) }
    var reviewPhotos by remember { mutableStateOf<List<GalleryPhoto>>(emptyList()) }
    var reviewVideos by remember { mutableStateOf<List<GalleryVideo>>(emptyList()) }
    var showTrash by rememberSaveable { mutableStateOf(false) }
    var compareKey by rememberSaveable { mutableStateOf<Long?>(null) }
    var compareStartId by rememberSaveable { mutableStateOf<Long?>(null) }
    var previewPhotoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var previewFromFavorites by rememberSaveable { mutableStateOf(false) }
    var previewOverride by remember { mutableStateOf<List<GalleryPhoto>?>(null) }
    var swipeOrigin by remember { mutableStateOf<SwipeOrigin?>(null) }
    var showPickYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var showFolderExclude by remember { mutableStateOf(false) }
    // v1.3.1 — 📷 사진만 보기(상단 헤더 접기) · 메인 대시보드 달력의 선택 날짜
    var photoOnly by rememberSaveable { mutableStateOf(false) }
    var selectedDateKey by rememberSaveable { mutableStateOf<String?>(null) }
    // v1.4.0 — 성장 프로필 설정 시트 · 비교 다이얼로그 나란히 보기 초기값
    var showProfileEdit by remember { mutableStateOf(false) }
    var compareSideBySide by remember { mutableStateOf(false) }
    // v1.7.0 — ✨ 정리 보기 전환 · 🧠 취향 상세 · ✂️ Auto-Cull 미리보기
    var cleanupView by rememberSaveable { mutableStateOf(CleanupView.RECOMMEND) }
    var showTaste by remember { mutableStateOf(false) }
    var autoCullRequest by remember { mutableStateOf<AutoCullRequest?>(null) }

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
    // 📦 v1.8.0 빠진 사진 선택 · 🎬 동영상 선택 (아래 선택 바에 표시)
    // v1.8.3 — 빠진 사진 탭에 보이는 🚫 제외 폴더 사진도 직접 고르면 그 자리에서 바로 정리할 수 있으므로 선택 집합에 포함한다
    // (⭐ 즐겨찾기만 보호 · 폴더 제외 설정(excludedBuckets)은 그대로 유지)
    val missingSelectedPhotos = remember(state.allPhotos, state.missingSelectedIds, state.favoriteIds) {
        state.allPhotos.filter {
            it.id in state.missingSelectedIds && it.id !in state.favoriteIds
        }
    }
    val missingSelectedBytes = remember(missingSelectedPhotos) { missingSelectedPhotos.sumOf { it.sizeBytes } }
    val missingSelectedExcludedCount = remember(missingSelectedPhotos, state.excludedBuckets) {
        MissingDirectRules.excludedFolderCount(missingSelectedPhotos, state.excludedBuckets)
    }
    val videoSelectedNow = remember(state.allVideos, state.videoSelectedIds, state.excludedBuckets) {
        state.allVideos.filter { it.id in state.videoSelectedIds && it.bucketName !in state.excludedBuckets }
    }
    val videoSelectedBytes = remember(videoSelectedNow) { videoSelectedNow.sumOf { it.sizeBytes } }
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
    // v1.4.0 — ✨ EPIK 제외 상태 · 🕰️ 그해 오늘 추억 카드
    val epikBuckets = remember(state.allPhotos) {
        state.allPhotos.map { it.bucketName }.distinct().filter { isEpikBucket(it) }
    }
    val epikExcludedCount = remember(epikBuckets, state.excludedBuckets) {
        epikBuckets.count { it in state.excludedBuckets }
    }
    val moments = remember(visiblePhotos) { OnThisDay.collect(visiblePhotos) }

    // ── v1.3.1 메인 대시보드 달력 상태 (월 이동 · 날짜별 장수 · 날짜 필터) ──────────
    val latestPhotoDate = remember(visiblePhotos) {
        visiblePhotos.maxByOrNull { it.dateTakenMs }?.takeIf { it.dateTakenMs > 0L }?.let { p ->
            runCatching { LocalDate.parse(Timeline.dateKeyOf(p.dateTakenMs)) }.getOrNull()
        }
    }
    var calYear by rememberSaveable { mutableIntStateOf(latestPhotoDate?.year ?: LocalDate.now().year) }
    var calMonth by rememberSaveable { mutableIntStateOf(latestPhotoDate?.monthValue ?: LocalDate.now().monthValue) }
    var calInitialized by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(latestPhotoDate) {
        if (!calInitialized && latestPhotoDate != null) {
            calYear = latestPhotoDate.year
            calMonth = latestPhotoDate.monthValue
            calInitialized = true
        }
    }
    val dayCounts = remember(state.filteredPhotos) { Timeline.dayCounts(state.filteredPhotos) }
    val calYearOptions = remember(dayCounts, calYear) {
        (dayCounts.keys.mapNotNull { it.take(4).toIntOrNull() } + calYear).distinct().sortedDescending()
    }
    // 연도 필터를 바꾸면 그 해 사진이 있는 달로 달력을 옮기고 날짜 필터는 해제한다
    var lastYearFilter by remember { mutableStateOf(state.yearFilter) }
    LaunchedEffect(state.yearFilter, dayCounts) {
        if (lastYearFilter != state.yearFilter) {
            selectedDateKey = null
            lastYearFilter = state.yearFilter
        }
        val y = state.yearFilter ?: return@LaunchedEffect
        val months = dayCounts.keys
            .filter { it.startsWith(String.format(Locale.US, "%04d-", y)) }
            .mapNotNull { it.substring(5, 7).toIntOrNull() }
        if (y != calYear) {
            calYear = y
            months.maxOrNull()?.let { calMonth = it }
        } else if (months.isNotEmpty() && calMonth !in months) {
            // 선택한 해에 사진이 없는 달을 보고 있으면 사진이 있는 가장 최근 달로 옮긴다
            calMonth = months.max()
        }
    }
    val dateFilteredPhotos = remember(state.filteredPhotos, selectedDateKey) {
        Timeline.photosOnDate(state.filteredPhotos, selectedDateKey)
    }
    LaunchedEffect(state.filteredPhotos, selectedDateKey) {
        val key = selectedDateKey ?: return@LaunchedEffect
        if (state.filteredPhotos.isNotEmpty() && state.filteredPhotos.none { Timeline.dateKeyOf(it.dateTakenMs) == key }) {
            selectedDateKey = null
        }
    }
    val dateFilteredFavorites = remember(favoritePhotos, selectedDateKey) {
        Timeline.photosOnDate(favoritePhotos, selectedDateKey)
    }
    val stepCalMonth: (Long) -> Unit = { delta ->
        val ym = YearMonth.of(calYear, calMonth).plusMonths(delta)
        calYear = ym.year
        calMonth = ym.monthValue
        selectedDateKey = null
    }
    val selectDateKey: (String?) -> Unit = { key -> selectedDateKey = key }
    val jumpCalMonth: (Int, Int) -> Unit = { y, m ->
        calYear = y
        calMonth = m
        selectedDateKey = null
    }

    val swipePhotos = remember(swipeOrigin, dateFilteredPhotos) {
        when (swipeOrigin) {
            SwipeOrigin.MEMORY -> state.groups.filter { it.photos.size > 1 }.flatMap { it.photos }.map { it.photo }
            SwipeOrigin.TIMELINE -> Timeline.sortedPhotos(dateFilteredPhotos)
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

    val openReview: (PhotoCleanerViewModel.DeleteOrigin, List<GalleryPhoto>) -> Unit = { origin, photos ->
        reviewOrigin = origin
        reviewPhotos = photos
        reviewVideos = emptyList()
    }
    val openVideoReview: (List<GalleryVideo>) -> Unit = { videos ->
        reviewOrigin = PhotoCleanerViewModel.DeleteOrigin.VIDEO
        reviewPhotos = emptyList()
        reviewVideos = videos
    }
    val openTrash: () -> Unit = {
        viewModel.loadTrash()
        showTrash = true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CompactTopBar(
                photoOnly = photoOnly,
                onTogglePhotoOnly = { photoOnly = !photoOnly },
                onSelfCheck = viewModel::openSelfCheck,
                onRefresh = {
                    viewModel.loadGallery()
                    viewModel.loadTrash()
                    if (state.hasVideoPermission) viewModel.loadVideos()
                },
                trashCount = state.trashPhotos.size,
                onOpenTrash = openTrash
            )
        },
        bottomBar = {
            when (state.tab) {
                HomeTab.MEMORY -> {
                    if (cleanupView != CleanupView.RECOMMEND) {
                        if (timelineSelectedPhotos.isNotEmpty()) {
                            TimelineSelectionBar(
                                count = timelineSelectedPhotos.size,
                                bytes = timelineSelectedBytes,
                                onFavorite = { viewModel.favoriteMany(timelineSelectedPhotos.map { it.id }) },
                                onKeep = { viewModel.keepTimelineMany(timelineSelectedPhotos.map { it.id }) },
                                onDelete = { openReview(PhotoCleanerViewModel.DeleteOrigin.TIMELINE, timelineSelectedPhotos) },
                                onOptimize = {
                                    viewModel.openJpgOptimizer(
                                        timelineSelectedPhotos.map { it.id },
                                        "정리 보기 선택 ${timelineSelectedPhotos.size}장"
                                    )
                                }
                            )
                        }
                    } else if (state.phase == Phase.RESULT && deletePhotos.isNotEmpty()) {
                        DeleteBottomBar("🧐 정리할 ${deletePhotos.size}장 최종 검토 · ${formatBytes(deleteBytes)}") {
                            openReview(PhotoCleanerViewModel.DeleteOrigin.MEMORY, deletePhotos)
                        }
                    }
                }

                HomeTab.MISSING -> {
                    // 📦 v1.8.0 빠진 사진 — 고르면 ⭐ 즐겨찾기 · 🙆 보관 · 📌 정리 대상에 포함 · 🧐 최종 검토
                    if (missingSelectedPhotos.isNotEmpty()) {
                        MissingSelectionBar(
                            count = missingSelectedPhotos.size,
                            bytes = missingSelectedBytes,
                            onFavorite = { viewModel.favoriteMissingMany(missingSelectedPhotos.map { it.id }) },
                            onKeep = { viewModel.keepMissingMany(missingSelectedPhotos.map { it.id }) },
                            onInclude = { viewModel.includeMissing(missingSelectedPhotos.map { it.id }) },
                            onDelete = { openReview(PhotoCleanerViewModel.DeleteOrigin.MISSING, missingSelectedPhotos) },
                            onOptimize = {
                                viewModel.openJpgOptimizer(
                                    missingSelectedPhotos.map { it.id },
                                    "📦 빠진 사진 선택 ${missingSelectedPhotos.size}장"
                                )
                            },
                            excludedFolderCount = missingSelectedExcludedCount
                        )
                    }
                }

                HomeTab.VIDEOS -> {
                    // 🎬 v1.8.0 동영상 — 선택한 동영상의 예상 확보 용량 합계와 함께 최종 검토로
                    if (videoSelectedNow.isNotEmpty()) {
                        VideoSelectionBar(
                            count = videoSelectedNow.size,
                            bytes = videoSelectedBytes,
                            onClear = viewModel::clearVideoSelection,
                            onReview = { openVideoReview(videoSelectedNow) }
                        )
                    }
                }

                HomeTab.CALENDAR, HomeTab.TIMELINE -> {
                    if (timelineSelectedPhotos.isNotEmpty()) {
                        TimelineSelectionBar(
                            count = timelineSelectedPhotos.size,
                            bytes = timelineSelectedBytes,
                            onFavorite = { viewModel.favoriteMany(timelineSelectedPhotos.map { it.id }) },
                            onKeep = { viewModel.keepTimelineMany(timelineSelectedPhotos.map { it.id }) },
                            onDelete = { openReview(PhotoCleanerViewModel.DeleteOrigin.TIMELINE, timelineSelectedPhotos) },
                            onOptimize = {
                                viewModel.openJpgOptimizer(
                                    timelineSelectedPhotos.map { it.id },
                                    "선택한 ${timelineSelectedPhotos.size}장"
                                )
                            }
                        )
                    }
                }

                HomeTab.FAVORITES -> Unit
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (state.tab) {
                HomeTab.MEMORY -> MemoryTabContent(
                    state = state,
                    viewModel = viewModel,
                    years = years,
                    yearCounts = yearCounts,
                    yearTotal = yearTotal,
                    excludedCount = excludedCount,
                    epikBucketCount = epikBuckets.size,
                    epikExcludedCount = epikExcludedCount,
                    moments = moments,
                    multiCount = multiGroups.size,
                    singleCount = singleGroups.size,
                    keptCount = keptCount,
                    deleteCount = deletePhotos.size,
                    deleteBytes = deleteBytes,
                    photoOnly = photoOnly,
                    selectedTab = state.tab,
                    onSelectTab = viewModel::setTab,
                    calYear = calYear,
                    calMonth = calMonth,
                    dayCounts = dayCounts,
                    selectedDateKey = selectedDateKey,
                    onStepMonth = stepCalMonth,
                    onSelectDate = selectDateKey,
                    onOpenProfileEdit = { showProfileEdit = true },
                    onOpenMoment = { list, id ->
                        previewOverride = list
                        previewFromFavorites = false
                        previewPhotoId = id
                    },
                    onOpenCompare = { groupKey, photoId ->
                        compareKey = groupKey
                        compareStartId = photoId
                        compareSideBySide = false
                    },
                    onOpenCompareSideBySide = { groupKey ->
                        compareKey = groupKey
                        compareStartId = null
                        compareSideBySide = true
                    },
                    onOpenSwipe = {
                        viewModel.clearSwipeUndo()
                        swipeOrigin = SwipeOrigin.MEMORY
                    },
                    onOpenPick = openPick,
                    onOpenFolderExclude = openFolderExclude,
                    trashCount = state.trashPhotos.size,
                    onOpenTrash = openTrash,
                    onRequestLocationPermission = onRequestLocationPermission,
                    cleanupView = cleanupView,
                    onSelectCleanup = { v ->
                        if (v != cleanupView) {
                            viewModel.clearTimelineSelection()
                            cleanupView = v
                        }
                    },
                    onOpenTaste = { showTaste = true },
                    onOpenAutoCull = { title, photos -> autoCullRequest = AutoCullRequest(title, photos) },
                    onOpenJpgBatch = { viewModel.openJpgBatch("✨ 추천 화면 대용량 일괄") }
                )

                HomeTab.MISSING -> MissingTabScreen(
                    state = state,
                    viewModel = viewModel,
                    selectedTab = state.tab,
                    onSelectTab = viewModel::setTab,
                    photoOnly = photoOnly,
                    onOpenReview = { photos -> openReview(PhotoCleanerViewModel.DeleteOrigin.MISSING, photos) }
                )

                HomeTab.VIDEOS -> VideoTabScreen(
                    state = state,
                    viewModel = viewModel,
                    selectedTab = state.tab,
                    onSelectTab = viewModel::setTab,
                    photoOnly = photoOnly,
                    onRequestVideoPermission = onRequestVideoPermission,
                    onOpenReview = openVideoReview
                )

                HomeTab.CALENDAR -> CalendarTabScreen(
                    state = state,
                    viewModel = viewModel,
                    excludedCount = excludedCount,
                    photoOnly = photoOnly,
                    selectedTab = state.tab,
                    onSelectTab = viewModel::setTab,
                    calYear = calYear,
                    calMonth = calMonth,
                    dayCounts = dayCounts,
                    selectedDateKey = selectedDateKey,
                    onStepMonth = stepCalMonth,
                    onSelectDate = selectDateKey,
                    onJumpMonth = jumpCalMonth,
                    yearOptions = calYearOptions,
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
                    photos = dateFilteredPhotos,
                    years = years,
                    yearCounts = yearCounts,
                    yearTotal = yearTotal,
                    excludedCount = excludedCount,
                    photoOnly = photoOnly,
                    selectedTab = state.tab,
                    onSelectTab = viewModel::setTab,
                    calYear = calYear,
                    calMonth = calMonth,
                    dayCounts = dayCounts,
                    selectedDateKey = selectedDateKey,
                    onStepMonth = stepCalMonth,
                    onSelectDate = selectDateKey,
                    onOpenPreview = openPreviewFromTimeline,
                    onOpenSwipe = {
                        viewModel.clearSwipeUndo()
                        swipeOrigin = SwipeOrigin.TIMELINE
                    },
                    onOpenPick = openPick,
                    onOpenFolderExclude = openFolderExclude
                )

                HomeTab.FAVORITES -> FavoritesScreen(
                    state = state,
                    viewModel = viewModel,
                    favorites = dateFilteredFavorites,
                    years = years,
                    yearCounts = yearCounts,
                    yearTotal = yearTotal,
                    excludedCount = excludedCount,
                    photoOnly = photoOnly,
                    selectedTab = state.tab,
                    onSelectTab = viewModel::setTab,
                    calYear = calYear,
                    calMonth = calMonth,
                    dayCounts = dayCounts,
                    selectedDateKey = selectedDateKey,
                    onStepMonth = stepCalMonth,
                    onSelectDate = selectDateKey,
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

    // 🧐 v1.5.0 삭제 전 최종 검토 시트 — 바로 OS 휴지통 요청을 띄우지 않고 썸네일로 먼저 확인한다
    val originNow = reviewOrigin
    val reviewItems = remember(reviewPhotos, reviewVideos) {
        reviewPhotos.map { ReviewItem(it.id, it.uri, it.displayName, it.sizeBytes, false) } +
            reviewVideos.map { ReviewItem(it.id, it.uri, it.displayName, it.sizeBytes, true) }
    }
    if (originNow != null && reviewItems.isNotEmpty()) {
        // v1.8.3 — 빠진 사진 직접 정리에 🚫 제외 폴더 사진이 섮여 있으면 최종 검토 시트에도 안내를 띄운다
        val reviewExcludedCount = if (originNow == PhotoCleanerViewModel.DeleteOrigin.MISSING) {
            MissingDirectRules.excludedFolderCount(reviewPhotos, state.excludedBuckets)
        } else 0
        DeleteReviewDialog(
            origin = originNow,
            items = reviewItems,
            keptIds = state.keptIds,
            extraNotice = MissingDirectRules.excludedNotice(reviewExcludedCount),
            favoriteIds = if (originNow == PhotoCleanerViewModel.DeleteOrigin.VIDEO) emptySet() else state.favoriteIds,
            timelineSelectedIds = when (originNow) {
                PhotoCleanerViewModel.DeleteOrigin.MISSING -> state.missingSelectedIds
                PhotoCleanerViewModel.DeleteOrigin.VIDEO -> state.videoSelectedIds
                else -> state.timelineSelectedIds
            },
            onTogglePhoto = { id ->
                when (originNow) {
                    PhotoCleanerViewModel.DeleteOrigin.MEMORY -> viewModel.toggleKeep(id)
                    PhotoCleanerViewModel.DeleteOrigin.TIMELINE -> viewModel.toggleTimelineSelection(id)
                    PhotoCleanerViewModel.DeleteOrigin.MISSING -> viewModel.toggleMissingSelection(id)
                    PhotoCleanerViewModel.DeleteOrigin.VIDEO -> viewModel.toggleVideoSelection(id)
                }
            },
            onConfirm = { ids ->
                viewModel.startDeleteIds(ids, originNow)
                reviewOrigin = null
                reviewPhotos = emptyList()
                reviewVideos = emptyList()
            },
            onDismiss = {
                reviewOrigin = null
                reviewPhotos = emptyList()
                reviewVideos = emptyList()
            }
        )
    }

    // ♻️ v1.5.0 OS 휴지통 복원 모달 (Android 11+)
    if (showTrash) {
        TrashDialog(
            state = state,
            onRestore = { ids -> viewModel.restoreTrashed(ids) },
            onRefresh = viewModel::loadTrash,
            onDismiss = { showTrash = false }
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
            initialSideBySide = compareSideBySide,
            onDismiss = { compareKey = null; compareStartId = null; compareSideBySide = false },
            onToggle = viewModel::toggleKeep,
            onKeepOnly = { photoId, ids -> viewModel.keepOnly(photoId, ids) },
            onToggleFavorite = viewModel::toggleFavorite
        )
    }

    val previewId = previewPhotoId
    if (previewId != null) {
        val ordered = remember(dateFilteredPhotos, dateFilteredFavorites, previewFromFavorites, previewOverride) {
            when {
                previewOverride != null -> previewOverride!!
                previewFromFavorites -> dateFilteredFavorites
                else -> Timeline.sortedPhotos(dateFilteredPhotos)
            }
        }
        if (ordered.any { it.id == previewId }) {
            TimelinePreviewDialog(
                photos = ordered,
                startPhotoId = previewId,
                selectedIds = state.timelineSelectedIds,
                favoriteIds = state.favoriteIds,
                notes = state.notes,
                birthday = state.growth.birthday,
                allowSelect = !previewFromFavorites,
                onDismiss = { previewPhotoId = null; previewOverride = null },
                onToggleSelect = viewModel::toggleTimelineSelection,
                onToggleFavorite = viewModel::toggleFavorite,
                onSaveNote = viewModel::setNote,
                onToggleImportant = viewModel::toggleImportant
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
            onApply = { id, origin, action -> viewModel.applySwipe(id, origin, action) },
            onUndo = { viewModel.undoSwipe() },
            onDismiss = { swipeOrigin = null }
        )
    }

    if (showProfileEdit) {
        ProfileEditDialog(
            growth = state.growth,
            onSave = { nickname, birthday ->
                viewModel.updateProfile(nickname, birthday)
                showProfileEdit = false
            },
            onDismiss = { showProfileEdit = false }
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

    // 🧠 v1.7.0 내 취향 학습 상세 · 초기화
    if (showTaste) {
        TasteDialog(
            profile = state.tasteProfile,
            onReset = viewModel::resetTaste,
            onDismiss = { showTaste = false }
        )
    }

    // ✂️ v1.7.0 Auto-Cull 드라이런 미리보기 — 확인 시 OS 30일 휴지통
    val autoCullNow = autoCullRequest
    if (autoCullNow != null) {
        AutoCullSheet(
            title = autoCullNow.title,
            photos = autoCullNow.photos,
            favoriteIds = state.favoriteIds,
            onConfirm = { ids ->
                viewModel.startDeleteIds(ids, PhotoCleanerViewModel.DeleteOrigin.TIMELINE)
                autoCullRequest = null
            },
            onDismiss = { autoCullRequest = null }
        )
    }

    // 🗜 v1.8.2 JPG 용량 최적화 시트 — 선택한 사진만 변환 / 대용량 일괄 추천
    if (state.jpgOptimize != null) {
        JpgOptimizeSheet(
            state = state,
            viewModel = viewModel,
            onDismiss = viewModel::closeJpgOptimizer
        )
    }
}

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

// ── v1.3.1 컴팩트 상단 앱바 (1줄: 제목 · ♻️ 휴지통 · 🧪 자가점검 · 새로고침 · 📷 사진만 보기) ────────

@Composable
private fun CompactTopBar(
    photoOnly: Boolean,
    onTogglePhotoOnly: () -> Unit,
    onSelfCheck: () -> Unit,
    onRefresh: () -> Unit,
    trashCount: Int,
    onOpenTrash: () -> Unit
) {
    // v1.8.1 — 큰 글꼴 배율(1.15배 이상)에서는 제목이 '베스트 ...'로 잘리지 않게
    // 제목·♻️ 휴지통 / 🧪·새로고침·📷 사진만 두 줄로 나눠 배치한다. 보통 배율은 기존 1줄 유지.
    val stacked = MissingGridRules.shouldStackTopBar(LocalDensity.current.fontScale)
    Surface(color = MaterialTheme.colorScheme.background) {
        if (stacked) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopBarTitle(Modifier.weight(1f))
                    TopBarTrashPill(trashCount, onOpenTrash)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopBarSelfCheckButton(onSelfCheck)
                    TopBarRefreshButton(onRefresh)
                    TopBarPhotoOnlyPill(photoOnly, onTogglePhotoOnly)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = 48.dp)
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopBarTitle(Modifier.weight(1f))
                TopBarTrashPill(trashCount, onOpenTrash)
                TopBarSelfCheckButton(onSelfCheck)
                TopBarRefreshButton(onRefresh)
                TopBarPhotoOnlyPill(photoOnly, onTogglePhotoOnly)
            }
        }
    }
}

@Composable
private fun TopBarTitle(modifier: Modifier = Modifier) {
    Text(
        "베스트 사진 정리기",
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/** ♻️ v1.5.0 휴지통 복원 버튼 — OS 30일 휴지통에 있는 사진이 있으면 장수를 함께 보여 준다 */
@Composable
private fun TopBarTrashPill(trashCount: Int, onOpenTrash: () -> Unit) {
    val trashShape = RoundedCornerShape(999.dp)
    Surface(
        shape = trashShape,
        color = if (trashCount > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (trashCount > 0) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .padding(end = 2.dp)
            .clip(trashShape)
            .clickable(onClick = onOpenTrash)
    ) {
        Text(
            if (trashCount > 0) "♻️ $trashCount" else "♻️ 복원",
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (trashCount > 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun TopBarSelfCheckButton(onSelfCheck: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onSelfCheck),
        contentAlignment = Alignment.Center
    ) {
        Text("🧪", fontSize = 18.sp)
    }
}

@Composable
private fun TopBarRefreshButton(onRefresh: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onRefresh),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Refresh,
            contentDescription = "갤러리 새로고침",
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun TopBarPhotoOnlyPill(photoOnly: Boolean, onTogglePhotoOnly: () -> Unit) {
    val pillShape = RoundedCornerShape(999.dp)
    Surface(
        shape = pillShape,
        color = if (photoOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = if (photoOnly) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .padding(start = 2.dp)
            .clip(pillShape)
            .clickable(onClick = onTogglePhotoOnly)
    ) {
        Text(
            if (photoOnly) "📷 사진만 ✓" else "📷 사진만",
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (photoOnly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        )
    }
}

// ── v1.3.1 메인 대시보드 달력 (월 이동 · 날짜별 장수 · 날짜 탭 필터/해제 · 전체 보기) ──

@Composable
private fun CalendarMonthArrow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun CalendarCard(
    calYear: Int,
    calMonth: Int,
    counts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 36.dp,
    yearOptions: List<Int> = emptyList(),
    onJumpMonth: ((Int, Int) -> Unit)? = null
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val cells = remember(calYear, calMonth) { Timeline.calendarCells(calYear, calMonth) }
    val weeks = remember(cells, calYear, calMonth) { Timeline.calendarWeeks(cells, calYear, calMonth) }
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CalendarMonthArrow("◀") { onStepMonth(-1) }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (onJumpMonth != null && yearOptions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { pickerOpen = true }
                        ) {
                            Text(
                                "${calYear}년 ${calMonth}월 ▾",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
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
                                            onClick = { pickerOpen = false; onJumpMonth(y, calMonth) },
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
                                                        .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                                        .clickable { pickerOpen = false; onJumpMonth(calYear, m) },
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
                    } else {
                        Text(
                            "${calYear}년 ${calMonth}월",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
                CalendarMonthArrow("▶") { onStepMonth(1) }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
                    Text(
                        d,
                        fontSize = 10.sp,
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
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                weeks.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            val key = date.toString()
                            val count = counts[key] ?: 0
                            val inMonth = date.year == calYear && date.monthValue == calMonth
                            val selected = selectedDateKey == key && inMonth
                            val cellShape = RoundedCornerShape(8.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = cellHeight)
                                    .padding(0.5.dp)
                                    .clip(cellShape)
                                    .background(
                                        when {
                                            selected -> MaterialTheme.colorScheme.primary
                                            count > 0 && inMonth -> MaterialTheme.colorScheme.primaryContainer
                                            else -> Color.Transparent
                                        }
                                    )
                                    .then(
                                        if (!selected && count > 0 && inMonth)
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), cellShape)
                                        else Modifier
                                    )
                                    .clickable {
                                        when {
                                            !inMonth -> onJumpMonth?.invoke(date.year, date.monthValue)
                                            count > 0 -> onSelectDate(if (selected) null else key)
                                            selected -> onSelectDate(null)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "${date.dayOfMonth}",
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = if (count > 0 && inMonth) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = when {
                                            selected -> MaterialTheme.colorScheme.onPrimary
                                            !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            date.dayOfWeek == DayOfWeek.SUNDAY -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1
                                    )
                                    if (count > 0 && inMonth) {
                                        Text(
                                            "● $count",
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Text(" ", fontSize = 9.sp, lineHeight = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (selectedDateKey != null) {
                val label = remember(selectedDateKey) { Timeline.dateTitleFromKey(selectedDateKey) }
                val cnt = counts[selectedDateKey] ?: 0
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "📅 $label · ${cnt}장",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.clickable { onSelectDate(null) }
                        ) {
                            Text(
                                "전체 보기 ✕",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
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

/** 보기 크기 전환: 큰 1열 피드 / 2열 큰 카드 / 3열 모아보기 / 4열 모아보기 */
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
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                // 🛡 v1.8.5 — 큰 글꼴에서 2줄이 돼도 위아래 여백 유지
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    // 🛡 v1.8.5 — 큰 글꼴(1.3x) 360dp 에서 '정리할 3723장 최종 검토 · 1.2 GB' 끝이 잘리지 않게 2줄 허용
                    maxLines = 2,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** v1.4.0 타임라인·달력 다중 선택 바 — 일괄 ⭐ 즐겨찾기 · 🙆 보관(남김) · 🗑 휴지통 */
@Composable
private fun TimelineSelectionBar(
    count: Int,
    bytes: Long,
    onFavorite: () -> Unit,
    onKeep: () -> Unit,
    onDelete: () -> Unit,
    onOptimize: () -> Unit = {}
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
            // 🗜 v1.8.2 선택한 사진만 JPG 용량 최적화 — 바로 프리셋·원본 처리 시트로
            OutlinedButton(
                onClick = onOptimize,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "🗜 선택한 ${count}장 JPG 최적화",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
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
                    "🗑 선택한 ${count}장 휴지통으로 · ${formatBytes(bytes)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ── 🧐 v1.5.0 삭제 전 최종 검토 시트 — 탭해서 제외(→ 남김) · 남은 사진만 휴지통으로 ─────────

@Composable
private fun DeleteReviewDialog(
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
                    if (isVideo) "🧐 동영상 삭제 전 최종 검토" else "🧐 삭제 전 최종 검토",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
    }
}

// ── ♻️ v1.5.0 OS 휴지통 복원 모달 — 선택 복원 / 전체 복원 ────────────────────

@Composable
private fun TrashDialog(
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
    }
}

// ── ✨ 추억 추천 탭 ─────────────────────────────────────────────────────

private data class MemorySection(
    val key: String,
    val title: String,
    val subtitle: String,
    val multi: List<PhotoGroupUi>,
    val singles: List<ScoredPhoto>,
    val latestMs: Long = 0L
) {
    val totalPhotos: Int get() = multi.sumOf { it.photos.size } + singles.size
}

/**
 * 추억 추천 그룹을 섹션으로 묶는다 (순수 계산)
 * - 🎈 나들이·장소 세션 모드(v1.6.0): 세션 하나가 한 섹션 — 제목 `📍 장소 · 10:15~12:20 (84장)`,
 *   부제 `💛 추천 8장 · 정리 후보 76장`. 4장 미만 낱장 컷은 날짜별로 모아 '정리 대상 아님'으로 보여 준다.
 * - 🎯 정밀 모드: 기존 시간·장소별 / 날짜별 / 폴더(앨범)별 섹션.
 */
private fun buildMemorySections(
    groups: List<PhotoGroupUi>,
    basis: GroupBasis,
    groupingMode: GroupingMode = GroupingMode.PRECISE,
    keptIds: Set<Long> = emptySet(),
    favoriteIds: Set<Long> = emptySet()
): List<MemorySection> {
    class Acc(val title: String) {
        val multi = ArrayList<PhotoGroupUi>()
        val singles = ArrayList<ScoredPhoto>()
        var total = 0
        var latestMs = 0L
        var outingSession = false
        var outingSingles = false
    }
    val map = LinkedHashMap<String, Acc>()
    for (g in groups) {
        val first = g.photos.first().photo
        val key: String
        val title: String
        if (groupingMode == GroupingMode.OUTING) {
            if (g.isOutingSession) {
                key = g.sessionKey ?: Timeline.dateKeyOf(first.dateTakenMs)
                title = g.sessionTitle ?: Timeline.dateTitleOf(first.dateTakenMs)
            } else {
                key = "single-" + Timeline.dateKeyOf(first.dateTakenMs)
                title = "🕒 ${Timeline.dateTitleOf(first.dateTakenMs)} · 낱장 컷"
            }
        } else when (basis) {
            GroupBasis.TIME_PLACE -> {
                // v1.5.0 — 같은 날짜·시간·장소 세션끼리만 한 섹션으로 묶인다
                key = g.sessionKey ?: Timeline.dateKeyOf(first.dateTakenMs)
                title = g.sessionTitle ?: Timeline.dateTitleOf(first.dateTakenMs)
            }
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
        val maxMs = g.photos.maxOf { it.photo.dateTakenMs }
        if (maxMs > acc.latestMs) acc.latestMs = maxMs
        if (groupingMode == GroupingMode.OUTING) {
            if (g.isOutingSession) acc.outingSession = true else acc.outingSingles = true
        }
    }
    val sections = map.map { (key, acc) ->
        val sub = when {
            acc.outingSession -> {
                val kept = acc.multi.sumOf { g -> g.photos.count { it.photo.id in keptIds || it.photo.id in favoriteIds } }
                val del = acc.multi.sumOf { it.photos.size } - kept
                "💛 추천 ${kept}장 · 정리 후보 ${del}장"
            }
            acc.outingSingles -> "사진 ${acc.total}장 · 정리 대상 아님 (4장 미만 세션은 묶지 않아요)"
            else -> buildString {
                append("사진 ${acc.total}장")
                if (acc.multi.isNotEmpty()) append(" · 비슷한 묶음 ${acc.multi.size}개")
                if (acc.singles.isNotEmpty()) append(" · 낱장 ${acc.singles.size}장")
            }
        }
        MemorySection(key, acc.title, sub, acc.multi, acc.singles, acc.latestMs)
    }
    return when {
        groupingMode == GroupingMode.OUTING -> sections.sortedWith(
            compareBy<MemorySection> { if (it.key.startsWith(Timeline.UNKNOWN_KEY)) 1 else 0 }
                .thenByDescending { it.latestMs }
        )
        basis == GroupBasis.TIME_PLACE -> sections.sortedWith(
            compareBy<MemorySection> { if (it.key.startsWith(Timeline.UNKNOWN_KEY)) 1 else 0 }
                .thenByDescending { it.key }
        )
        basis == GroupBasis.DATE -> sections.sortedWith(
            compareBy<MemorySection> { if (it.key == Timeline.UNKNOWN_KEY) 1 else 0 }
                .thenByDescending { it.key }
        )
        else -> sections.sortedByDescending { it.totalPhotos }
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
    epikBucketCount: Int,
    epikExcludedCount: Int,
    moments: List<OnThisDayMoment>,
    multiCount: Int,
    singleCount: Int,
    keptCount: Int,
    deleteCount: Int,
    deleteBytes: Long,
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenMoment: (List<GalleryPhoto>, Long) -> Unit,
    onOpenCompare: (Long, Long) -> Unit,
    onOpenCompareSideBySide: (Long) -> Unit,
    onOpenSwipe: () -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit,
    trashCount: Int = 0,
    onOpenTrash: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    cleanupView: CleanupView = CleanupView.RECOMMEND,
    onSelectCleanup: (CleanupView) -> Unit = {},
    onOpenTaste: () -> Unit = {},
    onOpenAutoCull: (String, List<ScoredPhoto>) -> Unit = { _, _ -> },
    onOpenJpgBatch: () -> Unit = {}
) {
    val statText = when (state.phase) {
        Phase.RESULT -> "${yearTotal}장 · 정리 ${deleteCount}장 (${formatBytes(deleteBytes)})"
        Phase.ANALYZING -> "${yearTotal}장 · 분석 중 ${state.progressDone}/${state.progressTotal}"
        Phase.NEEDS_SCAN -> "${yearTotal}장 · 분석 전"
    }
    val groupPhotoCount = remember(state.groups) {
        state.groups.filter { it.photos.size > 1 }.sumOf { it.photos.size }
    }
    val progressPct = if (groupPhotoCount > 0) (keptCount * 100f / groupPhotoCount).roundToInt().coerceIn(0, 100) else 0
    val today = LocalDate.now()
    // 달력에서 고른 날짜가 있으면 그 날 사진이 든 묶음만 보여 준다
    val sections = remember(
        state.groups, state.groupBasis, state.groupingMode, selectedDateKey, state.keptIds, state.favoriteIds
    ) {
        val groups = if (selectedDateKey == null) state.groups else state.groups.mapNotNull { g ->
            val ps = g.photos.filter { Timeline.dateKeyOf(it.photo.dateTakenMs) == selectedDateKey }
            if (ps.isEmpty()) null else PhotoGroupUi(
                ps,
                g.bestSharp,
                sessionKey = g.sessionKey,
                sessionTitle = g.sessionTitle,
                recommendedCount = g.recommendedCount.coerceAtMost(ps.size),
                isOutingSession = g.isOutingSession
            )
        }
        buildMemorySections(groups, state.groupBasis, state.groupingMode, state.keptIds, state.favoriteIds)
    }
    val columns = state.viewSize.columns
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // 🧹 v1.7.0 정리 보기(스크린샷·대용량) 계산 — 분석된 사진 목록에서만 고른다 (⭐ 즐겨찾기·🚫 제외 폴더 자동 보호)
    val nowMs = remember(state.filteredPhotos.size, state.yearFilter, state.albumId) { System.currentTimeMillis() }
    var shotAge by rememberSaveable { mutableIntStateOf(StorageCleanup.SCREENSHOT_DAYS_30) }
    val cleanupShots = remember(state.filteredPhotos, state.favoriteIds, state.excludedBuckets, shotAge, nowMs) {
        StorageCleanup.oldScreenshots(state.filteredPhotos, nowMs, shotAge, state.favoriteIds, state.excludedBuckets)
    }
    val cleanupLarge = remember(state.filteredPhotos, state.favoriteIds, state.excludedBuckets, nowMs) {
        StorageCleanup.largePhotos(state.filteredPhotos, favoriteIds = state.favoriteIds, excludedBuckets = state.excludedBuckets)
    }
    val allScored = remember(state.groups) { state.groups.flatMap { it.photos }.distinctBy { it.photo.id } }
    val listState = rememberLazyListState()
    val sectionTitles = remember(sections) { sections.associate { it.key to it.title } }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = maxOf(12.dp, FastScrollMath.EDGE_CLEARANCE_DP.dp), top = 2.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 📷 사진만 보기: 탭·대시보드·달력·요약·도구를 모두 접어 사진만 화면 가득 보여 준다
        if (!photoOnly) {
            item(key = "tabs") {
                HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
            }
            // 🧹 v1.7.0 스크린샷·대용량 정리 보기에서는 목록이 바로 보이도록 대시보드를 접는다
            if (cleanupView == CleanupView.RECOMMEND) {
            item(key = "dashboard") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // v1.4.0 베베메모 스타일 대시보드: 성장 프로필 → 요약 지표 → 그해 오늘 → 연도/요약 바 → 달력
                    GrowthProfileCard(
                        growth = state.growth,
                        today = today,
                        onEdit = onOpenProfileEdit
                    )
                    SummaryMetricsCard(
                        totalCount = yearTotal,
                        deleteCount = deleteCount,
                        deleteBytes = deleteBytes,
                        progressPct = progressPct,
                        keptInGroups = keptCount,
                        groupPhotoCount = groupPhotoCount,
                        excludedCount = excludedCount,
                        epikExcludedCount = epikExcludedCount,
                        epikBucketCount = epikBucketCount,
                        onOpenFolderExclude = onOpenFolderExclude
                    )
                    OnThisDayCard(
                        moments = moments,
                        favoriteIds = state.favoriteIds,
                        onOpen = onOpenMoment,
                        onToggleFavorite = viewModel::toggleFavorite
                    )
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
                        trashCount = trashCount,
                        onOpenTrash = onOpenTrash,
                        onOpenJpgBatch = onOpenJpgBatch
                    )
                    CalendarCard(
                        calYear = calYear,
                        calMonth = calMonth,
                        counts = dayCounts,
                        selectedDateKey = selectedDateKey,
                        onStepMonth = onStepMonth,
                        onSelectDate = onSelectDate
                    )
                }
            }
            }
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
            if (!photoOnly) {
                item(key = "cleanup-switch") {
                    CleanupViewChips(selected = cleanupView, onSelect = onSelectCleanup)
                }
            }
            if (cleanupView == CleanupView.RECOMMEND) {
            if (!photoOnly) {
                // 🎈 v1.6.0 상단 간편 조절 칩 + 🎨 v1.7.0 장르 프리셋 + 🧠 취향 학습 배지
                item(key = "quick-chips") {
                    GroupingQuickChips(state = state, viewModel = viewModel, onOpenTaste = onOpenTaste)
                }
                item(key = "summary") {
                    SummaryCard(
                        state = state,
                        multiCount = multiCount,
                        singleCount = singleCount,
                        keptCount = keptCount,
                        deleteCount = deleteCount,
                        deleteBytes = deleteBytes,
                        onReleaseReviewedKeeps = viewModel::releaseReviewedKeeps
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
                        // ✂️ v1.7.0 예산형 Auto-Cull — 지우기 전에 남길 N장·확보 용량을 미리 보여 준다
                        if (allScored.isNotEmpty()) {
                            ActionPill(
                                text = "✂️ 상위 N장만 남기기 (전체 ${allScored.size}장)",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onOpenAutoCull("전체 사진 ${allScored.size}장", allScored) }
                            )
                        }
                        // 🗜 v1.8.2 JPG 용량 최적화 — 해상도는 크게 변하지 않고 가볍게 (원본 유지 기본)
                        ActionPill(
                            text = "🗜 용량 줄이기 (JPG 최적화)",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onOpenJpgBatch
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
                                    if (state.groupingMode == GroupingMode.PRECISE) {
                                        Text(
                                            "비슷한 사진 묶음 기준 (🎯 정밀 모드)",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            GroupBasis.entries.forEach { b ->
                                                FilterChip(
                                                    selected = state.groupBasis == b,
                                                    onClick = { viewModel.setGroupBasis(b) },
                                                    label = {
                                                        Text(
                                                            b.shortLabel,
                                                            fontSize = 12.sp,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        Text(
                                            when (state.groupBasis) {
                                                GroupBasis.TIME_PLACE ->
                                                    "📍 같은 날짜 · 2시간 이내 · 같은 장소(800m 이내, GPS 없으면 30분) 사진 세션 안에서만 비슷한 사진을 묶고 추천 컷을 골라요."
                                                GroupBasis.DATE -> "📅 같은 날짜 사진 안에서 비슷한 사진을 묶어요."
                                                GroupBasis.FOLDER -> "📁 같은 폴더(앨범) 안에서 비슷한 사진을 묶어요."
                                            },
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 16.sp
                                        )
                                    } else {
                                        Text(
                                            "🎈 나들이·장소 세션 모드 (기본)",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "📍 같은 날짜 · 같은 장소(GPS 1.5km 이내) · 2시간 이내로 이어진 대량 사진을 한 세션으로 묶고, 밝고 선명하고 귀엽게 나온 베스트 컷을 여러 장 추천해요. 세션 모양·추천 개수는 위 상단 칩에서 바로 바꿔요.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 16.sp
                                        )
                                    }
                                    // 📍 v1.5.0 휴지통 복원 버튼 (설정 안에서도 한 번 누를 수 있게)
                                    OutlinedButton(
                                        onClick = onOpenTrash,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            if (trashCount > 0) "♻️ 휴지통 복원 (${trashCount}장)" else "♻️ 휴지통 복원",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // 📍 위치 권한 상태 — 선택 권한, 거부해도 날짜·시간으로 동작
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        Text(
                                            if (state.hasLocationPermission) {
                                                "📍 위치 정보 권한 허용됨 — 사진 EXIF의 촬영 위치를 기기 안에서만 읽어 장소별로 묶어요."
                                            } else {
                                                "📍 위치 권한을 허용하면 사진의 촬영 위치(EXIF GPS)를 기기 안에서만 읽어 ‘전북 익산시 부근’처럼 장소별로 묶어요. 거부해도 날짜·시간별로 동작해요."
                                            },
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 16.sp
                                        )
                                        if (!state.hasLocationPermission) {
                                            OutlinedButton(
                                                onClick = onRequestLocationPermission,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 44.dp),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text(
                                                    "📍 위치 권한 허용하고 장소별로 묶기",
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
                        }
                    }
                }
            }

            if (sections.isEmpty() && selectedDateKey != null) {
                item(key = "memory-empty-date") {
                    Text(
                        "📅 ${Timeline.dateTitleFromKey(selectedDateKey)}에는 추천할 사진이 없어요. 달력의 '전체 보기 ✕'를 누르면 전체로 돌아가요.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                    )
                }
            }

            sections.forEach { section ->
                item(key = "sec|${section.key}") {
                    MemorySectionHeader(section)
                }
                section.multi.forEachIndexed { gi, group ->
                    if (group.isOutingSession) {
                        // 🎈 v1.6.0 나들이 세션 카드: 추천 컷(최대 10장)은 카드 안에, 수십~수백 장 정리 후보는
                        // LazyColumn 아이템으로 나누어 스크롤해도 무겁지 않게 보여 준다.
                        val groupKey = group.photos.first().photo.id
                        item(key = "sg|${section.key}|$gi") {
                            OutingSessionHeaderCard(
                                group = group,
                                state = state,
                                columns = columns,
                                onOpen = { photoId -> onOpenCompare(groupKey, photoId) },
                                onToggleKeep = viewModel::toggleKeep,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onKeepAll = viewModel::keepAllInGroup,
                                onKeepPicks = { ids, picks -> viewModel.keepPicks(ids, picks) }
                            )
                        }
                        val candidates = group.photos.drop(group.recommendedCount.coerceIn(1, group.photos.size))
                        if (candidates.isNotEmpty()) {
                            item(key = "sh|${section.key}|$gi") {
                                Text(
                                    "🧹 정리 후보 ${candidates.size}장 — 탭해서 '남김'으로 바꾸거나, 눌러서 크게 비교해 보세요",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            itemsIndexed(
                                items = candidates.chunked(columns),
                                key = { ri, row -> "sc|${section.key}|$gi|$ri|${row.first().photo.id}" }
                            ) { _, row ->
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
                                            onClick = { onOpenCompare(groupKey, fid) },
                                            onToggleKeep = { viewModel.toggleKeep(fid) },
                                            onToggleFavorite = { viewModel.toggleFavorite(fid) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        item(key = "sf|${section.key}|$gi") {
                            OutingSessionFooter(
                                onCompareSideBySide = { onOpenCompareSideBySide(groupKey) },
                                onUngroup = { viewModel.ungroupPhotos(group.photoIds) },
                                onAutoCull = {
                                    onOpenAutoCull(
                                        "${group.sessionTitle ?: section.title} · 사진 ${group.photos.size}장",
                                        group.photos
                                    )
                                }
                            )
                        }
                    } else {
                        item(key = "g|${section.key}|${group.photos.first().photo.id}") {
                            GroupCard(
                                group = group,
                                state = state,
                                columns = columns,
                                onOpen = { photoId -> onOpenCompare(group.photos.first().photo.id, photoId) },
                                onCompareSideBySide = { onOpenCompareSideBySide(group.photos.first().photo.id) },
                                onToggleKeep = viewModel::toggleKeep,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onKeepOnly = { photoId, ids -> viewModel.keepOnly(photoId, ids) },
                                onKeepAll = viewModel::keepAllInGroup,
                                onUngroup = viewModel::ungroupPhotos
                            )
                        }
                    }
                }
                if (section.singles.isNotEmpty()) {
                    item(key = "singles-h|${section.key}") {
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
                        key = { row -> "sr|${section.key}|${row.first().photo.id}" }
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
            } else if (cleanupView == CleanupView.SCREENSHOTS) {
                item(key = "cleanup-shots-head") {
                    CleanupHeader(
                        title = "🖼️ 오래된 스크린샷 ${cleanupShots.size}장 · ${formatBytes(cleanupShots.sumOf { it.sizeBytes })}",
                        note = "30일/90일 이상 지난 스크린샷만 모았어요. ⭐ 즐겨찾기와 🚫 제외 폴더는 자동으로 빠져요. 사진을 탭해 체크한 뒤 아래 버튼으로 30일 휴지통에 정리해요.",
                        chips = listOf(StorageCleanup.SCREENSHOT_DAYS_30 to "30일 이상", StorageCleanup.SCREENSHOT_DAYS_90 to "90일 이상"),
                        selectedChip = shotAge,
                        onSelectChip = { shotAge = it },
                        allSelected = cleanupShots.isNotEmpty() && cleanupShots.all { it.id in state.timelineSelectedIds },
                        onToggleAll = {
                            if (cleanupShots.all { it.id in state.timelineSelectedIds }) viewModel.clearTimelineSelection()
                            else viewModel.selectTimelineMany(cleanupShots.map { it.id })
                        },
                        onOpenJpgBatch = onOpenJpgBatch
                    )
                }
                if (cleanupShots.isEmpty()) {
                    item(key = "cleanup-shots-empty") {
                        Text(
                            "🖼️ ${shotAge}일 이상 지난 스크린샷이 없어요. (⭐ 즐겨찾기·🚫 제외 폴더 제외)",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                        )
                    }
                }
                items(cleanupShots.chunked(3), key = { row -> "cs-${row.first().id}" }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { p ->
                            CleanupPhotoTile(
                                photo = p,
                                selected = p.id in state.timelineSelectedIds,
                                onClick = { viewModel.toggleTimelineSelection(p.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                item(key = "cleanup-large-head") {
                    CleanupHeader(
                        title = "📦 대용량 사진 ${cleanupLarge.size}장 · ${formatBytes(cleanupLarge.sumOf { it.sizeBytes })}",
                        note = "5MB 이상 큰 사진부터(없으면 용량 상위) 최대 50장을 보여줘요. ⭐ 즐겨찾기와 🚫 제외 폴더는 자동으로 빠져요. 사진을 탭해 체크한 뒤 아래 버튼으로 30일 휴지통에 정리해요.",
                        allSelected = cleanupLarge.isNotEmpty() && cleanupLarge.all { it.id in state.timelineSelectedIds },
                        onToggleAll = {
                            if (cleanupLarge.all { it.id in state.timelineSelectedIds }) viewModel.clearTimelineSelection()
                            else viewModel.selectTimelineMany(cleanupLarge.map { it.id })
                        },
                        onOpenJpgBatch = onOpenJpgBatch
                    )
                }
                if (cleanupLarge.isEmpty()) {
                    item(key = "cleanup-large-empty") {
                        Text(
                            "📦 정리할 대용량 사진이 없어요. (⭐ 즐겨찾기·🚫 제외 폴더 제외)",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                        )
                    }
                }
                items(cleanupLarge.chunked(3), key = { row -> "cl-${row.first().id}" }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { p ->
                            CleanupPhotoTile(
                                photo = p,
                                selected = p.id in state.timelineSelectedIds,
                                onClick = { viewModel.toggleTimelineSelection(p.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    // ⚡ v1.8.0 패스트 스크롤바 — 오른쪽 가장자리를 끌면 날짜·세션 제목 말풍선과 함께 바로 점프
    ListFastScroller(
        state = listState,
        labelForIndex = { idx ->
            val key = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.key as? String
            key?.split("|")?.getOrNull(1)?.let { sectionTitles[it] }
        },
        modifier = Modifier.align(Alignment.CenterEnd)
    )
    }
}

@Composable
private fun CleanupViewChips(selected: CleanupView, onSelect: (CleanupView) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CleanupView.entries.forEach { v ->
            FilterChip(
                selected = selected == v,
                onClick = { onSelect(v) },
                label = { Text(v.label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
            )
        }
    }
}

@Composable
private fun CleanupHeader(
    title: String,
    note: String,
    allSelected: Boolean,
    onToggleAll: () -> Unit,
    chips: List<Pair<Int, String>> = emptyList(),
    selectedChip: Int = 0,
    onSelectChip: (Int) -> Unit = {},
    onOpenJpgBatch: (() -> Unit)? = null
) {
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
                title,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                note,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
            if (chips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    chips.forEach { (days, label) ->
                        FilterChip(
                            selected = selectedChip == days,
                            onClick = { onSelectChip(days) },
                            label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onToggleAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    if (allSelected) "선택 해제" else "전체 선택",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            // 🗜 v1.8.2 정리 보기에서 대용량 일괄 JPG 최적화로 바로 진입
            if (onOpenJpgBatch != null) {
                OutlinedButton(
                    onClick = onOpenJpgBatch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "🗜 용량 줄이기 (JPG 최적화)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupPhotoTile(
    photo: GalleryPhoto,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
        ) {
            Text(
                if (selected) "✓ 선택" else "＋ 선택",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
        ) {
            Text(
                formatBytes(photo.sizeBytes),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            section.subtitle,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ── v1.4.0 베베메모 스타일 대시보드 구성 요소 ───────────────────────────

/** 👶 아기·가족 성장 프로필 카드 — 애칭 + 오늘 기준 월령 배지 (생일 미설정이면 설정 칩) */
@Composable
private fun GrowthProfileCard(
    growth: GrowthProfile,
    today: LocalDate,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val age = remember(growth.birthday, today) { Growth.ageLabel(growth.birthday, today) }
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text("👶", fontSize = 22.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    growth.displayName,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (age != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(999.dp), color = SoftYellow) {
                            Text(
                                "🍼 $age",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF5C4300),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            growth.birthday?.let { "생일 $it" } ?: "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onEdit)
                    ) {
                        Text(
                            "🎂 생일 설정하고 월령 보기",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onEdit)
            ) {
                Text(
                    "✎ 프로필",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    progress: Float? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
        Text(
            sub,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 📊 요약 지표 바 — 전체 사진 · 정리 가능 용량 · 정리 진행률 · ✨EPIK/🚫폴더 제외 상태 */
@Composable
private fun SummaryMetricsCard(
    totalCount: Int,
    deleteCount: Int,
    deleteBytes: Long,
    progressPct: Int,
    keptInGroups: Int,
    groupPhotoCount: Int,
    excludedCount: Int,
    epikExcludedCount: Int,
    epikBucketCount: Int,
    onOpenFolderExclude: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    title = "전체 사진",
                    value = "${totalCount}장",
                    sub = "제외 폴더 빼고",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "정리 가능 용량",
                    value = formatBytes(deleteBytes),
                    sub = if (deleteCount > 0) "정리 대상 ${deleteCount}장" else "정리 대상 없음",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    title = "정리 진행률",
                    value = "${progressPct}%",
                    sub = if (groupPhotoCount > 0) "남김 ${keptInGroups} / 묶음 사진 ${groupPhotoCount}장" else "분석 후 표시돼요",
                    progress = progressPct / 100f,
                    modifier = Modifier.weight(1f)
                )
                val epikExcluded = epikBucketCount > 0 && epikExcludedCount == epikBucketCount
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (excludedCount > 0) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable(onClick = onOpenFolderExclude)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "제외 폴더",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            epikExcluded -> "✨ EPIK 제외 중"
                            epikBucketCount > 0 -> "EPIK 미제외 (${epikExcludedCount}/${epikBucketCount})"
                            else -> "EPIK 폴더 없음"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (excludedCount > 0) "🚫 폴더 ${excludedCount}개 제외" else "🚫 제외 없음",
                        fontSize = 10.sp,
                        color = if (excludedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (excludedCount > 0 || epikBucketCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenFolderExclude),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (epikExcludedCount > 0) ExcludeChip("✨ EPIK 제외")
                    if (excludedCount > 0) ExcludeChip("🚫 폴더 제외 ${excludedCount}")
                    Spacer(Modifier.weight(1f))
                    Text(
                        "탭해서 바꾸기 ›",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ExcludeChip(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onErrorContainer,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** 🕰️ 그해 오늘 — N년 전 같은 날(±1일) 사진을 가로 스크롤 미니 카드로 보여 준다 */
@Composable
private fun OnThisDayCard(
    moments: List<OnThisDayMoment>,
    favoriteIds: Set<Long>,
    onOpen: (List<GalleryPhoto>, Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (moments.isEmpty()) return
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "🕰️ 그해 오늘",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${moments.sumOf { it.photos.size }}장의 추억",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                moments.forEach { moment ->
                    items(moment.photos.take(12), key = { "otd-${it.id}" }) { photo ->
                        MomentCard(
                            moment = moment,
                            photo = photo,
                            favorite = photo.id in favoriteIds,
                            onClick = { onOpen(moment.photos, photo.id) },
                            onToggleFavorite = { onToggleFavorite(photo.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MomentCard(
    moment: OnThisDayMoment,
    photo: GalleryPhoto,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .size(128.dp)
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
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(54.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
        ) {
            Text(
                moment.label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                moment.dateLabel,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 9.sp,
                maxLines = 1
            )
        }
        RoundToggle(
            label = if (favorite) "⭐" else "☆",
            active = favorite,
            activeColor = MaterialTheme.colorScheme.secondary,
            size = 30.dp,
            fontSize = 12,
            onClick = onToggleFavorite,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
        )
    }
}

/** 👶 성장 프로필 편집 시트 — 애칭·생일(선택)을 직접 입력해 기기 로컬에 저장 */
@Composable
private fun ProfileEditDialog(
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
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .then(
                if (selected) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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

/** 🎈 v1.6.0/v1.7.0 상단 간편 조절 칩 — 🎨 장르 프리셋 · 🧠 취향 학습 · 나들이 강도(느슨하게/보통/정밀) + 세션당 추천 개수 (가로 스크롤: 큰 글꼴에서도 안 잘림) */
@Composable
private fun GroupingQuickChips(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    onOpenTaste: () -> Unit = {}
) {
    val outing = state.groupingMode == GroupingMode.OUTING
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "🎨 장르 프리셋 (바꾸면 재스캔 없이 바로 재점수화)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhotoGenre.entries.forEach { g ->
                    FilterChip(
                        selected = state.photoGenre == g,
                        onClick = { viewModel.setPhotoGenre(g) },
                        label = { Text(g.shortLabel, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    )
                }
            }
            Text(
                state.photoGenre.desc,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
            // 🧠 v1.7.0 내 취향 학습 배지 — 탭하면 상세·초기화 팝업
            val taste = state.tasteProfile
            val badgeShape = RoundedCornerShape(999.dp)
            Surface(
                shape = badgeShape,
                color = if (taste.active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = if (taste.active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .clip(badgeShape)
                    .clickable(onClick = onOpenTaste)
            ) {
                Text(
                    tasteBadgeText(taste),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (taste.active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Text(
                "학습 결과는 추천 순서에만 반영하고 사진을 자동으로 지우지 않아요.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "스마트 묶기 강도",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutingStrength.entries.forEach { st ->
                    FilterChip(
                        selected = outing && state.outingStrength == st,
                        onClick = { viewModel.setOutingStrength(st) },
                        label = {
                            Text(st.shortLabel, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    )
                }
                FilterChip(
                    selected = !outing,
                    onClick = { viewModel.setGroupingMode(GroupingMode.PRECISE) },
                    label = {
                        Text("🎯 정밀 (중복·연사)", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                )
            }
            if (outing) {
                Text(
                    "세션당 추천 컷 수",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PickCountPref.entries.forEach { pref ->
                        FilterChip(
                            selected = state.pickPref == pref,
                            onClick = { viewModel.setPickPref(pref) },
                            label = {
                                Text(
                                    if (pref == PickCountPref.AUTO) "자동 (장수 비례)" else pref.label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
                Text(
                    state.outingStrength.desc,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                Text(
                    "추천 자동 기준: 4~6장→1 · 7~10장→2 · 11~30장→3 · 31~80장→5 · 81~200장→8 · 201장 이상→10장",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            } else {
                Text(
                    "🎯 정밀 모드 — 방향·인물 유무·4×4 색상·시간 창 4중 게이트로 거의 똑같은 중복·연사 컷만 묶어요. 묶음 기준과 민감도는 ⚙ 설정에서 바꿀 수 있어요.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

/** 🎈 v1.6.0 나들이 세션 카드 앞부분 — 세션 요약 + 선택 칩 + 추천 컷(최대 10장) */
@Composable
private fun OutingSessionHeaderCard(
    group: PhotoGroupUi,
    state: UiState,
    columns: Int,
    onOpen: (Long) -> Unit,
    onToggleKeep: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onKeepAll: (Set<Long>) -> Unit,
    onKeepPicks: (Set<Long>, Set<Long>) -> Unit
) {
    val ids = remember(group) { group.photoIds }
    val picks = remember(group) { group.recommendedPhotos }
    val pickIds = remember(group) { picks.mapTo(HashSet()) { it.photo.id } }
    val candidates = remember(group) { group.photos.drop(picks.size) }
    val keptInGroup = group.photos.count { it.photo.id in state.keptIds || it.photo.id in state.favoriteIds }
    val delInGroup = group.photos.size - keptInGroup
    val allKept = delInGroup == 0
    // 🛡 v1.8.5 — 추천 컷 전부가 실제로 남김일 때만 '추천만 남김'이다.
    // v1.8.4는 '추천이 아닌 사진 중 남김이 없다'만 봐서, 추천 컷이 통째로 정리 대상에서 빠져 있어도
    // '추천 컷 N장만 남기고…' 모순 문구가 떴다.
    val picksOnly = candidates.isNotEmpty() &&
        MemoryRecommendation.isRecommendedOnly(ids, pickIds, state.keptIds, state.favoriteIds)
    val allDropped = !allKept && ReviewHistoryRules.isGroupAllDropped(ids, state.keptIds, state.favoriteIds)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 🛡 v1.8.5 — 제목과 배지를 세로로 분리해 큰 글꼴에서도 제목이 3줄로 꺾이지 않게 한다
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "🎈 나들이 세션 · 사진 ${group.photos.size}장",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    lineHeight = 21.sp
                )
                val pillBg = when {
                    allDropped -> MaterialTheme.colorScheme.errorContainer
                    !allKept -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.tertiaryContainer
                }
                val pillFg = when {
                    allDropped -> MaterialTheme.colorScheme.onErrorContainer
                    !allKept -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onTertiaryContainer
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        when {
                            allKept -> "🙆 모두 남김"
                            allDropped -> "⚠ 모두 정리 대상 · 남긴 사진 0장"
                            else -> "💛 추천 ${keptInGroup}장 · 정리 후보 ${delInGroup}장"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        maxLines = 2,
                        lineHeight = 16.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GroupChoiceChip(
                    label = "💛 추천만 남김",
                    selected = picksOnly,
                    onClick = { onKeepPicks(ids, pickIds) },
                    modifier = Modifier.weight(1f)
                )
                GroupChoiceChip(
                    label = "🙆 모두 남김",
                    selected = allKept,
                    onClick = { onKeepAll(ids) },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                when {
                    allKept -> "이 세션은 모두 남겨요. 정리하는 사진이 없어요."
                    picksOnly -> "💛 추천 컷 ${picks.size}장만 남기고 나머지 ${candidates.size}장을 정리 후보로 골랐어요."
                    allDropped -> "⚠ 이 세션은 사진 ${group.photos.size}장이 모두 정리 대상이에요. 추천 컷 $picks.size장이 정리 대상에 들어가 있어요 — 남길 사진은 '✓ 남길 사진'으로 바꾸거나 '💛 추천만 남김'을 눌러 주세요."
                    else -> "직접 고르는 중 — 사진의 '✓ 남김 / 정리' 배지를 눌러 바꿀 수 있어요."
                },
                fontSize = 12.sp,
                fontWeight = if (allDropped) FontWeight.Bold else FontWeight.Normal,
                color = if (allDropped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )

            val topPick = picks.first()
            val topKept = topPick.photo.id in state.keptIds || topPick.photo.id in state.favoriteIds
            RecommendedPhotoCard(
                scored = topPick,
                sharpest = isSharpest(topPick, group.bestSharp, state.mode),
                kept = topKept,
                favorite = topPick.photo.id in state.favoriteIds,
                onClick = { onOpen(topPick.photo.id) },
                onToggleKeep = { onToggleKeep(topPick.photo.id) },
                onToggleFavorite = { onToggleFavorite(topPick.photo.id) }
            )

            if (picks.size > 1) {
                Text(
                    "💛 추천 컷 ${picks.size}장 — 밝고 또렷하고 표정 좋은 베스트 컷",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                picks.drop(1).chunked(columns).forEach { row ->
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
        }
    }
}

/** 🎈 v1.6.0/v1.7.0 나들이 세션 카드 끝 — ⚖ 나란히 비교 · 🔓 그룹 풀기 · ✂️ 상위 N장만 남기기 */
@Composable
private fun OutingSessionFooter(
    onCompareSideBySide: () -> Unit,
    onUngroup: () -> Unit,
    onAutoCull: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val cmpShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 34.dp)
                .clip(cmpShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(onClick = onCompareSideBySide)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                "⚖ 나란히 비교",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val unlockShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .heightIn(min = 34.dp)
                .clip(unlockShape)
                .border(1.dp, MaterialTheme.colorScheme.outline, unlockShape)
                .clickable(onClick = onUngroup)
                .padding(horizontal = 12.dp, vertical = 7.dp),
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
    // ✂️ v1.7.0 이 세션에서 상위 N장만 남기기 — 드라이런 미리보기 후 OS 30일 휴지통
    ActionPill(
        text = "✂️ 상위 N장만 남기기 (이 세션)",
        modifier = Modifier.fillMaxWidth(),
        onClick = onAutoCull
    )
    }
}

@Composable
private fun GroupCard(
    group: PhotoGroupUi,
    state: UiState,
    columns: Int,
    onOpen: (Long) -> Unit,
    onCompareSideBySide: () -> Unit,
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
    // 🛡 v1.8.5 — 남긴 사진이 0장(모두 정리 대상)이면 '직접 고르는 중' 대신 솔직하게 경고한다
    val allDropped = ReviewHistoryRules.isGroupAllDropped(ids, state.keptIds, state.favoriteIds)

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
                val pillBg = when {
                    allDropped -> MaterialTheme.colorScheme.errorContainer
                    delInGroup > 0 -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.tertiaryContainer
                }
                val pillFg = when {
                    allDropped -> MaterialTheme.colorScheme.onErrorContainer
                    delInGroup > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onTertiaryContainer
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        when {
                            delInGroup == 0 -> "모두 남김"
                            allDropped -> "⚠ 0장 남김 · ${delInGroup}장 정리"
                            else -> "${keptInGroup}장 남김 · ${delInGroup}장 정리"
                        },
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
                when {
                    allDropped -> "⚠ 이 그룹은 사진 ${group.photos.size}장이 모두 정리 대상이에요. 추천 컷을 남기려면 '💛 추천만'을, 모두 남기려면 '🙆 모두 남김'을 누르세요."
                    choice == MemoryRecommendation.GroupChoice.RECOMMENDED_ONLY -> "💛 추억 추천 컷 1장만 남기고 나머지 ${(group.photos.size - 1).coerceAtLeast(0)}장을 정리 대상으로 골랐어요."
                    choice == MemoryRecommendation.GroupChoice.KEEP_ALL -> "이 그룹은 모두 남겨요. 정리하는 사진이 없어요."
                    else -> "직접 고르는 중 — 사진의 '✓ 남김 / 정리' 배지를 눌러 바꿀 수 있어요."
                },
                fontSize = 12.sp,
                fontWeight = if (allDropped) FontWeight.Bold else FontWeight.Normal,
                color = if (allDropped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // v1.4.0 — 2~4장을 크게 나란히 비교하며 추천 이유를 보고 직접 고르기
                val cmpShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clip(cmpShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(onClick = onCompareSideBySide)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        "⚖ 나란히 비교",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val unlockShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clip(unlockShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, unlockShape)
                        .clickable { onUngroup(ids) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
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

// ── 🕒 타임라인 탭 ─────────────────────────────────────────────────────

@Composable
private fun TimelineScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    photos: List<GalleryPhoto>,
    years: List<Int>,
    yearCounts: Map<Int, Int>,
    yearTotal: Int,
    excludedCount: Int,
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onOpenSwipe: () -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val unit = state.timelineUnit
    // v1.4.0 💬 메모 검색 — 성장 메모에 검색어가 들어간 사진만 보여 준다
    var memoQuery by rememberSaveable { mutableStateOf("") }
    val memoMatchIds = remember(state.notes, memoQuery) { PhotoNotesStore.searchIds(state.notes, memoQuery) }
    val shownPhotos = remember(photos, memoQuery, memoMatchIds) {
        if (memoQuery.isBlank()) photos else photos.filter { it.id in memoMatchIds }
    }
    // v1.4.0 🕒 일 / 월 / 연 묶기
    val built = remember(shownPhotos, unit) { Timeline.buildGrouped(shownPhotos, unit) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val viewSize = state.viewSize
    val columns = viewSize.columns

    // v1.3.1 통합 스크롤: 탭 · 대시보드/달력 · 도구 · 메모 검색 · 월/연 점프 칩이 모두 그리드 안의 헤더라서
    // 스크롤하면 사진과 함께 위로 말려 올라간다. 📷 사진만 보기면 헤더를 아예 넣지 않는다.
    val headerOffset = if (photoOnly) 0 else 4 + if (built.months.isNotEmpty()) 1 else 0
    var activeMonth by remember { mutableStateOf("") }

    LaunchedEffect(built) {
        if (built.months.isNotEmpty() && built.months.none { it.monthKey == activeMonth }) {
            activeMonth = built.months.first().monthKey
        }
    }
    LaunchedEffect(gridState, built, headerOffset) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { idx ->
            val entryIdx = idx - headerOffset
            val key = when {
                entryIdx < 0 -> built.months.firstOrNull()?.monthKey
                else -> built.monthAt.getOrNull(entryIdx)
            }
            if (key != null && key != Timeline.UNKNOWN_KEY) activeMonth = key
        }
    }
    // '사진만 보기'를 다시 펼치면 맨 위(대시보드·달력)를 바로 보여 준다
    var wasPhotoOnly by remember { mutableStateOf(photoOnly) }
    LaunchedEffect(photoOnly) {
        if (wasPhotoOnly && !photoOnly) scope.launch { gridState.animateScrollToItem(0) }
        wasPhotoOnly = photoOnly
    }

    val totalBytes = remember(photos) { photos.sumOf { it.sizeBytes } }
    val selectedInTimeline = remember(photos, state.timelineSelectedIds, state.favoriteIds) {
        photos.filter { it.id in state.timelineSelectedIds && it.id !in state.favoriteIds }
    }
    val selectedBytes = remember(selectedInTimeline) { selectedInTimeline.sumOf { it.sizeBytes } }
    val hasSelection = selectedInTimeline.isNotEmpty()
    val pct = if (hasSelection && totalBytes > 0L) (selectedBytes * 100.0 / totalBytes).roundToInt() else 0
    val hPad = if (columns == 1) 12.dp else if (columns == 2) 10.dp else 6.dp
    val gap = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp
    val statText = if (hasSelection) "선택 ${selectedInTimeline.size}장 · ${formatBytes(selectedBytes)} (${pct}%)"
    else "${yearTotal}장 · ✓로 정리 선택"

    // v1.4.0 길게 눌러 드래그 다중 선택 — 보이는 셀의 루트 좌표를 기록해 지나가는 셀을 선택한다
    val cellBounds = remember { HashMap<Long, Rect>() }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun registerCell(id: Long, rect: Rect) {
        val stale = cellBounds.filter { it.key != id && it.value == rect }.keys.toList()
        for (k in stale) cellBounds.remove(k)
        cellBounds[id] = rect
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it }
            .pointerInput(built, photos) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // ⚡ v1.8.3 패스트 스크롤 히트 띠(오른쪽 가장자리 14dp)에서 시작한 손가락은 선택 드래그로 보지 않는다
                    if (size.width - down.position.x < FastScrollMath.EDGE_HIT_DP.dp.toPx()) return@awaitEachGesture
                    // 길게 누르기(약 0.5초) 판정 — 그 전에 움직이거나 손을 떼면 일반 탭/스크롤로 넘긴다
                    val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var still = true
                        while (still) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null || !ch.pressed ||
                                (ch.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) still = false
                        }
                        false
                    }
                    if (held != null) return@awaitEachGesture
                    val visited = HashSet<Long>()
                    fun hit(position: Offset) {
                        val rc = rootCoords ?: return
                        val rootPos = rc.localToRoot(position)
                        val id = cellBounds.entries.firstOrNull { it.value.contains(rootPos) }?.key ?: return
                        if (visited.add(id)) viewModel.selectTimelineMany(listOf(id))
                    }
                    hit(down.position)
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        hit(ch.position)
                        ch.consume()
                        if (!ch.pressed) break
                    }
                }
            }
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = hPad, end = maxOf(hPad, FastScrollMath.EDGE_CLEARANCE_DP.dp), top = 2.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 5.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            if (!photoOnly) {
                item(key = "timeline-tabs", span = { GridItemSpan(maxLineSpan) }) {
                    HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
                }
                item(key = "timeline-dashboard", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            onOpenJpgBatch = { viewModel.openJpgBatch("📅 타임라인 대용량 일괄") }
                        )
                        CalendarCard(
                            calYear = calYear,
                            calMonth = calMonth,
                            counts = dayCounts,
                            selectedDateKey = selectedDateKey,
                            onStepMonth = onStepMonth,
                            onSelectDate = onSelectDate
                        )
                    }
                }
                item(key = "timeline-tools", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ViewSizeToggle(selected = viewSize, onSelect = viewModel::setViewSize)
                        // v1.4.0 — 일 / 월 / 연 묶기 단위 전환
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TimelineUnit.entries.forEach { u ->
                                val sel = unit == u
                                val chipShape = RoundedCornerShape(999.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .clip(chipShape)
                                        .background(
                                            if (sel) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .then(
                                            if (sel) Modifier
                                            else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, chipShape)
                                        )
                                        .clickable { viewModel.setTimelineUnit(u) }
                                        .padding(horizontal = 4.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${u.label} 보기",
                                        fontSize = 12.sp,
                                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (sel) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ActionPill("🃏 큰 사진으로 하나씩", Modifier.weight(1f), onClick = onOpenSwipe)
                        }
                        Text(
                            if (columns == 1) "사진을 누르면 크게 보기 · 길게 누른 채 드래그하면 여러 장 선택"
                            else "☆ 즐겨찾기 · ✓ 정리 대상 · 사진을 누르면 크게 보기 · 길게 누른 채 드래그하면 여러 장 선택",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
                // v1.4.0 — 💬 성장 메모 검색
                item(key = "timeline-search", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = memoQuery,
                            onValueChange = { memoQuery = it.take(30) },
                            placeholder = {
                                Text(
                                    "💬 메모로 사진 찾기",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (memoQuery.isNotEmpty()) {
                                    IconButton(onClick = { memoQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "검색 지우기")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (memoQuery.isNotBlank()) {
                            Text(
                                "💬 '${memoQuery.trim()}' 메모가 있는 사진 ${shownPhotos.size}장",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (built.months.isNotEmpty()) {
                    item(key = "timeline-months", span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(built.months, key = { it.monthKey }) { m ->
                                FilterChip(
                                    selected = activeMonth == m.monthKey,
                                    onClick = {
                                        activeMonth = m.monthKey
                                        scope.launch {
                                            gridState.animateScrollToItem((m.firstIndex + headerOffset).coerceAtLeast(0))
                                        }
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
                }
            }

            if (shownPhotos.isEmpty()) {
                item(key = "timeline-empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🕒", fontSize = 34.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when {
                                state.loadingGallery -> "갤러리 불러오는 중…"
                                memoQuery.isNotBlank() -> "💬 '${memoQuery.trim()}' 메모가 있는 사진이 없어요"
                                selectedDateKey != null -> "${Timeline.dateTitleFromKey(selectedDateKey)}에는 사진이 없어요"
                                else -> "표시할 사진이 없어요"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                memoQuery.isNotBlank() -> "검색어를 지우거나 다른 메모 단어로 찾아보세요."
                                selectedDateKey != null -> "달력 아래 '전체 보기 ✕'를 누르면 전체 사진으로 돌아가요."
                                else -> "앨범·연도·제외 폴더 설정을 바꾸면 다른 사진도 볼 수 있어요."
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                built.entries.forEach { entry ->
                    when (entry) {
                        is Timeline.Entry.Header -> item(
                            key = "h-${entry.dateKey}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            TimelineDayHeader(
                                header = entry,
                                ageBadge = Growth.ageLabelAt(state.growth.birthday, entry.latestMs),
                                selectedIds = state.timelineSelectedIds,
                                favoriteIds = state.favoriteIds,
                                onToggleDay = { viewModel.toggleDaySelection(entry.photoIds) }
                            )
                        }

                        is Timeline.Entry.Photo -> item(key = "p-${entry.photo.id}") {
                            val pid = entry.photo.id
                            val note = state.notes[pid]
                            TimelinePhotoCell(
                                photo = entry.photo,
                                selected = pid in state.timelineSelectedIds && pid !in state.favoriteIds,
                                favorite = pid in state.favoriteIds,
                                important = note?.important == true,
                                memo = note?.memo.orEmpty(),
                                viewSize = viewSize,
                                onToggleSelect = { viewModel.toggleTimelineSelection(pid) },
                                onToggleFavorite = { viewModel.toggleFavorite(pid) },
                                onOpen = { onOpenPreview(pid) },
                                modifier = Modifier.onGloballyPositioned { c ->
                                    registerCell(pid, c.boundsInRoot())
                                }
                            )
                        }
                    }
                }
            }
        }
        // ⚡ v1.8.0 패스트 스크롤바 — 그리드 오른쪽 가장자리를 끌면 월 말풍선과 함께 바로 점프
        GridFastScroller(
            state = gridState,
            labelForIndex = label@{ idx ->
                val entryIdx = idx - headerOffset
                if (entryIdx < 0) return@label null
                val mk = built.monthAt.getOrNull(entryIdx) ?: return@label null
                val jump = built.months.firstOrNull { it.monthKey == mk }
                FastScrollMath.friendlyMonth(jump?.label ?: mk.takeIf { it != Timeline.UNKNOWN_KEY })
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun ActionPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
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

@Composable
private fun TimelineDayHeader(
    header: Timeline.Entry.Header,
    ageBadge: String?,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    header.title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                // v1.4.0 — 생일 설정 시 촬영일 기준 월령 배지
                if (ageBadge != null) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SoftYellow
                    ) {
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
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
                    maxLines = 1,
                    softWrap = false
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

// ── 📅 달력 탭 (월간 달력 + 날짜 탭 → 그 날 사진 큰 그리드) ──────────────────

@Composable
private fun CalendarTabScreen(
    state: UiState,
    viewModel: PhotoCleanerViewModel,
    excludedCount: Int,
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onJumpMonth: (Int, Int) -> Unit,
    yearOptions: List<Int>,
    onOpenPreview: (List<GalleryPhoto>, Long) -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val photos = state.filteredPhotos
    val byDate = remember(photos) {
        photos.filter { it.dateTakenMs > 0L }.groupBy { Timeline.dateKeyOf(it.dateTakenMs) }
    }
    val dayPhotos = remember(selectedDateKey, byDate) {
        selectedDateKey?.let { byDate[it] }
            ?.sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
            ?: emptyList()
    }
    val monthPhotos = remember(photos, calYear, calMonth) {
        Timeline.photosInMonth(photos, calYear, calMonth)
            .sortedWith(compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id })
    }
    val shown = if (selectedDateKey != null) dayPhotos else monthPhotos
    val columns = state.viewSize.columns
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val hPad = if (columns == 1) 12.dp else if (columns == 2) 10.dp else 6.dp
    val gap = if (columns == 1) 12.dp else if (columns == 2) 8.dp else 5.dp

    var wasPhotoOnly by remember { mutableStateOf(photoOnly) }
    LaunchedEffect(photoOnly) {
        if (wasPhotoOnly && !photoOnly) scope.launch { gridState.animateScrollToItem(0) }
        wasPhotoOnly = photoOnly
    }

    val selectable = remember(shown, state.favoriteIds) { shown.filter { it.id !in state.favoriteIds } }
    val allSel = selectable.isNotEmpty() && selectable.all { it.id in state.timelineSelectedIds }
    val heading = if (selectedDateKey != null) {
        "${Timeline.dateTitleFromKey(selectedDateKey)} · ${shown.size}장"
    } else {
        "${calYear}년 ${calMonth}월 · ${shown.size}장"
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = hPad, end = maxOf(hPad, FastScrollMath.EDGE_CLEARANCE_DP.dp), top = 2.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 5.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        if (!photoOnly) {
            item(key = "cal-tabs", span = { GridItemSpan(maxLineSpan) }) {
                HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
            }
            item(key = "cal-card", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarCard(
                        calYear = calYear,
                        calMonth = calMonth,
                        counts = dayCounts,
                        selectedDateKey = selectedDateKey,
                        onStepMonth = onStepMonth,
                        onSelectDate = onSelectDate,
                        cellHeight = 42.dp,
                        yearOptions = yearOptions,
                        onJumpMonth = onJumpMonth
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                softWrap = false,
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
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            state.yearFilter?.let { "필터 ${it}년" } ?: "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
            item(key = "cal-day-header", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        heading,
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
                                .clickable { viewModel.toggleDaySelection(shown.map { it.id }) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                when {
                                    allSel && selectedDateKey != null -> "✓ 이날 전체 해제"
                                    allSel -> "✓ 이 달 전체 해제"
                                    selectedDateKey != null -> "이날 전체 선택"
                                    else -> "이 달 전체 선택"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (allSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        if (shown.isEmpty()) {
            item(key = "cal-empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            state.loadingGallery -> "갤러리 불러오는 중…"
                            photos.isEmpty() -> "표시할 사진이 없어요"
                            selectedDateKey != null -> "${Timeline.dateTitleFromKey(selectedDateKey)}에는 사진이 없어요"
                            else -> "${calYear}년 ${calMonth}월에는 사진이 없어요.\n사진이 있는 달로 이동하거나 날짜를 눌러 보세요"
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            gridItems(shown, key = { "cal-${it.id}" }) { photo ->
                val calNote = state.notes[photo.id]
                TimelinePhotoCell(
                    photo = photo,
                    selected = photo.id in state.timelineSelectedIds && photo.id !in state.favoriteIds,
                    favorite = photo.id in state.favoriteIds,
                    important = calNote?.important == true,
                    memo = calNote?.memo.orEmpty(),
                    viewSize = state.viewSize,
                    onToggleSelect = { viewModel.toggleTimelineSelection(photo.id) },
                    onToggleFavorite = { viewModel.toggleFavorite(photo.id) },
                    onOpen = { onOpenPreview(shown, photo.id) }
                )
            }
        }
    }
    GridFastScroller(
        state = gridState,
        labelForIndex = { heading },
        modifier = Modifier.align(Alignment.CenterEnd)
    )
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
    photoOnly: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    calYear: Int,
    calMonth: Int,
    dayCounts: Map<String, Int>,
    selectedDateKey: String?,
    onStepMonth: (Long) -> Unit,
    onSelectDate: (String?) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onOpenPick: (Int) -> Unit,
    onOpenFolderExclude: () -> Unit
) {
    val columns = state.viewSize.columns
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var wasPhotoOnly by remember { mutableStateOf(photoOnly) }
    LaunchedEffect(photoOnly) {
        if (wasPhotoOnly && !photoOnly) scope.launch { gridState.animateScrollToItem(0) }
        wasPhotoOnly = photoOnly
    }
    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (columns == 1) 14.dp else if (columns == 2) 10.dp else 6.dp,
            end = maxOf(if (columns == 1) 14.dp else if (columns == 2) 10.dp else 6.dp, FastScrollMath.EDGE_CLEARANCE_DP.dp),
            top = 4.dp,
            bottom = 24.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 5.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (columns == 1) 12.dp else 8.dp)
    ) {
        if (!photoOnly) {
            item(key = "fav-tabs", span = { GridItemSpan(maxLineSpan) }) {
                HomeTabSwitcher(selected = selectedTab, onSelect = onSelectTab)
            }
            item(key = "fav-header", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        onOpenJpgBatch = { viewModel.openJpgBatch("⭐ 즐겨찾기 화면 대용량 일괄") }
                    )
                    CalendarCard(
                        calYear = calYear,
                        calMonth = calMonth,
                        counts = dayCounts,
                        selectedDateKey = selectedDateKey,
                        onStepMonth = onStepMonth,
                        onSelectDate = onSelectDate
                    )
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
                            // 🗜 v1.8.2 즐겨찾기 선택 상태에서 바로 JPG 최적화 — 즐겨찾기 사진만 시트에 담는다
                            OutlinedButton(
                                onClick = {
                                    viewModel.openJpgOptimizer(
                                        favorites.map { it.id },
                                        "⭐ 즐겨찾기 ${favorites.size}장"
                                    )
                                },
                                enabled = favorites.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "🗜 즐겨찾기 ${favorites.size}장 JPG 최적화",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
        if (favorites.isEmpty()) {
            item(key = "fav-empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("⭐", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (selectedDateKey != null) "이 날짜에는 즐겨찾기한 사진이 없어요"
                            else "아직 즐겨찾기한 사진이 없어요",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (selectedDateKey != null) "달력 아래 '전체 보기 ✕'를 누르면 전체 즐겨찾기로 돌아가요."
                            else "추천·달력·타임라인에서 사진의 ☆를 누르면\n여기에 모이고, 정리 대상에서 자동으로 보호돼요.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        } else {
            // ✅ v1.8.1 — v1.8.0까지 chunked(columns) Row를 그리드 안에 또 넣어 3열×3=9열로 쪼그라들던 문제 수정
            // (단일 단계: 사진 1장 = 그리드 아이템 1개, 그리드 키 "fr-{id}" 유지 → 패스트 스크롤 날짜 말풍선 그대로)
            gridItems(
                items = favorites,
                key = { photo -> "fr-${photo.id}" }
            ) { photo ->
                FavoriteTile(
                    photo = photo,
                    columns = columns,
                    onClick = { onOpenPreview(photo.id) },
                    onToggleFavorite = { viewModel.toggleFavorite(photo.id) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    val favById = remember(favorites) { favorites.associateBy { it.id } }
    GridFastScroller(
        state = gridState,
        labelForIndex = { idx ->
            val key = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.key as? String
            val id = key?.removePrefix("fr-")?.toLongOrNull()
            id?.let { favById[it] }?.let { Timeline.dateTitleOf(it.dateTakenMs) }
        },
        modifier = Modifier.align(Alignment.CenterEnd)
    )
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

// ── 전체 화면 타임라인 미리보기 (두 번 탭 확대 · 정리 대상 토글 · ⭐ · 💬 메모) ──────────

@Composable
private fun TimelinePreviewDialog(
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

// ── 🃏 스와이프 정리 모드 ────────────────────────────────────────────────

@Composable
private fun SwipeReviewDialog(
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
            if (state.groupingMode == GroupingMode.PRECISE) {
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
            } else {
                Text(
                    "🎈 나들이 모드에서는 상단 '스마트 묶기 강도' 칩으로 느슨하게/보통/정밀을, '세션당 추천 컷 수' 칩으로 추천 개수를 바로 바꿔요. 민감도는 🎯 정밀 모드에서만 적용돼요.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }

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
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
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
    deleteBytes: Long,
    onReleaseReviewedKeeps: () -> Unit = {}
) {
    var confirmRelease by remember { mutableStateOf(false) }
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
            // 🛡 v1.8.5 — 캐시 재확인·업데이트 직후 추천 컷이 정리 대상에서 자동으로 돌아온 장수를 알려 준다
            if (state.recoveredPickCount > 0) {
                Text(
                    "🛡 추천 사진 ${state.recoveredPickCount}장 자동 보호 복구 — 추천 컷이 정리 대상에서 빠졌어요.",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary,
                    lineHeight = 18.sp
                )
            }
            // 🛡 v1.8.4 — 이미 정리·남김을 마친 과거 사진은 캐시 재확인 때 다시 정리 대상으로 잡히지 않는다
            if (state.reviewedKeepIds.isNotEmpty()) {
                val reviewedCount = state.reviewedKeepIds.count { it in state.keptIds || it in state.favoriteIds }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "🛡 과거 보호 ${state.reviewedKeepIds.size}장 — 이미 정리·남김을 마친 사진은 다시 정리 대상으로 잡지 않아요.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!confirmRelease) {
                    OutlinedButton(
                        onClick = { confirmRelease = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "🛡 과거 보호 해제(전체 다시 보기)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "⚠️ 정말 해제할까요? 과거 보호 ${state.reviewedKeepIds.size}장(그중 남길 사진 ${reviewedCount}장)이 다시 새 추천으로 계산돼 정리 후보에 나올 수 있어요. ⭐ 즐겨찾기는 그대로 보호돼요.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                lineHeight = 17.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        confirmRelease = false
                                        onReleaseReviewedKeeps()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("해제", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center)
                                }
                                OutlinedButton(
                                    onClick = { confirmRelease = false },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("취소", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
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

// ── 전체 화면 비교 다이얼로그 (v1.4.0: 나란히 비교 + 크게 확대 + 추천 이유) ──────────

@Composable
private fun CompareDialog(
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
                                        kept = sp.photo.id in keptIds || sp.photo.id in favoriteIds,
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

/** v1.4.0 나란히 비교 타일 — 큰 사진 + 추천 이유 배지 + 남김/즐겨찾기 직접 선택 */
@Composable
private fun SideBySideTile(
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

private fun tasteBadgeText(p: TasteProfile): String =
    if (p.active) "🧠 내 취향 학습 중 (${p.learnedCount}건 반영)"
    else "🧠 내 취향 학습 ${p.learnedCount}/${TasteLearner.MIN_SAMPLES}건"

/** 🧠 v1.7.0 내 취향 학습 상세 팝업 — 축별 가중치와 초기화 버튼 */
@Composable
private fun TasteDialog(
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

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

internal fun formatDate(ms: Long): String {
    if (ms <= 0L) return "날짜 정보 없음"
    return SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(ms))
}
