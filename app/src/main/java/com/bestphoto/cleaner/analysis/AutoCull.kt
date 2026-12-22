package com.bestphoto.cleaner.analysis

import kotlin.math.ceil

/**
 * ✂️ v1.7.0 예산형 Auto-Cull 규칙 (드라이런 미리보기용 · 순수 Kotlin · 자가 점검 가능)
 *
 * 상위 N장(또는 20%)만 남기는 계획을 먼저 계산해 보여 준다.
 * - ⭐ 즐겨찾기는 어떤 예산에서도 무조건 남긴다(절대 정리 후보가 되지 않는다).
 * - 예산 N장에는 즐겨찾기도 포함된다. 즐겨찾기가 N장보다 많으면 즐겨찾기만 남는다.
 * - 남은 자리는 즐겨찾기가 아닌 사진 중 점수가 높은 순으로 채운다.
 * - 미리보기에서 사용자가 직접 포함/제외를 바꿀 수 있고, 확인 전에는 아무것도 지우지 않는다.
 */
object AutoCull {

    enum class Budget(val key: String, val label: String, val fixed: Int) {
        TOP3("top3", "3장", 3),
        TOP5("top5", "5장", 5),
        TOP10("top10", "10장", 10),
        TOP20("top20", "20장", 20),
        PERCENT20("pct20", "비율 20%", 0);

        companion object {
            fun fromKey(key: String?): Budget = entries.firstOrNull { it.key == key } ?: TOP10
        }
    }

    data class Candidate(
        val id: Long,
        val sizeBytes: Long,
        val score: Float,
        val favorite: Boolean = false
    )

    /** [keepIds] 남길 사진 · [deleteIds] 정리 후보(점수 높은 순) · [savedBytes] 확보 예상 용량 */
    data class Plan(
        val keepIds: Set<Long>,
        val deleteIds: List<Long>,
        val savedBytes: Long,
        val budget: Int
    )

    /** 예산 → 남길 장수 (비율 20%는 올림, 최소 1장) */
    fun budgetCount(budget: Budget, total: Int): Int {
        if (total <= 0) return 0
        return when (budget) {
            Budget.PERCENT20 -> ceil(total * 0.2).toInt().coerceAtLeast(1).coerceAtMost(total)
            else -> budget.fixed.coerceAtMost(total)
        }
    }

    fun plan(candidates: List<Candidate>, budget: Budget): Plan {
        if (candidates.isEmpty()) return Plan(emptySet(), emptyList(), 0L, 0)
        val want = budgetCount(budget, candidates.size)
        val keep = LinkedHashSet<Long>()
        for (c in candidates) if (c.favorite) keep.add(c.id)
        if (keep.size < want) {
            candidates.asSequence()
                .filter { !it.favorite }
                .sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.id })
                .take(want - keep.size)
                .forEach { keep.add(it.id) }
        }
        val delete = candidates
            .filter { it.id !in keep }
            .sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.id })
        return Plan(keep, delete.map { it.id }, delete.sumOf { it.sizeBytes }, want)
    }

    /** 미리보기에서 [id] 한 장을 포함/제외로 바꾼 계획. ⭐ 즐겨찾기는 바꿀 수 없다. */
    fun toggle(candidates: List<Candidate>, plan: Plan, id: Long): Plan {
        val c = candidates.firstOrNull { it.id == id } ?: return plan
        if (c.favorite) return plan
        val keep = plan.keepIds.toMutableSet()
        val delete = plan.deleteIds.toMutableList()
        if (id in keep) {
            keep.remove(id)
            delete.add(id)
        } else {
            keep.add(id)
            delete.remove(id)
        }
        return plan.copy(keepIds = keep, deleteIds = delete, savedBytes = savedBytes(candidates, delete))
    }

    /** 정리 목록의 용량 합 — 즐겨찾기가 섞여 있어도 0으로 센다 */
    fun savedBytes(candidates: List<Candidate>, deleteIds: Collection<Long>): Long {
        val ids = deleteIds.toSet()
        return candidates.filter { it.id in ids && !it.favorite }.sumOf { it.sizeBytes }
    }
}
