package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.GalleryPhoto
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 🗜 v1.8.2 JPG 용량 최적화 — 화질·해상도 프리셋 3종 (순수 Kotlin · 자가 점검 가능)
 *
 * - [KEEP85]  해상도 그대로 · 화질 85% (기본 추천) — 눈으로 구분 거의 안 되고 보통 40~70% 절감
 * - [KEEP90]  해상도 그대로 · 화질 90% (초고화질 유지)
 * - [EDGE2560] 긴 변 최대 2560px · 화질 82% (더 가볍게)
 */
enum class JpgPreset(
    val key: String,
    val label: String,
    val title: String,
    val desc: String,
    val quality: Int,
    val maxLongEdge: Int?
) {
    KEEP85(
        key = "keep85",
        label = "해상도 그대로 · 화질 85% (기본 추천)",
        title = "해상도 그대로 · 화질 85%",
        desc = "기본 추천 — 눈으로 구분 거의 안 되고 보통 40~70% 절감돼요",
        quality = 85,
        maxLongEdge = null
    ),
    KEEP90(
        key = "keep90",
        label = "해상도 그대로 · 화질 90% (초고화질 유지)",
        title = "해상도 그대로 · 화질 90%",
        desc = "초고화질 유지 — 절감 폭은 조금 작지만 화질을 최대한 지켜요",
        quality = 90,
        maxLongEdge = null
    ),
    EDGE2560(
        key = "edge2560",
        label = "긴 변 최대 2560px · 화질 82% (더 가볍게)",
        title = "긴 변 최대 2560px · 화질 82%",
        desc = "더 가볍게 — 긴 변을 2560px로 줄여 용량을 가장 크게 아껴요",
        quality = 82,
        maxLongEdge = 2560
    );

    companion object {
        fun fromKey(key: String?): JpgPreset = entries.firstOrNull { it.key == key } ?: KEEP85
    }
}

/** 🗜 v1.8.2 대용량 일괄 추천 조건 필터 */
enum class JpgBatchFilter(val key: String, val label: String) {
    MB3("3mb", "3MB+"),
    MB5("5mb", "5MB+"),
    PNG_HEIC("png_heic", "PNG·HEIC만"),
    ALL("all", "전체 대상");

    companion object {
        fun fromKey(key: String?): JpgBatchFilter = entries.firstOrNull { it.key == key } ?: MB3
    }
}

/** 사진 한 장의 최적화 결과 상태 */
enum class JpgItemStatus(val key: String, val label: String) {
    CONVERTED("converted", "변환 완료"),
    SKIPPED("skipped", "이미 최적화됨(건너뜀)"),
    FAILED("failed", "실패")
}

/** 사진 한 장의 최적화 결과 */
data class JpgItemResult(
    val id: Long,
    val name: String,
    val status: JpgItemStatus,
    val originalBytes: Long,
    val newBytes: Long = 0L,
    val newName: String = "",
    val reason: String = ""
)

/** 완료 리포트 — 변환 완료 N장 · 건너뜀 M장 · 실패 K장 · 총 절감 X.XX GB (YY%) */
data class JpgOptimizeReport(
    val converted: Int,
    val skipped: Int,
    val failed: Int,
    val originalBytes: Long,
    val savedBytes: Long,
    val items: List<JpgItemResult> = emptyList()
) {
    val percent: Int
        get() = if (originalBytes > 0L) (savedBytes * 100.0 / originalBytes).roundToInt().coerceIn(0, 100) else 0
}

/** 🔎 v1.8.4 이미 최적화된 변환본(`*_opt.jpg`)과 그 원본의 짝 — 원본만 OS 휴지통으로 보내면 중복이 사라진다 */
data class OptimizedOriginalPair(
    val copy: GalleryPhoto,
    val original: GalleryPhoto,
    /** 양쪽 촬영 시각 차이(ms). 한쪽이라도 촬영 시각을 모르면 null */
    val dateDiffMs: Long?
) {
    /** 원본에서 변환본을 뺀 절감 용량(바이트) */
    val savedBytes: Long get() = (original.sizeBytes - copy.sizeBytes).coerceAtLeast(0L)
}

