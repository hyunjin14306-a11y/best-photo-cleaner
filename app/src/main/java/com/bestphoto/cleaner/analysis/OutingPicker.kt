package com.bestphoto.cleaner.analysis

import kotlin.math.abs

/**
 * 🎈 v1.6.0 나들이 세션 '여러 장 베스트 컷' 선정기 (순수 Kotlin · 결정적 · 네트워크 없음)
 *
 * 점수([Candidate.score] — 밝고·선명하고·귀엽게 나온 정도)가 가장 높은 사진부터 고르되,
 * 이미 뽑힌 컷과 비슷한 장면(비슷한 dHash·색감·비슷한 시각)에는 감점을 주어
 * 같은 순간의 비슷한 컷만 몰려 뽑히지 않고 시간대·장면이 다양한 베스트 컷이 뽑히게 한다.
 * 감점은 '이미 뽑힌 컷과의 최대 감점' 하나만 쓴다(여러 장과 겹쳐도 감점이 무한정 쌓이지 않음).
 */
object OutingPicker {

    data class Candidate<T>(
        val item: T,
        val timeMs: Long,
        val score: Float,
        val dHash: Long,
        val colorGrid: FloatArray? = null
    )

    /** 이 정도로 닮은 dHash는 사실상 같은 구도로 본다 */
    const val NEAR_DUP_HAMMING = 8

    /** 같은 장면일 수 있는 dHash 범위 */
    const val SIMILAR_HAMMING = 14

    const val MAX_PENALTY = 42f

    /** 🛡 v1.8.5 — 점수가 NaN·무한대인 사진이 있어도 정렬·선정이 무너지지 않게 0점으로 다룬다 */
    private fun safeScore(v: Float): Float = if (v.isFinite()) v else 0f

    fun penalty(c: Candidate<*>, p: Candidate<*>, timeSpread: Float = 1f): Float {
        var pen = 0f
        val ham = PhotoGrouping.hamming(c.dHash, p.dHash)
        pen += when {
            ham <= NEAR_DUP_HAMMING -> 35f
            ham <= SIMILAR_HAMMING -> 12f
            else -> 0f
        }
        val cg = c.colorGrid
        val pg = p.colorGrid
        if (cg != null && pg != null && PhotoGrouping.isValidColorGrid(cg) && PhotoGrouping.isValidColorGrid(pg)) {
            val diff = PhotoGrouping.colorDiff(cg, pg)
            if (diff.isFinite() && diff <= 0.12f) pen += 6f * (1f - diff / 0.12f)
        }
        if (c.timeMs > 0L && p.timeMs > 0L) {
            val dt = abs(c.timeMs - p.timeMs)
            val spread = if (timeSpread.isFinite()) timeSpread else 1f
            pen += spread * when {
                dt <= 2 * 60_000L -> 14f
                dt <= 8 * 60_000L -> 7f
                dt <= 20 * 60_000L -> 3f
                else -> 0f
            }
        }
        return if (pen.isFinite()) pen.coerceIn(0f, MAX_PENALTY) else 0f
    }

    /**
     * 상위 [k]장을 뽑아 원래 인덱스로 돌려준다. 결과는 점수 높은 순(동점이면 원래 순서).
     * @param timeSpread 시간이 가까운 컷에 주는 감점 배율 (🎉 행사·일상 장르는 1.6 — 시간 분산 강화)
     * @return 뽑힌 후보 인덱스 목록 (맨 앞이 세션의 대표 추천 컷)
     */
    fun pick(cands: List<Candidate<*>>, k: Int, timeSpread: Float = 1f): List<Int> {
        val n = cands.size
        if (n == 0 || k <= 0) return emptyList()
        val want = k.coerceAtMost(n)
        val picked = ArrayList<Int>(want)
        val used = BooleanArray(n)
        repeat(want) {
            var bestIdx = -1
            var bestEff = Float.NEGATIVE_INFINITY
            for (i in 0 until n) {
                if (used[i]) continue
                var pen = 0f
                for (p in picked) pen = maxOf(pen, penalty(cands[i], cands[p], timeSpread))
                val eff = safeScore(cands[i].score) - pen
                if (bestIdx < 0 || eff > bestEff + 1e-6f) {
                    bestEff = eff
                    bestIdx = i
                }
            }
            if (bestIdx < 0) return@repeat
            used[bestIdx] = true
            picked.add(bestIdx)
        }
        // 🛡 v1.8.5 — 점수 높은 순, 동점이면 원래 순서 (NaN 점수는 0점으로 정렬해 비교 불일치 방지)
        return picked.sortedWith(compareByDescending<Int> { safeScore(cands[it].score) }.thenBy { it })
    }
}
