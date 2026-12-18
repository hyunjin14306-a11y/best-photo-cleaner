package com.bestphoto.cleaner.analysis

import java.time.Instant
import java.time.ZoneId

/**
 * 📚 연도(1년) 500장(또는 300장) 앨범 추천 (순수 Kotlin · 자가 점검 가능).
 *
 * 포토북·앨범용으로 그 해 사진 중 최대 [limit]장을 다음 순서로 고른다.
 *  1) ⭐ 즐겨찾기 최우선 포함
 *  2) 비슷한 사진 묶음(그룹)에서는 대표 1장만 — 즐겨찾기가 있는 묶음은 즐겨찾기가 대표가 되고 나머지는 건너뜀
 *  3) 1~12월 월별 균형 배분 — 각 월에 최소 할당량(남은 슬롯 ÷ 활동 월 수)을 먼저 채움
 *  4) 남은 슬롯은 추억 추천 점수(memorable) 순으로 전역 채움 (최대 500장)
 */
object YearAlbumPicker {

    const val DEFAULT_LIMIT = 500
    val LIMITS = listOf(300, 500)

    /** 선택 후보 한 장 (그룹 정보 포함) */
    data class Candidate(
        val photoId: Long,
        val month: Int,          // 1..12, 날짜 없음 = 0
        val memorable: Float,    // 0..100 추억 추천 점수
        val isFavorite: Boolean,
        val groupId: Long,       // 같은 비슷한 묶음이면 같은 값 (낱장은 고유값)
        val isGroupTop: Boolean, // 그 묶음의 💛 추천 대표 컷인지
        val groupSize: Int
    )

    enum class Reason(val emoji: String, val label: String) {
        FAVORITE("⭐", "즐겨찾기"),
        GROUP_BEST("💛", "비슷한 묶음 대표"),
        MONTH_BALANCE("📅", "월별 균형"),
        HIGH_SCORE("✨", "추천 점수 상위")
    }

    data class Pick(
        val photoId: Long,
        val month: Int,
        val memorable: Float,
        val reasons: List<Reason>
    )

    data class Result(
        val year: Int,
        val limit: Int,
        val totalYearPhotos: Int,
        val candidateCount: Int,
        val picks: List<Pick>,
        val monthCounts: Map<Int, Int>,
        val favoriteIncluded: Int,
        val duplicateSkipped: Int,
        val perMonthQuota: Int
    )

    /** 촬영 시각(ms) → 월(1..12), 날짜 정보가 없으면 0 */
    fun monthOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        if (ms > 0L) Instant.ofEpochMilli(ms).atZone(zone).monthValue else 0

