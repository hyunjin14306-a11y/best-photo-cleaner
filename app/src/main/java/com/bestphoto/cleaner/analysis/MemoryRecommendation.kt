package com.bestphoto.cleaner.analysis

/**
 * 추억 추천 그룹의 선택 상태와 즐겨찾기·삭제 보호 규칙 (순수 Kotlin · 자가 점검 가능).
 *
 * 핵심 원칙
 *  - AI(추천 점수)는 "💛 추억 추천 컷"을 1순위로 제안할 뿐, 지우기를 강제하지 않는다.
 *  - 사용자는 그룹마다 '💛 추천만' / '🙆 모두 남김' / '✋ 직접' 중 하나를 고를 수 있다.
 *  - ⭐ 즐겨찾기한 사진은 어떤 경우에도 삭제 대상(정리 후보)에 포함되지 않는다.
 */
object MemoryRecommendation {

    enum class GroupChoice(val label: String) {
        RECOMMENDED_ONLY("💛 추천만"),
        KEEP_ALL("🙆 모두 남김"),
        MANUAL("✋ 직접")
    }

    /**
     * 🛡 남김/정리 판정의 단일 기준 — 남기기로 고른 사진([keptIds])이거나 ⭐ 즐겨찾기면 남김.
     * UI 배지·개수·문구·삭제 후보·ViewModel 이 모두 이 함수 하나를 거친다(판정이 두 곳에서 갈라지지 않게).
     */
    fun isKept(photoId: Long, keptIds: Set<Long>, favoriteIds: Set<Long>): Boolean =
        photoId in keptIds || photoId in favoriteIds

    /** 그룹 사진들 중 남긴 사진 수 — [isKept] 단일 기준 */
    fun keptCount(groupIds: Collection<Long>, keptIds: Set<Long>, favoriteIds: Set<Long>): Int =
        groupIds.count { isKept(it, keptIds, favoriteIds) }

    /**
     * 그룹 사진들 중 실제로 정리(삭제) 대상이 되는 id 목록.
     * 남기기로 고른 사진([keptIds])과 즐겨찾기([favoriteIds])는 절대 포함하지 않는다.
     */
    fun deleteCandidates(
        groupIds: Collection<Long>,
        keptIds: Set<Long>,
        favoriteIds: Set<Long>
    ): List<Long> = groupIds.filter { !isKept(it, keptIds, favoriteIds) }

    /** 그룹 사진들 중 정리 후보(삭제 대상) 장수 — [deleteCandidates] 단일 기준 */
    fun deleteCandidateCount(groupIds: Collection<Long>, keptIds: Set<Long>, favoriteIds: Set<Long>): Int =
        groupIds.count { !isKept(it, keptIds, favoriteIds) }

    /**
     * '이 사진만 남기기' / '추천 컷만 남기기'를 눌렀을 때 남길 id 집합.
     * 고른 사진 하나 + 그 그룹에 속한 즐겨찾기 전부(보호).
     */
    fun keepOnly(groupIds: Collection<Long>, chosenId: Long, favoriteIds: Set<Long>): Set<Long> {
        val out = HashSet<Long>()
        out.add(chosenId)
        for (id in groupIds) if (id in favoriteIds) out.add(id)
        return out
    }

    /**
     * 그룹의 현재 선택 상태 판정 (즐겨찾기는 '남김'으로 치지 않고 별도 보호로 본다).
     * - 즐겨찾기를 뺀 나머지가 모두 남김이면 → KEEP_ALL
     * - 즐겨찾기를 뺀 나머지 중 추천 컷 하나만 남았으면 → RECOMMENDED_ONLY
     * - 그 외(사용자가 직접 일부만 남김) → MANUAL
     */
    fun choiceOf(
        groupIds: Collection<Long>,
        keptIds: Set<Long>,
        favoriteIds: Set<Long>,
        recommendedId: Long
    ): GroupChoice {
        val candidates = groupIds.filter { it !in favoriteIds }
        if (candidates.isEmpty()) return GroupChoice.KEEP_ALL
        val keptCandidates = candidates.filter { it in keptIds }
        return when {
            keptCandidates.size == candidates.size -> GroupChoice.KEEP_ALL
            keptCandidates.size == 1 && keptCandidates[0] == recommendedId -> GroupChoice.RECOMMENDED_ONLY
            else -> GroupChoice.MANUAL
        }
    }

    /** '이날 전체' 선택 등에서 즐겨찾기를 빼고 실제로 선택할 수 있는 id만 골라낸다 */
    fun selectableIds(ids: Collection<Long>, favoriteIds: Set<Long>): List<Long> =
        ids.filter { it !in favoriteIds }

    /**
     * 🛡 v1.8.5 '💛 추천만 남김' 상태 판정(나들이 세션처럼 추천 컷이 여러 장일 때).
     * **추천 컷 전부가 실제로 남김이고, 추천 컷이 아닌 사진은 하나도 남김이 아닐 때만** true다.
     * (v1.8.4는 '추천이 아닌 사진 중 남김이 없다'만 보고, 추천 컷이 통째로 정리 대상에서 빠져 있어도
     *  '💛 추천 컷 N장만 남기고 나머지 …를 정리 후보로 골랐어요'라는 모순 문구를 보여 줬다.)
     * 즐겨찾기는 choiceOf 와 같은 방식으로 판정에서 뺀다(별도 보호).
     */
    fun isRecommendedOnly(
        groupIds: Collection<Long>,
        pickIds: Collection<Long>,
        keptIds: Set<Long>,
        favoriteIds: Set<Long>
    ): Boolean {
        val cands = groupIds.filter { it !in favoriteIds }
        if (cands.isEmpty() || pickIds.isEmpty()) return false
        val candSet = cands.toSet()
        val pickCands = pickIds.filter { it in candSet }.toSet()
        if (pickCands.isEmpty()) return false
        val keptCands = cands.filter { it in keptIds }.toSet()
        return keptCands == pickCands
    }

    /** 🛡 v1.8.5 그룹의 모든 사진이 정리 대상인지 — 이 경우엔 '직접 고르는 중' 대신 솔직한 경고 문구를 보여 준다 */
    fun isAllDelete(groupIds: Collection<Long>, keptIds: Set<Long>, favoriteIds: Set<Long>): Boolean =
        groupIds.isNotEmpty() && groupIds.none { isKept(it, keptIds, favoriteIds) }
}
