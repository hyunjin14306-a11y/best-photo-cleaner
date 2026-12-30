package com.bestphoto.cleaner.ui

import android.Manifest
import android.app.Application
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bestphoto.cleaner.analysis.ClusteredPhoto
import com.bestphoto.cleaner.analysis.JpgBatchFilter
import com.bestphoto.cleaner.analysis.JpgItemResult
import com.bestphoto.cleaner.analysis.JpgItemStatus
import com.bestphoto.cleaner.analysis.JpgOptimizeReport
import com.bestphoto.cleaner.analysis.JpgOptimizeRules
import com.bestphoto.cleaner.analysis.JpgOptimizer
import com.bestphoto.cleaner.analysis.JpgPreset
import com.bestphoto.cleaner.analysis.MemoryRecommendation
import com.bestphoto.cleaner.analysis.MissingDirectRules
import com.bestphoto.cleaner.analysis.MissingPhotos
import com.bestphoto.cleaner.analysis.OptimizedOriginalPair
import com.bestphoto.cleaner.analysis.OutingPicker
import com.bestphoto.cleaner.analysis.OutingSessions
import com.bestphoto.cleaner.analysis.PhotoAnalyzer
import com.bestphoto.cleaner.analysis.PhotoFeatures
import com.bestphoto.cleaner.analysis.PhotoGrouping
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.analysis.PhotoSessions
import com.bestphoto.cleaner.analysis.ReviewHistoryRules
import com.bestphoto.cleaner.analysis.SelfCheck
import com.bestphoto.cleaner.analysis.TasteLearner
import com.bestphoto.cleaner.analysis.VideoCleanup
import com.bestphoto.cleaner.analysis.VideoMinSize
import com.bestphoto.cleaner.analysis.VideoSort
import com.bestphoto.cleaner.analysis.TasteProfile
import com.bestphoto.cleaner.data.CachedFeature
import com.bestphoto.cleaner.data.FeatureCacheStore
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.GalleryRepository
import com.bestphoto.cleaner.data.GalleryVideo
import com.bestphoto.cleaner.data.Growth
import com.bestphoto.cleaner.data.GrowthProfile
import com.bestphoto.cleaner.data.GrowthProfileStore
import com.bestphoto.cleaner.data.GroupBasis
import com.bestphoto.cleaner.data.GroupingMode
import com.bestphoto.cleaner.data.PersistedSession
import com.bestphoto.cleaner.data.OutingStrength
import com.bestphoto.cleaner.data.PhotoNote
import com.bestphoto.cleaner.data.PhotoNotesStore
import com.bestphoto.cleaner.data.PickCountPref
import com.bestphoto.cleaner.data.PhotoGenre
import com.bestphoto.cleaner.data.SafeDeletePolicy
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.SessionStore
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.SwipeAction
import com.bestphoto.cleaner.data.SwipeOrigin
import com.bestphoto.cleaner.data.SwipeUndoEntry
import com.bestphoto.cleaner.data.SwipeUndoRules
import com.bestphoto.cleaner.data.TimelineUnit
import com.bestphoto.cleaner.data.TrashRestoreRules
import com.bestphoto.cleaner.data.TrashedPhoto
import com.bestphoto.cleaner.data.ViewSize
import com.bestphoto.cleaner.data.YearAlbumExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

/** 채점이 끝난 사진 한 장 */
data class ScoredPhoto(
    val photo: GalleryPhoto,
    val features: PhotoFeatures,
    val score: Float,
    /** 귀엽고 추억이 될 만한 컷 점수 (0..100) — 그룹의 '💛 추억 추천 컷' 1순위 선정에 사용 */
    val memorable: Float,
    val mode: ShootMode
)

/** 유사 사진 그룹 (사진은 추억 추천 순 → 점수 순으로 정렬, 첫 번째가 '💛 추억 추천 컷') */
data class PhotoGroupUi(
    val photos: List<ScoredPhoto>,
    val bestSharp: Float,
    /** 📍 시간·장소별 세션 정보 (v1.5.0 · TIME_PLACE 묶음에서만 채워진다) */
    val sessionKey: String? = null,
    val sessionTitle: String? = null,
    /** 🎈 v1.6.0 나들이 세션에서 여러 장 추천한 경우, photos 앞쪽 [recommendedCount]장이 추천 컷 */
    val recommendedCount: Int = 1,
    /** 🎈 v1.6.0 나들이·장소 세션 카드인지 (여러 장 추천 + 나머지 정리 후보 UI) */
    val isOutingSession: Boolean = false
) {
    /** 그룹에서 가장 추천하는 '💛 추억 추천 컷' */
    val recommended: ScoredPhoto get() = photos.first()
    /** 🎈 추천 컷 목록 (나들이 세션은 여러 장, 정밀 모드는 1장) */
    val recommendedPhotos: List<ScoredPhoto> get() = photos.take(recommendedCount.coerceIn(1, photos.size))
    val photoIds: Set<Long> get() = photos.mapTo(HashSet()) { it.photo.id }
}

enum class Phase { NEEDS_SCAN, ANALYZING, RESULT }

/** 메인 화면 상단 4개 탭 (v1.3.0 — 독립 📅 달력 탭 신설) */
enum class HomeTab(val label: String) {
    MEMORY("✨ 추천"),
    /** 📦 v1.8.0 추천·정리 대상에서 빠진 사진을 따로 모아 보는 탭 */
    MISSING("📦 빠진 사진"),
    /** 🎬 v1.8.0 기기 내 동영상 정리 탭 */
    VIDEOS("🎬 동영상"),
    CALENDAR("📅 달력"),
    TIMELINE("🕒 타임라인"),
    FAVORITES("⭐ 즐겨찾기");

    companion object {
        /** v1.1.0 의 "BEST" 탭은 "MEMORY" 로 이어받는다 */
        fun fromKey(key: String?): HomeTab = when (key) {
            "BEST" -> MEMORY
            else -> entries.firstOrNull { it.name == key } ?: MEMORY
        }
    }
}

/** 시스템 삭제 확인창·레거시 권한 요청을 UI가 실행하도록 전달하는 계획 */
sealed interface DeletePlan {
    /**
     * 시스템 삭제 확인 다이얼로그.
     * v1.4.0: API 30+ 는 OS 30일 휴지통(createTrashRequest), 별도로 API 29 복구 권한은 trashed=false.
     */
    data class LaunchSystem(val sender: IntentSender, val count: Int, val trashed: Boolean = true) : DeletePlan

    /** Android 9 이하에서 직접 삭제 전 WRITE_EXTERNAL_STORAGE 런타임 권한 요청 */
    data class NeedWritePermission(val count: Int) : DeletePlan

    /** ♻️ OS 휴지통 복원 확인창 (createTrashRequest(..., false)) — v1.5.0 */
    data class RestoreTrashed(val sender: IntentSender, val ids: List<Long>) : DeletePlan

    /** 🗜 v1.8.2 JPG 최적화: 변환 성공 + 용량이 줄어든 원본만 OS 30일 휴지통으로 보내는 확인창 */
    data class TrashOptimizedOriginals(val sender: IntentSender, val count: Int) : DeletePlan

    data object None : DeletePlan
}

/** 📚 1년 베스트 앨범 폴더 내보내기 진행/결과 상태 */
data class ExportState(
    val year: Int,
    /** 내보내기 종류 태그: "year-2024" / "pick-2024-500" */
    val tag: String = "",
    val total: Int = 0,
    val done: Int = 0,
    val copied: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val running: Boolean = true,
    val finished: Boolean = false,
    val folderLabel: String = "",
    val error: String? = null
)

data class UiState(
    val hasPermission: Boolean = false,
    val loadingGallery: Boolean = false,
    val allPhotos: List<GalleryPhoto> = emptyList(),
    val filteredPhotos: List<GalleryPhoto> = emptyList(),
    val mode: ShootMode = ShootMode.PERSON,
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val albumId: String? = null,
    val periodDays: Int = 0,
    /** 연도 필터 (null = 전체, 예: 2026) */
    val yearFilter: Int? = null,
    /** 🚫 정리 제외 폴더(bucketName) — 이 폴더의 사진은 추천·타임라인·삭제 대상에서 완전히 빠진다 */
    val excludedBuckets: Set<String> = emptySet(),
    val tab: HomeTab = HomeTab.MEMORY,
    val phase: Phase = Phase.NEEDS_SCAN,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val groups: List<PhotoGroupUi> = emptyList(),
    val analyzedCount: Int = 0,
    val keptIds: Set<Long> = emptySet(),
    /** ⭐ 즐겨찾기한 사진 id — 삭제 대상에서 자동 보호 */
    val favoriteIds: Set<Long> = emptySet(),
    /** 🔓 '비슷한 사진 아님(그룹 풀기)'으로 낱장 처리한 사진 id */
    val ungroupedIds: Set<Long> = emptySet(),
    /** 추억 추천 묶음 기준 (📍 시간·장소별 기본 / 📅 날짜별 / 📁 폴더별) — 🎯 정밀 모드에서 사용 */
    val groupBasis: GroupBasis = GroupBasis.TIME_PLACE,
    /** 🎈 v1.6.0 스마트 묶기 모드 (나들이·장소 세션 기본 / 정밀 중복·연사) */
    val groupingMode: GroupingMode = GroupingMode.OUTING,
    /** 🎈 v1.6.0 나들이 세션 강도 (느슨하게 하루/2시간 · 보통 1시간) */
    val outingStrength: OutingStrength = OutingStrength.RELAXED,
    /** 🎈 v1.6.0 세션당 추천 컷 수 선택 (자동 / 1장 / 3장 / 5장) */
    val pickPref: PickCountPref = PickCountPref.AUTO,
    /** 🎨 v1.7.0 장르별 가중치 프리셋 (자동 / 아기·인물 / 여행·풍경 / 행사·일상) */
    val photoGenre: PhotoGenre = PhotoGenre.AUTO,
    /** 🧠 v1.7.0 내 취향 학습 프로필 — 남김/정리 선택으로 누적된 5축 특성·보정 가중치 */
    val tasteProfile: TasteProfile = TasteProfile(),
    /** 📦 v1.8.0 빠진 사진 탭에서 선택한 사진 id (삭제 검토·보관·포함 대상) */
    val missingSelectedIds: Set<Long> = emptySet(),
    /** 📦 v1.8.0 빠진 사진 → '정리 대상에 포함' 수동 정리 큐 사진 id (SessionStore v5 저장) */
    val missingIncludedIds: Set<Long> = emptySet(),
    /** 🎬 v1.8.0 기기 내 동영상 목록 · 권한 · 정렬 상태 */
    val allVideos: List<GalleryVideo> = emptyList(),
    val hasVideoPermission: Boolean = false,
    val videosLoaded: Boolean = false,
    val videoSort: VideoSort = VideoSort.SIZE_DESC,
    val videoMinSize: VideoMinSize = VideoMinSize.ALL,
    val videoSelectedIds: Set<Long> = emptySet(),
    /** 사진 보기 크기 (1열 피드 / 2열 큰 카드 / 3열 모아보기) */
    val viewSize: ViewSize = ViewSize.TWO,
    /** 지금 필터된 사진 중 기기 내부 캐시(feature cache)에 특징이 있는 장수 */
    val cachedCount: Int = 0,
    /** 이번 분석에서 캐시로 즉시 복원한 장수 (AnalyzingCard·ScanCard 안내용) */
    val restoredCount: Int = 0,
    /** 날짜별 타임라인에서 삭제(정리) 대상으로 체크한 사진 id */
    val timelineSelectedIds: Set<Long> = emptySet(),
    val pendingPlan: DeletePlan? = null,
    val message: String? = null,
    /** 📚 연도 베스트 앨범 폴더 내보내기 상태 (다이얼로그 표시용) */
    val export: ExportState? = null,
    val showSelfCheck: Boolean = false,
    val selfCheck: List<SelfCheck.Result> = emptyList(),
    /** 👶 아기·가족 성장 프로필 (선택 입력 · 기기 로컬 저장) — v1.4.0 */
    val growth: GrowthProfile = GrowthProfile(),
    /** 💬 사진별 성장 메모·⭐ 중요 순간 (filesDir/photo_notes.json) — v1.4.0 */
    val notes: Map<Long, PhotoNote> = emptyMap(),
    /** 🕒 타임라인 묶기 단위 (일/월/연) — v1.4.0 */
    val timelineUnit: TimelineUnit = TimelineUnit.DAY,
    /** ↩ 스와이프 정리 모드 실행 취소 스택 — v1.4.0 */
    val swipeUndo: List<SwipeUndoEntry> = emptyList(),
    /** ♻️ OS 30일 휴지통에 들어 있는 사진 목록 — v1.5.0 (Android 11+) */
    val trashPhotos: List<TrashedPhoto> = emptyList(),
    val trashLoading: Boolean = false,
    val trashLoaded: Boolean = false,
    /** 📍 사진 위치 정보(ACCESS_MEDIA_LOCATION) 권한 허용 여부 — 선택 권한, 없어도 날짜·시간으로 동작 */
    val hasLocationPermission: Boolean = false,
    /** 📍 기존 캐시에 GPS 보강 중 여부 */
    val gpsEnriching: Boolean = false,
    /** 🗜 v1.8.2 JPG 용량 최적화 시트 상태 (null이면 닫힘) */
    val jpgOptimize: JpgOptimizeState? = null,
    /** 🛡 v1.8.4 검토를 마쳐 '남김'으로 보호한 사진 id (SessionStore v6 저장) — 캐시 재확인 때 다시 정리 대상으로 잡지 않는다 */
    val reviewedKeepIds: Set<Long> = emptySet(),
    /** 🛡 v1.8.5 유저가 명시적으로 '정리 대상'으로 둔 사진 id (SessionStore v6 선택 필드) — 추천 컷이어도 자동 보호 복구하지 않는다 */
    val explicitDropIds: Set<Long> = emptySet(),
    /** 🛡 v1.8.5 이번 캐시 재확인에서 자동 보호 복구한 추천 사진 수 (SummaryCard 안내 1줄) */
    val recoveredPickCount: Int = 0,
    /** 🗜 v1.8.4 JPG 최적화 원본을 30일 휴지통으로 보내기 설정 — 마지막으로 고른 값을 기억한다 (API 30+ 기본 ON) */
    val jpgTrashOriginals: Boolean = JpgOptimizeRules.defaultTrashOriginals(Build.VERSION.SDK_INT)
)

/** 🗜 v1.8.2 JPG 최적화 진입 방식 — ① 선택한 사진만 / ② 대용량 일괄 추천 */
enum class JpgOptimizeMode { SELECTED, BATCH }

