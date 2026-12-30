package com.bestphoto.cleaner.analysis

/**
 * 🛡 v1.8.4 '한 번 검토해서 남긴 사진' 보호 규칙 (순수 Kotlin · 자가 점검 가능)
 *
 * v1.8.3까지는 정리(삭제) 뒤 살아남은 형제 사진이나 기본 추천 컷이 `keptIds`에만 잠깐
 * 들어 있다가, 캐시 재확인(`loadGallery` → `regroup`) 때 `keptCustomized == false`면
 * 버려지고 새 추천으로 다시 계산됐다. 그래서 이미 정리한 나들이 세션의 남은 사진들이
 * 다시 '정리 대상'으로 잡히는 문제가 있었다.
 *
 * v1.8.4는 검토를 마친 사진을 `reviewedKeepIds`(SessionStore v6 저장)에 남겨
 *  - `finishDelete` 가 삭제된 사진이 속했던 그룹의 살아남은 형제를 자동 보호하고
 *  - `regroup` 이 그룹 밖 사진·`analysisDone=true` & `keptCustomized=false` 상태에서도
 *    `keptIds`·`reviewedKeepIds`를 보존하며
 *  - `reviewedKeepIds` 뿐인 과거 그룹은 정리 후보 0장으로 처리한다.
 *  - 유저가 직접 남김을 해제하면 그 사진만 `reviewedKeepIds`에서 뺀다(유저 의도 존중).
 */
object ReviewHistoryRules {

    data class KeptResult(val keptIds: Set<Long>, val pendingApplied: Boolean)

    data class ReviewKeepState(val keptIds: Set<Long>, val reviewedKeepIds: Set<Long>)

    /**
     * `finishDelete` — 삭제된 사진이 속했던 그룹들의 '살아남은 형제' 중 아직 갤러리에 있는 사진.
     * 단독 그룹(형제 없음)은 아무것도 보호하지 않는다.
     */
    fun survivingSiblings(
        deletedIds: Collection<Long>,
        groupPhotoIds: List<Set<Long>>,
        remainingIds: Set<Long>
    ): Set<Long> {
        if (deletedIds.isEmpty()) return emptySet()
        val deleted = deletedIds.toSet()
        val out = HashSet<Long>()
        for (g in groupPhotoIds) {
            if (g.none { it in deleted }) continue
            for (id in g) {
                if (id !in deleted && id in remainingIds) out.add(id)
            }
        }
        return out
    }

    /** 삭제 완료 직후 상태 — 남은 사진의 keptIds·reviewedKeepIds에 살아남은 형제를 더하고 삭제분을 뺀다 */
    fun afterFinishDelete(
        keptIds: Set<Long>,
        reviewedKeepIds: Set<Long>,
        deletedIds: Collection<Long>,
        groupPhotoIds: List<Set<Long>>,
        remainingIds: Set<Long>
    ): ReviewKeepState {
        val deleted = deletedIds.toSet()
        val siblings = survivingSiblings(deleted, groupPhotoIds, remainingIds)
        val kept = ((keptIds - deleted) + siblings).filterTo(HashSet()) { it in remainingIds }
        val reviewed = ((reviewedKeepIds - deleted) + siblings).filterTo(HashSet()) { it in remainingIds }
        return ReviewKeepState(kept, reviewed)
    }

    /** 유저가 직접 남김/해제한 결과 — 남김 추가면 reviewed 에 넣고, 정리 대상으로 바꾸면 뺀다 */
    fun withManualKeep(reviewedKeepIds: Set<Long>, ids: Collection<Long>, keep: Boolean): Set<Long> =
        if (keep) reviewedKeepIds + ids else reviewedKeepIds - ids.toSet()

    /** 그룹 선택(이 사진만 남기기 / 모두 남김 / 추천만 남김) 결과 — 그룹 안 reviewed 를 지우고 남긴 사진을 다시 넣는다 */
    fun withGroupKeep(reviewedKeepIds: Set<Long>, groupPhotoIds: Set<Long>, keptInGroupIds: Set<Long>): Set<Long> =
        (reviewedKeepIds - groupPhotoIds) + keptInGroupIds.filter { it in groupPhotoIds }

