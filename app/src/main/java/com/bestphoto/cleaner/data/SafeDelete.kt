package com.bestphoto.cleaner.data

/**
 * 2단계 안전 삭제 정책 (v1.4.0).
 * - Android 11(API 30) 이상: MediaStore.createTrashRequest 로 OS 30일 휴지통에 안전하게 이동하는 것을 기본으로 한다.
 * - Android 10 이하: 기존 삭제 확인 요청 / RecoverableSecurityException(복구 권한) 폴백을 유지한다.
 */
object SafeDeletePolicy {
    const val TRASH_API = 30

    fun usesTrash(apiLevel: Int): Boolean = apiLevel >= TRASH_API
}

enum class SwipeOrigin { MEMORY, TIMELINE }

/**
 * ♻️ OS 휴지통 복원 규칙 (v1.5.0 · 순수 Kotlin · 자가 점검 가능)
 *
 * Android 11(API 30)+ 에서는 MediaStore.createTrashRequest(resolver, uris, setTrash) 로
 * 휴지통 이동(setTrash=true)과 복원(setTrash=false)을 모두 수행한다.
 * 복원은 반드시 [RESTORE_SET_TRASH](false) 로 요청해야 원래 갤러리 위치로 되돌아간다.
 */
object TrashRestoreRules {
    /** 휴지통 조회·복원 API 를 쓸 수 있는 최소 API 레벨 (Android 11) */
    const val TRASH_API = 30

    /** createTrashRequest(resolver, uris, false) — 휴지통에서 꺼내 원래 위치로 복원 */
    const val RESTORE_SET_TRASH = false

    fun canListTrash(apiLevel: Int): Boolean = apiLevel >= TRASH_API

    /** isRestore=true 면 setTrash=false, 휴지통으로 보내기(isRestore=false) 면 setTrash=true */
    fun setTrashFlag(isRestore: Boolean): Boolean = !isRestore

    /** 사용자가 고른 id 중 지금 휴지통 목록에 실제로 있는 id만 복원 대상으로 삼는다 */
    fun restoreTargets(selectedIds: Collection<Long>, availableIds: Collection<Long>): List<Long> {
        val available = availableIds.toSet()
        return selectedIds.filter { it in available }.distinct()
    }

    /** 휴지통 만료(DATE_EXPIRES)까지 남은 일수 (올림, 이미 지났으면 0) */
    fun daysLeft(expiresAtMs: Long, nowMs: Long): Int {
        if (expiresAtMs <= 0L) return 0
        val diff = expiresAtMs - nowMs
        if (diff <= 0L) return 0
        return ((diff + 86_400_000L - 1L) / 86_400_000L).toInt()
    }

    /**
     * 휴지통 행 포함 여부 — Android 11+ 쿼리에서 QUERY_ARG_MATCH_TRASHED=MATCH_ONLY 가 동작하지 않거나
     * MATCH_ONLY 를 무시하고 전체 행을 돌려주는 기기 호환을 위해 IS_TRASHED 값을 함께 확인한다.
     * [isTrashed] 가 -1 이면 컬럼을 읽을 수 없는 경우로, MATCH_ONLY 조회일 때만 휴지통으로 인정한다.
     */
    fun rowMatchesTrash(isTrashed: Int, matchOnlySupported: Boolean): Boolean =
        if (isTrashed < 0) matchOnlySupported else isTrashed == 1
}

/**
 * 🧐 '삭제 전 최종 검토' 시트 규칙 (v1.5.0 · 순수 Kotlin · 자가 점검 가능)
 *
 * 추천으로 골랐더라도 사용자가 시트에서 탭해 제외한 사진(→ 남김)과 즐겨찾기는
 * 절대 삭제 대상에 남지 않는다.
 */
object DeleteReviewRules {
    /** 최초 후보 중 제외(남김)·즐겨찾기·없는 id를 뺀 실제로 휴지통으로 보낼 id 목록 */
    fun remaining(candidateIds: List<Long>, excludedIds: Set<Long>, favoriteIds: Set<Long>): List<Long> =
        candidateIds.filter { it !in excludedIds && it !in favoriteIds }.distinct()

    fun canConfirm(remainingCount: Int): Boolean = remainingCount > 0

    fun confirmLabel(remainingCount: Int): String =
        if (remainingCount > 0) "선택한 ${remainingCount}장 휴지통으로 보내기" else "남길 사진만 있어요"
}

enum class SwipeAction { KEEP, DELETE, FAVORITE }

data class SwipeUndoEntry(
    val photoId: Long,
    val origin: SwipeOrigin,
    val prevKept: Boolean,
    val prevSelected: Boolean,
    val prevFavorite: Boolean
)

