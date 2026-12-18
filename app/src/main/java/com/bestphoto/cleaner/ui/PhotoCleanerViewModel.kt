package com.bestphoto.cleaner.ui

import android.Manifest
import android.app.Application
import android.app.RecoverableSecurityException
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bestphoto.cleaner.analysis.ClusteredPhoto
import com.bestphoto.cleaner.analysis.PhotoAnalyzer
import com.bestphoto.cleaner.analysis.PhotoFeatures
import com.bestphoto.cleaner.analysis.PhotoGrouping
import com.bestphoto.cleaner.analysis.PhotoScoring
import com.bestphoto.cleaner.analysis.SelfCheck
import com.bestphoto.cleaner.data.CachedFeature
import com.bestphoto.cleaner.data.FeatureCacheStore
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.GalleryRepository
import com.bestphoto.cleaner.data.PersistedSession
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.SessionStore
import com.bestphoto.cleaner.data.ShootMode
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
    val mode: ShootMode
)

/** 유사 사진 그룹 (사진은 점수 내림차순) */
data class PhotoGroupUi(
    val photos: List<ScoredPhoto>,
    val bestSharp: Float
) {
    val isMulti: Boolean get() = photos.size > 1
    val bestSharpPhoto: ScoredPhoto get() = photos.first()
}

enum class Phase { NEEDS_SCAN, ANALYZING, RESULT }

/** 메인 화면 상단 2개 탭 */
enum class HomeTab(val label: String) {
    BEST("✨ 베스트 컷 정리"),
    TIMELINE("📅 날짜별 타임라인")
}

/** 시스템 삭제 확인창·레거시 권한 요청을 UI가 실행하도록 전달하는 계획 */
sealed interface DeletePlan {
    /** 시스템 삭제 확인 다이얼로그(API 30+ createDeleteRequest 또는 API 29 복구 권한) */
    data class LaunchSystem(val sender: IntentSender, val count: Int) : DeletePlan

    /** Android 9 이하에서 직접 삭제 전 WRITE_EXTERNAL_STORAGE 런타임 권한 요청 */
    data class NeedWritePermission(val count: Int) : DeletePlan

    data object None : DeletePlan
}

data class UiState(
    val hasPermission: Boolean = false,
    val loadingGallery: Boolean = false,
    val allPhotos: List<GalleryPhoto> = emptyList(),
    val filteredPhotos: List<GalleryPhoto> = emptyList(),
    val mode: ShootMode = ShootMode.PERSON,
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val albumId: String? = null,
    val periodDays: Int = 0,
    val tab: HomeTab = HomeTab.BEST,
    val phase: Phase = Phase.NEEDS_SCAN,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val groups: List<PhotoGroupUi> = emptyList(),
    val analyzedCount: Int = 0,
    val keptIds: Set<Long> = emptySet(),
    /** 지금 필터된 사진 중 기기 내부 캐시(feature cache)에 특징이 있는 장수 */
    val cachedCount: Int = 0,
    /** 이번 분석에서 캐시로 즉시 복원한 장수 (AnalyzingCard·ScanCard 안내용) */
    val restoredCount: Int = 0,
    /** 날짜별 타임라인에서 삭제(정리) 대상으로 체크한 사진 id */
    val timelineSelectedIds: Set<Long> = emptySet(),
    val pendingPlan: DeletePlan? = null,
    val message: String? = null,
    val showSelfCheck: Boolean = false,
    val selfCheck: List<SelfCheck.Result> = emptyList()
)

class PhotoCleanerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GalleryRepository(application)
    private val analyzer = PhotoAnalyzer(application)
    private val featureStore = FeatureCacheStore(application)
    private val sessionStore = SessionStore(application)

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
    private var pendingRestoreKept: Set<Long>? = null
    private var analysisInProgress = false
    private var analysisDone = false
    private val saveExecutor = Executors.newSingleThreadExecutor()

    private enum class DeleteChannel { NONE, SYSTEM, LEGACY }
    private enum class DeleteOrigin { BEST, TIMELINE }
    private var deleteChannel = DeleteChannel.NONE
    private var deleteOrigin = DeleteOrigin.BEST
    private var pendingSystemIds: List<Long> = emptyList()
    private val legacyQueue = ArrayDeque<Long>()
    private val legacyDeleted = ArrayList<Long>()

    init {
        val saved = runCatching { sessionStore.load() }.getOrNull()
        if (saved != null) {
            keptCustomized = saved.keptCustomized
            pendingRestoreKept = if (saved.keptCustomized) saved.keptIds.toSet() else null
            analysisInProgress = saved.analysisInProgress
            analysisDone = saved.analysisDone
            _state.value = UiState(
                mode = ShootMode.fromKey(saved.mode),
                sensitivity = Sensitivity.fromKey(saved.sensitivity),
                albumId = saved.albumId,
                periodDays = saved.periodDays,
                tab = runCatching { HomeTab.valueOf(saved.tab) }.getOrDefault(HomeTab.BEST),
                timelineSelectedIds = saved.timelineSelectedIds.toSet()
            )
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
            analysisDone = analysisDone
        )
    }

    /** 마지막 화면 상태(탭·모드·민감도·수동 선택·분석 진행 여부)를 내부 저장소에 남긴다 */
    fun persistSession() {
        if (!sessionReady) return
        val snap = snapshotSession()
        runCatching { saveExecutor.execute { runCatching { sessionStore.save(snap) } } }
    }

    // ── 권한 · 갤러리 로딩 ──────────────────────────────────────────────

    fun syncPermission() {
        val granted = hasMediaPermission(getApplication())
        val st = _state.value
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
            _state.update { it.copy(hasPermission = false) }
        }
    }

    fun onPermissionGranted() {
        loadAttempted = false
        syncPermission()
    }

    fun onPermissionDenied() {
        _state.update { it.copy(hasPermission = false) }
    }

    fun loadGallery() {
        if (loadJob?.isActive == true) return
        loadAttempted = true
        analysisJob?.cancel()
        regroupJob?.cancel()
        // 새로고침 전에 결과 화면을 보고 있었다면 사용자가 직접 바꿔 둔 남길 사진을 다시 채워 넣는다
        if (keptCustomized && _state.value.phase == Phase.RESULT) pendingRestoreKept = _state.value.keptIds
        _state.update { it.copy(loadingGallery = true) }
        loadJob = viewModelScope.launch {
            val photos = withContext(Dispatchers.IO) { repository.loadAllImages() }
            withContext(Dispatchers.IO) { syncFeatureCacheWithDisk(photos) }
            val validIds = photos.mapTo(HashSet()) { it.id }
            var filteredNow: List<GalleryPhoto> = emptyList()
            var cachedNow = 0
            _state.update { st ->
                val album = st.albumId?.takeIf { id -> photos.any { it.bucketId == id } }
                val filtered = applyFilter(photos, album, st.periodDays)
                val cached = countCached(filtered)
                filteredNow = filtered
                cachedNow = cached
                st.copy(
                    loadingGallery = false,
                    allPhotos = photos,
                    filteredPhotos = filtered,
                    albumId = album,
                    phase = Phase.NEEDS_SCAN,
                    groups = emptyList(),
                    keptIds = emptySet(),
                    analyzedCount = 0,
                    progressDone = 0,
                    progressTotal = 0,
                    restoredCount = 0,
                    cachedCount = cached,
                    timelineSelectedIds = st.timelineSelectedIds.filterTo(HashSet()) { it in validIds }
                )
            }
            onGalleryLoaded(filteredNow, cachedNow)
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

    // ── 필터 · 모드 · 탭 ───────────────────────────────────────────────

    private fun applyFilter(photos: List<GalleryPhoto>, albumId: String?, periodDays: Int): List<GalleryPhoto> {
        val cutoff = if (periodDays > 0) System.currentTimeMillis() - periodDays * 86_400_000L else 0L
        return photos.filter { p ->
            (albumId == null || p.bucketId == albumId) && (cutoff == 0L || p.dateTakenMs >= cutoff)
        }
    }

    fun setTab(tab: HomeTab) {
        if (_state.value.tab == tab) return
        _state.update { it.copy(tab = tab) }
        persistSession()
    }

    fun setMode(mode: ShootMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    fun setSensitivity(sensitivity: Sensitivity) {
        if (_state.value.sensitivity == sensitivity) return
        _state.update { it.copy(sensitivity = sensitivity) }
        persistSession()
        if (_state.value.phase == Phase.RESULT) regroup()
    }

    fun setAlbum(albumId: String?) {
        if (_state.value.albumId == albumId) return
        resetForFilter { st ->
            val filtered = applyFilter(st.allPhotos, albumId, st.periodDays)
            st.copy(albumId = albumId, filteredPhotos = filtered)
        }
    }

    fun setPeriodDays(days: Int) {
        if (_state.value.periodDays == days) return
        resetForFilter { st ->
            val filtered = applyFilter(st.allPhotos, st.albumId, days)
            st.copy(periodDays = days, filteredPhotos = filtered)
        }
    }

    private fun resetForFilter(transform: (UiState) -> UiState) {
        analysisJob?.cancel()
        regroupJob?.cancel()
        analysisInProgress = false
        analysisDone = false
        pendingRestoreKept = null
        _state.update { st ->
            val next = transform(st)
            next.copy(
                phase = Phase.NEEDS_SCAN,
                groups = emptyList(),
                keptIds = emptySet(),
                analyzedCount = 0,
                progressDone = 0,
                progressTotal = 0,
                restoredCount = 0,
                cachedCount = countCached(next.filteredPhotos),
                timelineSelectedIds = emptySet()
            )
        }
        persistSession()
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

    private fun computeGroups(
        photos: List<GalleryPhoto>,
        mode: ShootMode,
        sens: Sensitivity,
        features: Map<Long, PhotoFeatures>
    ): GroupComputation {
        val items = ArrayList<ClusteredPhoto<GalleryPhoto>>(photos.size)
        for (p in photos) {
            val f = features[p.id] ?: continue
            items.add(ClusteredPhoto(p, p.dateTakenMs, f))
        }
        val clusters = PhotoGrouping.cluster(items, sens)
        val scoredGroups = clusters.map { cluster ->
            val scored = cluster.map { cp ->
                ScoredPhoto(cp.item, cp.features, PhotoScoring.score(cp.features, mode), mode)
            }.sortedWith(compareByDescending<ScoredPhoto> { it.score }.thenBy { it.photo.id })
            val bestSharp = scored.maxOf { PhotoScoring.sharp(it.features, mode) }
            PhotoGroupUi(scored, bestSharp)
        }
        val multi = scoredGroups.filter { it.photos.size > 1 }
            .sortedByDescending { g -> g.photos.maxOf { it.photo.dateTakenMs } }
        val singles = scoredGroups.filter { it.photos.size == 1 }
            .sortedByDescending { g -> g.photos[0].photo.dateTakenMs }
        val kept = multi.map { it.photos.first().photo.id }.toSet()
        return GroupComputation(multi + singles, kept, items.size)
    }

    /** 캐시된 특징으로 즉시 다시 채점·묶기 (모드/민감도 변경, 삭제 후, 캐시 복원) */
    private fun regroup() {
        regroupJob?.cancel()
        val snapshot = _state.value
        val mode = snapshot.mode
        val sens = snapshot.sensitivity
        val photos = snapshot.filteredPhotos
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
            val comp = withContext(Dispatchers.Default) { computeGroups(photos, mode, sens, features) }
            var appliedPending = false
            _state.update { cur ->
                when {
                    cur.mode != mode || cur.sensitivity != sens -> cur
                    comp.count == 0 -> cur.copy(
                        phase = Phase.NEEDS_SCAN,
                        restoredCount = 0,
                        message = "사진을 읽을 수 없어 분석하지 못했어요. 다른 사진이나 필터로 다시 시도해 주세요."
                    )
                    else -> {
                        val groupIds = HashSet<Long>()
                        comp.groups.forEach { g -> g.photos.forEach { groupIds.add(it.photo.id) } }
                        val pending = pendingRestoreKept
                        val restored = pending?.filterTo(HashSet()) { it in groupIds }
                        appliedPending = restored != null
                        val kept = if (!restored.isNullOrEmpty()) restored else comp.keptIds
                        cur.copy(
                            phase = Phase.RESULT,
                            groups = comp.groups,
                            keptIds = kept,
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
            if (now.phase == Phase.RESULT && now.mode == mode && now.sensitivity == sens) {
                if (appliedPending) pendingRestoreKept = null
                analysisDone = true
                analysisInProgress = false
                persistSession()
            } else if (now.phase == Phase.NEEDS_SCAN) {
                analysisInProgress = false
                persistSession()
            }
        }
    }

    // ── 남길 사진 선택 ──────────────────────────────────────────────────

    fun toggleKeep(photoId: Long) {
        _state.update { st ->
            val kept = if (photoId in st.keptIds) st.keptIds - photoId else st.keptIds + photoId
            st.copy(keptIds = kept)
        }
        keptCustomized = true
        persistSession()
    }

    fun keepOnly(photoId: Long, groupPhotoIds: Set<Long>) {
        _state.update { st ->
            st.copy(keptIds = (st.keptIds - groupPhotoIds) + photoId)
        }
        keptCustomized = true
        persistSession()
    }

    private fun deleteTargets(st: UiState): List<GalleryPhoto> {
        val out = ArrayList<GalleryPhoto>()
        for (g in st.groups) {
            if (g.photos.size <= 1) continue
            for (p in g.photos) {
                if (p.photo.id !in st.keptIds) out.add(p.photo)
            }
        }
        return out
    }

    // ── 날짜별 타임라인 선택 ────────────────────────────────────────────

    fun toggleTimelineSelection(photoId: Long) {
        _state.update { st ->
            val sel = if (photoId in st.timelineSelectedIds) st.timelineSelectedIds - photoId
            else st.timelineSelectedIds + photoId
            st.copy(timelineSelectedIds = sel)
        }
        persistSession()
    }

    /** 날짜 머리글의 "이날 전체" — 그날 사진이 모두 선택돼 있으면 해제, 아니면 전부 선택 */
    fun toggleDaySelection(photoIds: Collection<Long>) {
        if (photoIds.isEmpty()) return
        _state.update { st ->
            val ids = photoIds.toSet()
            val allSelected = ids.all { it in st.timelineSelectedIds }
            val sel = if (allSelected) st.timelineSelectedIds - ids else st.timelineSelectedIds + ids
            st.copy(timelineSelectedIds = sel)
        }
        persistSession()
    }

    fun clearTimelineSelection() {
        if (_state.value.timelineSelectedIds.isEmpty()) return
        _state.update { it.copy(timelineSelectedIds = emptySet()) }
        persistSession()
    }

    // ── 실제 삭제 (Android 11+ 공식 MediaStore 삭제 API + 이하 버전 호환) ───────

    /** 베스트 컷 정리 탭: 그룹에서 '지움'으로 남은 사진 일괄 삭제 */
    fun startDelete() {
        val targets = deleteTargets(_state.value)
        if (targets.isEmpty()) {
            setMessage("지울 사진이 없습니다.")
            return
        }
        startDeleteTargets(targets, DeleteOrigin.BEST)
    }

    /** 날짜별 타임라인 탭: 체크한 사진만 골라서 삭제 */
    fun startTimelineDelete() {
        val st = _state.value
        val targets = st.allPhotos.filter { it.id in st.timelineSelectedIds }
        if (targets.isEmpty()) {
            setMessage("정리할 사진을 먼저 체크해 주세요.")
            return
        }
        startDeleteTargets(targets, DeleteOrigin.TIMELINE)
    }

    private fun startDeleteTargets(targets: List<GalleryPhoto>, origin: DeleteOrigin) {
        val resolver = getApplication<Application>().contentResolver
        deleteOrigin = origin
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pending = MediaStore.createDeleteRequest(resolver, targets.map { it.uri })
                pendingSystemIds = targets.map { it.id }
                deleteChannel = DeleteChannel.SYSTEM
                _state.update { it.copy(pendingPlan = DeletePlan.LaunchSystem(pending.intentSender, targets.size)) }
            } else {
                legacyQueue.clear()
                legacyQueue.addAll(targets.map { it.id })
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
            val photo = _state.value.allPhotos.firstOrNull { it.id == id }
            if (photo == null) {
                legacyQueue.removeFirst()
                continue
            }
            try {
                val rows = ctx.contentResolver.delete(photo.uri, null, null)
                if (rows > 0) legacyDeleted.add(id)
                legacyQueue.removeFirst()
            } catch (e: RecoverableSecurityException) {
                // Android 10: 시스템이 건별 삭제 동의를 요청한다
                _state.update {
                    it.copy(pendingPlan = DeletePlan.LaunchSystem(e.userAction.actionIntent.intentSender, legacyQueue.size))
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
        finishDelete(done)
    }

    fun onWritePermissionResult(granted: Boolean) {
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
                pendingSystemIds = emptyList()
                deleteChannel = DeleteChannel.NONE
                if (approved) finishDelete(ids) else setMessage("삭제를 취소했어요.")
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
                    if (done.isNotEmpty()) finishDelete(done) else setMessage("삭제를 취소했어요.")
                }
            }

            DeleteChannel.NONE -> Unit
        }
    }

    fun onDeleteLaunchFailed(reason: String?) {
        deleteChannel = DeleteChannel.NONE
        pendingSystemIds = emptyList()
        legacyQueue.clear()
        legacyDeleted.clear()
        setMessage("삭제 확인창을 열지 못했어요${if (reason.isNullOrBlank()) "" else ": $reason"}")
    }

    private fun finishDelete(ids: List<Long>) {
        if (ids.isEmpty()) {
            setMessage("삭제된 사진이 없어요.")
            return
        }
        val idSet = ids.toSet()
        synchronized(cacheLock) {
            for (id in idSet) {
                featureCache.remove(id)
                featureStamp.remove(id)
            }
        }
        _state.update { st ->
            val remaining = st.allPhotos.filterNot { it.id in idSet }
            val filtered = applyFilter(remaining, st.albumId, st.periodDays)
            st.copy(
                allPhotos = remaining,
                filteredPhotos = filtered,
                timelineSelectedIds = st.timelineSelectedIds - idSet,
                cachedCount = countCached(filtered)
            )
        }
        if (_state.value.phase == Phase.RESULT) {
            regroup()
        } else {
            persistSession()
        }
        setMessage("사진 ${ids.size}장을 정리했어요.")
    }

    fun consumePlan() {
        _state.update { it.copy(pendingPlan = null) }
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
        analyzer.close()
        // 대기 중인 저장이 모두 끝난 뒤 마지막 세션을 한 번 더 남긴다 (분석 중 닫혀도 이어하기 유지)
        runCatching {
            val snap = snapshotSession()
            saveExecutor.submit { runCatching { sessionStore.save(snap) } }.get(1, TimeUnit.SECONDS)
        }
        runCatching { saveExecutor.shutdown() }
    }

    companion object {
        const val ANALYSIS_PARALLELISM = 3
        /** 분석 중 이 장수마다 특징 캐시 파일에 덧붙여 저장한다 */
        const val CACHE_SAVE_EVERY = 20

        fun hasMediaPermission(context: android.content.Context): Boolean {
            val permission = requiredMediaPermission()
            return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

        fun requiredMediaPermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}
