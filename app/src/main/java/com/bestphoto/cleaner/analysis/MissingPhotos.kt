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
                !JpgOptimizeRules.isOptimizedCopy(p) &&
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
        // 🛡 v1.8.4 변환본(Pictures/최적화_JPG/*_opt.jpg)은 빠진 사진(정리 대상 풀)에서 자동 제외
        val visible = visiblePhotos.filterNot { JpgOptimizeRules.isOptimizedCopy(it) }
        val excluded = excludedFolderPhotos.filterNot { JpgOptimizeRules.isOptimizedCopy(it) }
        val out = ArrayList<MissingItem>()
        if (!analyzed) {
            for (p in visible) {
                out.add(MissingItem(p, MissingReason.NOT_ANALYZED, p.id in manualQueueIds))
            }
            for (p in excluded) {
                out.add(MissingItem(p, MissingReason.EXCLUDED_FOLDER, p.id in manualQueueIds))
            }
            return sort(out)
        }
        for (p in visible) {
            if (p.id in groupedIds) continue
            val reason = if (p.id in ungroupedIds) MissingReason.UNGROUPED else MissingReason.NO_GROUP
            out.add(MissingItem(p, reason, p.id in manualQueueIds))
        }
        for (p in excluded) {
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

/**
 * 🗑 v1.8.3 '빠진 사진 바로 정리' 규칙 (순수 Kotlin · 자가 점검 가능).
 *
 * v1.8.0~v1.8.2에는 빠진 사진을 정리하려면 `📌 정리 대상에 포함`(수동 정리 큐)에 담은 뒤
 * `🧐 정리 포함 N장 검토`로 한 번 더 들어가야 했고, 🚫 제외 폴더 사진은 선택 단계에서 아예 빠져
 * 바로 정리할 수 없었다. v1.8.3부터는 📦 빠진 사진 탭의 사진 아래 `🗑 정리` / `🙆 남김` 버튼,
 * 전체 화면 뷰어의 `🗑 이 사진 정리`, 다중 선택 바에서 큐를 거치지 않고 바로 최종 검토 → OS 30일 휴지통으로 간다.
 *
 * 안전장치(그대로 유지):
 *  - ⭐ 즐겨찾기는 무슨 일이 있어도 직접 정리 대상에서 빠진다.
 *  - 실제 휴지통 이동은 항상 `🧐 삭제 전 최종 검토` 시트 → OS `MediaStore.createTrashRequest(..., true)` 확인창을 거친다.
 *  - 🚫 제외 폴더 사진이라도 '빠진 사진' 탭에서 사용자가 직접 고른 경우엔 정리할 수 있지만,
 *    **폴더 제외 설정(`excludedBuckets`) 자체는 자동으로 풀지 않는다** — 그 사진만 휴지통으로 가고 설정은 유지된다.
 */
object MissingDirectRules {
    /** 바로 정리 가능 여부 — ⭐ 즐겨찾기만 보호한다(나머지는 사용자가 직접 고른 사진이면 즉시 정리 가능) */
    fun canDirectDelete(photoId: Long, favoriteIds: Set<Long>): Boolean = photoId !in favoriteIds

    /**
     * 직접 정리(최종 검토 → OS 30일 휴지통) 대상.
     * - 지금 갤러리에 있는 사진만, ⭐ 즐겨찾기는 제외
     * - 🚫 제외 폴더 사진도 포함한다(빠진 사진 탭에서 사용자가 직접 골랐으므로) — 대신 폴더 제외 설정은 건드리지 않는다
     */
    fun deleteTargets(
        ids: Collection<Long>,
        allPhotos: List<GalleryPhoto>,
        favoriteIds: Set<Long>
    ): List<GalleryPhoto> {
        val byId = allPhotos.associateBy { it.id }
        return ids.distinct().mapNotNull { byId[it] }.filter { canDirectDelete(it.id, favoriteIds) }
    }

    /** 정리 대상 중 🚫 제외 폴더로 설정된 폴더 사진 수 (안내 문구용) */
    fun excludedFolderCount(targets: List<GalleryPhoto>, excludedBuckets: Set<String>): Int =
        targets.count { it.bucketName in excludedBuckets }

    /** 제외 폴더 사진이 섞여 있을 때의 안내 — 직접 정리해도 폴더 제외 설정은 그대로 유지된다 */
    fun excludedNotice(count: Int): String? =
        if (count <= 0) null
        else "🚫 제외 폴더 사진 ${count}장이 포함돼 있어요. 지금 고른 사진만 30일 휴지통으로 옮기고, 폴더 제외 설정은 그대로 유지돼요."

    /** 직접 정리가 끝난 뒤에도 제외 폴더 설정은 바뀌지 않는다 */
    fun excludedBucketsAfterDirectDelete(before: Set<String>): Set<String> = before

    /** 상태 3종(남김·수동 정리 큐·선택) */
    data class DirectState(
        val keptIds: Set<Long>,
        val queueIds: Set<Long>,
        val selectedIds: Set<Long>
    )

    /** 🙆 남김 처리 결과: 선택·수동 큐에서 빼고 keptIds에 넣는다 */
    fun applyKeep(
        keptIds: Set<Long>,
        queueIds: Set<Long>,
        selectedIds: Set<Long>,
        ids: Collection<Long>
    ): DirectState {
        val set = ids.toSet()
        return DirectState(keptIds + set, queueIds - set, selectedIds - set)
    }

    /** 🗑 직접 정리 성공 후 상태: 선택·수동 큐·keptIds에서 지운다 */
    fun applyDelete(
        keptIds: Set<Long>,
        queueIds: Set<Long>,
        selectedIds: Set<Long>,
        deletedIds: Collection<Long>
    ): DirectState {
        val set = deletedIds.toSet()
        return DirectState(keptIds - set, queueIds - set, selectedIds - set)
    }

    /**
     * 정리(regroup) 뒤에도 갤러리에 남아 있는 사진의 '남김'(keptIds)은 유지한다.
     * (v1.8.0~v1.8.2는 그룹에 속한 사진만 keptIds를 남겨, 빠진 사진·제외 폴더에서 누른 '남김'이 regroup 때 사라졌다)
     */
    fun preservedKeptIds(keptIds: Set<Long>, stillExistingIds: Set<Long>, favoriteIds: Set<Long>): Set<Long> {
        val out = HashSet<Long>()
        for (id in keptIds) if (id in stillExistingIds) out.add(id)
        for (id in favoriteIds) if (id in stillExistingIds) out.add(id)
        return out
    }
}
