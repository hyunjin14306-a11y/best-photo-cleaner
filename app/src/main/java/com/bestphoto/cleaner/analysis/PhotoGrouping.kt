package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.Sensitivity
import kotlin.math.abs

/**
 * 클러스터링 항목 (사진 + 촬영 시각 + 특징 + 방향 메타데이터).
 * - [width]·[height]: MediaStore의 원본 픽셀 크기. 0이면 크기를 알 수 없는 것으로 보고
 *   가로/세로 방향 검사를 건너뛴다.
 */
data class ClusteredPhoto<T>(
    val item: T,
    val timeMs: Long,
    val features: PhotoFeatures,
    val width: Int = 0,
    val height: Int = 0
)

/**
 * v1.4.1 정밀 클러스터링 — Anchor(대표 시드) · Complete-Linkage.
 *
 * v1.4.0까지는 Union-Find로 dHash 해밍 거리만 보면(≤10) 시간·색상과 무관하게 전역 매칭해,
 * A~B, B~C, C~D가 조금씩 닮은 사진들이 수천 장짜리 한 그룹으로 연쇄 합병(Chaining)됐다.
 *
 * v1.4.1은 모든 매칭에 아래 AND 게이트를 적용한다.
 *  a) 가로/세로 방향 일치 (width/height가 0이면 예외)
 *  b) 인물(얼굴 검출) 유무 일치 — 인물 사진과 인물 없는 사진은 절대 같은 그룹이 되지 않는다
 *  c) 4×4 색상 분포(colorGrid) 차이 ≤ sens.colorMax — 어떤 매칭 경로든 반드시 통과
 *     (야외 사진과 실내 사진은 dHash 명암 방향이 우연히 비슷해도 색상 차이에서 걸러진다)
 *  d) 시간 창별 dHash 해밍 상한
 *     - 완전 동일·재저장본: 해밍 ≤ exactMax (시간 무관 — 카톡 재저장 등)
 *     - 연사(30초, LOOSE 60초): 해밍 ≤ burstMax
 *     - 같은 촬영 시간대(15분, LOOSE 30분): 해밍 ≤ nearTimeMax
 *     - 그보다 떨어진 사진은 exactMax 수준(거의 똑같은 컷)만 묶는다
 *
 * 클러스터링은 Union-Find 대신 Anchor(클러스터의 첫 사진)와 기존 멤버 전원에게
 * 각각 매칭되는 사진만 받아들이는 Complete-Linkage 방식이라 연쇄 합병이 일어나지 않는다.
 * 한 그룹이 비정상적으로 커지지 않도록 안전 상한(연사 12장 · 연사 외 6장)을 둔다.
 */
object PhotoGrouping {

    /** 기본 연사 창(참고용) — 실제 판정은 Sensitivity.burstWindowMs를 쓴다 */
    const val BURST_WINDOW_MILLIS = 30_000L

    /** 기본 같은 촬영 시간대 창(참고용) — 실제 판정은 Sensitivity.nearWindowMs를 쓴다 */
    const val NEAR_TIME_WINDOW_MILLIS = 15 * 60_000L

    /** 연사로 이어진 클러스터의 최대 크기 (안전 상한) */
    const val MAX_CLUSTER_SIZE = 12

    /** 연사가 아닌(재저장본·같은 시간대) 클러스터의 최대 크기 — 더 타이트하게 */
    const val MAX_CLUSTER_NON_BURST = 6

    /** 색상 분포를 확인할 수 없는 손상·옛 캐시일 때 허용하는 최대 해밍 거리 */
    const val FALLBACK_EXACT_MAX = 2

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * 4×4 평균 RGB 48개 격자가 실제 분석 결과인지 검사한다.
     * 길이가 모자라거나, 범위를 벗어났거나, 전부 0(디코드 실패로 채워진 기본값)이면 무효.
     */
    fun isValidColorGrid(grid: FloatArray): Boolean {
        if (grid.size < 48) return false
        var sum = 0f
        for (i in 0 until 48) {
            val v = grid[i]
            if (v.isNaN() || v < -0.5f || v > 255.5f) return false
            sum += v
        }
        return sum > 1f
    }

    /** 4×4 색상 분포 평균 차이 (0..1). 48개 값이 모두 있어야 계산하며 없으면 1(최대 차이)을 돌려준다. */
    fun colorDiff(a: FloatArray, b: FloatArray): Float {
        if (a.size < 48 || b.size < 48) return 1f
        var sum = 0f
        for (i in 0 until 48) sum += abs(a[i] - b[i])
        return sum / (48f * 255f)
    }

    /** 가로/세로 방향이 같은지. width/height가 0인 사진은 방향을 알 수 없으므로 통과시킨다. */
    fun sameOrientation(aWidth: Int, aHeight: Int, bWidth: Int, bHeight: Int): Boolean {
        if (aWidth <= 0 || aHeight <= 0 || bWidth <= 0 || bHeight <= 0) return true
        return (aWidth >= aHeight) == (bWidth >= bHeight)
    }