    /** 남길 사진 기본값 + 즐겨찾기 + 검토 완료 보호(reviewed) 합집합 (갤러리에 남은 사진만) */
    fun withReviewedKeep(
        baseKeptIds: Set<Long>,
        reviewedKeepIds: Set<Long>,
        favoriteIds: Set<Long>,
        existingIds: Set<Long>
    ): Set<Long> {
        val out = HashSet<Long>()
        for (id in baseKeptIds) if (id in existingIds) out.add(id)
        for (id in reviewedKeepIds) if (id in existingIds) out.add(id)
        for (id in favoriteIds) if (id in existingIds) out.add(id)
        return out
    }

    /**
     * `regroup()` 직후 남길 사진 집합.
     * - pendingRestoreKept(저장됐던 keptIds 복원) → 그룹 안이든 밖이든 allPhotos 에 남아 있으면 보존
     * - keptCustomized → 현재 keptIds 중 갤러리에 남은 것 전부 보존
     * - analysisDoneBefore(캐시 재확인·삭제 후 재그룹) → keptCustomized 가 false여도 현재 keptIds 보존
     * - 그 외(첫 분석 / 모드·강도·추천 수·장르 변경으로 재추천) → 새 기본 추천 + 즐겨찾기
     * 어느 경우든 reviewedKeepIds·favoriteIds 는 항상 보호한다.
     */
    fun keptAfterRegroup(
        currentKeptIds: Set<Long>,
        reviewedKeepIds: Set<Long>,
        favoriteIds: Set<Long>,
        existingIds: Set<Long>,
        defaultKeptIds: Set<Long>,
        pendingRestoreKept: Set<Long>?,
        keptCustomized: Boolean,
        analysisDoneBefore: Boolean
    ): KeptResult {
        val fav = favoriteIds.filterTo(HashSet()) { it in existingIds }
        val pending = pendingRestoreKept?.let { p -> p.filterTo(HashSet()) { it in existingIds } }
        val base: Set<Long> = when {
            pending != null -> pending + fav
            keptCustomized -> MissingDirectRules.preservedKeptIds(currentKeptIds, existingIds, favoriteIds)
            analysisDoneBefore -> MissingDirectRules.preservedKeptIds(currentKeptIds, existingIds, favoriteIds)
            else -> defaultKeptIds.filterTo(HashSet()) { it in existingIds } + fav
        }
        val merged = withReviewedKeep(base, reviewedKeepIds, favoriteIds, existingIds)
        return KeptResult(merged, pending != null)
    }

    /**
     * 모드·강도·추천 수·장르를 바꿔 다시 추천할 때 state 에 남길 keptIds —
     * 미검토 사진은 새 추천으로 다시 계산하도록 빼고, reviewedKeepIds·즐겨찾기만 남긴다.
     */
    fun keptForRecompute(keptIds: Set<Long>, reviewedKeepIds: Set<Long>, favoriteIds: Set<Long>): Set<Long> {
        val out = HashSet<Long>()
        for (id in keptIds) if (id in reviewedKeepIds || id in favoriteIds) out.add(id)
        for (id in reviewedKeepIds) out.add(id)
        for (id in favoriteIds) out.add(id)
        return out
    }

    // ── 🛡 v1.8.5 선정 불변식 — 추천 컷은 '명시적으로 해제한 사진'만 빼고 항상 남김으로 보호 ───────────

    /**
     * 그룹 하나의 추천 컷 보호 정보. [photoIds]는 그룹 사진 전부, [pickIds]는 그 그룹의 추천 컷(💛).
     * 낱장 컷(정리 대상이 아닌 1장 그룹)은 넣지 않는다.
     */
    data class GroupPicks(val photoIds: Set<Long>, val pickIds: Set<Long>)

    /** v1.8.5 regroup 결과 */
    data class KeptPlan(
        /** 최종 남길 사진 id */
        val keptIds: Set<Long>,
        /** 이번 regroup에서 추천 컷(💛)으로 보호해 넣은 id (명시적 해제분 제외) */
        val protectedPickIds: Set<Long>,
        /** 유저가 명시적으로 '정리 대상'으로 둔 추천 컷 id */
        val droppedPickIds: Set<Long>
    )