/**
 * 🗜 v1.8.2 JPG 용량 최적화의 안전·품질 가드 규칙 (순수 Kotlin · 자가 점검 가능)
 *
 * - 더 작아질 때만 저장: 압축 결과가 원본의 97% 미만(≥3% 절감)일 때만 새 파일을 만든다.
 * - EXIF 정방향 회전 계산: 원본 EXIF 방향값을 90° 단위 회전 + 좌우/상하 반전으로 풀어 저장은 항상 NORMAL.
 * - 원본 휴지통 필터: 변환 성공 + 용량이 줄어든 사진만 휴지통 후보(실패·건너뜀은 절대 제외).
 * - 중복 파일명 방지 · 변환본(최적화_JPG) 재변환 방지.
 */
object JpgOptimizeRules {
    /** 새 JPG를 저장하는 Pictures 하위 폴더 이름 */
    const val OPTIMIZED_FOLDER = "최적화_JPG"

    /**
     * 절감 가드: 새 바이트가 원본의 97% 미만(= 3% 이상 절감)일 때만 저장한다.
     * 정수 비교(newBytes * 100 < originalBytes * 97)로 부동소수 오차를 피한다.
     */
    const val SAVE_THRESHOLD_PERCENT = 97L
    const val MIN_SAVING_PERCENT = 3

    /** 안전 디코딩 상한 — 이 화소(약 32MP)를 넘으면 inSampleSize를 2배씩 올린다 (1억 화소 OOM 방지) */
    const val MAX_SAFE_DECODE_PIXELS = 32_000_000L

    const val MB = 1024L * 1024L
    const val GB = 1024L * 1024L * 1024L

    // EXIF 방향값 (androidx ExifInterface.ORIENTATION_* 와 같은 값 — 순수 Kotlin 유지를 위해 상수로 둔다)
    const val EXIF_NORMAL = 1
    const val EXIF_FLIP_HORIZONTAL = 2
    const val EXIF_ROTATE_180 = 3
    const val EXIF_FLIP_VERTICAL = 4
    const val EXIF_TRANSPOSE = 5
    const val EXIF_ROTATE_90 = 6
    const val EXIF_TRANSVERSE = 7
    const val EXIF_ROTATE_270 = 8

    /** 갤러리에 보이는 폴더 이름 */
    fun folderName(): String = OPTIMIZED_FOLDER

    /** 화면에 보여 줄 새 저장 폴더: Pictures/최적화_JPG/ */
    fun folderLabel(): String = "Pictures/$OPTIMIZED_FOLDER/"

    /** 이미 변환본 폴더(최적화_JPG)에 있는 사진인지 — 재변환 방지용 */
    fun isOptimizedCopy(p: GalleryPhoto): Boolean {
        val b = p.bucketName.replace(" ", "")
        return b.contains(OPTIMIZED_FOLDER, ignoreCase = true)
    }

    /**
     * 🛡 v1.8.4 정리 대상 풀 — 변환본(최적화_JPG)은 추천·나들이 묶기·빠진 사진 분류에서 자동 제외한다.
     * (allPhotos 에는 그대로 남아 원본 매칭·타임라인 확인에 쓴다)
     */
    fun cleanupPool(photos: List<GalleryPhoto>): List<GalleryPhoto> = photos.filterNot { isOptimizedCopy(it) }

    // ── ♻️ v1.8.4 원본 휴지통 기본값 · 사후 정리 · 이미 최적화된 원본 찾기 ─────────────────

    /** OS 30일 휴지통(MediaStore.createTrashRequest)을 지원하는 최소 API (Android 11) */
    const val TRASH_MIN_SDK = 30

    /** 이미 최적화된 원본 매칭 시 촬영 시각 허용 오차(ms) */
    const val ALREADY_MATCH_WINDOW_MS = 2_000L

