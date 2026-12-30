package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.GalleryPhoto

/**
 * 🧹 v1.7.0 오래된 스크린샷 · 대용량 사진 정리 필터 (순수 Kotlin · 자가 점검 가능)
 *
 * 이미 스캔된 MediaStore 사진 목록에서만 고른다(추가 권한·네트워크 없음).
 * - 오래된 스크린샷: 30일 / 90일 이상 지난 스크린샷 폴더·파일명 사진
 * - 대용량: 5MB 이상(없으면 용량 상위) 최대 50장
 * - ⭐ 즐겨찾기와 🚫 제외 폴더 사진은 목록에서 뺀다(자동 보호).
 */
object StorageCleanup {
    const val SCREENSHOT_DAYS_30 = 30
    const val SCREENSHOT_DAYS_90 = 90
    const val LARGE_PHOTO_BYTES = 5L * 1024 * 1024
    const val LARGE_TOP_N = 50
    private const val DAY_MS = 86_400_000L

    fun isScreenshot(p: GalleryPhoto): Boolean {
        val text = (p.bucketName + " " + p.displayName).lowercase()
        return text.contains("screenshot") || text.contains("스크린샷") ||
            text.contains("screen_shot") || text.contains("screen shot")
    }

    /** 촬영 시각이 [minAgeDays]일 이상 지났는지 (시각이 없으면 false) */
    private fun isOlderThan(p: GalleryPhoto, nowMs: Long, minAgeDays: Int): Boolean =
        p.dateTakenMs > 0L && nowMs - p.dateTakenMs >= minAgeDays * DAY_MS

    fun oldScreenshots(
        photos: List<GalleryPhoto>,
        nowMs: Long,
        minAgeDays: Int,
        favoriteIds: Set<Long> = emptySet(),
        excludedBuckets: Set<String> = emptySet()
    ): List<GalleryPhoto> = photos
        .filter {
            isScreenshot(it) && isOlderThan(it, nowMs, minAgeDays) &&
                it.id !in favoriteIds && it.bucketName !in excludedBuckets
        }
        .sortedWith(compareBy<GalleryPhoto> { it.dateTakenMs }.thenBy { it.id })

    /** 5MB 이상을 용량 큰 순으로 최대 [topN]장. 해당 사진이 없으면 용량 상위 [topN]장으로 대신한다. */
    fun largePhotos(
        photos: List<GalleryPhoto>,
        thresholdBytes: Long = LARGE_PHOTO_BYTES,
        topN: Int = LARGE_TOP_N,
        favoriteIds: Set<Long> = emptySet(),
        excludedBuckets: Set<String> = emptySet()
    ): List<GalleryPhoto> {
        val safe = photos.filter { it.id !in favoriteIds && it.bucketName !in excludedBuckets && it.sizeBytes > 0L }
        val above = safe.filter { it.sizeBytes >= thresholdBytes }
        val pool = above.ifEmpty { safe }
        return pool.sortedWith(compareByDescending<GalleryPhoto> { it.sizeBytes }.thenByDescending { it.id })
            .take(topN)
    }
}