    /**
     * 🛡 v1.8.5 regroup 뒤 남길 사진 집합 — **선정 불변식**
     *
     * 1. ⭐ 즐겨찾기·검토 완료 남김(`reviewedKeepIds`)·이전 버전(v≤5)에서 넘어온 남김은 항상 보호한다.
     * 2. 모든 그룹의 **💛 추천 컷(pickIds)은 유저가 명시적으로 정리 대상으로 해제(`explicitDropIds`)하지 않은 한**
     *    그룹이 바뀌거나 캐시를 다시 확인하거나 v1.8.4에서 덮어쓰기 업데이트한 직후에도 자동으로 남김에 들어간다.
     *    → v1.8.4에서 추천 컷이 `keptIds`에서 빠진 채 저장된 오염 세션도 별도 초기화 없이 자동 복구된다.
     * 3. 유저가 직접 남김을 해제하거나(`toggleKeep(false)`), '이 사진만 남기기'/'추천만 남김'으로 그룹의 다른 사진을
     *    정리 대상으로 정한 의도는 `explicitDropIds`로 기록되어 그대로 존중된다.
     * 4. 모드·강도·추천 수·장르를 바꿔 재추천할 때는 ViewModel이 `explicitDropIds`를 비우고 호출한다.
     */
    fun keptAfterRegroupV2(
        reviewedKeepIds: Set<Long>,
        favoriteIds: Set<Long>,
        existingIds: Set<Long>,
        groups: List<GroupPicks>,
        explicitDropIds: Set<Long> = emptySet(),
        legacyKeptIds: Set<Long>? = null
    ): KeptPlan {
        val drop = explicitDropIds
        val kept = HashSet<Long>()
        // ⭐ 즐겨찾기는 어떤 경우에도 보호한다 (명시적 해제 기록보다 우선)
        for (id in favoriteIds) if (id in existingIds) kept.add(id)
        // 🛡 검토 완료 남김 — 명시적 해제 기록이 있으면 해제가 우선
        for (id in reviewedKeepIds) if (id in existingIds && id !in drop) kept.add(id)
        // 이전 버전(v≤5)에서 넘어온 남김 (v1.8.5에서는 init 에서 reviewedKeepIds 로 합쳐져 legacyKeptIds 는 null)
        if (legacyKeptIds != null) {
            for (id in legacyKeptIds) if (id in existingIds && id !in drop) kept.add(id)
        }
        // 💛 추천 컷 — 명시적으로 해제하지 않은 추천 컷은 항상 남김으로 보호
        val protectedPicks = HashSet<Long>()
        val droppedPicks = HashSet<Long>()
        for (g in groups) {
            for (p in g.pickIds) {
                if (p !in g.photoIds || p !in existingIds) continue
                if (p in drop) {
                    droppedPicks.add(p)
                    continue
                }
                protectedPicks.add(p)
                kept.add(p)
            }
        }
        // 즐겨찾기는 해제 기록이 있어도 보호 (droppedPicks 에서 제외)
        droppedPicks.removeAll(favoriteIds)
        return KeptPlan(kept, protectedPicks, droppedPicks)
    }

    /**
     * 🛡 v1.8.5 — 그룹에 남긴 사진이 하나도 없는지(모두 정리 대상으로 골라진 상태인지).
     * 이 상태에서는 '💛 추천 컷 N장만 남기고…' 같은 문구를 절대 보여 주지 않고 솔직하게 안내한다.
     */
    fun isGroupAllDropped(groupPhotoIds: Collection<Long>, keptIds: Set<Long>, favoriteIds: Set<Long>): Boolean =
        groupPhotoIds.isNotEmpty() && groupPhotoIds.none { it in keptIds || it in favoriteIds }

    /** 그룹 하나의 정리 후보 장수 — keptIds·즐겨찾기 어디에도 없이 남은 사진만 후보 */
    fun cleanupCandidateIds(
        groupPhotoIds: Collection<Long>,
        keptIds: Set<Long>,
        favoriteIds: Set<Long>
    ): List<Long> = groupPhotoIds.filter { it !in keptIds && it !in favoriteIds }

    /** 그룹 하나의 정리 후보 장수 */
    fun cleanupCandidateCount(groupPhotoIds: Collection<Long>, keptIds: Set<Long>, favoriteIds: Set<Long>): Int =
        cleanupCandidateIds(groupPhotoIds, keptIds, favoriteIds).size
}
