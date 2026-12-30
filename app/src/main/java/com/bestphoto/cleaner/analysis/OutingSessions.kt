package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.OutingStrength
import com.bestphoto.cleaner.data.PickCountPref
import com.bestphoto.cleaner.data.Timeline
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 🎈 나들이·장소 세션 한 묶음 (v1.6.0 · 순수 Kotlin · 네트워크 없음)
 * - [key]: "2026-12-20#001" 형태의 정렬 가능한 세션 키 (날짜 + 그날의 순번)
 * - [title]: "📍 전북 익산시 부근 · 10:15~12:20 (84장)" 또는
 *            "🕒 12월 20일 오전 나들이 · 10:15~11:50 (42장)"
 * - [recommendable]: 최소 4장 이상이라 '세션'으로 추천·정리 대상이 되는 묶음인지
 */
data class OutingSession<T>(
    val key: String,
    val dateKey: String,
    val title: String,
    val placeLabel: String,
    val timeLabel: String,
    val startMs: Long,
    val endMs: Long,
    val hasGps: Boolean,
    val items: List<T>
) {
    val size: Int get() = items.size
    /** 최소 [OutingSessions.MIN_SESSION_PHOTOS]장 이상부터 세션으로 인정한다 (그보다 작으면 낱장 컷) */
    val recommendable: Boolean get() = items.size >= OutingSessions.MIN_SESSION_PHOTOS
}

/**
 * 🎈 v1.6.0 나들이·장소 세션 나누기 (순수 Kotlin)
 *
 * 같은 날짜 안에서 시간순으로 이어 가며:
 *  - GPS가 있는 사진(세션 시작 GPS 기준): 연속 촬영 간격 ≤ [OutingStrength.maxGapMs] (느슨 2시간 · 보통 1시간)
 *    AND 세션 시작점에서 [OutingStrength.maxDistanceMeters] 1.5km 이내 → 같은 세션
 *    (오프라인 장소 라벨은 시·군·구 단위라 경계 판정에는 쓰지 않고 세션 제목 표시에만 쓴다).
 *  - GPS가 없는 사진(또는 한쪽만 GPS): 연속 간격 ≤ [OutingStrength.noGpsMaxGapMs] (45분/30분)
 *    AND 세션 시작부터 ≤ [OutingStrength.noGpsMaxTotalMs] (2시간/1시간) → 같은 시간대 세션.
 *  - 날짜가 다르거나, 시간 갭이 기준을 넘거나, 거리가 1.5km를 넘거나,
 *    세션 장수가 [OutingStrength.maxSessionPhotos] (300/200장)에 닿으면 새 세션으로 분리.
 *  - 결과 세션 중 4장 미만은 [OutingSession.recommendable] = false (낱장 컷으로 다룬다).
 */
object OutingSessions {

    /** 세션으로 추천하고 정리 후보를 나누는 최소 장수 */
    const val MIN_SESSION_PHOTOS = 4

    private val CLOCK_FMT = DateTimeFormatter.ofPattern("H:mm", Locale.KOREA)

    private class Bucket<T>(val startMs: Long) {
        val items = ArrayList<T>()
        var prevTimeMs: Long = startMs
        var anchorLat: Double? = null
        var anchorLon: Double? = null
        var anchorLabel: String? = null
    }

    /** 같은 날짜의 두 사진이 한 세션으로 이어지는지 (직전 사진·세션 시작·GPS 기준) */
    fun fits(
        startMs: Long,
        prevTimeMs: Long,
        anchorLat: Double?,
        anchorLon: Double?,
        count: Int,
        curTimeMs: Long,
        curLat: Double?,
        curLon: Double?,
        strength: OutingStrength,
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (startMs <= 0L || curTimeMs <= 0L) return false
        if (count >= strength.maxSessionPhotos) return false
        if (curTimeMs < prevTimeMs) return false
        if (Timeline.dateKeyOf(startMs, zone) != Timeline.dateKeyOf(curTimeMs, zone)) return false
        val gap = curTimeMs - prevTimeMs
        val aLat = anchorLat
        val aLon = anchorLon
        val curLoc = PlaceLabeler.sanitize(curLat, curLon)
        return if (aLat != null && aLon != null && curLoc != null) {
            // 오프라인 장소 라벨은 시·군·구 단위(수 km)로 넓어서, 같은 장소 판정은 세션 시작점 기준
            // Haversine 거리(1.5km)로 한다. 라벨은 세션 제목 표시에만 쓴다.
            val dist = PlaceLabeler.haversineMeters(aLat, aLon, curLoc.first, curLoc.second)
            gap <= strength.maxGapMs && dist <= strength.maxDistanceMeters
        } else {
            gap <= strength.noGpsMaxGapMs && (curTimeMs - startMs) <= strength.noGpsMaxTotalMs
        }
    }

    /** "10:15~12:20" 24시간 형식 촬영 시간 범위 */
    fun timeLabel(startMs: Long, endMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        if (startMs <= 0L) return ""
        val s = Instant.ofEpochMilli(startMs).atZone(zone).toLocalTime().format(CLOCK_FMT)
        if (endMs <= startMs) return s
        val e = Instant.ofEpochMilli(endMs).atZone(zone).toLocalTime().format(CLOCK_FMT)
        return "$s~$e"
    }

