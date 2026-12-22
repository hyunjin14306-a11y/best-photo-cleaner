package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.GalleryVideo

/** 🎬 v1.8.0 동영상 정렬 기준 */
enum class VideoSort(val key: String, val label: String) {
    SIZE_DESC("size", "용량 큰 순"),
    NEWEST("newest", "최신 순"),
    OLDEST("oldest", "오래된 순"),
    LONGEST("longest", "긴 영상 순");

    companion object {
        fun fromKey(key: String?): VideoSort = entries.firstOrNull { it.key == key } ?: SIZE_DESC
    }
}

/** 🎬 v1.8.0 동영상 최소 용량 필터 칩 */
enum class VideoMinSize(val key: String, val bytes: Long, val label: String) {
    ALL("all", 0L, "전체"),
    MB50("mb50", 50L * 1024 * 1024, "50MB+"),
    MB200("mb200", 200L * 1024 * 1024, "200MB+");

    companion object {
        fun fromKey(key: String?): VideoMinSize = entries.firstOrNull { it.key == key } ?: ALL
    }
}

/**
 * 🎬 v1.8.0 동영상 정리 순수 계산 (자가 점검 가능).
 * - 정렬: 용량 큰 순 / 최신 순 / 오래된 순 / 긴 영상 순
 * - 최소 용량 칩(전체·50MB+·200MB+)과 🚫 제외 폴더 적용
 * - 선택한 동영상의 예상 확보 용량 합계, 재생 시간(MM:SS) 표기
 */
object VideoCleanup {

    /** Android 13+ 전체 동영상 접근 권한 / Android 12 이하 저장공간 읽기 권한 (문자열 그대로 권한 이름) */
    const val PERMISSION_READ_MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO"
    const val PERMISSION_READ_EXTERNAL_STORAGE = "android.permission.READ_EXTERNAL_STORAGE"

    fun requiredPermission(sdkInt: Int): String =
        if (sdkInt >= 33) PERMISSION_READ_MEDIA_VIDEO else PERMISSION_READ_EXTERNAL_STORAGE

    fun apply(
        videos: List<GalleryVideo>,
        sort: VideoSort,
        minSize: VideoMinSize = VideoMinSize.ALL,
        excludedBuckets: Set<String> = emptySet()
    ): List<GalleryVideo> {
        val filtered = videos.filter { it.sizeBytes >= minSize.bytes && it.bucketName !in excludedBuckets }
        return when (sort) {
            VideoSort.SIZE_DESC -> filtered.sortedWith(
                compareByDescending<GalleryVideo> { it.sizeBytes }.thenByDescending { it.dateTakenMs }.thenByDescending { it.id }
            )
            VideoSort.NEWEST -> filtered.sortedWith(
                compareByDescending<GalleryVideo> { it.dateTakenMs }.thenByDescending { it.id }
            )
            VideoSort.OLDEST -> filtered.sortedWith(
                compareBy<GalleryVideo> { it.dateTakenMs }.thenBy { it.id }
            )
            VideoSort.LONGEST -> filtered.sortedWith(
                compareByDescending<GalleryVideo> { it.durationMs }.thenByDescending { it.sizeBytes }.thenByDescending { it.id }
            )
        }
    }

    /** 선택한 동영상의 예상 확보 용량 합계(바이트) */
    fun totalBytes(videos: Collection<GalleryVideo>): Long = videos.sumOf { it.sizeBytes }

    fun selectedVideos(videos: List<GalleryVideo>, selectedIds: Set<Long>): List<GalleryVideo> =
        videos.filter { it.id in selectedIds }

    /** 재생 시간 "MM:SS", 1시간 이상이면 "H:MM:SS", 알 수 없으면 "--:--" */
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "--:--"
        val totalSec = durationMs / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }
}
