package com.bestphoto.cleaner.data

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * ⚡ v1.8.0 패스트 스크롤바 순수 계산 (자가 점검 가능).
 * - [indexAt]: 손가락 y 좌표(px) → 바로 점프할 항목 인덱스
 * - [fraction]: 현재 첫 항목 인덱스 → 손잡이 위치 비율(0..1)
 * - [thumbLengthPx]: 손잡이 길이 — 최소 터치 길이 이상, 트랙 높이 × 보이는 항목 / 전체 항목
 * - [isScrollable]: 목록이 한 화면보다 길 때만 손잡이를 보여 준다
 */
object FastScrollMath {
    // ── ⚡ v1.8.3 길게 누르기 가드 · 오른쪽 가장자리 히트 영역 ───────────────────
    //
    // v1.8.0~v1.8.2 원인: 패스트 스크롤바가 목록 오른쪽 36dp를 덮고 `awaitFirstDown` 직후 바로
    // `onJump()` + `down.consume()` 을 실행했다. 그래서 그 띠 안에 있던 사진 타일의 '정리'/'✓ 남김'
    // 버튼(추천 타일 하단, 타임라인 ✓ 토글, 빠진 사진 체크 원)을 누르면 버튼 대신 목록이 그 위치로
    // 점프해 화면이 움직였다. v1.8.3부터는 ① 가장자리 히트 띠를 14dp로 좁혀 버튼(가장자리에서
    // 16dp 이상 안쪽)과 겹치지 않게 하고 ② 380ms 길게 눌러야만 활성화한다.

    /** 길게 눌러야 패스트 스크롤이 활성화되는 시간(ms) — 350~400ms 범위 */
    const val LONG_PRESS_MS = 380L

    /** 패스트 스크롤이 반응하는 오른쪽 가장자리 히트 띠의 폭(dp) — v1.8.0의 36dp에서 축소 */
    const val EDGE_HIT_DP = 14f

    /** 스크롤 목록에서 누를 수 있는 버튼은 오른쪽 가장자리에서 최소 이만큼 안쪽에 둔다(dp) */
    const val EDGE_CLEARANCE_DP = 16f

    /** 손잡이의 보이는 폭(dp) — 길게 눌러 활성화되면 굵어져 '지금 움직일 수 있다'를 보여 준다 */
    const val THUMB_IDLE_DP = 7f
    const val THUMB_ARMED_DP = 11f

    /** 길게 누르기 판정: 임계 시간 이상 누르고 있고 손가락이 터치 슬롭 안에서만 움직였을 때 */
    fun isLongPressArmed(elapsedMs: Long, movedPx: Float, touchSlopPx: Float): Boolean =
        elapsedMs >= LONG_PRESS_MS && movedPx <= touchSlopPx

    /** 오른쪽 가장자리에서 [distanceFromEdgeDp] 떨어진 지점이 패스트 스크롤 히트 띠 안인지 */
    fun hitsEdgeStrip(distanceFromEdgeDp: Float): Boolean =
        distanceFromEdgeDp >= 0f && distanceFromEdgeDp < EDGE_HIT_DP

    /** 버튼 오른쪽 끝이 패스트 스크롤 히트 띠와 겹치지 않을 만큼 안쪽에 있는지 */
    fun isClearOfEdgeStrip(distanceFromEdgeDp: Float): Boolean =
        distanceFromEdgeDp >= EDGE_CLEARANCE_DP

    /** 활성화 상태에 따른 손잡이 폭(dp) */
    fun thumbWidthDp(armed: Boolean): Float = if (armed) THUMB_ARMED_DP else THUMB_IDLE_DP

    /** 길게 눌러 활성화됐을 때 말풍선 위에 띄우는 안내 문구 */
    fun armedHint(): String = "길게 누르기 활성화 — 위아래로 끌어 이동"

    /** 트랙 위아래 여백(px)을 뺀 구간에서 y 위치에 해당하는 항목 인덱스 (0..total-1) */
    fun indexAt(y: Float, trackTopPx: Float, trackHeightPx: Float, total: Int): Int {
        if (total <= 1 || trackHeightPx <= 0f) return 0
        val f = ((y - trackTopPx) / trackHeightPx).coerceIn(0f, 1f)
        return (f * (total - 1)).roundToInt().coerceIn(0, total - 1)
    }

    /** 첫 보이는 항목 인덱스 → 손잡이 위치 비율(0..1) */
    fun fraction(firstIndex: Int, total: Int): Float {
        if (total <= 1) return 0f
        return (firstIndex.toFloat() / (total - 1)).coerceIn(0f, 1f)
    }

    /** 손잡이 길이(px). 화면에 보이는 비율만큼 길어지되 최소 터치 길이보다 짧아지지 않는다 */
    fun thumbLengthPx(trackHeightPx: Float, visibleCount: Int, total: Int, minThumbPx: Float): Float {
        if (trackHeightPx <= 0f) return 0f
        val ratio = if (total <= 0) 1f else (visibleCount.toFloat() / total).coerceIn(0f, 1f)
        return max(minThumbPx, trackHeightPx * ratio).coerceAtMost(trackHeightPx)
    }

    /** 손잡이 위쪽 오프셋(px) — 트랙 안에서 0..(track - thumb) 범위로 제한 */
    fun thumbTopPx(trackHeightPx: Float, thumbPx: Float, fraction: Float): Float =
        max(0f, trackHeightPx - thumbPx) * fraction.coerceIn(0f, 1f)

    /** 목록이 화면보다 길 때만 손잡이 표시 */
    fun isScrollable(total: Int, visibleCount: Int): Boolean =
        total > 0 && visibleCount > 0 && total > visibleCount

    /** 드래그 중 손잡이 옆에 띄우는 말풍선 문구 — 라벨이 있으면 `라벨 · 34 / 120` */
    fun bubbleLabel(label: String?, index: Int, total: Int): String {
        val pos = "${index + 1} / $total"
        val clean = label?.trim().orEmpty()
        return if (clean.isEmpty()) pos else "$clean · $pos"
    }

    /** 타임라인 월 라벨("2026.12" / "2026년")을 말풍선용("2026년 12월")으로 다듬는다 */
    fun friendlyMonth(label: String?): String? {
        val raw = label?.trim().orEmpty()
        if (raw.isEmpty() || raw == "unknown") return null
        val dot = raw.split(".")
        if (dot.size == 2) {
            val y = dot[0].toIntOrNull()
            val m = dot[1].toIntOrNull()
            if (y != null && m != null) return "${y}년 ${m}월"
        }
        return raw
    }
}