/** 🗜 v1.8.2 JPG 용량 최적화 시트 상태 */
data class JpgOptimizeState(
    val mode: JpgOptimizeMode = JpgOptimizeMode.BATCH,
    val sourceLabel: String = "",
    /** SELECTED 모드: 시트가 다루는 사진 id (선택 해제한 사진도 목록에는 남는다) */
    val candidateIds: List<Long> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val filter: JpgBatchFilter = JpgBatchFilter.MB3,
    val protectFavorites: Boolean = true,
    val preset: JpgPreset = JpgPreset.KEEP85,
    /** false = 🛡️ 원본 유지 · 변환본 새로 저장 / true = ♻️ 원본을 OS 30일 휴지통으로 (v1.8.4: 마지막 설정 기억 · API 30+ 기본 ON) */
    val trashOriginals: Boolean = JpgOptimizeRules.defaultTrashOriginals(Build.VERSION.SDK_INT),
    val running: Boolean = false,
    val cancelRequested: Boolean = false,
    val total: Int = 0,
    val done: Int = 0,
    val savedBytes: Long = 0L,
    val converted: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val finished: Boolean = false,
    val cancelled: Boolean = false,
    val report: JpgOptimizeReport? = null,
    val trashRequested: Boolean = false,
    val trashCount: Int = 0,
    /** null = 확인창 대기/해당 없음 · true = 휴지통 이동 승인 · false = 사용자가 취소 */
    val trashApproved: Boolean? = null,
    val error: String? = null,
    /** 🔎 v1.8.4 이미 최적화된 원본 찾기 — 짝지어진 변환본·원본 목록 */
    val alreadyPairs: List<OptimizedOriginalPair> = emptyList(),
    /** 확인 목록에서 휴지통으로 보낼 원본 id (선택 해제 가능) */
    val alreadySelectedIds: Set<Long> = emptySet(),
    /** 확인 목록 화면 표시 여부 */
    val showAlreadyTrash: Boolean = false
)

class PhotoCleanerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GalleryRepository(application)
    private val analyzer = PhotoAnalyzer(application)
    private val featureStore = FeatureCacheStore(application)
    private val sessionStore = SessionStore(application)
    private val growthStore = GrowthProfileStore(application)
    private val notesStore = PhotoNotesStore(application)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** 한 번 분석한 사진의 특징은 세션 동안 캐시해 모드/민감도 변경·재실행 시 재사용한다 */
    private val cacheLock = Any()
    private val featureCache = HashMap<Long, PhotoFeatures>()
    /** id → 분석 당시의 DATE_MODIFIED(밀리초). 이 값이 같아야 캐시를 유효하다고 본다 */
    private val featureStamp = HashMap<Long, Long>()
    private var cacheDiskLoaded = false

    private var loadJob: Job? = null
    private var analysisJob: Job? = null
    private var regroupJob: Job? = null
    private var loadAttempted = false

    // ── 이어하기 상태 ───────────────────────────────────────────────────
    private var sessionReady = false
    private var keptCustomized = false
    /** 🛡 v1.8.5 직전 regroup 결과의 keptIds — 새로 복구된 추천 사진 수를 세는 기준선 */
    private var baselineKept: Set<Long> = emptySet()
    private var analysisInProgress = false
    private var analysisDone = false
    private val saveExecutor = Executors.newSingleThreadExecutor()

    private enum class DeleteChannel { NONE, SYSTEM, LEGACY, RESTORE, JPG_TRASH }
    enum class DeleteOrigin { MEMORY, TIMELINE, MISSING, VIDEO }
    /** ♻️ JPG 최적화 원본 휴지통 확인창을 기다리는 id · Android 9 이하 쓰기 권한 대기 여부 */
    private var jpgTrashIds: List<Long> = emptyList()
    /** 🔎 v1.8.4 이 휴지통 요청이 '이미 최적화된 원본 찾기'에서 온 것인지 */
    private var jpgTrashIsAlready = false
    private var pendingJpgStart = false
    private var jpgJob: Job? = null
    private var deleteChannel = DeleteChannel.NONE
    private var deleteUsesTrash = false
    /** 🎬 v1.8.0 이번 삭제 요청이 동영상인지 (allVideos 에서 찾고 allVideos 에서 지운다) */
    private var deleteIsVideo = false
    private var pendingSystemIds: List<Long> = emptyList()
    private val legacyQueue = ArrayDeque<Long>()
    private val legacyDeleted = ArrayList<Long>()
    /** ♻️ 복원 확인창을 기다리는 휴지통 사진 id 목록 (v1.5.0) */
    private var restoreIds: List<Long> = emptyList()
    /** 📍 GPS 읽기를 이미 시도한 사진 id (실패한 사진을 매번 다시 읽지 않기 위함) */
    private val gpsTried = HashSet<Long>()
    private var gpsEnrichJob: Job? = null
    private var loadVideosJob: Job? = null

    init {
        val profile = runCatching { growthStore.load() }.getOrDefault(GrowthProfile())
        val notes = runCatching { notesStore.load() }.getOrDefault(emptyMap())
        val saved = runCatching { sessionStore.load() }.getOrNull()
        val locGranted = hasLocationPermission(application)
        val videoGranted = hasVideoPermission(application)
        if (saved != null) {
            keptCustomized = saved.keptCustomized
            analysisInProgress = saved.analysisInProgress
            analysisDone = saved.analysisDone
            // 🛡 v1.8.5 — 이전에 저장된 남김(keptIds)을 기준선으로 잡아 두면 캐시 재확인 때 복구된 추천 사진 수를 셀 수 있다
            baselineKept = saved.keptIds.toSet()
            val favorites = saved.favoriteIds.toSet()
            val savedReviewed = saved.reviewedKeepIds.toSet()
            // 🛡 v1.8.5 — v1.8.3 이하(v<6)는 검토 완료 보호 집합이 없어 keptIds가 유일한 '남김' 기록이다 → reviewedKeepIds로 합쳐 보존
            // v6(v1.8.4)은 reviewedKeepIds 가 이미 완전하므로 keptIds(추천 컷 포함·오염 가능)를 기준으로 새로 계산한다.
            val validReviewed = if (saved.version < 6) savedReviewed + saved.keptIds.toSet() else savedReviewed
            val savedDrops = saved.explicitDropIds.toSet() - favorites
            // v1.5.0 — v1.4.1 이전 세션(v<2)에 저장된 기본값 'date'는 새 기본값 'place_time'으로 한 번만 이전한다
            val savedBasis = GroupBasis.fromKey(saved.groupBasis).let { b ->
                if (saved.version < 2 && b == GroupBasis.DATE) GroupBasis.TIME_PLACE else b
            }
            _state.value = UiState(
                mode = ShootMode.fromKey(saved.mode),
                sensitivity = Sensitivity.fromKey(saved.sensitivity),
                albumId = saved.albumId,
                periodDays = saved.periodDays,
                yearFilter = saved.yearFilter.takeIf { it > 0 },
                excludedBuckets = saved.excludedBuckets.toSet(),
                tab = HomeTab.fromKey(saved.tab),
                timelineSelectedIds = saved.timelineSelectedIds.filterTo(HashSet()) { it !in favorites },
                favoriteIds = favorites,
                ungroupedIds = saved.ungroupedIds.toSet(),
                groupBasis = savedBasis,
                groupingMode = GroupingMode.fromKey(saved.groupingMode),
                outingStrength = OutingStrength.fromKey(saved.outingStrength),
                pickPref = PickCountPref.fromKey(saved.pickPref),
                photoGenre = PhotoGenre.fromKey(saved.photoGenre),
                tasteProfile = saved.tasteProfile,
                missingIncludedIds = saved.manualQueueIds.toSet(),
                videoSort = VideoSort.fromKey(saved.videoSort),
                videoMinSize = VideoMinSize.fromKey(saved.videoMinSize),
                viewSize = ViewSize.fromKey(saved.viewSize),
                timelineUnit = TimelineUnit.fromKey(saved.timelineUnit),
                reviewedKeepIds = validReviewed,
                explicitDropIds = savedDrops,
                jpgTrashOriginals = JpgOptimizeRules.resolveTrashOriginals(saved.jpgTrashOriginals, Build.VERSION.SDK_INT),
                growth = profile,
                notes = notes,
                hasLocationPermission = locGranted,
                hasVideoPermission = videoGranted
            )
        } else {
            _state.value = UiState(growth = profile, notes = notes, hasLocationPermission = locGranted, hasVideoPermission = videoGranted)
        }
        sessionReady = true
    }

    // ── 내부 캐시 도우미 ────────────────────────────────────────────────

    /** id + dateModifiedMs 가 모두 일치하는 캐시 특징만 돌려준다 */
    private fun cachedFeatureOf(photo: GalleryPhoto): PhotoFeatures? = synchronized(cacheLock) {
        if (featureStamp[photo.id] == photo.dateModifiedMs) featureCache[photo.id] else null
    }

    private fun putCache(photo: GalleryPhoto, features: PhotoFeatures) {
        synchronized(cacheLock) {
            featureCache[photo.id] = features
            featureStamp[photo.id] = photo.dateModifiedMs
        }
    }

    private fun countCached(photos: List<GalleryPhoto>): Int = synchronized(cacheLock) {
        var n = 0
        for (p in photos) if (featureStamp[p.id] == p.dateModifiedMs && featureCache.containsKey(p.id)) n++
        n
    }

    private fun collectFeatures(photos: List<GalleryPhoto>): Map<Long, PhotoFeatures> {
        val out = HashMap<Long, PhotoFeatures>(photos.size)
        synchronized(cacheLock) {
            for (p in photos) {
                if (featureStamp[p.id] == p.dateModifiedMs) featureCache[p.id]?.let { out[p.id] = it }
            }
        }
        return out
    }

    /**
     * 첫 갤러리 로딩 때 filesDir 의 특징 캐시를 메모리에 올리고,
     * 지금 갤러리에 없는 사진·수정된 사진(id 또는 dateModifiedMs 불일치)의 캐시는 버린 뒤 다시 쓴다.
     */
    private fun syncFeatureCacheWithDisk(photos: List<GalleryPhoto>) {
        if (!cacheDiskLoaded) {
            val entries = runCatching { featureStore.load() }.getOrDefault(emptyMap())
            synchronized(cacheLock) {
                for ((id, e) in entries) {
                    if (!featureCache.containsKey(id)) {
                        featureCache[id] = e.features
                        featureStamp[id] = e.modifiedMs
                    }
                }
            }
            cacheDiskLoaded = true
        }
        val stampById = HashMap<Long, Long>(photos.size * 2)
        for (p in photos) stampById[p.id] = p.dateModifiedMs
        val valid = ArrayList<CachedFeature>(photos.size)
        synchronized(cacheLock) {
            val iter = featureCache.keys.iterator()
            while (iter.hasNext()) {
                val id = iter.next()
                val expected = stampById[id]
                if (expected == null || featureStamp[id] != expected) {
                    iter.remove()
                    featureStamp.remove(id)
                } else {
                    val f = featureCache[id]
                    if (f != null) valid.add(CachedFeature(id, expected, f))
                }
            }
        }
        runCatching { featureStore.rewrite(valid) }
    }

    // ── 세션 저장/복원 ──────────────────────────────────────────────────

    private fun snapshotSession(): PersistedSession {
        val st = _state.value
        return PersistedSession(
            tab = st.tab.name,
            mode = st.mode.key,
            sensitivity = st.sensitivity.key,
            albumId = st.albumId,
            periodDays = st.periodDays,
            keptIds = st.keptIds.toList(),
            keptCustomized = keptCustomized,
            timelineSelectedIds = st.timelineSelectedIds.toList(),
            analysisInProgress = analysisInProgress,
            analysisDone = analysisDone,
            favoriteIds = st.favoriteIds.toList(),
            ungroupedIds = st.ungroupedIds.toList(),
            groupBasis = st.groupBasis.key,
            viewSize = st.viewSize.key,
            yearFilter = st.yearFilter ?: 0,
            excludedBuckets = st.excludedBuckets.toList(),
            timelineUnit = st.timelineUnit.key,
            groupingMode = st.groupingMode.key,
            outingStrength = st.outingStrength.key,
            pickPref = st.pickPref.key,
            photoGenre = st.photoGenre.key,
            tasteProfile = st.tasteProfile,
            manualQueueIds = st.missingIncludedIds.toList(),
            videoSort = st.videoSort.key,
            videoMinSize = st.videoMinSize.key,
            reviewedKeepIds = st.reviewedKeepIds.toList(),
            explicitDropIds = st.explicitDropIds.toList(),
            jpgTrashOriginals = st.jpgTrashOriginals
        )
    }

    /** 마지막 화면 상태(탭·모드·민감도·수동 선택·즐겨찾기·분석 진행 여부)를 내부 저장소에 남긴다 */
    fun persistSession() {
        if (!sessionReady) return
        val snap = snapshotSession()
        runCatching { saveExecutor.execute { runCatching { sessionStore.save(snap) } } }
    }

    // ── 권한 · 갤러리 로딩 ──────────────────────────────────────────────

    fun syncPermission() {
        val granted = hasMediaPermission(getApplication())
        val locGranted = hasLocationPermission(getApplication())
        val videoGranted = hasVideoPermission(getApplication())
        val st = _state.value
        if (locGranted != st.hasLocationPermission) {
            _state.update { it.copy(hasLocationPermission = locGranted) }
            if (locGranted) enrichGpsIfPermitted()
        }
        // 🎬 v1.8.0 동영상 권한 — 허용돼 있으면 앱을 열 때마다 목록을 백그라운드로 갱신한다
        if (videoGranted != st.hasVideoPermission) {
            _state.update { it.copy(hasVideoPermission = videoGranted) }
        }
        if (granted && videoGranted && _state.value.allVideos.isEmpty() && !_state.value.videosLoaded) {
            loadVideos()
        }
        if (granted) {
            if (!st.hasPermission) {
                _state.update { it.copy(hasPermission = true) }
                loadGallery()
            } else if (st.allPhotos.isEmpty() && !st.loadingGallery && !loadAttempted) {
                loadGallery()
            }
        } else if (st.hasPermission) {
            analysisJob?.cancel()
            regroupJob?.cancel()
            gpsEnrichJob?.cancel()
            _state.update { it.copy(hasPermission = false) }
        }
    }

    fun onPermissionGranted() {
        loadAttempted = false
        syncPermission()
    }

    /** 📍 선택 위치 권한(ACCESS_MEDIA_LOCATION) 결과 — 거부되어도 앱은 날짜·시간만으로 정상 동작한다 */
    fun onLocationPermissionResult(granted: Boolean) {
        _state.update { it.copy(hasLocationPermission = granted && hasLocationPermission(getApplication())) }
        if (granted) {
            setMessage("📍 위치 정보 권한을 허용했어요. 사진 속 촬영 위치로 장소별 묶음을 만들어요(기기 안에서만).")
            enrichGpsIfPermitted()
        } else {
            setMessage("📍 위치 권한을 허용하지 않아도 날짜·시간 기준으로 정상 동작해요.")
        }
    }

    fun onPermissionDenied() {
        _state.update { it.copy(hasPermission = false) }
    }

    fun loadGallery() {
        if (loadJob?.isActive == true) return
        loadAttempted = true
        analysisJob?.cancel()
        regroupJob?.cancel()
        // 🛡 v1.8.5 새로고침 전 결과 화면에 남김 사진이 있었다면 기준선으로 잡아 둔다 (keptIds는 regroup이 선정 불변식으로 다시 계산)
        if (_state.value.keptIds.isNotEmpty()) baselineKept = _state.value.keptIds
        _state.update { it.copy(loadingGallery = true) }
        loadJob = viewModelScope.launch {
            val photos = withContext(Dispatchers.IO) { repository.loadAllImages() }
            withContext(Dispatchers.IO) { syncFeatureCacheWithDisk(photos) }
            val validIds = photos.mapTo(HashSet()) { it.id }
            var filteredNow: List<GalleryPhoto> = emptyList()
            var cachedNow = 0
            _state.update { st ->
                val album = st.albumId?.takeIf { id -> photos.any { it.bucketId == id } }
                val year = st.yearFilter?.takeIf { y -> photos.any { YearAlbumExporter.yearOf(it.dateTakenMs) == y } }
                val filtered = applyFilter(photos, album, st.periodDays, year, st.excludedBuckets)
                val cached = countCached(filtered)
                filteredNow = filtered
                cachedNow = cached
                val favorites = st.favoriteIds.filterTo(HashSet()) { it in validIds }
                st.copy(
                    loadingGallery = false,
                    allPhotos = photos,
                    filteredPhotos = filtered,
                    albumId = album,
                    yearFilter = year,
                    phase = Phase.NEEDS_SCAN,
                    groups = emptyList(),
                    keptIds = emptySet(),
                    analyzedCount = 0,
                    progressDone = 0,
                    progressTotal = 0,
                    restoredCount = 0,
                    cachedCount = cached,
                    favoriteIds = favorites,
                    reviewedKeepIds = st.reviewedKeepIds.filterTo(HashSet()) { it in validIds },
                    explicitDropIds = st.explicitDropIds.filterTo(HashSet()) { it in validIds },
                    recoveredPickCount = 0,
                    ungroupedIds = st.ungroupedIds.filterTo(HashSet()) { it in validIds },
                    timelineSelectedIds = st.timelineSelectedIds.filterTo(HashSet()) { it in validIds && it !in favorites },
                    missingSelectedIds = st.missingSelectedIds.filterTo(HashSet()) { it in validIds && it !in favorites },
                    missingIncludedIds = st.missingIncludedIds.filterTo(HashSet()) { it in validIds },
                    swipeUndo = emptyList()
                )
            }
            onGalleryLoaded(filteredNow, cachedNow)
            // ♻️ 휴지통 장수 표시·복원 목록을 백그라운드로 갱신한다 (Android 11+)
            loadTrash()
        }
    }

    /**
     * 갤러리 로딩 직후 이어하기 판단.
     * 1) 필터된 사진 전부가 캐시에 있으면 → 재분석 없이 즉시 결과 복원(regroup)
     * 2) 앱을 나가서 중단된 분석이 있으면 → 남은 사진만 이어서 자동 분석
     * 3) 그 외 → 캐시가 있으면 ScanCard 에 "캐시 N장 복원 · 남은 M장 이어서 분석" 안내
     */
    private fun onGalleryLoaded(photos: List<GalleryPhoto>, cached: Int) {
        if (photos.isEmpty()) {
            persistSession()
            return
        }
        val missing = (photos.size - cached).coerceAtLeast(0)
        when {
            missing == 0 -> {
                _state.update {
                    it.copy(
                        phase = Phase.ANALYZING,
                        progressDone = cached,
                        progressTotal = photos.size,
                        restoredCount = cached
                    )
                }
                persistSession()
                regroup()
            }

            analysisInProgress -> startAnalysis()

            else -> persistSession()
        }
    }

    // ── 필터 · 모드 · 탭 · 보기 방식 ──────────────────────────────────────

    private fun applyFilter(
        photos: List<GalleryPhoto>,
        albumId: String?,
        periodDays: Int,
        yearFilter: Int? = null,
        excludedBuckets: Set<String> = emptySet()
    ): List<GalleryPhoto> {
        val cutoff = if (periodDays > 0) System.currentTimeMillis() - periodDays * 86_400_000L else 0L
        val byYear = YearAlbumExporter.filterByYear(photos, yearFilter)
        return byYear.filter { p ->
            p.bucketName !in excludedBuckets &&
                (albumId == null || p.bucketId == albumId) &&
                (cutoff == 0L || p.dateTakenMs >= cutoff)
        }
    }

    fun setTab(tab: HomeTab) {
        if (_state.value.tab == tab) return
        _state.update { it.copy(tab = tab) }
        persistSession()
    }

    fun setGroupBasis(basis: GroupBasis) {
        if (_state.value.groupBasis == basis) return
        _state.update { it.copy(groupBasis = basis) }
        persistSession()
        // 📍 시간·장소별은 세션 안에서만 묶으므로 기준이 바뀌면 다시 묶는다
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    /** 🎈 v1.6.0 묶기 모드 전환 (나들이·장소 세션 ↔ 정밀 중복·연사) — 캐시로 즉시 재그룹핑 */
    fun setGroupingMode(mode: GroupingMode) {
        if (_state.value.groupingMode == mode) return
        _state.update { it.copy(groupingMode = mode, ungroupedIds = emptySet()) }
        resetCustomKeptForRegroup()
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    /** 🎈 v1.6.0 나들이 세션 강도 선택 (느슨하게 하루/2시간 ↔ 보통 1시간) — 정밀이면 나들이 모드로 전환 */
    fun setOutingStrength(strength: OutingStrength) {
        val st = _state.value
        if (st.groupingMode == GroupingMode.OUTING && st.outingStrength == strength) return
        _state.update { it.copy(groupingMode = GroupingMode.OUTING, outingStrength = strength, ungroupedIds = emptySet()) }
        resetCustomKeptForRegroup()
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    /** 🎈 v1.6.0 세션당 추천 컷 수 선택 (자동 / 1장 / 3장 / 5장) — 캐시로 즉시 재그룹핑 */
    fun setPickPref(pref: PickCountPref) {
        if (_state.value.pickPref == pref) return
        _state.update { it.copy(pickPref = pref) }
        resetCustomKeptForRegroup()
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    /** 🎨 v1.7.0 장르 프리셋 전환 — 재스캔 없이 캐시 특징으로 즉시 재점수화·재추천한다 */
    fun setPhotoGenre(genre: PhotoGenre) {
        if (_state.value.photoGenre == genre) return
        _state.update { it.copy(photoGenre = genre) }
        resetCustomKeptForRegroup()
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    /** 🧠 v1.7.0 내 취향 학습 초기화 — 누적된 선택·가중치를 모두 지운다 */
    fun resetTaste() {
        if (_state.value.tasteProfile == TasteProfile()) return
        _state.update { it.copy(tasteProfile = TasteLearner.reset()) }
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
        setMessage("🧠 내 취향 학습을 초기화했어요.")
    }

    /** 선택한 사진들의 5축 특성을 취향 프로필에 누적한다 (특징 캐시가 있는 사진만) */
    private fun recordTaste(ids: Collection<Long>, kept: Boolean) {
        if (ids.isEmpty()) return
        val byId = _state.value.allPhotos.associateBy { it.id }
        var profile = _state.value.tasteProfile
        var changed = false
        for (id in ids.distinct()) {
            val p = byId[id] ?: continue
            val f = cachedFeatureOf(p) ?: continue
            profile = TasteLearner.record(profile, f, kept)
            changed = true
        }
        if (changed) {
            _state.update { it.copy(tasteProfile = profile) }
            persistSession()
        }
    }

    /** 묶기 모드·강도·추천 개수가 바뀌면 사용자가 직접 바꿔 둔 남김을 새 추천으로 다시 계산한다 (⭐ 즐겨찾기·🛡 검토 완료 보호는 항상 보호) */
    private fun resetCustomKeptForRegroup() {
        keptCustomized = false
        analysisDone = false
        baselineKept = emptySet()
        // v1.8.5 — 미검토 사진·명시적 해제 기록은 새 추천으로 다시 계산하되 reviewedKeepIds·즐겨찾기는 남긴다
        _state.update { st ->
            st.copy(
                keptIds = ReviewHistoryRules.keptForRecompute(st.keptIds, st.reviewedKeepIds, st.favoriteIds),
                explicitDropIds = emptySet(),
                recoveredPickCount = 0
            )
        }
    }

    /** 🛡 v1.8.4 과거 보호 해제(전체 다시 보기) — reviewedKeepIds 를 비우고 새 추천으로 다시 계산한다 (⭐ 즐겨찾기는 그대로 보호) */
    fun releaseReviewedKeeps() {
        val count = _state.value.reviewedKeepIds.size + _state.value.explicitDropIds.size
        if (count == 0) return
        keptCustomized = false
        analysisDone = false
        baselineKept = emptySet()
        _state.update { st ->
            st.copy(
                keptIds = st.keptIds.filterTo(HashSet()) { it in st.favoriteIds },
                reviewedKeepIds = emptySet(),
                explicitDropIds = emptySet(),
                recoveredPickCount = 0
            )
        }
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
        setMessage("🛡 과거 보호 ${count}장을 해제했어요. 사진을 다시 추천으로 계산해요(⭐ 즐겨찾기는 그대로 보호).")
    }

    fun setViewSize(size: ViewSize) {
        if (_state.value.viewSize == size) return
        _state.update { it.copy(viewSize = size) }
        persistSession()
    }

    /** 🕒 타임라인 묶기 단위 (일/월/연) — v1.4.0 */
    fun setTimelineUnit(unit: TimelineUnit) {
        if (_state.value.timelineUnit == unit) return
        _state.update { it.copy(timelineUnit = unit) }
        persistSession()
    }

    /** 👶 성장 프로필(애칭·생일) 저장 — SharedPreferences 로컬 저장, 비워 두면 미설정 */
    fun updateProfile(nickname: String, birthday: String?) {
        val cleanNick = nickname.trim().take(24).ifEmpty { GrowthProfile.DEFAULT_NICKNAME }
        val cleanBirthday = Growth.parseDate(birthday)?.toString()
        val profile = GrowthProfile(nickname = cleanNick, birthday = cleanBirthday)
        runCatching { growthStore.save(profile) }
        _state.update { it.copy(growth = profile) }
        setMessage(
            if (cleanBirthday == null) "프로필을 저장했어요. 생일을 입력하면 월령 배지가 보여요."
            else "👶 ${profile.displayName} 프로필을 저장했어요."
        )
    }

    /** 💬 사진 상세 뷰어의 짧은 성장 메모 저장 (filesDir/photo_notes.json) */
    fun setNote(photoId: Long, memo: String) {
        val clean = memo.trim().take(PhotoNotesStore.MAX_MEMO_LENGTH)
        _state.update { cur ->
            val prev = cur.notes[photoId] ?: PhotoNote.EMPTY
            val next = prev.copy(memo = clean)
            val map = cur.notes.toMutableMap()
            if (next.isEmpty) map.remove(photoId) else map[photoId] = next
            cur.copy(notes = map)
        }
        saveNotesAsync()
    }

    /** ⭐ 사진 상세 뷰어의 '중요 순간' 배지 토글 */
    fun toggleImportant(photoId: Long) {
        var nowImportant = false
        _state.update { cur ->
            val prev = cur.notes[photoId] ?: PhotoNote.EMPTY
            val next = prev.copy(important = !prev.important)
            nowImportant = next.important
            val map = cur.notes.toMutableMap()
            if (next.isEmpty) map.remove(photoId) else map[photoId] = next
            cur.copy(notes = map)
        }
        saveNotesAsync()
        setMessage(if (nowImportant) "⭐ 중요 순간으로 표시했어요." else "중요 순간 표시를 해제했어요.")
    }

    private fun saveNotesAsync() {
        val snap = _state.value.notes
        runCatching { saveExecutor.execute { runCatching { notesStore.save(snap) } } }
    }

    fun setMode(mode: ShootMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
        resetCustomKeptForRegroup()
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    fun setSensitivity(sensitivity: Sensitivity) {
        if (_state.value.sensitivity == sensitivity) return
        _state.update { it.copy(sensitivity = sensitivity) }
        resetCustomKeptForRegroup()
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    fun setAlbum(albumId: String?) {
        if (_state.value.albumId == albumId) return
        resetForFilter { st ->
            val filtered = applyFilter(st.allPhotos, albumId, st.periodDays, st.yearFilter, st.excludedBuckets)
            st.copy(albumId = albumId, filteredPhotos = filtered)
        }
    }

    fun setPeriodDays(days: Int) {
        if (_state.value.periodDays == days) return
        resetForFilter { st ->
            val filtered = applyFilter(st.allPhotos, st.albumId, days, st.yearFilter, st.excludedBuckets)
            st.copy(periodDays = days, filteredPhotos = filtered)
        }
    }

    /** 연도(1년) 단위 필터 — null이면 전체 */
    fun setYearFilter(year: Int?) {
        if (_state.value.yearFilter == year) return
        resetForFilter { st ->
            val filtered = applyFilter(st.allPhotos, st.albumId, st.periodDays, year, st.excludedBuckets)
            st.copy(yearFilter = year, filteredPhotos = filtered)
        }
    }

    /** 🚫 정리 제외 폴더 지정 — 제외한 폴더 사진은 추천·타임라인·500장 앨범·삭제 후보에서 완전히 빠진다 */
    fun setExcludedBuckets(buckets: Set<String>) {
        if (_state.value.excludedBuckets == buckets) return
        resetForFilter { st ->
            val filtered = applyFilter(st.allPhotos, st.albumId, st.periodDays, st.yearFilter, buckets)
            st.copy(excludedBuckets = buckets, filteredPhotos = filtered)
        }
        setMessage(
            if (buckets.isEmpty()) "🚫 폴더 제외를 모두 해제했어요."
            else "🚫 제외 폴더 ${buckets.size}개 — 이 폴더 사진은 정리·삭제 대상에서 빠져요."
        )
    }

    private fun resetForFilter(transform: (UiState) -> UiState) {
        analysisJob?.cancel()
        regroupJob?.cancel()
        analysisInProgress = false
        analysisDone = false
        // v1.8.5 — 필터를 바꿔도 reviewedKeepIds·explicitDropIds 는 그대로이고 keptIds 는 regroup이 선정 불변식으로 다시 계산한다
        if (_state.value.keptIds.isNotEmpty()) baselineKept = _state.value.keptIds
        var filteredAfter: List<GalleryPhoto> = emptyList()
        var cachedAfter = 0
        _state.update { st ->
            val next = transform(st)
            val cached = countCached(next.filteredPhotos)
            filteredAfter = next.filteredPhotos
            cachedAfter = cached
            next.copy(
                phase = Phase.NEEDS_SCAN,
                groups = emptyList(),
                analyzedCount = 0,
                progressDone = 0,
                progressTotal = 0,
                restoredCount = 0,
                cachedCount = cached,
                timelineSelectedIds = emptySet(),
                missingSelectedIds = emptySet(),
                swipeUndo = emptyList(),
                recoveredPickCount = 0
            )
        }
        persistSession()
        // 연도·앨범을 바꿨을 때 그 사진들이 전부 캐시에 있으면 버튼 없이 바로 결과를 복원한다
        onGalleryLoaded(filteredAfter, cachedAfter)
    }

    // ── 분석 ──────────────────────────────────────────────────────────

    fun startAnalysis() {
        val st = _state.value
        val photos = st.filteredPhotos
        if (photos.isEmpty()) {
            setMessage("분석할 사진이 없습니다.")
            return
        }
        analysisJob?.cancel()
        regroupJob?.cancel()
        val alreadyCached = countCached(photos)
        _state.update {
            it.copy(
                phase = Phase.ANALYZING,
                progressDone = alreadyCached,
                progressTotal = photos.size,
                restoredCount = alreadyCached,
                groups = emptyList(),
                keptIds = emptySet(),
                recoveredPickCount = 0,
                analyzedCount = 0
            )
        }
        analysisInProgress = true
        analysisDone = false
        persistSession()

        analysisJob = viewModelScope.launch {
            // 분석 중 20장마다(그리고 완료·중단 시) 캐시 파일에 덧붙여 저장할 묶음
            val toSave: MutableList<CachedFeature> = Collections.synchronizedList(ArrayList())

            suspend fun flushPending() {
                val batch = synchronized(toSave) {
                    val copy = toSave.toList()
                    toSave.clear()
                    copy
                }
                if (batch.isNotEmpty()) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching { featureStore.append(batch) }
                    }
                }
            }

            try {
                val missing = photos.filter { cachedFeatureOf(it) == null }
                val counter = AtomicInteger(alreadyCached)
                val sinceSave = AtomicInteger(0)
                val step = max(1, photos.size / 100)
                coroutineScope {
                    val permits = Semaphore(ANALYSIS_PARALLELISM)
                    missing.map { photo ->
                        async(Dispatchers.Default) {
                            permits.withPermit {
                                val f = try {
                                    analyzer.analyze(photo.uri)
                                } catch (t: Throwable) {
                                    null
                                }
                                if (f != null) {
                                    putCache(photo, f)
                                    toSave.add(CachedFeature(photo.id, photo.dateModifiedMs, f))
                                    if (sinceSave.incrementAndGet() % CACHE_SAVE_EVERY == 0) flushPending()
                                }
                                val done = counter.incrementAndGet()
                                if (done % step == 0 || done == photos.size) {
                                    _state.update { s ->
                                        if (s.phase == Phase.ANALYZING) s.copy(progressDone = done) else s
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                flushPending()
                if (!isActive) return@launch
                _state.update { it.copy(progressDone = photos.size) }
                regroup()
            } catch (ce: CancellationException) {
                flushPending()
                throw ce
            } catch (t: Throwable) {
                flushPending()
                analysisInProgress = false
                _state.update {
                    it.copy(
                        phase = Phase.NEEDS_SCAN,
                        restoredCount = 0,
                        cachedCount = countCached(it.filteredPhotos),
                        message = "분석 중 오류가 났어요: ${t.message ?: "알 수 없는 오류"}"
                    )
                }
                persistSession()
            }
        }
    }

    private data class GroupComputation(
        val groups: List<PhotoGroupUi>,
        val keptIds: Set<Long>,
        val count: Int
    )

    private data class SessionTag(val key: String, val title: String)

    private fun scoredOf(
        cp: ClusteredPhoto<GalleryPhoto>,
        mode: ShootMode,
        taste: TasteProfile,
        genre: PhotoGenre
    ): ScoredPhoto =
        ScoredPhoto(
            photo = cp.item,
            features = cp.features,
            score = PhotoScoring.score(cp.features, mode),
            // 🧠 취향 학습 + 🎨 장르 가중치가 반영된 추천 점수 (나들이·정밀 모드 공통)
            memorable = PhotoScoring.outingPickScore(cp.features, taste, genre),
            mode = mode
        )

    private fun singleGroupOf(
        cp: ClusteredPhoto<GalleryPhoto>,
        mode: ShootMode,
        taste: TasteProfile,
        genre: PhotoGenre
    ): PhotoGroupUi {
        val sp = scoredOf(cp, mode, taste, genre)
        return PhotoGroupUi(listOf(sp), PhotoScoring.sharp(cp.features, mode))
    }

    private fun computeGroups(
        photos: List<GalleryPhoto>,
        mode: ShootMode,
        sens: Sensitivity,
        features: Map<Long, PhotoFeatures>,
        favorites: Set<Long>,
        ungrouped: Set<Long>,
        basis: GroupBasis = GroupBasis.TIME_PLACE,
        groupingMode: GroupingMode = GroupingMode.OUTING,
        outingStrength: OutingStrength = OutingStrength.RELAXED,
        pickPref: PickCountPref = PickCountPref.AUTO,
        taste: TasteProfile = TasteProfile(),
        genre: PhotoGenre = PhotoGenre.AUTO,
        reviewedKeep: Set<Long> = emptySet()
    ): GroupComputation {
        val items = ArrayList<ClusteredPhoto<GalleryPhoto>>(photos.size)
        for (p in photos) {
            // 🛡 v1.8.4 변환본(Pictures/최적화_JPG)은 원본과 같은 날짜·장소라도 정리 대상 그룹에서 자동 제외
            if (JpgOptimizeRules.isOptimizedCopy(p)) continue
            val f = features[p.id] ?: continue
            // v1.4.1 — 가로/세로 방향 게이트용으로 원본 width/height도 넘긴다
            items.add(ClusteredPhoto(p, p.dateTakenMs, f, p.width, p.height))
        }
        val scoreOrder = compareByDescending<ScoredPhoto> { it.memorable }
            .thenByDescending { it.score }
            .thenBy { it.photo.id }

        // ── 🎈 v1.6.0 나들이·장소 세션 모드 (기본) ────────────────────────────────
        // 같은 날짜·시간·장소 세션을 하나의 '나들이 묶음'으로 만들고, 그 안에서
        // 밝고·선명하고·귀엽게 나온 베스트 컷을 여러 장 추천(남김), 나머지는 정리 후보로 둔다.
        if (groupingMode == GroupingMode.OUTING) {
            val sessions = OutingSessions.group(
                items = items,
                timeOf = { it.timeMs },
                latOf = { it.features.lat },
                lonOf = { it.features.lon },
                strength = outingStrength
            )
            val groups = ArrayList<PhotoGroupUi>()
            val kept = HashSet<Long>()
            for (s in sessions) {
                // 🔓 그룹 풀기로 표시된 사진은 세션에서 빼 낱장 컷으로
                val active = ArrayList<ClusteredPhoto<GalleryPhoto>>(s.items.size)
                for (cp in s.items) {
                    if (cp.item.id in ungrouped) groups.add(singleGroupOf(cp, mode, taste, genre))
                    else active.add(cp)
                }
                // 최소 4장 미만 세션은 추천·정리 대상이 아닌 낱장 컷
                if (active.size < OutingSessions.MIN_SESSION_PHOTOS) {
                    for (cp in active) groups.add(singleGroupOf(cp, mode, taste, genre))
                    continue
                }
                val k = OutingSessions.pickCount(pickPref, active.size)
                val cands = active.map { cp ->
                    OutingPicker.Candidate(
                        item = cp.item.id,
                        timeMs = cp.timeMs,
                        score = PhotoScoring.outingPickScore(cp.features, taste, genre),
                        dHash = cp.features.dHash,
                        colorGrid = cp.features.colorGrid
                    )
                }
                val pickIds = OutingPicker.pick(cands, k, genre.timeSpread).mapTo(HashSet()) { cands[it].item }
                val scored = active.map { cp -> scoredOf(cp, mode, taste, genre) }
                val picks = scored.filter { it.photo.id in pickIds }.sortedWith(scoreOrder)
                val rest = scored.filter { it.photo.id !in pickIds }.sortedWith(scoreOrder)
                kept.addAll(pickIds)
                // 🛡 v1.8.4 이미 검토해서 남긴 사진은 이 세션에서 다시 정리 후보가 되지 않는다
                for (sp in scored) if (sp.photo.id in reviewedKeep) kept.add(sp.photo.id)
                groups.add(
                    PhotoGroupUi(
                        photos = picks + rest,
                        bestSharp = scored.maxOf { PhotoScoring.sharp(it.features, mode) },
                        sessionKey = s.key,
                        sessionTitle = s.title,
                        recommendedCount = picks.size.coerceAtLeast(1),
                        isOutingSession = true
                    )
                )
            }
            for (g in groups) for (sp in g.photos) if (sp.photo.id in favorites) kept.add(sp.photo.id)
            val multi = groups.filter { it.photos.size > 1 }
                .sortedByDescending { g -> g.photos.maxOf { it.photo.dateTakenMs } }
            val singles = groups.filter { it.photos.size == 1 }
                .sortedByDescending { g -> g.photos[0].photo.dateTakenMs }
            return GroupComputation(multi + singles, kept, items.size)
        }

        // ── 🎯 v1.4.1/v1.5.0 정밀 중복·연사 모드 (4중 게이트) ────────────────────
        // 📍 시간·장소별이면 먼저 같은 날짜·2시간·800m(또는 GPS 없으면 30분) 세션으로 나누고
        // '그 세션 안에서만' 유사 사진을 묶는다. 다른 장소·시간대 사진이 섞이는 현상을 원천 차단.
        val clusters: List<Pair<List<ClusteredPhoto<GalleryPhoto>>, SessionTag?>> =
            if (basis == GroupBasis.TIME_PLACE) {
                val sessions = PhotoSessions.group(
                    items = items,
                    timeOf = { it.timeMs },
                    latOf = { it.features.lat },
                    lonOf = { it.features.lon }
                )
                val out = ArrayList<Pair<List<ClusteredPhoto<GalleryPhoto>>, SessionTag?>>()
                for (s in sessions) {
                    val tag = SessionTag(s.key, s.title)
                    val cs = PhotoGrouping.clusterWithUngrouped(s.items, sens) { it.id in ungrouped }
                    for (c in cs) out.add(c to tag)
                }
                out
            } else {
                // '비슷한 사진 아님(그룹 풀기)'으로 표시된 사진은 클러스터링에서 빠져 각자 낱장 그룹이 된다
                PhotoGrouping.clusterWithUngrouped(items, sens) { it.id in ungrouped }.map { it to null }
            }
        val scoredGroups = clusters.map { (cluster, tag) ->
            val scored = cluster.map { cp -> scoredOf(cp, mode, taste, genre) }.sortedWith(scoreOrder)
            val bestSharp = scored.maxOf { PhotoScoring.sharp(it.features, mode) }
            PhotoGroupUi(
                scored,
                bestSharp,
                sessionKey = tag?.key,
                sessionTitle = tag?.title
            )
        }
        val multi = scoredGroups.filter { it.photos.size > 1 }
            .sortedByDescending { g -> g.photos.maxOf { it.photo.dateTakenMs } }
        val singles = scoredGroups.filter { it.photos.size == 1 }
            .sortedByDescending { g -> g.photos[0].photo.dateTakenMs }
        // 기본 '남김' = 각 그룹의 추천 컷 + 즐겨찾기(절대 삭제되지 않게 보호) + 🛡 검토 완료 보호
        val kept = HashSet<Long>()
        multi.forEach { kept.add(it.recommended.photo.id) }
        for (g in scoredGroups) for (sp in g.photos) {
            if (sp.photo.id in favorites || sp.photo.id in reviewedKeep) kept.add(sp.photo.id)
        }
        return GroupComputation(multi + singles, kept, items.size)
    }

    /** 캐시된 특징으로 즉시 다시 채점·묶기 (모드/민감도/묶음기준/나들이 강도·추천 개수 변경, 삭제 후, 캐시 복원, 그룹 풀기) */
    private fun regroup() {
        regroupJob?.cancel()
        val snapshot = _state.value
        val mode = snapshot.mode
        val sens = snapshot.sensitivity
        val basis = snapshot.groupBasis
        val groupingMode = snapshot.groupingMode
        val outingStrength = snapshot.outingStrength
        val pickPref = snapshot.pickPref
        val taste = snapshot.tasteProfile
        val genre = snapshot.photoGenre
        val photos = snapshot.filteredPhotos
        val favorites = snapshot.favoriteIds
        val ungrouped = snapshot.ungroupedIds
        val reviewedKeep = snapshot.reviewedKeepIds
        val explicitDrop = snapshot.explicitDropIds
        val analysisDoneBefore = analysisDone
        if (photos.isEmpty()) {
            _state.update {
                it.copy(
                    phase = Phase.NEEDS_SCAN,
                    groups = emptyList(),
                    keptIds = emptySet(),
                    analyzedCount = 0,
                    restoredCount = 0
                )
            }
            persistSession()
            return
        }
        regroupJob = viewModelScope.launch {
            val features = withContext(Dispatchers.Default) { collectFeatures(photos) }
            val comp = withContext(Dispatchers.Default) {
                computeGroups(photos, mode, sens, features, favorites, ungrouped, basis, groupingMode, outingStrength, pickPref, taste, genre, reviewedKeep)
            }
            // 🛡 v1.8.5 — 그룹마다 '💛 추천 컷' id 를 모은다. 낱장 컷(정리 대상이 아닌 1장 그룹)은 제외.
            val groupPicks = comp.groups.filter { it.photos.size > 1 }.map { g ->
                ReviewHistoryRules.GroupPicks(
                    photoIds = g.photoIds,
                    pickIds = g.recommendedPhotos.mapTo(HashSet()) { it.photo.id }
                )
            }
            var applied = false
            _state.update { cur ->
                when {
                    cur.mode != mode || cur.sensitivity != sens || cur.groupBasis != basis ||
                        cur.groupingMode != groupingMode || cur.outingStrength != outingStrength ||
                        cur.pickPref != pickPref || cur.tasteProfile != taste || cur.photoGenre != genre ||
                        cur.reviewedKeepIds != reviewedKeep || cur.explicitDropIds != explicitDrop -> cur
                    comp.count == 0 -> cur.copy(
                        phase = Phase.NEEDS_SCAN,
                        restoredCount = 0,
                        message = "사진을 읽을 수 없어 분석하지 못했어요. 다른 사진이나 필터로 다시 시도해 주세요."
                    )
                    else -> {
                        val existingIds = cur.allPhotos.mapTo(HashSet()) { it.id }
                        // 🛡 v1.8.5 선정 불변식 — 모든 그룹의 추천 컷은 유저가 명시적으로 정리 대상으로 해제하지 않은 한
                        // 그룹 재편성·캐시 재확인·v1.8.4 오염 세션 덮어쓰기 직후에도 항상 남김으로 보호한다.
                        val plan = ReviewHistoryRules.keptAfterRegroupV2(
                            reviewedKeepIds = cur.reviewedKeepIds,
                            favoriteIds = cur.favoriteIds,
                            existingIds = existingIds,
                            groups = groupPicks,
                            explicitDropIds = cur.explicitDropIds
                        )
                        // 캐시 재확인 때 이전 keptIds에 없던 추천 컷이 복구되면 그 수를 안내한다
                        val recovered = if (analysisDoneBefore) {
                            (plan.protectedPickIds - baselineKept).size.coerceAtLeast(0)
                        } else 0
                        applied = true
                        cur.copy(
                            phase = Phase.RESULT,
                            groups = comp.groups,
                            keptIds = plan.keptIds,
                            recoveredPickCount = recovered,
                            analyzedCount = comp.count,
                            progressDone = comp.count,
                            progressTotal = comp.count,
                            restoredCount = 0,
                            cachedCount = comp.count
                        )
                    }
                }
            }
            val now = _state.value
            if (applied && now.phase == Phase.RESULT && now.mode == mode && now.sensitivity == sens && now.groupBasis == basis &&
                now.groupingMode == groupingMode && now.outingStrength == outingStrength && now.pickPref == pickPref &&
                now.tasteProfile == taste && now.photoGenre == genre && now.reviewedKeepIds == reviewedKeep &&
                now.explicitDropIds == explicitDrop) {
                baselineKept = now.keptIds
                analysisDone = true
                analysisInProgress = false
                persistSession()
                // 📍 위치 권한이 있고 GPS가 없는 기존 캐시가 있으면 백그라운드로 EXIF 위치만 보강한다
                enrichGpsIfPermitted()
            } else if (now.phase == Phase.NEEDS_SCAN) {
                analysisInProgress = false
                persistSession()
            }
        }
    }

    // ── 남길 사진 선택 · 즐겨찾기 · 그룹 풀기 ─────────────────────────────

    fun toggleKeep(photoId: Long) {
        val st = _state.value
        if (photoId in st.favoriteIds && photoId in st.keptIds) {
            setMessage("⭐ 즐겨찾기 사진은 보호 중이에요. 별을 해제하면 정리 대상으로 바꿀 수 있어요.")
            return
        }
        val nowKept = photoId !in st.keptIds
        _state.update { cur ->
            val kept = if (nowKept) cur.keptIds + photoId else cur.keptIds - photoId
            val reviewed = ReviewHistoryRules.withManualKeep(cur.reviewedKeepIds, listOf(photoId), nowKept)
            // 🛡 v1.8.5 — '정리 대상'으로 바꾼 의도를 기록해 regroup 때 추천 컷 자동 복구가 되돌리지 않게 한다
            val drops = if (nowKept) cur.explicitDropIds - photoId else cur.explicitDropIds + photoId
            cur.copy(keptIds = kept, reviewedKeepIds = reviewed, explicitDropIds = drops)
        }
        keptCustomized = true
        persistSession()
        recordTaste(listOf(photoId), kept = nowKept)
    }

    /** '이 사진만 남기기' / '💛 추천 컷만 남기기' — 그 그룹의 즐겨찾기는 함께 보호된다 */
    fun keepOnly(photoId: Long, groupPhotoIds: Set<Long>) {
        _state.update { st ->
            val next = MemoryRecommendation.keepOnly(groupPhotoIds, photoId, st.favoriteIds)
            st.copy(
                keptIds = (st.keptIds - groupPhotoIds) + next,
                reviewedKeepIds = ReviewHistoryRules.withGroupKeep(st.reviewedKeepIds, groupPhotoIds, next),
                // 고른 사진·즐겨찾기를 뺀 나머지는 명시적으로 정리 대상
                explicitDropIds = (st.explicitDropIds + groupPhotoIds) - next
            )
        }
        keptCustomized = true
        persistSession()
        recordTaste(listOf(photoId), kept = true)
        recordTaste(groupPhotoIds.filter { it != photoId && it !in _state.value.favoriteIds }, kept = false)
    }

    /** '🙆 모두 남기기' — 그 그룹은 아무것도 정리하지 않는다 */
    fun keepAllInGroup(groupPhotoIds: Set<Long>) {
        if (groupPhotoIds.isEmpty()) return
        _state.update { st ->
            st.copy(
                keptIds = st.keptIds + groupPhotoIds,
                reviewedKeepIds = st.reviewedKeepIds + groupPhotoIds,
                explicitDropIds = st.explicitDropIds - groupPhotoIds
            )
        }
        keptCustomized = true
        persistSession()
    }

    /** 🎈 v1.6.0 나들이 세션 '💛 추천 N장만 남기기' — 추천 컷 전부 + ⭐ 즐겨찾기를 남기고 나머지를 정리 후보로 */
    fun keepPicks(groupPhotoIds: Set<Long>, pickIds: Set<Long>) {
        if (groupPhotoIds.isEmpty()) return
        _state.update { st ->
            val protect = pickIds.filterTo(HashSet()) { it in groupPhotoIds } +
                st.favoriteIds.filterTo(HashSet()) { it in groupPhotoIds }
            st.copy(
                keptIds = (st.keptIds - groupPhotoIds) + protect,
                reviewedKeepIds = ReviewHistoryRules.withGroupKeep(st.reviewedKeepIds, groupPhotoIds, protect),
                // 추천 컷·즐겨찾기 이외는 명시적으로 정리 대상 (추천 컷 해제 기록도 지운다)
                explicitDropIds = (st.explicitDropIds + groupPhotoIds) - protect
            )
        }
        keptCustomized = true
        persistSession()
        val keepNow = pickIds.filterTo(HashSet()) { it in groupPhotoIds }
        recordTaste(keepNow, kept = true)
        recordTaste(groupPhotoIds.filter { it !in keepNow && it !in _state.value.favoriteIds }, kept = false)
        setMessage("💛 추천 컷 ${keepNow.size}장만 남기고 나머지 ${(groupPhotoIds.size - keepNow.size).coerceAtLeast(0)}장을 정리 후보로 골랐어요.")
    }

    /** ⭐ 즐겨찾기 토글 — 추가하면 남김 + 타임라인 선택 해제(삭제 대상에서 자동 보호) */
    fun toggleFavorite(photoId: Long) {
        var added = false
        _state.update { st ->
            if (photoId in st.favoriteIds) {
                st.copy(favoriteIds = st.favoriteIds - photoId)
            } else {
                added = true
                st.copy(
                    favoriteIds = st.favoriteIds + photoId,
                    keptIds = st.keptIds + photoId,
                    reviewedKeepIds = st.reviewedKeepIds + photoId,
                    explicitDropIds = st.explicitDropIds - photoId,
                    timelineSelectedIds = st.timelineSelectedIds - photoId
                )
            }
        }
        if (added) {
            keptCustomized = true
            recordTaste(listOf(photoId), kept = true)
        }
        persistSession()
        setMessage(if (added) "⭐ 즐겨찾기에 추가했어요. 정리 대상에서 자동 보호돼요." else "즐겨찾기를 해제했어요.")
    }

    /** 🔓 '비슷한 사진 아님(그룹 풀기)' — 이 묶음은 다시 낱장 컷으로 따로 보여 준다 */
    fun ungroupPhotos(groupPhotoIds: Set<Long>) {
        if (groupPhotoIds.isEmpty()) return
        _state.update { st -> st.copy(ungroupedIds = st.ungroupedIds + groupPhotoIds) }
        persistSession()
        setMessage("🔓 비슷한 사진 묶음을 풀었어요. 낱장 컷으로 따로 보여요.")
        regroup()
    }

    // ── 날짜별 타임라인 선택 ────────────────────────────────────────────

    fun toggleTimelineSelection(photoId: Long) {
        val st = _state.value
        if (photoId in st.favoriteIds && photoId !in st.timelineSelectedIds) {
            setMessage("⭐ 즐겨찾기 사진은 보호 중이라 정리 대상에서 빠져요. 별을 해제하면 선택할 수 있어요.")
            return
        }
        _state.update { cur ->
            val sel = if (photoId in cur.timelineSelectedIds) cur.timelineSelectedIds - photoId
            else cur.timelineSelectedIds + photoId
            cur.copy(timelineSelectedIds = sel)
        }
        persistSession()
    }

    /** 날짜 머리글의 "이날 전체" — 즐겨찾기는 빼고 선택/해제한다 */
    fun toggleDaySelection(photoIds: Collection<Long>) {
        if (photoIds.isEmpty()) return
        val st = _state.value
        val candidates = MemoryRecommendation.selectableIds(photoIds, st.favoriteIds)
        if (candidates.isEmpty()) {
            setMessage("이 날 사진은 모두 ⭐ 즐겨찾기라 정리 대상에서 보호돼요.")
            return
        }
        _state.update { cur ->
            val ids = candidates.toSet()
            val allSelected = ids.all { it in cur.timelineSelectedIds }
            val sel = if (allSelected) cur.timelineSelectedIds - ids else cur.timelineSelectedIds + ids
            cur.copy(timelineSelectedIds = sel)
        }
        persistSession()
    }

    fun clearTimelineSelection() {
        if (_state.value.timelineSelectedIds.isEmpty()) return
        _state.update { it.copy(timelineSelectedIds = emptySet()) }
        persistSession()
    }

    /** 길게 눌러 드래그 다중 선택 — 방문한 사진들을 한 번에 정리 대상에 추가 (즐겨찾기는 보호) */
    fun selectTimelineMany(photoIds: Collection<Long>) {
        if (photoIds.isEmpty()) return
        val st = _state.value
        val add = photoIds.filterTo(HashSet()) { it !in st.favoriteIds && it !in st.timelineSelectedIds }
        if (add.isEmpty()) return
        _state.update { cur -> cur.copy(timelineSelectedIds = cur.timelineSelectedIds + add) }
        persistSession()
    }

    /** 선택한 사진 일괄 ⭐ 즐겨찾기 (즐겨찾기는 삭제 대상에서 자동 보호) */
    fun favoriteMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        var added = 0
        _state.update { cur ->
            val toAdd = ids.filterTo(HashSet()) { it !in cur.favoriteIds }
            added = toAdd.size
            cur.copy(
                favoriteIds = cur.favoriteIds + toAdd,
                keptIds = cur.keptIds + toAdd,
                reviewedKeepIds = cur.reviewedKeepIds + toAdd,
                explicitDropIds = cur.explicitDropIds - toAdd,
                timelineSelectedIds = cur.timelineSelectedIds - toAdd
            )
        }
        if (added > 0) {
            keptCustomized = true
            recordTaste(ids.filter { it in _state.value.favoriteIds }, kept = true)
            persistSession()
            setMessage("⭐ ${added}장을 즐겨찾기에 추가했어요. 정리 대상에서 보호돼요.")
        }
    }

    /** 선택한 사진 일괄 보관(남김) — 정리 대상에서 빼고 남길 사진으로 표시 */
    fun keepTimelineMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        _state.update { cur ->
            cur.copy(
                timelineSelectedIds = cur.timelineSelectedIds - set,
                keptIds = cur.keptIds + set,
                reviewedKeepIds = cur.reviewedKeepIds + set,
                explicitDropIds = cur.explicitDropIds - set
            )
        }
        keptCustomized = true
        persistSession()
        recordTaste(set, kept = true)
        setMessage("🙆 ${set.size}장을 보관(남김)으로 표시했어요.")
    }

    // ── 🃏 스와이프 정리 모드용: 한 장 단위 남김/정리/즐겨찾기 ──────────────

    // ── 🃏 스와이프 정리 모드 v1.4.0: 실행 취소(Undo) 스택 ─────────────────────

    /**
     * 스와이프 결정 적용(남김/정리/즐겨찾기). 즐겨찾기 보호에 막히면 false.
     * 이전 상태를 스택에 쌓아 두어 execution undo 로 그대로 되돌릴 수 있다.
     */
    fun applySwipe(photoId: Long, origin: SwipeOrigin, action: SwipeAction): Boolean {
        val st = _state.value
        val snap = SwipeUndoRules.Snapshot(st.keptIds, st.timelineSelectedIds, st.favoriteIds)
        val result = SwipeUndoRules.apply(snap, photoId, origin, action) ?: run {
            setMessage("⭐ 즐겨찾기 사진은 보호 중이라 정리 대상으로 바꿀 수 없어요.")
            return false
        }
        val (next, entry) = result
        val keepNow = action != SwipeAction.DELETE
        _state.update { cur ->
            cur.copy(
                keptIds = next.keptIds,
                timelineSelectedIds = next.timelineSelectedIds,
                favoriteIds = next.favoriteIds,
                reviewedKeepIds = ReviewHistoryRules.withManualKeep(cur.reviewedKeepIds, listOf(photoId), keepNow),
                explicitDropIds = if (keepNow) cur.explicitDropIds - photoId else cur.explicitDropIds + photoId,
                swipeUndo = (cur.swipeUndo + entry).takeLast(SWIPE_UNDO_LIMIT)
            )
        }
        keptCustomized = true
        persistSession()
        when (action) {
            SwipeAction.KEEP -> recordTaste(listOf(photoId), kept = true)
            SwipeAction.DELETE -> recordTaste(listOf(photoId), kept = false)
            SwipeAction.FAVORITE -> if (photoId !in snap.favoriteIds) recordTaste(listOf(photoId), kept = true)
        }
        return true
    }

    /** ↩ 마지막 스와이프 결정 되돌리기 — 되돌린 사진 id (스택이 비었으면 null) */
    fun undoSwipe(): Long? {
        val st = _state.value
        val entry = st.swipeUndo.lastOrNull() ?: return null
        val snap = SwipeUndoRules.Snapshot(st.keptIds, st.timelineSelectedIds, st.favoriteIds)
        val restored = SwipeUndoRules.undo(snap, entry)
        _state.update { cur ->
            cur.copy(
                keptIds = restored.keptIds,
                timelineSelectedIds = restored.timelineSelectedIds,
                favoriteIds = restored.favoriteIds,
                reviewedKeepIds = ReviewHistoryRules.withManualKeep(cur.reviewedKeepIds, listOf(entry.photoId), entry.prevKept),
                explicitDropIds = if (entry.prevKept) cur.explicitDropIds - entry.photoId else cur.explicitDropIds + entry.photoId,
                swipeUndo = cur.swipeUndo.dropLast(1)
            )
        }
        persistSession()
        return entry.photoId
    }

    fun clearSwipeUndo() {
        if (_state.value.swipeUndo.isEmpty()) return
        _state.update { it.copy(swipeUndo = emptyList()) }
    }

    // ── 📦 v1.8.0 빠진 사진: 선택 · 보관 · 정리 대상에 포함(수동 정리 큐) ─────────

    fun toggleMissingSelection(photoId: Long) {
        val st = _state.value
        if (photoId in st.favoriteIds && photoId !in st.missingSelectedIds) {
            setMessage("⭐ 즐겨찾기 사진은 보호 중이라 정리 대상으로 고를 수 없어요.")
            return
        }
        _state.update { cur ->
            val sel = if (photoId in cur.missingSelectedIds) cur.missingSelectedIds - photoId
            else cur.missingSelectedIds + photoId
            cur.copy(missingSelectedIds = sel)
        }
    }

    /** 빠진 사진 일괄 선택 (즐겨찾기 보호) */
    fun selectMissingMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val fav = _state.value.favoriteIds
        val add = ids.filterTo(HashSet()) { it !in fav }
        if (add.isEmpty()) return
        _state.update { cur -> cur.copy(missingSelectedIds = cur.missingSelectedIds + add) }
    }

    fun clearMissingSelection() {
        if (_state.value.missingSelectedIds.isEmpty()) return
        _state.update { it.copy(missingSelectedIds = emptySet()) }
    }

    /** 빠진 사진 일괄 ⭐ 즐겨찾기 (삭제 대상에서 자동 보호) */
    fun favoriteMissingMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        var added = 0
        _state.update { cur ->
            val toAdd = ids.filterTo(HashSet()) { it !in cur.favoriteIds }
            added = toAdd.size
            cur.copy(
                favoriteIds = cur.favoriteIds + toAdd,
                keptIds = cur.keptIds + toAdd,
                reviewedKeepIds = cur.reviewedKeepIds + toAdd,
                explicitDropIds = cur.explicitDropIds - toAdd,
                missingSelectedIds = cur.missingSelectedIds - toAdd
            )
        }
        if (added > 0) {
            keptCustomized = true
            recordTaste(ids.filter { it in _state.value.favoriteIds }, kept = true)
            persistSession()
            setMessage("⭐ ${added}장을 즐겨찾기에 추가했어요. 정리 대상에서 보호돼요.")
        }
    }

    /** 빠진 사진 일괄 보관(남김) — 선택·수동 큐에서 빼고 keptIds에 넣는다 */
    fun keepMissingMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        _state.update { cur ->
            val next = MissingDirectRules.applyKeep(
                keptIds = cur.keptIds,
                queueIds = cur.missingIncludedIds,
                selectedIds = cur.missingSelectedIds,
                ids = set
            )
            cur.copy(
                missingSelectedIds = next.selectedIds,
                keptIds = next.keptIds,
                reviewedKeepIds = cur.reviewedKeepIds + set,
                explicitDropIds = cur.explicitDropIds - set,
                missingIncludedIds = next.queueIds
            )
        }
        keptCustomized = true
        persistSession()
        recordTaste(set, kept = true)
        setMessage("🙆 ${set.size}장을 보관(남김)으로 표시했어요.")
    }

    /** 📌 빠진 사진을 '정리 대상에 포함' — 수동 정리 큐에 담아 모아 두고 나중에 한 번에 검토·정리한다 */
    fun includeMissing(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val st = _state.value
        val byId = st.allPhotos.associateBy { it.id }
        // 🚫 제외 폴더 사진은 폴더 제외를 풀기 전에는 정리 대상에 넣지 않는다 (영구 제외 보호 유지)
        val allowed = ids.filter { byId[it]?.bucketName !in st.excludedBuckets }
        if (allowed.isEmpty()) {
            setMessage("🚫 제외 폴더 사진은 먼저 '제외 풀기'를 누른 뒤 정리 대상에 포함할 수 있어요.")
            return
        }
        val next = MissingPhotos.include(st.missingIncludedIds, allowed, st.favoriteIds)
        val added = next.size - st.missingIncludedIds.size
        if (added <= 0) {
            setMessage("⭐ 즐겨찾기 사진은 보호 중이라 정리 대상에 포함되지 않아요.")
            return
        }
        _state.update { cur -> cur.copy(missingIncludedIds = next, missingSelectedIds = cur.missingSelectedIds - ids.toSet()) }
        persistSession()
        setMessage("📌 ${added}장을 정리 대상에 포함했어요. 빠진 사진 탭의 '포함된 사진 검토'에서 한 번에 정리해요.")
    }

    /** 수동 정리 큐에서 빼기 */
    fun excludeMissingIncluded(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        _state.update { cur -> cur.copy(missingIncludedIds = MissingPhotos.exclude(cur.missingIncludedIds, ids)) }
        persistSession()
    }

    // ── 🎬 v1.8.0 동영상: 권한 · 목록 · 정렬 · 선택 · 삭제 ───────────────────────

    /** 동영상 접근 권한 결과 — 허용하면 바로 목록을 읽어 온다 */
    fun onVideoPermissionResult(granted: Boolean) {
        val ok = granted && hasVideoPermission(getApplication())
        _state.update { it.copy(hasVideoPermission = ok) }
        if (ok) {
            setMessage("🎬 동영상 접근 권한을 허용했어요. 기기 안에서 동영상 목록을 읽어요.")
            loadVideos()
        } else {
            setMessage("🎬 동영상 권한을 허용하지 않아 동영상 정리는 사진 정리와 따로 동작해요. 필요할 때 다시 허용해 주세요.")
        }
    }

    /** 기기 내 동영상 목록을 읽는다 (인터넷 없이 MediaStore 메타데이터만) */
    fun loadVideos() {
        if (loadVideosJob?.isActive == true) return
        val app = getApplication<Application>()
        if (!hasVideoPermission(app)) {
            _state.update { it.copy(hasVideoPermission = false, videosLoaded = true) }
            return
        }
        loadVideosJob = viewModelScope.launch {
            val videos = withContext(Dispatchers.IO) { runCatching { repository.loadAllVideos() }.getOrDefault(emptyList()) }
            val valid = videos.mapTo(HashSet()) { it.id }
            _state.update { cur ->
                cur.copy(
                    hasVideoPermission = true,
                    allVideos = videos,
                    videosLoaded = true,
                    videoSelectedIds = cur.videoSelectedIds.filterTo(HashSet()) { it in valid }
                )
            }
        }
    }

    fun setVideoSort(sort: VideoSort) {
        if (_state.value.videoSort == sort) return
        _state.update { it.copy(videoSort = sort) }
        persistSession()
    }

    fun setVideoMinSize(min: VideoMinSize) {
        if (_state.value.videoMinSize == min) return
        _state.update { it.copy(videoMinSize = min) }
        persistSession()
    }

    fun toggleVideoSelection(videoId: Long) {
        _state.update { cur ->
            val sel = if (videoId in cur.videoSelectedIds) cur.videoSelectedIds - videoId else cur.videoSelectedIds + videoId
            cur.copy(videoSelectedIds = sel)
        }
    }

    fun selectVideoMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        _state.update { cur -> cur.copy(videoSelectedIds = cur.videoSelectedIds + ids) }
    }

    fun clearVideoSelection() {
        if (_state.value.videoSelectedIds.isEmpty()) return
        _state.update { it.copy(videoSelectedIds = emptySet()) }
    }

    /** 🎬 선택한 동영상을 OS 30일 휴지통으로 보낸다 (최종 검토 시트 확인 뒤 호출) */
    fun startDeleteVideoIds(ids: Collection<Long>) {
        val st = _state.value
        val byId = st.allVideos.associateBy { it.id }
        val targets = ids.distinct().mapNotNull { byId[it] }
            .filter { it.bucketName !in st.excludedBuckets }
        if (targets.isEmpty()) {
            setMessage("지울 동영상이 없습니다.")
            return
        }
        deleteIsVideo = true
        startDeleteUris(targets.map { it.uri }, targets.map { it.id })
    }

    // ── 실제 삭제 (Android 11+ 공식 MediaStore 삭제 API + 이하 버전 호환) ───────

    /**
     * 🧐 v1.5.0 삭제 전 최종 검토 시트에서 확정한 id만 휴지통으로 보낸다.
     * 검토 시트에서 탭해 제외한 사진(→ 남김)과 ⭐ 즐겨찾기·🚫 제외 폴더 사진은
     * 무슨 일이 있어도 대상을 빠진다.
     */
    fun startDeleteIds(ids: Collection<Long>, origin: DeleteOrigin) {
        if (origin == DeleteOrigin.VIDEO) {
            startDeleteVideoIds(ids)
            return
        }
        val st = _state.value
        val byId = st.allPhotos.associateBy { it.id }
        // 🧐 v1.5.0 최종 검토 시트에서 고른 id — ⭐ 즐겨찾기와 아직 '남김'인 사진은 무슨 일이 있어도 빠진다
        val remaining = ids.toList().filter {
            it !in st.favoriteIds && (origin != DeleteOrigin.MEMORY || it !in st.keptIds)
        }
        // v1.8.3 — 📦 빠진 사진 탭에서 직접 고른 정리(MISSING)는 🚫 제외 폴더 사진도 바로 휴지통으로 옮긴다.
        // (사용자가 빠진 사진 목록에서 그 사진을 직접 확인하고 '정리'를 눌렀기 때문 · 폴더 제외 설정 자체는 그대로 유지)
        val targets = remaining.mapNotNull { byId[it] }
            .filter { origin == DeleteOrigin.MISSING || it.bucketName !in st.excludedBuckets }
            .distinctBy { it.id }
        if (targets.isEmpty()) {
            setMessage(
                if (remaining.isNotEmpty()) "🚫 제외 폴더 사진은 이 화면에서 정리 대상에 포함되지 않아요. '📦 빠진 사진' 탭에서 직접 고르면 바로 정리할 수 있어요."
                else "지울 사진이 없습니다."
            )
            return
        }
        deleteIsVideo = false
        startDeleteUris(targets.map { it.uri }, targets.map { it.id })
    }

    // ── 🗜 v1.8.2 JPG 용량 최적화 (완전 오프라인 · 화질·해상도 프리셋 + 원본 처리 방식 선택) ──────────

    /** ① 선택한 사진만 변환 — 선택 바·뷰어·즐겨찾기에서 넘어온 id 로 시트를 연다 */
    fun openJpgOptimizer(ids: Collection<Long>, sourceLabel: String) {
        val st = _state.value
        val validIds = st.allPhotos.mapTo(HashSet()) { it.id }
        val targets = ids.distinct().filter { it in validIds }
        if (targets.isEmpty()) {
            setMessage("🗜 JPG 최적화할 사진을 먼저 골라 주세요.")
            return
        }
        _state.update {
            it.copy(
                jpgOptimize = JpgOptimizeState(
                    mode = JpgOptimizeMode.SELECTED,
                    sourceLabel = sourceLabel,
                    candidateIds = targets,
                    selectedIds = targets.toSet(),
                    // 🗜 v1.8.4 — 마지막으로 고른 '원본 30일 휴지통' 설정을 시트를 다시 열어도 그대로 기억한다
                    trashOriginals = st.jpgTrashOriginals
                )
            )
        }
    }

    /** ② 대용량 일괄 추천 — 조건 필터(3MB+ / 5MB+ / PNG·HEIC만 / 전체 대상)로 후보를 모아 시트를 연다 */
    fun openJpgBatch(sourceLabel: String = "대용량 일괄 추천") {
        val st = _state.value
        val filter = JpgBatchFilter.MB3
        val candidates = JpgOptimizeRules.batchCandidates(
            photos = st.allPhotos,
            filter = filter,
            favoriteIds = st.favoriteIds,
            protectFavorites = true,
            excludedBuckets = st.excludedBuckets
        )
        _state.update {
            it.copy(
                jpgOptimize = JpgOptimizeState(
                    mode = JpgOptimizeMode.BATCH,
                    sourceLabel = sourceLabel,
                    filter = filter,
                    protectFavorites = true,
                    selectedIds = candidates.mapTo(LinkedHashSet()) { it.id },
                    trashOriginals = st.jpgTrashOriginals
                )
            )
        }
    }

    fun toggleJpgSelection(id: Long) {
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            val next = if (id in j.selectedIds) j.selectedIds - id else j.selectedIds + id
            cur.copy(jpgOptimize = j.copy(selectedIds = next))
        }
    }

    fun selectJpgMany(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            cur.copy(jpgOptimize = j.copy(selectedIds = j.selectedIds + ids))
        }
    }

    fun clearJpgSelection() {
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            cur.copy(jpgOptimize = j.copy(selectedIds = emptySet()))
        }
    }

    /** 일괄 필터 변경 — 새 조건의 후보를 모두 선택한 상태로 시작한다 */
    fun setJpgFilter(filter: JpgBatchFilter) {
        val st = _state.value
        val j = st.jpgOptimize ?: return
        if (j.running) return
        val candidates = JpgOptimizeRules.batchCandidates(
            photos = st.allPhotos,
            filter = filter,
            favoriteIds = st.favoriteIds,
            protectFavorites = j.protectFavorites,
            excludedBuckets = st.excludedBuckets
        )
        _state.update { cur ->
            cur.copy(jpgOptimize = j.copy(filter = filter, selectedIds = candidates.mapTo(LinkedHashSet()) { it.id }))
        }
    }

    /** ⭐ 즐겨찾기 보호 토글 (기본 ON) — 바꾸면 현재 조건 후보를 다시 선택한다 */
    fun setJpgProtectFavorites(protect: Boolean) {
        val st = _state.value
        val j = st.jpgOptimize ?: return
        if (j.running) return
        val candidates = JpgOptimizeRules.batchCandidates(
            photos = st.allPhotos,
            filter = j.filter,
            favoriteIds = st.favoriteIds,
            protectFavorites = protect,
            excludedBuckets = st.excludedBuckets
        )
        _state.update { cur ->
            cur.copy(jpgOptimize = j.copy(protectFavorites = protect, selectedIds = candidates.mapTo(LinkedHashSet()) { it.id }))
        }
    }

    fun setJpgPreset(preset: JpgPreset) {
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            if (j.running) cur else cur.copy(jpgOptimize = j.copy(preset = preset))
        }
    }

    fun setJpgTrashOriginals(trash: Boolean) {
        val j = _state.value.jpgOptimize ?: return
        if (j.running) return
        _state.update { cur ->
            cur.copy(
                jpgOptimize = cur.jpgOptimize?.copy(trashOriginals = trash),
                jpgTrashOriginals = trash
            )
        }
        // 🗜 v1.8.4 — 앱을 꺼다 켜도 유저가 마지막으로 고른 설정을 기억한다 (SessionStore v6)
        persistSession()
    }

    /** 중단 — 다음 사진으로 넘어가기 전에 멈춘다 (원본 휴지통은 실행하지 않는다) */
    fun cancelJpgOptimize() {
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            cur.copy(jpgOptimize = j.copy(cancelRequested = true))
        }
    }

    /** 시트 닫기 — 진행 중이면 중단 요청만 하고 결과를 본 뒤 닫는다 */
    fun closeJpgOptimizer() {
        val j = _state.value.jpgOptimize ?: return
        if (j.running) {
            cancelJpgOptimize()
            return
        }
        _state.update { it.copy(jpgOptimize = null) }
    }

    /** 🗜 JPG 최적화 시작 — 한 장씩 순차 처리 · 진행률·절감량 갱신 · 중단 가능 */
    fun startJpgOptimize() {
        val st = _state.value
        val j = st.jpgOptimize ?: return
        if (j.running) return
        val app = getApplication<Application>()
        val byId = st.allPhotos.associateBy { it.id }
        val targets: List<GalleryPhoto> = when (j.mode) {
            JpgOptimizeMode.SELECTED -> j.candidateIds.mapNotNull { byId[it] }.filter { it.id in j.selectedIds }
            JpgOptimizeMode.BATCH -> JpgOptimizeRules.batchCandidates(
                photos = st.allPhotos,
                filter = j.filter,
                favoriteIds = st.favoriteIds,
                protectFavorites = j.protectFavorites,
                excludedBuckets = st.excludedBuckets
            ).filter { it.id in j.selectedIds }
        }
        if (targets.isEmpty()) {
            setMessage("🗜 변환할 사진을 먼저 선택해 주세요.")
            return
        }
        // Android 9 이하: Pictures 폴더에 쓰려면 저장공간 쓰기 권한이 필요하다
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingJpgStart = true
                _state.update { it.copy(pendingPlan = DeletePlan.NeedWritePermission(targets.size)) }
                return
            }
        }
        if (jpgJob?.isActive == true) return
        pendingJpgStart = false
        val preset = j.preset
        val trashOriginals = j.trashOriginals
        _state.update {
            it.copy(
                jpgOptimize = j.copy(
                    running = true,
                    cancelRequested = false,
                    total = targets.size,
                    done = 0,
                    savedBytes = 0L,
                    converted = 0,
                    skipped = 0,
                    failed = 0,
                    finished = false,
                    cancelled = false,
                    report = null,
                    trashRequested = false,
                    trashCount = 0,
                    trashApproved = null,
                    error = null,
                    alreadyPairs = emptyList(),
                    alreadySelectedIds = emptySet(),
                    showAlreadyTrash = false
                )
            )
        }
        jpgJob = viewModelScope.launch {
            val results = ArrayList<JpgItemResult>()
            val existing = withContext(Dispatchers.IO) {
                runCatching { JpgOptimizer.existingNames(app) }.getOrDefault(emptySet())
            }.toMutableSet()
            var savedBytes = 0L
            var converted = 0
            var skipped = 0
            var failed = 0
            var cancelled = false
            for ((index, photo) in targets.withIndex()) {
                if (_state.value.jpgOptimize?.cancelRequested == true) {
                    cancelled = true
                    break
                }
                val res = try {
                    JpgOptimizer.optimizeOne(app, photo, preset, existing)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    JpgItemResult(
                        photo.id, photo.displayName, JpgItemStatus.FAILED, photo.sizeBytes,
                        reason = t.message?.takeIf { it.isNotBlank() } ?: "변환 중 오류가 났어요"
                    )
                }
                results.add(res)
                when (res.status) {
                    JpgItemStatus.CONVERTED -> {
                        converted++
                        savedBytes += (res.originalBytes - res.newBytes).coerceAtLeast(0L)
                        existing.add(res.newName)
                    }

                    JpgItemStatus.SKIPPED -> skipped++
                    JpgItemStatus.FAILED -> failed++
                }
                val doneNow = index + 1
                _state.update { cur ->
                    cur.jpgOptimize?.let { jj ->
                        cur.copy(jpgOptimize = jj.copy(done = doneNow, savedBytes = savedBytes, converted = converted, skipped = skipped, failed = failed))
                    } ?: cur
                }
            }
            val report = JpgOptimizeRules.reportOf(results)
            _state.update { cur ->
                cur.jpgOptimize?.let { jj ->
                    cur.copy(
                        jpgOptimize = jj.copy(
                            running = false,
                            cancelRequested = false,
                            finished = true,
                            cancelled = cancelled,
                            done = results.size,
                            report = report,
                            converted = report.converted,
                            skipped = report.skipped,
                            failed = report.failed,
                            savedBytes = report.savedBytes
                        )
                    )
                } ?: cur
            }
            // ♻️ 실제로 변환 성공하고 원본보다 작아진 사진만 OS 30일 휴지통 후보로 넘긴다
            val trashTargets = if (trashOriginals && !cancelled && JpgOptimizeRules.supportsTrash(Build.VERSION.SDK_INT)) {
                JpgOptimizeRules.trashTargetIds(results, true)
            } else emptyList()
            if (cancelled) {
                setMessage("⏹ JPG 최적화를 중단했어요 — 변환 완료 ${report.converted}장 · 건너뜀 ${report.skipped}장 · 실패 ${report.failed}장 (원본은 그대로 둬요)")
            } else if (trashTargets.isNotEmpty()) {
                requestTrashJpgOriginals(trashTargets)
            } else {
                setMessage(
                    "🗜 JPG 최적화 완료 — " + JpgOptimizeRules.summaryText(report) +
                        " · 새 파일은 ${JpgOptimizeRules.folderLabel()}에 저장했어요"
                )
            }
        }
    }

    /** ♻️ 변환 성공 + 더 작아진 원본만 MediaStore.createTrashRequest(resolver, uris, true)로 OS 30일 휴지통 이동 */
    private fun requestTrashJpgOriginals(ids: List<Long>, fromAlready: Boolean = false) {
        val app = getApplication<Application>()
        if (!JpgOptimizeRules.supportsTrash(Build.VERSION.SDK_INT)) {
            setMessage("♻️ 원본 30일 휴지통 이동은 Android 11 이상에서 지원돼요. 원본은 그대로 있고 변환본은 ${JpgOptimizeRules.folderLabel()}에 있어요.")
            return
        }
        val st = _state.value
        val byId = st.allPhotos.associateBy { it.id }
        val validIds = ids.distinct().filter { it in byId }
        val uris = validIds.mapNotNull { byId[it]?.uri }
        val report = st.jpgOptimize?.report
        if (uris.isEmpty()) {
            if (report != null && !fromAlready) setMessage("🗜 JPG 최적화 완료 — " + JpgOptimizeRules.summaryText(report))
            return
        }
        try {
            val pending = MediaStore.createTrashRequest(
                app.contentResolver,
                uris,
                true
            )
            jpgTrashIds = validIds
            jpgTrashIsAlready = fromAlready
            deleteChannel = DeleteChannel.JPG_TRASH
            _state.update { cur ->
                cur.copy(
                    pendingPlan = DeletePlan.TrashOptimizedOriginals(pending.intentSender, uris.size),
                    jpgOptimize = cur.jpgOptimize?.let { j ->
                        if (fromAlready) j.copy(trashRequested = true, trashCount = uris.size)
                        else j.copy(trashRequested = true, trashCount = uris.size, trashApproved = null)
                    }
                )
            }
        } catch (t: Throwable) {
            deleteChannel = DeleteChannel.NONE
            jpgTrashIds = emptyList()
            jpgTrashIsAlready = false
            _state.update { cur -> cur.copy(jpgOptimize = cur.jpgOptimize?.copy(trashRequested = false, trashCount = 0)) }
            setMessage("🗜 변환은 끝났지만 원본 휴지통 요청을 만들지 못했어요: ${t.message ?: "알 수 없는 오류"} — 원본은 그대로 있고 변환본은 ${JpgOptimizeRules.folderLabel()}에 있어요.")
        }
    }

    /** 🔎 v1.8.4 이미 최적화된 원본 찾기 — 목록·통계만 모으고 실제 이동은 목록에서 고른 뒤 OS 확인창으로만 */
    fun openAlreadyOptimizedTrash() {
        val st = _state.value
        val j = st.jpgOptimize ?: return
        if (j.running) return
        val pairs = JpgOptimizeRules.findAlreadyOptimizedOriginals(
            allPhotos = st.allPhotos,
            favoriteIds = st.favoriteIds,
            protectFavorites = true
        )
        if (pairs.isEmpty()) {
            setMessage("🔎 이미 최적화된 원본을 찾지 못했어요. ${JpgOptimizeRules.folderLabel()} 변환본과 짝이 맞는 원본이 없어요.")
            return
        }
        _state.update { cur ->
            cur.copy(
                jpgOptimize = cur.jpgOptimize?.copy(
                    alreadyPairs = pairs,
                    alreadySelectedIds = pairs.mapTo(LinkedHashSet()) { it.original.id },
                    showAlreadyTrash = true
                )
            )
        }
    }

    fun toggleAlreadyOriginal(originalId: Long) {
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            val next = if (originalId in j.alreadySelectedIds) j.alreadySelectedIds - originalId else j.alreadySelectedIds + originalId
            cur.copy(jpgOptimize = j.copy(alreadySelectedIds = next))
        }
    }

    fun selectAllAlreadyOriginals(all: Boolean) {
        _state.update { cur ->
            val j = cur.jpgOptimize ?: return@update cur
            cur.copy(jpgOptimize = j.copy(alreadySelectedIds = if (all) j.alreadyPairs.mapTo(HashSet()) { it.original.id } else emptySet()))
        }
    }

    fun cancelAlreadyOptimizedTrash() {
        _state.update { cur -> cur.copy(jpgOptimize = cur.jpgOptimize?.copy(showAlreadyTrash = false)) }
    }

    /** 🔎 확인 목록에서 고른 원본만 OS 30일 휴지통 확인창으로 보낸다 (체크 해제한 원본은 유지) */
    fun trashSelectedAlreadyOriginals() {
        val j = _state.value.jpgOptimize ?: return
        val ids = j.alreadyPairs.filter { it.original.id in j.alreadySelectedIds }.map { it.original.id }
        if (ids.isEmpty()) {
            setMessage("♻️ 휴지통으로 보낼 원본을 하나 이상 골라 주세요.")
            return
        }
        requestTrashJpgOriginals(ids, fromAlready = true)
    }

    /** ♻️ 완료 화면 사후 정리 — 변환 성공+더 작아진 원본 중 아직 안 보낸 사진을 다시 OS 확인창으로 */
    fun trashPendingJpgOriginals() {
        val st = _state.value
        val j = st.jpgOptimize ?: return
        if (j.running) return
        val report = j.report ?: return
        val existing = st.allPhotos.mapTo(HashSet()) { it.id }
        val ids = JpgOptimizeRules.pendingTrashOriginals(report.items, existing, j.trashApproved)
        if (ids.isEmpty()) {
            setMessage("♻️ 휴지통으로 보낼 변환 완료 원본이 없어요.")
            return
        }
        requestTrashJpgOriginals(ids)
    }

    /** ♻️ 승인된 JPG 최적화 원본을 갤러리 상태에서 제거 (변환본은 최적화_JPG 폴더에 그대로 남는다) */
    private fun finishJpgTrash(ids: List<Long>, already: Boolean = false) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        _state.update { st ->
            val remaining = st.allPhotos.filterNot { it.id in idSet }
            val filtered = applyFilter(remaining, st.albumId, st.periodDays, st.yearFilter, st.excludedBuckets)
            st.copy(
                allPhotos = remaining,
                filteredPhotos = filtered,
                timelineSelectedIds = st.timelineSelectedIds - idSet,
                missingSelectedIds = st.missingSelectedIds - idSet,
                missingIncludedIds = st.missingIncludedIds - idSet,
                favoriteIds = st.favoriteIds - idSet,
                ungroupedIds = st.ungroupedIds - idSet,
                keptIds = st.keptIds - idSet,
                reviewedKeepIds = st.reviewedKeepIds - idSet,
                explicitDropIds = st.explicitDropIds - idSet,
                notes = st.notes - idSet,
                swipeUndo = st.swipeUndo.filterNot { it.photoId in idSet },
                cachedCount = countCached(filtered)
            )
        }
        synchronized(cacheLock) {
            for (id in idSet) {
                featureCache.remove(id)
                featureStamp.remove(id)
            }
        }
        saveNotesAsync()
        // 🛡 v1.8.5 — 변환본·원본 정리 뒤 regroup 에서 사라진 사진이 추천 복구 수로 잘못 세어지지 않게 기준선을 맞춘다
        baselineKept = _state.value.keptIds
        if (_state.value.phase == Phase.RESULT) regroup() else persistSession()
        loadTrash()
        setMessage(
            if (already) "♻️ 이미 최적화된 원본 ${ids.size}장을 30일 휴지통으로 옮겼어요. 변환본은 ${JpgOptimizeRules.folderLabel()}에 있어요."
            else "♻️ JPG 변환을 마친 원본 ${ids.size}장을 30일 휴지통으로 옮겼어요. 변환본은 ${JpgOptimizeRules.folderLabel()}에 있어요."
        )
    }

    private fun startDeleteUris(uris: List<android.net.Uri>, ids: List<Long>) {
        val resolver = getApplication<Application>().contentResolver
        try {
            if (SafeDeletePolicy.usesTrash(Build.VERSION.SDK_INT)) {
                // v1.4.0 2단계 안전 삭제: OS 30일 휴지통으로 안전하게 이동하는 createTrashRequest 가 기본
                // (일부 기기에서 휴지통 요청을 지원하지 않으면 기존 삭제 확인 요청으로 폴백)
                val pending = try {
                    deleteUsesTrash = true
                    MediaStore.createTrashRequest(resolver, uris, true)
                } catch (_: Throwable) {
                    deleteUsesTrash = false
                    MediaStore.createDeleteRequest(resolver, uris)
                }
                pendingSystemIds = ids
                deleteChannel = DeleteChannel.SYSTEM
                _state.update {
                    it.copy(pendingPlan = DeletePlan.LaunchSystem(pending.intentSender, ids.size, trashed = deleteUsesTrash))
                }
            } else {
                deleteUsesTrash = false
                legacyQueue.clear()
                legacyQueue.addAll(ids)
                legacyDeleted.clear()
                continueLegacy()
            }
        } catch (t: Throwable) {
            deleteChannel = DeleteChannel.NONE
            pendingSystemIds = emptyList()
            legacyQueue.clear()
            setMessage("삭제 요청을 만들지 못했어요: ${t.message ?: "알 수 없는 오류"}")
        }
    }

    private fun continueLegacy() {
        val ctx = getApplication<Application>()
        deleteChannel = DeleteChannel.LEGACY
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                _state.update { it.copy(pendingPlan = DeletePlan.NeedWritePermission(legacyQueue.size)) }
                return
            }
        }
        while (legacyQueue.isNotEmpty()) {
            val id = legacyQueue.first()
            val uri = if (deleteIsVideo) _state.value.allVideos.firstOrNull { it.id == id }?.uri
            else _state.value.allPhotos.firstOrNull { it.id == id }?.uri
            if (uri == null) {
                legacyQueue.removeFirst()
                continue
            }
            try {
                val rows = ctx.contentResolver.delete(uri, null, null)
                if (rows > 0) legacyDeleted.add(id)
                legacyQueue.removeFirst()
            } catch (e: RecoverableSecurityException) {
                // Android 10: 시스템이 건별 삭제 동의를 요청한다
                deleteUsesTrash = false
                _state.update {
                    it.copy(pendingPlan = DeletePlan.LaunchSystem(e.userAction.actionIntent.intentSender, legacyQueue.size, trashed = false))
                }
                return
            } catch (e: SecurityException) {
                legacyQueue.clear()
                deleteChannel = DeleteChannel.NONE
                setMessage("삭제 권한이 없어요. 설정에서 사진 접근 권한을 확인해 주세요.")
                return
            }
        }
        val done = legacyDeleted.toList()
        legacyDeleted.clear()
        deleteChannel = DeleteChannel.NONE
        finishDelete(done, trashed = false)
    }

    fun onWritePermissionResult(granted: Boolean) {
        if (pendingJpgStart) {
            pendingJpgStart = false
            if (granted) startJpgOptimize()
            else setMessage("🗜 JPG 최적화 새 파일을 저장하려면 저장공간 쓰기 권한이 필요해요.")
            return
        }
        if (granted) {
            continueLegacy()
        } else {
            legacyQueue.clear()
            deleteChannel = DeleteChannel.NONE
            setMessage("사진을 삭제하려면 저장공간 쓰기 권한이 필요해요.")
        }
    }

    fun onSystemDeleteResult(approved: Boolean) {
        when (deleteChannel) {
            DeleteChannel.SYSTEM -> {
                val ids = pendingSystemIds
                val trashed = deleteUsesTrash
                pendingSystemIds = emptyList()
                deleteChannel = DeleteChannel.NONE
                if (approved) finishDelete(ids, trashed) else {
                    deleteIsVideo = false
                    setMessage("삭제를 취소했어요.")
                }
            }

            DeleteChannel.LEGACY -> {
                if (approved) {
                    if (legacyQueue.isNotEmpty()) legacyDeleted.add(legacyQueue.removeFirst())
                    continueLegacy()
                } else {
                    legacyQueue.clear()
                    deleteChannel = DeleteChannel.NONE
                    val done = legacyDeleted.toList()
                    legacyDeleted.clear()
                    if (done.isNotEmpty()) finishDelete(done, trashed = false) else {
                        deleteIsVideo = false
                        setMessage("삭제를 취소했어요.")
                    }
                }
            }

            DeleteChannel.NONE -> Unit

            DeleteChannel.RESTORE -> {
                val ids = restoreIds
                restoreIds = emptyList()
                deleteChannel = DeleteChannel.NONE
                if (approved) finishRestore(ids) else setMessage("복원을 취소했어요.")
            }

            DeleteChannel.JPG_TRASH -> {
                val ids = jpgTrashIds
                val fromAlready = jpgTrashIsAlready
                jpgTrashIds = emptyList()
                jpgTrashIsAlready = false
                deleteChannel = DeleteChannel.NONE
                if (approved) {
                    if (fromAlready) {
                        val gone = ids.toSet()
                        _state.update { cur ->
                            cur.copy(jpgOptimize = cur.jpgOptimize?.let { j ->
                                j.copy(
                                    alreadyPairs = j.alreadyPairs.filterNot { it.original.id in gone },
                                    alreadySelectedIds = j.alreadySelectedIds - gone,
                                    showAlreadyTrash = false
                                )
                            })
                        }
                        finishJpgTrash(ids, already = true)
                    } else {
                        _state.update { cur -> cur.copy(jpgOptimize = cur.jpgOptimize?.copy(trashApproved = true)) }
                        finishJpgTrash(ids)
                    }
                } else if (fromAlready) {
                    setMessage("원본 휴지통 이동을 취소했어요. 원본은 그대로 있어요.")
                } else {
                    _state.update { cur -> cur.copy(jpgOptimize = cur.jpgOptimize?.copy(trashApproved = false)) }
                    setMessage("원본 휴지통 이동을 취소했어요. 원본은 그대로 있고 변환본은 ${JpgOptimizeRules.folderLabel()}에 저장돼 있어요.")
                }
            }
        }
    }

    fun onDeleteLaunchFailed(reason: String?) {
        val wasRestore = deleteChannel == DeleteChannel.RESTORE
        val wasJpgTrash = deleteChannel == DeleteChannel.JPG_TRASH
        deleteChannel = DeleteChannel.NONE
        if (wasJpgTrash) {
            jpgTrashIds = emptyList()
            jpgTrashIsAlready = false
            _state.update { cur -> cur.copy(jpgOptimize = cur.jpgOptimize?.copy(trashRequested = false, trashCount = 0, trashApproved = null)) }
            setMessage("원본 휴지통 확인창을 열지 못했어요${if (reason.isNullOrBlank()) "" else ": $reason"} — 변환본은 ${JpgOptimizeRules.folderLabel()}에 저장돼 있고 원본은 그대로 있어요.")
            return
        }
        pendingSystemIds = emptyList()
        restoreIds = emptyList()
        deleteIsVideo = false
        legacyQueue.clear()
        legacyDeleted.clear()
        if (wasRestore) {
            setMessage("복원 확인창을 열지 못했어요${if (reason.isNullOrBlank()) "" else ": $reason"} — 삼성 갤러리 → ≡ → 휴지통에서도 복구할 수 있어요.")
        } else {
            setMessage("삭제 확인창을 열지 못했어요${if (reason.isNullOrBlank()) "" else ": $reason"}")
        }
    }

    // ── ♻️ OS 30일 휴지통 조회·복원 (v1.5.0 · Android 11+) ───────────────────

    /** OS 휴지통 목록을 다시 읽는다 (쉼표 없이 UI에서 호출) */
    fun loadTrash() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            _state.update { it.copy(trashPhotos = emptyList(), trashLoading = false, trashLoaded = true) }
            return
        }
        if (_state.value.trashLoading) return
        _state.update { it.copy(trashLoading = true) }
        viewModelScope.launch {
            val videosAllowed = _state.value.hasVideoPermission && hasVideoPermission(getApplication())
            val list = withContext(Dispatchers.IO) {
                val images = runCatching { repository.loadTrashedImages() }.getOrDefault(emptyList())
                if (!videosAllowed) images
                else images + runCatching { repository.loadTrashedVideos() }.getOrDefault(emptyList())
            }.sortedWith(compareByDescending<TrashedPhoto> { it.dateTakenMs }.thenByDescending { it.id })
            _state.update { it.copy(trashPhotos = list, trashLoading = false, trashLoaded = true) }
        }
    }

    /**
     * ♻️ 선택한 휴지통 사진을 원래 갤러리로 복원한다.
     * MediaStore.createTrashRequest(resolver, uris, false) → OS 확인창 → 승인 시 즉시 복원.
     */
    fun restoreTrashed(ids: Collection<Long>) {
        val st = _state.value
        if (!TrashRestoreRules.canListTrash(Build.VERSION.SDK_INT)) {
            setMessage("♻️ 휴지통 복원은 Android 11 이상에서 지원돼요. 삼성 갤러리 → ≡ → 휴지통에서 복구해 주세요.")
            return
        }
        val targets = TrashRestoreRules.restoreTargets(ids, st.trashPhotos.map { it.id })
        if (targets.isEmpty()) {
            setMessage("♻️ 복원할 사진을 먼저 선택해 주세요.")
            return
        }
        val byId = st.trashPhotos.associateBy { it.id }
        val uris = targets.mapNotNull { byId[it]?.uri }
        if (uris.isEmpty()) {
            setMessage("♻️ 복원할 사진을 찾지 못했어요.")
            return
        }
        try {
            // setTrash = false → 휴지통에서 꺼내 원래 위치로 복원
            val pending = MediaStore.createTrashRequest(
                getApplication<Application>().contentResolver,
                uris,
                TrashRestoreRules.RESTORE_SET_TRASH
            )
            restoreIds = targets
            deleteChannel = DeleteChannel.RESTORE
            _state.update { it.copy(pendingPlan = DeletePlan.RestoreTrashed(pending.intentSender, targets)) }
        } catch (t: Throwable) {
            restoreIds = emptyList()
            deleteChannel = DeleteChannel.NONE
            setMessage("♻️ 복원 요청을 만들지 못했어요: ${t.message ?: "알 수 없는 오류"}")
        }
    }

    private fun finishRestore(ids: List<Long>) {
        if (ids.isEmpty()) {
            setMessage("복원된 사진이 없어요.")
            return
        }
        val idSet = ids.toSet()
        _state.update { st -> st.copy(trashPhotos = st.trashPhotos.filterNot { it.id in idSet }) }
        setMessage("♻️ 사진·동영상 ${ids.size}개를 원래 갤러리로 복원했어요. 갤러리를 새로고침할게요.")
        // 복원 완료 후 갤러리·동영상·휴지통을 자동으로 새로고침한다
        loadAttempted = false
        loadGallery()
        if (_state.value.hasVideoPermission) loadVideos()
        loadTrash()
    }

    private fun finishDelete(ids: List<Long>, trashed: Boolean) {
        if (deleteIsVideo) {
            finishDeleteVideos(ids, trashed)
            return
        }
        if (ids.isEmpty()) {
            setMessage("삭제된 사진이 없어요.")
            return
        }
        val idSet = ids.toSet()
        // 실제로 정리된 사진을 취향 학습에 '정리' 선택으로 누적한다 (특징 캐시를 지우기 전에)
        recordTaste(ids, kept = false)
        synchronized(cacheLock) {
            for (id in idSet) {
                featureCache.remove(id)
                featureStamp.remove(id)
            }
        }
        _state.update { st ->
            val remaining = st.allPhotos.filterNot { it.id in idSet }
            val filtered = applyFilter(remaining, st.albumId, st.periodDays, st.yearFilter, st.excludedBuckets)
            val remainingIds = remaining.mapTo(HashSet()) { it.id }
            // 🛡 v1.8.4 — 삭제된 사진이 속했던 그룹의 살아남은 형제를 자동으로 keptIds·reviewedKeepIds 에 넣는다.
            // 다음 캐시 재확인 때 이 형제들이 다시 정리 대상으로 잡히지 않게 한다.
            val review = ReviewHistoryRules.afterFinishDelete(
                keptIds = st.keptIds,
                reviewedKeepIds = st.reviewedKeepIds,
                deletedIds = idSet,
                groupPhotoIds = st.groups.map { it.photoIds },
                remainingIds = remainingIds
            )
            st.copy(
                allPhotos = remaining,
                filteredPhotos = filtered,
                timelineSelectedIds = st.timelineSelectedIds - idSet,
                missingSelectedIds = st.missingSelectedIds - idSet,
                missingIncludedIds = st.missingIncludedIds - idSet,
                favoriteIds = st.favoriteIds - idSet,
                ungroupedIds = st.ungroupedIds - idSet,
                keptIds = review.keptIds,
                reviewedKeepIds = review.reviewedKeepIds,
                explicitDropIds = st.explicitDropIds - idSet,
                notes = st.notes - idSet,
                swipeUndo = st.swipeUndo.filterNot { it.photoId in idSet },
                cachedCount = countCached(filtered)
            )
        }
        keptCustomized = true
        saveNotesAsync()
        // 🛡 v1.8.5 — 삭제 직후 regroup 의 복구 수 기준선을 맞춘다
        baselineKept = _state.value.keptIds
        if (_state.value.phase == Phase.RESULT) {
            regroup()
        } else {
            persistSession()
        }
        setMessage(
            if (trashed) "🗑 사진 ${ids.size}장을 30일 휴지통으로 옮겼어요. ♻️ 휴지통 복원 버튼으로 30일 안에 되돌릴 수 있어요."
            else "사진 ${ids.size}장을 정리했어요."
        )
        if (trashed) loadTrash()
    }

    private fun finishDeleteVideos(ids: List<Long>, trashed: Boolean) {
        deleteIsVideo = false
        if (ids.isEmpty()) {
            setMessage("삭제된 동영상이 없어요.")
            return
        }
        val idSet = ids.toSet()
        _state.update { st ->
            st.copy(
                allVideos = st.allVideos.filterNot { it.id in idSet },
                videoSelectedIds = st.videoSelectedIds - idSet
            )
        }
        setMessage(
            if (trashed) "🗑 동영상 ${ids.size}개를 30일 휴지통으로 옮겼어요. ♻️ 휴지통 복원 버튼으로 30일 안에 되돌릴 수 있어요."
            else "동영상 ${ids.size}개를 정리했어요."
        )
        if (trashed) loadTrash()
    }

    // ── 📍 GPS 보강 (v1.5.0 · EXIF 위치만 읽어 기존 캐시에 채움 · 기기 안에서만) ────────

    /**
     * 위치 권한이 허용된 경우, 특징 캐시에 GPS가 없는(또는 v1.4.1 이전 캐시) 사진의
     * EXIF 위치만 읽어 캐시를 보강한다. 재분석 없이도 바로 장소별 묶음이 동작하게 한다.
     */
    fun enrichGpsIfPermitted() {
        val app = getApplication<Application>()
        if (!hasLocationPermission(app)) return
        if (gpsEnrichJob?.isActive == true) return
        val photos = _state.value.filteredPhotos
        val candidates = photos.filter { p ->
            val f = cachedFeatureOf(p)
            val tried = synchronized(gpsTried) { p.id in gpsTried }
            f != null && f.lat == null && !tried
        }
        if (candidates.isEmpty()) return
        _state.update { it.copy(gpsEnriching = true) }
        gpsEnrichJob = viewModelScope.launch {
            val toSave: MutableList<CachedFeature> = Collections.synchronizedList(ArrayList())
            val updated = AtomicInteger(0)
            try {
                coroutineScope {
                    val permits = Semaphore(ANALYSIS_PARALLELISM)
                    candidates.map { photo ->
                        async(Dispatchers.IO) {
                            permits.withPermit {
                                val loc = try {
                                    analyzer.readLocation(photo.uri)
                                } catch (t: Throwable) {
                                    null
                                }
                                synchronized(gpsTried) { gpsTried.add(photo.id) }
                                if (loc != null) {
                                    val f = cachedFeatureOf(photo)
                                    if (f != null && f.lat == null) {
                                        val enriched = f.copy(lat = loc.first, lon = loc.second)
                                        putCache(photo, enriched)
                                        toSave.add(CachedFeature(photo.id, photo.dateModifiedMs, enriched))
                                        updated.incrementAndGet()
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                val batch = synchronized(toSave) { toSave.toList() }
                if (batch.isNotEmpty()) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching { featureStore.append(batch) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // GPS 보강 실패는 치명적이지 않다 — 날짜·시간 묶음으로 계속 동작
            }
            val n = updated.get()
            _state.update { it.copy(gpsEnriching = false) }
            if (n > 0 && _state.value.phase == Phase.RESULT) {
                setMessage("📍 사진 ${n}장의 촬영 위치를 읽어 장소별로 묶었어요.")
                regroup()
            }
        }
    }

    fun consumePlan() {
        _state.update { it.copy(pendingPlan = null) }
    }

    // ── 📚 1년 베스트 앨범 폴더로 모아 담기 (Pictures/베스트앨범_{연도}/) ──────────

    /** 📚 {연도}년 500장(300장) 앨범 추천 → Pictures/베스트앨범_{연도}_{장수}/ 폴더로 원본 화질 복사 */
    fun startPickExport(year: Int, limit: Int, photos: List<GalleryPhoto>) {
        startAlbumExport(
            tag = "pick-$year-$limit",
            year = year,
            photos = photos,
            folder = YearAlbumExporter.pickFolderName(year, limit)
        )
    }

    private fun startAlbumExport(tag: String, year: Int, photos: List<GalleryPhoto>, folder: String) {
        if (photos.isEmpty()) {
            setMessage("이 해에 담을 베스트 컷이 아직 없어요. ⭐ 즐겨찾기하거나 추억 추천 분석을 먼저 해 주세요.")
            return
        }
        if (_state.value.export?.running == true) return
        _state.update {
            it.copy(
                export = ExportState(
                    year = year,
                    tag = tag,
                    total = photos.size,
                    folderLabel = YearAlbumExporter.folderLabelFor(folder),
                    running = true
                )
            )
        }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val outcome = YearAlbumExporter.export(app, year, photos, onProgress = { done, copied, skipped, failed ->
                _state.update { st ->
                    st.export?.let { ex ->
                        st.copy(export = ex.copy(done = done, copied = copied, skipped = skipped, failed = failed))
                    } ?: st
                }
            }, folder = folder)
            _state.update { st ->
                st.export?.let { ex ->
                    st.copy(
                        export = ex.copy(
                            done = ex.total,
                            copied = outcome.copied,
                            skipped = outcome.skipped,
                            failed = outcome.failed,
                            running = false,
                            finished = true,
                            folderLabel = outcome.folderLabel,
                            error = outcome.error
                        )
                    )
                } ?: st
            }
        }
    }

    fun dismissExport() {
        _state.update { it.copy(export = null) }
    }

    // ── 메시지 · 자가 점검 ───────────────────────────────────────────────

    fun setMessage(msg: String) {
        _state.update { it.copy(message = msg) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun openSelfCheck() {
        val results = SelfCheck.run()
        _state.update { it.copy(showSelfCheck = true, selfCheck = results) }
    }

    fun closeSelfCheck() {
        _state.update { it.copy(showSelfCheck = false) }
    }

    override fun onCleared() {
        super.onCleared()
        analysisJob?.cancel()
        regroupJob?.cancel()
        gpsEnrichJob?.cancel()
        loadVideosJob?.cancel()
        jpgJob?.cancel()
        analyzer.close()
        // 대기 중인 저장이 모두 끝난 뒤 마지막 세션과 메모를 한 번 더 남긴다 (분석 중 닫혀도 이어하기 유지)
        runCatching {
            val snap = snapshotSession()
            val notes = _state.value.notes
            saveExecutor.submit {
                runCatching { sessionStore.save(snap) }
                runCatching { notesStore.save(notes) }
            }.get(1, TimeUnit.SECONDS)
        }
        runCatching { saveExecutor.shutdown() }
    }

    companion object {
        const val ANALYSIS_PARALLELISM = 3
        /** 분석 중 이 장수마다 특징 캐시 파일에 덧붙여 저장한다 */
        const val CACHE_SAVE_EVERY = 20
        /** 스와이프 실행 취소 스택 최대 개수 */
        const val SWIPE_UNDO_LIMIT = 30

        fun hasMediaPermission(context: android.content.Context): Boolean {
            val permission = requiredMediaPermission()
            return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

        fun requiredMediaPermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE

        /** 📍 사진 위치 정보(EXIF GPS) 읽기 권한 — Android 10+ 에서만 의미가 있으며, 선택 권한이다 */
        fun hasLocationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
            return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

        /** 🎬 v1.8.0 동영상 접근 권한 — Android 13+ READ_MEDIA_VIDEO, Android 12 이하 READ_EXTERNAL_STORAGE */
        fun requiredVideoPermission(): String =
            VideoCleanup.requiredPermission(Build.VERSION.SDK_INT)

        fun hasVideoPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, requiredVideoPermission()) == PackageManager.PERMISSION_GRANTED
    }
}
