package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.Sensitivity
import kotlin.math.abs

/** Union-Find 묶기용 항목 (사진 + 촬영 시각 + 특징) */
data class ClusteredPhoto<T>(
    val item: T,
    val timeMs: Long,
    val features: PhotoFeatures
)

/**
 * 64-bit dHash 해밍 거리 + 촬영 시각(연사 창 30초) + 4×4 색상 차이로
 * 비슷한 컷을 Union-Find 클러스터로 묶는다.
 */
object PhotoGrouping {

    const val BURST_WINDOW_MILLIS = 30_000L
    const val COLOR_NEAR_MARGIN = 6
    const val COLOR_DIFF_MAX = 0.035f

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun colorDiff(a: FloatArray, b: FloatArray): Float {
        val count = minOf(a.size, b.size, 48)
        if (count <= 0) return 1f
        var sum = 0f
        for (i in 0 until count) sum += abs(a[i] - b[i])
        return sum / (48f * 255f)
    }

    /** 두 사진을 같은 그룹으로 묶을지 판정 */
    fun isMatch(
        a: PhotoFeatures,
        aTimeMs: Long,
        b: PhotoFeatures,
        bTimeMs: Long,
        sens: Sensitivity
    ): Boolean {
        val d = hamming(a.dHash, b.dHash)
        val burst = aTimeMs > 0L && bTimeMs > 0L && abs(aTimeMs - bTimeMs) <= BURST_WINDOW_MILLIS
        if (d <= sens.globalMax) return true
        if (burst && d <= sens.burstMax) return true
        return d <= sens.globalMax + COLOR_NEAR_MARGIN && colorDiff(a.colorGrid, b.colorGrid) <= COLOR_DIFF_MAX
    }

    /** Union-Find 클러스터링. 입력 순서를 유지한 클러스터 목록을 반환한다. */
    fun <T> cluster(
        items: List<ClusteredPhoto<T>>,
        sens: Sensitivity
    ): List<List<ClusteredPhoto<T>>> {
        val n = items.size
        if (n == 0) return emptyList()
        val parent = IntArray(n) { it }

        fun find(x0: Int): Int {
            var x = x0
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        for (i in 0 until n) {
            val fi = items[i].features
            val ti = items[i].timeMs
            for (j in i + 1 until n) {
                if (isMatch(fi, ti, items[j].features, items[j].timeMs, sens)) union(i, j)
            }
        }

        val map = LinkedHashMap<Int, MutableList<ClusteredPhoto<T>>>()
        for (k in 0 until n) {
            val r = find(k)
            val list = map[r]
            if (list != null) list.add(items[k]) else map[r] = arrayListOf(items[k])
        }
        return map.values.toList()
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