    /** API 30+ 는 OS 30일 휴지통으로 안전하게 보낼 수 있어 기본 ON, 이하는 영구 삭제 위험이 있어 기본 OFF */
    fun defaultTrashOriginals(sdkInt: Int): Boolean = sdkInt >= TRASH_MIN_SDK

    /** 저장된 설정이 있으면 그대로 기억하고, 없으면(v1~v5 또는 첫 실행) 기기 API 기본값 */
    fun resolveTrashOriginals(saved: Boolean?, sdkInt: Int): Boolean = saved ?: defaultTrashOriginals(sdkInt)

    fun supportsTrash(sdkInt: Int): Boolean = sdkInt >= TRASH_MIN_SDK

    /** 30일 휴지통의 솔직한 안내 — 토글 설명·완료 카드에 쓴다 */
    fun trashHonestNotice(): String =
        "30일 휴지통으로 옮겨야 중복이 사라지며, 휴지통 안 파일은 30일 뒤 자동 삭제됩니다. " +
            "지금 바로 용량을 비우려면 삼성 갤러리 → ≡ → 휴지통 → 비우기를 눌러 주세요."

    /**
     * ♻️ v1.8.4 완료 화면 사후 정리 — 변환 성공 + 더 작아진 원본 중 아직 갤러리에 남아 있고
     * OS 휴지통 승인 전인 id. 원본 유지로 돌렸거나 휴지통 확인창을 취소·실패했을 때 다시 보낼 수 있다.
     */
    fun pendingTrashOriginals(
        results: List<JpgItemResult>,
        existingIds: Set<Long>,
        trashApproved: Boolean?
    ): List<Long> {
        if (trashApproved == true) return emptyList()
        return results.filter {
            it.status == JpgItemStatus.CONVERTED &&
                it.originalBytes > 0L && it.newBytes > 0L && it.newBytes < it.originalBytes &&
                it.id in existingIds
        }.map { it.id }.distinct()
    }

