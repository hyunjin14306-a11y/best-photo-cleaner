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
     * 그룹 사진들 중 실제로 정리(삭제) 대상이 되는 id 목록.
     * 남기기로 고른 사진([keptIds])과 즐겨찾기([favoriteIds])는 절대 포함하지 않는다.
     */
    fun deleteCandidates(
        groupIds: Collection<Long>,
        keptIds: Set<Long>,
        favoriteIds: Set<Long>
    ): List<Long> = groupIds.filter { it !in keptIds && it !in favoriteIds }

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
}
