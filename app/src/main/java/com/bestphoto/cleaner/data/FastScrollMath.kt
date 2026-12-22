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