    /** 확장자를 뗀 파일 이름 */
    private fun stemOf(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    /** 원본 파일 이름의 정규화 stem (확장자 제거 · 소문자) */
    fun plainStem(displayName: String): String = stemOf(displayName.trim()).lowercase(Locale.US)

    /**
     * 변환본 파일 이름 `IMG_1234_opt.jpg` / `IMG_1234_opt_2.jpg` → 정규화 base stem `img_1234`.
     * `_opt` / `_opt_숫자` 로 끝나지 않으면 null.
     */
    fun optimizedBaseStem(displayName: String): String? {
        val base = stemOf(displayName.trim()).lowercase(Locale.US)
        val m = OPT_SUFFIX.matchEntire(base) ?: return null
        return m.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    private val OPT_SUFFIX = Regex("^(.+)_opt(?:_\\d+)?$")

    /**
     * 🔎 v1.8.4 이미 최적화된 원본 찾기 — `Pictures/최적화_JPG/`의 `*_opt.jpg`·`*_opt_2.jpg` 와
     * 다른 폴더의 원본을 안전하게 짝지어 돌려준다. 실제 삭제는 하지 않는다(유저 확인 후 OS 휴지통 확인창).
     *  - 정규화 base stem 일치 (확장자·`_opt(_N)` 제거 · 소문자)
     *  - 양쪽 모두 촬영 시각이 있으면 차이 [ALREADY_MATCH_WINDOW_MS] 이내
     *  - 촬영 시각이 없으면 원본 용량이 변환본보다 엄격히 큰 경우만 인정 (항상 원본 > 변환본)
     *  - 자기 자신·같은 폴더·[protectFavorites] 의 즐겨찾기 원본은 제외, 한 원본은 한 번만
     */
    fun findAlreadyOptimizedOriginals(
        allPhotos: List<GalleryPhoto>,
        favoriteIds: Set<Long> = emptySet(),
        protectFavorites: Boolean = true
    ): List<OptimizedOriginalPair> {
        val copies = allPhotos.filter { isOptimizedCopy(it) }
        if (copies.isEmpty()) return emptyList()
        val originalsByStem: Map<String, List<GalleryPhoto>> = allPhotos.filter { p ->
            !isOptimizedCopy(p) && p.id > 0L &&
                (!protectFavorites || p.id !in favoriteIds) &&
                isSupportedImage(p.mimeType, p.displayName)
        }.groupBy { plainStem(it.displayName) }

        class Ranked(val pair: OptimizedOriginalPair, val dated: Boolean, val diff: Long)
        val ranked = ArrayList<Ranked>()
        for (c in copies) {
            val stem = optimizedBaseStem(c.displayName) ?: continue
            val cands = originalsByStem[stem] ?: continue
            for (o in cands) {
                if (o.id == c.id) continue
                if (o.bucketName == c.bucketName) continue          // 같은 폴더(최적화_JPG)는 제외
                if (o.sizeBytes <= c.sizeBytes) continue            // 원본이 더 큰 경우만 인정
                val bothDated = c.dateTakenMs > 0L && o.dateTakenMs > 0L
                val diff = if (bothDated) abs(c.dateTakenMs - o.dateTakenMs) else Long.MAX_VALUE
                if (bothDated && diff > ALREADY_MATCH_WINDOW_MS) continue
                ranked.add(Ranked(OptimizedOriginalPair(c, o, if (bothDated) diff else null), bothDated, diff))
            }
        }
        ranked.sortWith(
            compareBy<Ranked> { if (it.dated) 0 else 1 }
                .thenBy { if (it.dated) it.diff else 0L }
                .thenByDescending { it.pair.savedBytes }
                .thenByDescending { it.pair.original.id }
        )
        val usedCopies = HashSet<Long>()
        val usedOriginals = HashSet<Long>()
        val out = ArrayList<OptimizedOriginalPair>()
        for (r in ranked) {
            val cid = r.pair.copy.id
            val oid = r.pair.original.id
            if (cid in usedCopies || oid in usedOriginals) continue
            usedCopies.add(cid)
            usedOriginals.add(oid)
            out.add(r.pair)
        }
        return out.sortedWith(compareByDescending<OptimizedOriginalPair> { it.savedBytes }.thenByDescending { it.original.id })
    }

    private fun isSupportedImage(mimeType: String, displayName: String): Boolean {
        val m = mimeType.lowercase(Locale.US)
        if (m.startsWith("image/")) return true
        val n = displayName.lowercase(Locale.US)
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") ||
            n.endsWith(".heic") || n.endsWith(".heif") || n.endsWith(".webp")
    }

    private fun matchesFilter(p: GalleryPhoto, filter: JpgBatchFilter): Boolean = when (filter) {
        JpgBatchFilter.MB3 -> p.sizeBytes >= 3L * MB
        JpgBatchFilter.MB5 -> p.sizeBytes >= 5L * MB
        JpgBatchFilter.PNG_HEIC -> {
            val m = p.mimeType.lowercase(Locale.US)
            val n = p.displayName.lowercase(Locale.US)
            m == "image/png" || m == "image/heic" || m == "image/heif" ||
                n.endsWith(".png") || n.endsWith(".heic") || n.endsWith(".heif")
        }

        JpgBatchFilter.ALL -> true
    }

    /**
     * 대용량 일괄 추천 후보 — 조건 필터 + ⭐ 즐겨찾기 보호(토글) + 🚫 제외 폴더 + 변환본(최적화_JPG) 제외.
     * 용량 큰 순으로 돌려준다.
     */
    fun batchCandidates(
        photos: List<GalleryPhoto>,
        filter: JpgBatchFilter,
        favoriteIds: Set<Long> = emptySet(),
        protectFavorites: Boolean = true,
        excludedBuckets: Set<String> = emptySet()
    ): List<GalleryPhoto> = photos
        .filter { p ->
            p.id > 0L && p.sizeBytes > 0L &&
                !isOptimizedCopy(p) &&
                p.bucketName !in excludedBuckets &&
                isSupportedImage(p.mimeType, p.displayName) &&
                (!protectFavorites || p.id !in favoriteIds) &&
                matchesFilter(p, filter)
        }
        .sortedWith(compareByDescending<GalleryPhoto> { it.sizeBytes }.thenByDescending { it.id })

    /** 절감 가드 — 원본보다 3% 이상 작아질 때만 새 파일로 저장한다 */
    fun shouldSave(originalBytes: Long, newBytes: Long): Boolean =
        originalBytes > 0L && newBytes > 0L && newBytes * 100L < originalBytes * SAVE_THRESHOLD_PERCENT

    /** 절감률(%) — 줄어든 비율 (반올림) */
    fun savingsPercent(originalBytes: Long, newBytes: Long): Int {
        if (originalBytes <= 0L || newBytes <= 0L || newBytes >= originalBytes) return 0
        return ((originalBytes - newBytes) * 100.0 / originalBytes).roundToInt().coerceIn(0, 100)
    }

    /** 프리셋 해상도에 맞춘 긴 변 스케일 — maxLongEdge가 null이면 해상도 그대로 */
    fun scaledSize(width: Int, height: Int, maxLongEdge: Int?): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return width to height
        if (maxLongEdge == null || maxLongEdge <= 0) return width to height
        val long = max(width, height)
        if (long <= maxLongEdge) return width to height
        val scale = maxLongEdge.toDouble() / long
        val w = max(1, (width * scale).roundToInt())
        val h = max(1, (height * scale).roundToInt())
        return w to h
    }

    /**
     * 실제 디코딩·저장 목표 크기 — 프리셋 스케일을 적용한 뒤에도 화소가 32MP를 넘으면(예: 1억 화소 사진)
     * 같은 비율로 더 줄여 OOM 을 막는다. 보통 사진(≤32MP)은 프리셋 결과 그대로.
     */
    fun safeTargetSize(width: Int, height: Int, maxLongEdge: Int?): Pair<Int, Int> {
        val (w, h) = scaledSize(width, height, maxLongEdge)
        if (w <= 0 || h <= 0) return w to h
        val pixels = w.toLong() * h.toLong()
        if (pixels <= MAX_SAFE_DECODE_PIXELS) return w to h
        val scale = kotlin.math.sqrt(MAX_SAFE_DECODE_PIXELS.toDouble() / pixels)
        val sw = max(1, (w * scale).roundToInt())
        val sh = max(1, (h * scale).roundToInt())
        return sw to sh
    }

    /**
     * OOM 방지 inSampleSize(2의 거듭제곱).
     * - maxLongEdge 프리셋이면 샘플링 후에도 긴 변이 목표 이상 남도록, 해상도 유지면 총 화소가 32MP 이하가 되도록 올린다.
     */
    fun decodeSampleSize(width: Int, height: Int, maxLongEdge: Int?): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        if (maxLongEdge != null && maxLongEdge > 0) {
            val long = max(width, height)
            while (long / (sample * 2) >= maxLongEdge) sample *= 2
        }
        while ((width.toLong() / sample) * (height.toLong() / sample) > MAX_SAFE_DECODE_PIXELS) sample *= 2
        return sample
    }