    fun pick(candidates: List<Candidate>, year: Int, limit: Int = DEFAULT_LIMIT): Result {
        val max = limit.coerceAtLeast(1)
        val chosen = LinkedHashMap<Long, ArrayList<Reason>>(max)
        val info = HashMap<Long, Candidate>(candidates.size)
        for (c in candidates) info[c.photoId] = c

        fun choose(c: Candidate, reason: Reason) {
            if (c.photoId in chosen) return
            val list = ArrayList<Reason>(3)
            list.add(reason)
            if (!c.isFavorite && c.groupSize > 1) list.add(Reason.GROUP_BEST)
            list.sortBy { it.ordinal }
            chosen[c.photoId] = list
        }

        // 1) ⭐ 즐겨찾기 최우선 포함
        val favorites = candidates
            .filter { it.isFavorite }
            .sortedWith(compareByDescending<Candidate> { it.memorable }.thenBy { it.photoId })
        val favoriteIncludedIds = HashSet<Long>()
        for (c in favorites) {
            if (chosen.size >= max) break
            if (chosen.containsKey(c.photoId)) continue
            chosen[c.photoId] = arrayListOf(Reason.FAVORITE)
            favoriteIncludedIds.add(c.photoId)
        }
        val favGroups = HashSet<Long>()
        for (id in favoriteIncludedIds) info[id]?.let { favGroups.add(it.groupId) }

        // 2) 비슷한 묶음마다 대표 1장만
        val groups = LinkedHashMap<Long, ArrayList<Candidate>>()
        for (c in candidates) groups.getOrPut(c.groupId) { ArrayList() }.add(c)
        val reps = ArrayList<Candidate>()
        var duplicateSkipped = 0
        for ((gid, list) in groups) {
            if (gid in favGroups) {
                duplicateSkipped += list.count { !it.isFavorite }
                continue
            }
            val top = list.firstOrNull { it.isGroupTop }
                ?: list.maxWithOrNull(compareBy<Candidate> { it.memorable }.thenByDescending { it.photoId })
            if (top != null && top.photoId !in chosen) reps.add(top)
            duplicateSkipped += (list.size - 1).coerceAtLeast(0)
        }

        var quota = 0
        val remainingSlots = max - chosen.size
        if (remainingSlots > 0 && reps.isNotEmpty()) {
            // 3) 1~12월 월별 균형: 각 월에 최소 할당량 확보
            val byMonth = reps.filter { it.month in 1..12 }.groupBy { it.month }
            val activeMonths = byMonth.keys.sorted()
            quota = if (activeMonths.isNotEmpty()) maxOf(1, remainingSlots / activeMonths.size) else 0
            val leftovers = ArrayList<Candidate>()
            for (m in activeMonths) {
                val list = byMonth[m]!!.sortedWith(
                    compareByDescending<Candidate> { it.memorable }.thenBy { it.photoId }
                )
                val take = minOf(quota, list.size)
                for (i in list.indices) {
                    val c = list[i]
                    if (i < take && chosen.size < max) choose(c, Reason.MONTH_BALANCE)
                    else if (c.photoId !in chosen) leftovers.add(c)
                }
            }
            // 4) 나머지 슬롯은 추천 점수 순으로 채움
            for (c in reps) if (c.month !in 1..12 && c.photoId !in chosen) leftovers.add(c)
            leftovers.sortWith(compareByDescending<Candidate> { it.memorable }.thenBy { it.photoId })
            for (c in leftovers) {
                if (chosen.size >= max) break
                choose(c, Reason.HIGH_SCORE)
            }
        }

        val picks = chosen.map { (id, reasons) ->
            val c = info[id]
            Pick(
                photoId = id,
                month = c?.month ?: 0,
                memorable = c?.memorable ?: 0f,
                reasons = reasons.sortedBy { it.ordinal }
            )
        }.sortedWith(
            compareBy<Pick> { if (it.month in 1..12) it.month else 13 }
                .thenByDescending { it.memorable }
                .thenBy { it.photoId }
        )

        return Result(
            year = year,
            limit = max,
            totalYearPhotos = candidates.size,
            candidateCount = candidates.size,
            picks = picks,
            monthCounts = picks.groupingBy { it.month }.eachCount(),
            favoriteIncluded = favoriteIncludedIds.size,
            duplicateSkipped = duplicateSkipped,
            perMonthQuota = quota
        )
    }

    /** UiState 의 그룹(추억 추천)에서 연도 앨범 추천 후보를 만든다 — 사진 목록과 그룹 정보를 그대로 받는다 */
    fun buildCandidates(
        rows: List<Row>,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Candidate> {
        val out = ArrayList<Candidate>(rows.size)
        for (r in rows) {
            out.add(
                Candidate(
                    photoId = r.photoId,
                    month = monthOf(r.dateTakenMs, zone),
                    memorable = r.memorable,
                    isFavorite = r.isFavorite,
                    groupId = r.groupId,
                    isGroupTop = r.isGroupTop,
                    groupSize = r.groupSize
                )
            )
        }
        return out
    }

    /** 후보 생성을 위한 평평한 입력 행 */
    data class Row(
        val photoId: Long,
        val dateTakenMs: Long,
        val memorable: Float,
        val isFavorite: Boolean,
        val groupId: Long,
        val isGroupTop: Boolean,
        val groupSize: Int
    )
}
