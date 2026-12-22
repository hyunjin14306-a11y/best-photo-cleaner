package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.YearAlbumExporter

/**
 * 📦 v1.8.0 '정리 대상에서 빠진 사진' 분류 (순수 Kotlin · 자가 점검 가능).
 *
 * 추천(정리 대상) 그룹(2장 이상 묶음)에 들어가지 못한 사진을 따로 모아,
 * 사용자가 눈으로 확인하고 '정리 대상에 포함'·'보관'·'정리'를 직접 고르게 한다.
 * 사진 데이터는 바꾸지 않고 분류만 하므로 기존 keptIds·excludedBuckets·SessionStore 와 충돌하지 않는다.
 */
enum class MissingReason(val key: String, val label: String, val icon: String) {
    /** 아직 추천 분석 전 — 분석하면 그룹이 있는 사진과 빠진 사진이 나뉜다 */
    NOT_ANALYZED("pending", "분석 전", "⏳"),
    /** 🚫 폴더 제외로 정리 대상에서 빠진 사진 — 제외를 풀면 다시 포함된다 */
    EXCLUDED_FOLDER("excluded_folder", "제외 폴더", "🚫"),
    /** 🔓 사용자가 '비슷한 사진 아님(그룹 풀기)'으로 낱장 처리한 사진 */
    UNGROUPED("ungrouped", "그룹 풀기", "🔓"),
    /** 비슷한 사진·나들이 세션이 없어(단독, 4장 미만 세션) 정리 대상이 아닌 사진 */
    NO_GROUP("no_group", "단독·유사 없음", "🖼");

    companion object {
        fun fromKey(key: String?): MissingReason? = entries.firstOrNull { it.key == key }
    }
}

/** 빠진 사진 한 장 + 빠진 사유 + 사용자가 '정리 대상에 포함'(수동 정리 큐)으로 담았는지 */
data class MissingItem(
    val photo: GalleryPhoto,
    val reason: MissingReason,
    val included: Boolean = false
)

object MissingPhotos {

    /** 제외 폴더 중 현재 연도·기간·앨범 필터 범위에 드는 사진 (제외 폴더 사유로 보여 줄 대상) */
    fun scopeExcluded(
        allPhotos: List<GalleryPhoto>,
        excludedBuckets: Set<String>,
        albumId: String?,
        periodDays: Int,
        yearFilter: Int?,
        nowMs: Long
    ): List<GalleryPhoto> {
        if (excludedBuckets.isEmpty()) return emptyList()
        val cutoff = if (periodDays > 0) nowMs - periodDays * 86_400_000L else 0L
        return YearAlbumExporter.filterByYear(allPhotos, yearFilter).filter { p ->
            p.bucketName in excludedBuckets &&
                (albumId == null || p.bucketId == albumId) &&
                (cutoff == 0L || p.dateTakenMs >= cutoff)
        }
    }

    /**
     * 빠진 사진 분류.
     * - [visiblePhotos]: 현재 연도·기간·앨범 필터를 통과한 사진(제외 폴더 제외)
     * - [excludedFolderPhotos]: [scopeExcluded] 결과 — 제외 폴더라 [visiblePhotos]에서 빠진 사진
     * - [groupedIds]: 2장 이상 정리 대상 그룹에 포함된 사진 id
     * - [ungroupedIds]: 그룹 풀기로 낱장 처리한 사진 id
     * - [manualQueueIds]: 사용자가 '정리 대상에 포함'으로 담아 둔 사진 id (수동 정리 큐)
     * - [analyzed]: 추천 분석이 끝나 결과가 있는지 (아니면 전부 분석 전 사유)
     */
    fun classify(
        visiblePhotos: List<GalleryPhoto>,
        excludedFolderPhotos: List<GalleryPhoto> = emptyList(),
        groupedIds: Set<Long> = emptySet(),
        ungroupedIds: Set<Long> = emptySet(),
        manualQueueIds: Set<Long> = emptySet(),
        analyzed: Boolean
    ): List<MissingItem> {
        val out = ArrayList<MissingItem>()
        if (!analyzed) {
            for (p in visiblePhotos) {
                out.add(MissingItem(p, MissingReason.NOT_ANALYZED, p.id in manualQueueIds))
            }
            for (p in excludedFolderPhotos) {
                out.add(MissingItem(p, MissingReason.EXCLUDED_FOLDER, p.id in manualQueueIds))
            }
            return sort(out)
        }
        for (p in visiblePhotos) {
            if (p.id in groupedIds) continue
            val reason = if (p.id in ungroupedIds) MissingReason.UNGROUPED else MissingReason.NO_GROUP
            out.add(MissingItem(p, reason, p.id in manualQueueIds))
        }
        for (p in excludedFolderPhotos) {
            out.add(MissingItem(p, MissingReason.EXCLUDED_FOLDER, p.id in manualQueueIds))
        }
        return sort(out)
    }

    /** 사유 필터 (null = 전체), 'includedOnly' 면 수동 정리 큐에 담긴 사진만 */
    fun filterByReason(items: List<MissingItem>, reason: MissingReason?, includedOnly: Boolean = false): List<MissingItem> =
        items.filter { (reason == null || it.reason == reason) && (!includedOnly || it.included) }

    /** 수동 정리 큐(정리 대상에 포함)에 담긴 사진만 */
    fun includedPhotos(items: List<MissingItem>): List<GalleryPhoto> =
        items.filter { it.included }.map { it.photo }

    fun reasonCounts(items: List<MissingItem>): Map<MissingReason, Int> =
        items.groupingBy { it.reason }.eachCount()

    /** 수동 정리 큐에 포함 — ⭐ 즐겨찾기는 보호 대상이라 담지 않는다 */
    fun include(manualQueueIds: Set<Long>, ids: Collection<Long>, favoriteIds: Set<Long>): Set<Long> =
        manualQueueIds + ids.filter { it !in favoriteIds }

    /** 수동 정리 큐에서 빼기 */
    fun exclude(manualQueueIds: Set<Long>, ids: Collection<Long>): Set<Long> =
        manualQueueIds - ids.toSet()

    private fun sort(items: List<MissingItem>): List<MissingItem> =
        items.sortedWith(
            compareBy<MissingItem> { it.reason.ordinal }
                .thenByDescending { it.photo.dateTakenMs }
                .thenByDescending { it.photo.id }
        )
}