    /** EXIF 방향값 → 시계 방향 회전 각도(0/90/180/270) */
    fun exifRotationDegrees(orientation: Int): Int = when (orientation) {
        EXIF_ROTATE_90, EXIF_TRANSPOSE -> 90
        EXIF_ROTATE_180 -> 180
        EXIF_ROTATE_270, EXIF_TRANSVERSE -> 270
        else -> 0
    }

    /** EXIF 방향값 → 좌우 반전 필요 여부 */
    fun exifFlipHorizontal(orientation: Int): Boolean =
        orientation == EXIF_FLIP_HORIZONTAL || orientation == EXIF_TRANSPOSE || orientation == EXIF_TRANSVERSE

    /** EXIF 방향값 → 상하 반전 필요 여부 */
    fun exifFlipVertical(orientation: Int): Boolean = orientation == EXIF_FLIP_VERTICAL

    /** 회전·반전을 적용한 뒤의 가로·세로가 바뀌는 방향인지 (90/270° 계열) */
    fun exifSwapsDimensions(orientation: Int): Boolean = exifRotationDegrees(orientation) == 90 || exifRotationDegrees(orientation) == 270

    /**
     * 중복 파일명 방지 — 원본 이름에서 확장자를 떼고 `_opt.jpg`를 붙인다.
     * 이미 있는 이름이면 `_opt_2.jpg`, `_opt_3.jpg` … 로 번호를 올린다 (대소문자 무시).
     */
    fun outputFileName(displayName: String, existingNames: Collection<String>): String {
        val raw = displayName.trim().ifBlank { "photo" }
        val dot = raw.lastIndexOf('.')
        val base = (if (dot > 0) raw.substring(0, dot) else raw)
            .replace('/', '_').replace('\\', '_').trim().ifBlank { "photo" }
        val used = existingNames.mapTo(HashSet()) { it.lowercase(Locale.US) }
        val stem = "${base}_opt"
        var candidate = "$stem.jpg"
        var index = 2
        while (candidate.lowercase(Locale.US) in used) {
            candidate = "${stem}_$index.jpg"
            index++
        }
        return candidate
    }