    /** GPS 없는 세션 제목에 쓰는 시간대 낱말 */
    private fun dayPartWord(hour: Int): String = when {
        hour in 0..4 -> "새벽"
        hour in 5..8 -> "아침"
        hour in 9..11 -> "오전"
        hour in 12..17 -> "오후"
        hour in 18..21 -> "저녁"
        else -> "밤"
    }

    /** 📋 세션 제목: "📍 전북 익산시 부근 · 10:15~12:20 (84장)" / "🕒 12월 20일 오전 나들이 · 10:15~11:50 (42장)" */
    private fun titleOf(startMs: Long, endMs: Long, count: Int, placeLabel: String?, zone: ZoneId = ZoneId.systemDefault()): String {
        val time = timeLabel(startMs, endMs, zone)
        if (startMs <= 0L) return "🕒 날짜 정보 없음 · ${count}장"
        return if (placeLabel != null) {
            "📍 $placeLabel · $time (${count}장)"
        } else {
            val zdt = Instant.ofEpochMilli(startMs).atZone(zone)
            "🕒 ${zdt.monthValue}월 ${zdt.dayOfMonth}일 ${dayPartWord(zdt.hour)} 나들이 · $time (${count}장)"
        }
    }

    /**
     * 세션 장수에 비례한 자동 추천 컷 수 (v1.6.0)
     *  4~6장 → 1장 · 7~10장 → 2장 · 11~30장 → 3장 · 31~80장 → 5장 · 81~200장 → 8장 · 201장 이상 → 10장(최대)
     */
    fun autoPickCount(n: Int): Int = when {
        n < MIN_SESSION_PHOTOS -> 0
        n <= 6 -> 1
        n <= 10 -> 2
        n <= 30 -> 3
        n <= 80 -> 5
        n <= 200 -> 8
        else -> 10
    }

    /** 사용자가 고른 추천 개수(자동/1/3/5장) 적용 — 세션 장수를 넘지 않는다 */
    fun pickCount(pref: PickCountPref, n: Int): Int {
        if (n < MIN_SESSION_PHOTOS) return 0
        return when (pref) {
            PickCountPref.AUTO -> autoPickCount(n).coerceAtMost(n)
            else -> pref.fixed.coerceIn(1, n)
        }
    }

    /** 사진 목록을 시간순으로 정렬해 나들이·장소 세션으로 나눈다 */
    fun <T> group(
        items: List<T>,
        timeOf: (T) -> Long,
        latOf: (T) -> Double?,
        lonOf: (T) -> Double?,
        strength: OutingStrength = OutingStrength.RELAXED,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<OutingSession<T>> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedWith(
            compareBy<T> { t -> val ms = timeOf(t); if (ms > 0L) ms else Long.MAX_VALUE }
        )
        val buckets = ArrayList<Bucket<T>>()
        var current: Bucket<T>? = null
        for (item in sorted) {
            val t = timeOf(item)
            val loc = PlaceLabeler.sanitize(latOf(item), lonOf(item))
            val cur = current
            val fitsNow = cur != null && fits(
                startMs = cur.startMs,
                prevTimeMs = cur.prevTimeMs,
                anchorLat = cur.anchorLat,
                anchorLon = cur.anchorLon,
                count = cur.items.size,
                curTimeMs = t,
                curLat = latOf(item),
                curLon = lonOf(item),
                strength = strength,
                zone = zone
            )
            if (!fitsNow) {
                val fresh = Bucket<T>(t)
                fresh.items.add(item)
                fresh.prevTimeMs = t
                if (loc != null) {
                    fresh.anchorLat = loc.first
                    fresh.anchorLon = loc.second
                    fresh.anchorLabel = PlaceLabeler.labelFor(loc.first, loc.second)
                }
                buckets.add(fresh)
                current = fresh
            } else {
                val b = cur!!
                b.items.add(item)
                if (t > 0L) b.prevTimeMs = t
                if (b.anchorLat == null && loc != null) {
                    b.anchorLat = loc.first
                    b.anchorLon = loc.second
                    b.anchorLabel = PlaceLabeler.labelFor(loc.first, loc.second)
                }
            }
        }
        val perDateOrdinal = HashMap<String, Int>()
        val out = ArrayList<OutingSession<T>>(buckets.size)
        for (b in buckets) {
            val start = b.items.first().let(timeOf)
            val end = b.items.last().let(timeOf)
            val dateKey = Timeline.dateKeyOf(if (start > 0L) start else 0L, zone)
            val ordinal = (perDateOrdinal[dateKey] ?: 0) + 1
            perDateOrdinal[dateKey] = ordinal
            val key = "$dateKey#" + String.format(Locale.US, "%03d", ordinal)
            val hasGps = b.anchorLat != null
            val place = if (hasGps) (b.anchorLabel ?: PlaceLabeler.OUT_OF_RANGE_LABEL) else PlaceLabeler.NO_GPS_LABEL
            val label = timeLabel(start, end, zone)
            val title = titleOf(start, end, b.items.size, if (hasGps) place else null, zone)
            out.add(
                OutingSession(
                    key = key,
                    dateKey = dateKey,
                    title = title,
                    placeLabel = place,
                    timeLabel = label,
                    startMs = start,
                    endMs = end,
                    hasGps = hasGps,
                    items = b.items
                )
            )
        }
        return out
    }
}
