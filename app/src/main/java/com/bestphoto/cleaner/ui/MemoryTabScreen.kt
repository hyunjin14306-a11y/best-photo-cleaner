package com.bestphoto.cleaner.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.bestphoto.cleaner.analysis.MemoryRecommendation
import com.bestphoto.cleaner.analysis.StorageCleanup
import com.bestphoto.cleaner.analysis.TasteLearner
import com.bestphoto.cleaner.analysis.TasteProfile
import com.bestphoto.cleaner.data.AlbumSummary
import com.bestphoto.cleaner.data.DatePeriod
import com.bestphoto.cleaner.data.FastScrollMath
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.Growth
import com.bestphoto.cleaner.data.GrowthProfile
import com.bestphoto.cleaner.data.GroupBasis
import com.bestphoto.cleaner.data.GroupingMode
import com.bestphoto.cleaner.data.OnThisDayMoment
import com.bestphoto.cleaner.data.OutingStrength
import com.bestphoto.cleaner.data.PhotoGenre
import com.bestphoto.cleaner.data.PickCountPref
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.Timeline
import java.time.LocalDate
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** ✨ 추천·정리 탭 안의 보기 전환 (v1.7.0 — 나들이 세션 / 오래된 스크린샷 / 대용량) */
enum class CleanupView(val label: String) {
    RECOMMEND("📸 나들이 세션"),
    SCREENSHOTS("🖼️ 스크린샷"),
    LARGE("📦 대용량")
}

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
                val kept = acc.multi.sumOf { g -> MemoryRecommendation.keptCount(g.photoIds, keptIds, favoriteIds) }
                val del = acc.multi.sumOf { g -> MemoryRecommendation.deleteCandidateCount(g.photoIds, keptIds, favoriteIds) }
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
fun MemoryTabContent(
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
                        hasLocationPermission = state.hasLocationPermission,
                        gpsEnriching = state.gpsEnriching,
                        onRequestLocationPermission = onRequestLocationPermission,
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
                                            "📍 " + state.outingStrength.desc,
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
                                            kept = MemoryRecommendation.isKept(fid, state.keptIds, state.favoriteIds),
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

// ── v1.4.0 베베메모 스타일 대시보드 구성 요소 ───────────────────────────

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
    val keptInGroup = MemoryRecommendation.keptCount(ids, state.keptIds, state.favoriteIds)
    val delInGroup = MemoryRecommendation.deleteCandidateCount(ids, state.keptIds, state.favoriteIds)
    val allKept = delInGroup == 0
    // 🛡 v1.8.5 — 추천 컷 전부가 실제로 남김일 때만 '추천만 남김'이다.
    // v1.8.4는 '추천이 아닌 사진 중 남김이 없다'만 봐서, 추천 컷이 통째로 정리 대상에서 빠져 있어도
    // '추천 컷 N장만 남기고…' 모순 문구가 떴다.
    val picksOnly = candidates.isNotEmpty() &&
        MemoryRecommendation.isRecommendedOnly(ids, pickIds, state.keptIds, state.favoriteIds)
    val allDropped = !allKept && MemoryRecommendation.isAllDelete(ids, state.keptIds, state.favoriteIds)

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
                    allDropped -> "⚠ 이 세션은 사진 ${group.photos.size}장이 모두 정리 대상이에요. 추천 컷 ${picks.size}장이 정리 대상에 들어가 있어요 — 남길 사진은 '✓ 남길 사진'으로 바꾸거나 '💛 추천만 남김'을 눌러 주세요."
                    else -> "직접 고르는 중 — 사진의 '✓ 남김 / 정리' 배지를 눌러 바꿀 수 있어요."
                },
                fontSize = 12.sp,
                fontWeight = if (allDropped) FontWeight.Bold else FontWeight.Normal,
                color = if (allDropped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )

            val topPick = picks.first()
            val topKept = MemoryRecommendation.isKept(topPick.photo.id, state.keptIds, state.favoriteIds)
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
                                kept = MemoryRecommendation.isKept(fid, state.keptIds, state.favoriteIds),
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
        CompareActionsRow(onCompareSideBySide = onCompareSideBySide, onUngroup = onUngroup)
    // ✂️ v1.7.0 이 세션에서 상위 N장만 남기기 — 드라이런 미리보기 후 OS 30일 휴지통
    ActionPill(
        text = "✂️ 상위 N장만 남기기 (이 세션)",
        modifier = Modifier.fillMaxWidth(),
        onClick = onAutoCull
    )
    }
}

/** ⚖ 나란히 비교 · 🔓 그룹 풀기 공통 행 — 나들이 세션 카드와 그룹 카드가 같은 UI를 쓴다(v1.8.6 통합) */
@Composable
private fun CompareActionsRow(
    onCompareSideBySide: () -> Unit,
    onUngroup: () -> Unit
) {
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
    val keptInGroup = MemoryRecommendation.keptCount(ids, state.keptIds, state.favoriteIds)
    val delInGroup = MemoryRecommendation.deleteCandidateCount(ids, state.keptIds, state.favoriteIds)
    // 🛡 v1.8.5 — 남긴 사진이 0장(모두 정리 대상)이면 '직접 고르는 중' 대신 솔직하게 경고한다
    val allDropped = MemoryRecommendation.isAllDelete(ids, state.keptIds, state.favoriteIds)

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
                kept = MemoryRecommendation.isKept(recId, state.keptIds, state.favoriteIds),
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
                                kept = MemoryRecommendation.isKept(fid, state.keptIds, state.favoriteIds),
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

            CompareActionsRow(onCompareSideBySide = onCompareSideBySide, onUngroup = { onUngroup(ids) })
        }
    }
}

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
    hasLocationPermission: Boolean = false,
    gpsEnriching: Boolean = false,
    onRequestLocationPermission: () -> Unit = {},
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
            // 📍 v1.8.9 위치 권한 상태 1줄 배지 — 꺼져 있으면 바로 '위치 허용' 버튼으로 OS 권한 팝업을 띄운다
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        when {
                            gpsEnriching -> "📍 사진 촬영 위치(GPS) 확인 중…"
                            hasLocationPermission -> "📍 위치 기준 분리 켜짐 — 사진 촬영 위치로 장소를 나눠요."
                            else -> "📍 위치 권한 꺼짐 → 시간·장면으로만 분리 중"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hasLocationPermission) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (!hasLocationPermission && !gpsEnriching) {
                        OutlinedButton(
                            onClick = onRequestLocationPermission,
                            modifier = Modifier.heightIn(min = 40.dp),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "📍 위치 허용",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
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
                val reviewedCount = state.reviewedKeepIds.count { MemoryRecommendation.isKept(it, state.keptIds, state.favoriteIds) }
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

// ── 전체 화면 비교 다이얼로그 (v1.4.0: 나란히 비교 + 크게 확대 + 추천 이유) ──────────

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

private fun tasteBadgeText(p: TasteProfile): String =
    if (p.active) "🧠 내 취향 학습 중 (${p.learnedCount}건 반영)"
    else "🧠 내 취향 학습 ${p.learnedCount}/${TasteLearner.MIN_SAMPLES}건"