    /** 완료 리포트 집계 — 변환 성공(실제로 더 작아진 사진)만 절감 합계에 넣는다 */
    fun reportOf(results: List<JpgItemResult>): JpgOptimizeReport {
        val ok = results.filter { it.status == JpgItemStatus.CONVERTED && it.newBytes > 0L && it.newBytes < it.originalBytes }
        val orig = ok.sumOf { it.originalBytes }
        val saved = ok.sumOf { it.originalBytes - it.newBytes }
        return JpgOptimizeReport(
            converted = ok.size,
            skipped = results.count { it.status == JpgItemStatus.SKIPPED },
            failed = results.count { it.status == JpgItemStatus.FAILED },
            originalBytes = orig,
            savedBytes = saved,
            items = results
        )
    }

    /** 표시용 용량 문자열 (GB는 소수 2자리, 그 아래는 MB 소수 1자리) — 🩹 v1.8.8 숫자·단위 사이는 줄바꿈 없는 공백(NBSP) */
    fun formatSaved(bytes: Long): String = when {
        bytes <= 0L -> "0\u00A0MB"
        bytes >= GB -> String.format(Locale.US, "%.2f\u00A0GB", bytes / GB.toDouble())
        else -> String.format(Locale.US, "%.1f\u00A0MB", bytes / MB.toDouble())
    }

    /** 완료 요약: 변환 완료 N장 · 건너뜀 M장 · 실패 K장 · 총 절감 X.XX GB (YY%) */
    fun summaryText(report: JpgOptimizeReport): String =
        "변환 완료 ${report.converted}장 · 건너뜀 ${report.skipped}장 · 실패 ${report.failed}장 · " +
            "총 절감 ${formatSaved(report.savedBytes)} (${report.percent}%)"

    /** 진행 중 표시: N / M장 · 현재 절감 MB */
    fun progressText(done: Int, total: Int, savedBytes: Long): String =
        "$done / ${total}장 · 현재 절감 ${formatSaved(savedBytes)}"

    /**
     * ♻️ 원본을 OS 30일 휴지통으로 보낼 id 목록.
     * - 원본 유지 모드(trashOriginals=false)면 항상 비어 있다.
     * - 실제로 변환에 성공했고(CONVERTED) 새 파일이 원본보다 엄격히 작은 사진만 포함한다.
     *   실패(FAILED)·건너뜀(SKIPPED) 사진은 절대 휴지통에 넣지 않는다.
     */
    fun trashTargetIds(results: List<JpgItemResult>, trashOriginals: Boolean): List<Long> {
        if (!trashOriginals) return emptyList()
        return results
            .filter {
                it.status == JpgItemStatus.CONVERTED &&
                    it.originalBytes > 0L && it.newBytes > 0L && it.newBytes < it.originalBytes
            }
            .map { it.id }
            .distinct()
    }
}