    /** 두 사진을 같은 그룹으로 묶을지 판정 (모든 조건 AND) */
    fun isMatch(
        a: PhotoFeatures,
        aTimeMs: Long,
        aWidth: Int,
        aHeight: Int,
        b: PhotoFeatures,
        bTimeMs: Long,
        bWidth: Int,
        bHeight: Int,
        sens: Sensitivity
    ): Boolean {
        // (a) 방향(가로/세로) 일치 필수
        if (!sameOrientation(aWidth, aHeight, bWidth, bHeight)) return false

        // (b) 인물(얼굴 검출) 유무가 다르면 다른 장면 — 절대 묶지 않는다
        if (a.hasFace != b.hasFace) return false

        val d = hamming(a.dHash, b.dHash)

        // (c) 색상 분포 게이트 — colorGrid가 유효하면 어떤 매칭 경로든 반드시 통과
        val colorUsable = isValidColorGrid(a.colorGrid) && isValidColorGrid(b.colorGrid)
        if (colorUsable && colorDiff(a.colorGrid, b.colorGrid) > sens.colorMax) return false

        // 색상 분포를 확인할 수 없는(손상·옛 캐시) 사진은 아주 똑같은 컷만 허용
        val exactMax = if (colorUsable) sens.exactMax else minOf(sens.exactMax, FALLBACK_EXACT_MAX)

        // (d-1) 완전 동일·재저장본 — 시간 무관 (카톡 재저장 등)
        if (d <= exactMax) return true

        // 촬영 시각을 모르면 동일 컷 외에는 묶지 않는다
        if (aTimeMs <= 0L || bTimeMs <= 0L) return false

        val dt = abs(aTimeMs - bTimeMs)

        // (d-2) 연사 — 촬영 간격이 짧을 때만 넓은 해밍 허용
        if (dt <= sens.burstWindowMs && d <= sens.burstMax) return true

        // (d-3) 같은 촬영 시간대 — 조금 더 엄격한 해밍
        if (dt <= sens.nearWindowMs && d <= sens.nearTimeMax) return true

        // 15분(LOOSE 30분) 이상 떨어진 사진은 exactMax 수준만 (위에서 이미 처리)
        return false
    }

    fun isMatch(a: ClusteredPhoto<*>, b: ClusteredPhoto<*>, sens: Sensitivity): Boolean =
        isMatch(
            a.features, a.timeMs, a.width, a.height,
            b.features, b.timeMs, b.width, b.height,
            sens
        )

    /**
     * Anchor · Complete-Linkage 클러스터링. 입력 순서를 유지한 클러스터 목록을 반환한다.
     * 새 사진은 (1) 대표(시드)와 매칭되고 (2) 기존 멤버 모두와 각각 매칭될 때만 그 클러스터에 들어간다.
     */
    fun <T> cluster(
        items: List<ClusteredPhoto<T>>,
        sens: Sensitivity
    ): List<List<ClusteredPhoto<T>>> {
        val n = items.size
        if (n == 0) return emptyList()
        val clusters = ArrayList<MutableList<Int>>()
        for (i in 0 until n) {
            val cur = items[i]
            var joined = false
            for (c in 0 until clusters.size) {
                if (canJoin(cur, clusters[c], items, sens)) {
                    clusters[c].add(i)
                    joined = true
                    break
                }
            }
            if (!joined) clusters.add(mutableListOf(i))
        }
        return clusters.map { idx -> idx.map { items[it] } }
    }

    private fun <T> canJoin(
        cur: ClusteredPhoto<T>,
        members: MutableList<Int>,
        items: List<ClusteredPhoto<T>>,
        sens: Sensitivity
    ): Boolean {
        val anchor = items[members[0]]
        // 안전 상한: 대표와의 촬영 간격이 연사 창 안이면 12장, 아니면 더 타이트하게 6장
        val dt = if (cur.timeMs > 0L && anchor.timeMs > 0L) abs(cur.timeMs - anchor.timeMs) else Long.MAX_VALUE
        val sizeCap = if (dt <= sens.burstWindowMs) MAX_CLUSTER_SIZE else MAX_CLUSTER_NON_BURST
        if (members.size >= sizeCap) return false

        // 1) 대표(시드)와 매칭
        if (!isMatch(anchor, cur, sens)) return false
        // 2) 기존 멤버 모두와 매칭 (Complete-Linkage — 연쇄 합병 금지)
        for (k in 1 until members.size) {
            if (!isMatch(items[members[k]], cur, sens)) return false
        }
        return true
    }

    /**
     * '비슷한 사진 아님(그룹 풀기)'으로 표시된 항목([ungrouped])은 클러스터링에서 빼서
     * 각자 낱장 클러스터로 돌려준다. 나머지는 [cluster]와 동일하게 묶는다.
     */
    fun <T> clusterWithUngrouped(
        items: List<ClusteredPhoto<T>>,
        sens: Sensitivity,
        ungrouped: (T) -> Boolean
    ): List<List<ClusteredPhoto<T>>> {
        if (items.isEmpty()) return emptyList()
        val grouped = ArrayList<ClusteredPhoto<T>>(items.size)
        val singles = ArrayList<List<ClusteredPhoto<T>>>()
        for (it in items) {
            if (ungrouped(it.item)) singles.add(listOf(it)) else grouped.add(it)
        }
        return cluster(grouped, sens) + singles
    }
}
