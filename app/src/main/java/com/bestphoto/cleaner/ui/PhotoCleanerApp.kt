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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bestphoto.cleaner.BuildConfig
import com.bestphoto.cleaner.analysis.MemoryRecommendation
import com.bestphoto.cleaner.analysis.MissingDirectRules
import com.bestphoto.cleaner.data.AppVersion
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.GalleryVideo
import com.bestphoto.cleaner.data.MissingGridRules
import com.bestphoto.cleaner.data.OnThisDay
import com.bestphoto.cleaner.data.SwipeOrigin
import com.bestphoto.cleaner.data.Timeline
import com.bestphoto.cleaner.data.YearAlbumExporter
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private data class AutoCullRequest(val title: String, val photos: List<ScoredPhoto>)

@Composable
fun PhotoCleanerApp(viewModel: PhotoCleanerViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = remember { PhotoCleanerViewModel.requiredMediaPermission() }
    var deniedOnce by rememberSaveable { mutableStateOf(false) }

    var manualLocationRequest by remember { mutableStateOf(false) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLocationPermissionResult(granted)
        if (!granted && manualLocationRequest) {
            // 📍 v1.8.9 — 사용자가 '위치 허용'을 눌렀는데 '다시 묻지 않음'으로 거부된 상태면
            // OS 팝업이 뜨지 않으므로 앱 권한 설정 화면으로 바로 안내한다
            val act = context.findActivity()
            if (act != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                    act, Manifest.permission.ACCESS_MEDIA_LOCATION
                )
            ) {
                runCatching { openAppSettings(context) }
                viewModel.setMessage("📍 위치 권한이 꺼져 있어요. 앱 설정 → 권한 → 위치 정보에서 허용할 수 있어요.")
            }
        }
        manualLocationRequest = false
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
                    manualLocationRequest = true
                    runCatching { locationPermissionLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) }
                        .onFailure { manualLocationRequest = false }
                }
            },
            onRequestVideoPermission = {
                runCatching { videoPermissionLauncher.launch(PhotoCleanerViewModel.requiredVideoPermission()) }
                    .onFailure { viewModel.onVideoPermissionResult(false) }
            }
        )
    }
}

// ── 권한 안내 화면 ──────────────────────────────────────────────────────

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

/** Compose LocalContext(ContextWrapper)에서 Activity 찾기 — 권한 '다시 묻지 않음' 판정용 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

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
                        !MemoryRecommendation.isKept(it.photo.id, state.keptIds, state.favoriteIds) &&
                            it.photo.bucketName !in state.excludedBuckets
                    }
                    .map { it.photo }
            }
    }
    val deleteBytes = remember(deletePhotos) { deletePhotos.sumOf { it.sizeBytes } }
    val keptCount = remember(state.groups, state.keptIds, state.favoriteIds) {
        multiGroups.sumOf { g -> MemoryRecommendation.keptCount(g.photoIds, state.keptIds, state.favoriteIds) }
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
                        // 🩹 v1.8.8 — formatBytes 자체가 숫자·단위 사이를 NBSP로 묶으므로 여기서 따로 바꾸지 않는다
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
                    TopBarTitle(Modifier.weight(1f), besideBadge = true)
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
                TopBarTitle(Modifier.weight(1f), besideBadge = false)
                TopBarTrashPill(trashCount, onOpenTrash)
                TopBarSelfCheckButton(onSelfCheck)
                TopBarRefreshButton(onRefresh)
                TopBarPhotoOnlyPill(photoOnly, onTogglePhotoOnly)
            }
        }
    }
}

@Composable
private fun TopBarTitle(modifier: Modifier = Modifier, besideBadge: Boolean = true) {
    // 🏷 v1.8.8 — 설치 직후 새 버전인지 바로 보이도록 제목 옆(두 줄 배치) 또는 아래(한 줄 배치)에 작은 회색 캡슐 배지를 붙인다.
    // 버전 값은 빌드 설정의 BuildConfig.VERSION_NAME(AppVersion.badge로 'v1.8.8' 형태) — 하드코딩하지 않는다.
    val badge = remember { AppVersion.badge(BuildConfig.VERSION_NAME) }
    if (besideBadge) {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "베스트 사진 정리기",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(6.dp))
            VersionBadge(badge)
        }
    } else {
        Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
            Text(
                "베스트 사진 정리기",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            VersionBadge(badge)
        }
    }
}

/** 🏷 v1.8.8 버전 배지 — 10sp 회색 캡슐(예: v1.8.8). 큰 글꼴에서도 한 줄로만 표시한다 */
@Composable
private fun VersionBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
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

// ── v1.3.1 메인 대시보드 달력 (월 이동 · 날짜별 장수 · 날짜 탭 필터/해제 · 전체 보기) ──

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

// ── 🧐 v1.5.0 삭제 전 최종 검토 시트 — 탭해서 제외(→ 남김) · 남은 사진만 휴지통으로 ─────────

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