/** 스와이프 정리 모드의 결정 적용·실행 취소 규칙 (순수 Kotlin · 자가 점검 가능) */
object SwipeUndoRules {

    data class Snapshot(
        val keptIds: Set<Long>,
        val timelineSelectedIds: Set<Long>,
        val favoriteIds: Set<Long>
    )

    /**
     * 스와이프 결정 하나를 적용한다. 즐겨찾기 보호에 막히면 null(변경 없음)을 돌려준다.
     * @return 적용 후 스냅샷과 되돌리기 항목
     */
    fun apply(
        snapshot: Snapshot,
        photoId: Long,
        origin: SwipeOrigin,
        action: SwipeAction
    ): Pair<Snapshot, SwipeUndoEntry>? {
        val favorite = photoId in snapshot.favoriteIds
        if (action != SwipeAction.FAVORITE && favorite) return null
        val entry = SwipeUndoEntry(
            photoId = photoId,
            origin = origin,
            prevKept = photoId in snapshot.keptIds,
            prevSelected = photoId in snapshot.timelineSelectedIds,
            prevFavorite = favorite
        )
        val next = when (action) {
            SwipeAction.KEEP -> when (origin) {
                SwipeOrigin.MEMORY -> snapshot.copy(keptIds = snapshot.keptIds + photoId)
                SwipeOrigin.TIMELINE -> snapshot.copy(timelineSelectedIds = snapshot.timelineSelectedIds - photoId)
            }

            SwipeAction.DELETE -> when (origin) {
                SwipeOrigin.MEMORY -> snapshot.copy(keptIds = snapshot.keptIds - photoId)
                SwipeOrigin.TIMELINE -> snapshot.copy(timelineSelectedIds = snapshot.timelineSelectedIds + photoId)
            }

            SwipeAction.FAVORITE -> if (favorite) {
                snapshot.copy(favoriteIds = snapshot.favoriteIds - photoId)
            } else {
                snapshot.copy(
                    favoriteIds = snapshot.favoriteIds + photoId,
                    keptIds = snapshot.keptIds + photoId,
                    timelineSelectedIds = snapshot.timelineSelectedIds - photoId
                )
            }
        }
        return next to entry
    }

    fun undo(snapshot: Snapshot, entry: SwipeUndoEntry): Snapshot {
        val id = entry.photoId
        return Snapshot(
            keptIds = if (entry.prevKept) snapshot.keptIds + id else snapshot.keptIds - id,
            timelineSelectedIds = if (entry.prevSelected) snapshot.timelineSelectedIds + id else snapshot.timelineSelectedIds - id,
            favoriteIds = if (entry.prevFavorite) snapshot.favoriteIds + id else snapshot.favoriteIds - id
        )
    }

    // ── 🛡 v1.8.8 스와이프와 '✨ 추천(메모리)' 탭 검토 기록의 경계 ─────────────────────────
    // reviewedKeepIds·explicitDropIds 는 메모리 탭 그룹(나들이 세션·비슷한 사진)의 사진별 검토 기록이다.
    // 타임라인 스와이프(origin=TIMELINE)는 timelineSelectedIds 만 바꿔야 한다.
    // (v1.8.5~1.8.7은 타임라인 스와이프 '정리'도 explicitDropIds 에 더해, 메모리 탭의 추천 컷 보호를 풀고
    //  보지도 않은 세션이 '모두 정리 대상'으로 바뀌는 원인이 됐다)

    /** 이 스와이프가 메모리 탭 검토 기록(reviewedKeepIds·explicitDropIds)을 바꿔도 되는지 */
    fun touchesMemoryReview(origin: SwipeOrigin): Boolean = origin == SwipeOrigin.MEMORY

    /** 스와이프 뒤 explicitDropIds — MEMORY 출신일 때만 바꾸고, 타임라인 스와이프는 그대로 둔다 */
    fun dropsAfter(explicitDropIds: Set<Long>, origin: SwipeOrigin, photoId: Long, keepNow: Boolean): Set<Long> =
        when {
            !touchesMemoryReview(origin) -> explicitDropIds
            keepNow -> explicitDropIds - photoId
            else -> explicitDropIds + photoId
        }

    /** 되돌리기(undo) 뒤 explicitDropIds — 원래 스와이프의 출처(origin) 기준으로만 되돌린다 */
    fun dropsAfterUndo(explicitDropIds: Set<Long>, origin: SwipeOrigin, photoId: Long, prevKept: Boolean): Set<Long> =
        when {
            !touchesMemoryReview(origin) -> explicitDropIds
            prevKept -> explicitDropIds - photoId
            else -> explicitDropIds + photoId
        }
}
