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
}
