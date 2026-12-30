package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.Timeline
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 📍 시간·장소별 '장면/나들이 세션' 한 묶음 (v1.5.0 · 순수 Kotlin)
 * - [key]: "2026-12-18#003" 형태의 정렬 가능한 세션 키 (날짜 + 그날의 순번)
 * - [title]: "2026년 12월 18일 (금) · 전북 익산시 부근" 형태의 섹션 제목
 * - [timeLabel]: "오후 2:10~3:40" 촬영 시간 범위
 */
data class PhotoSession<T>(
    val key: String,
    val dateKey: String,
    val title: String,
    val placeLabel: String,
    val timeLabel: String,
    val startMs: Long,
    val endMs: Long,
    val items: List<T>
)

/**
 * 날짜 · 시간 · 장소(GPS)로 사진을 '촬영 세션'으로 나눈다 (v1.5.0 · 순수 Kotlin · 네트워크 없음).
 *
 * 세션 규칙 (연속된 두 사진을 시간순으로 비교):
 *  - 같은 날짜여야 한다.
 *  - 두 사진 모두 GPS가 있으면: 시간 간격 ≤ 2시간 AND GPS 거리 ≤ 800m
 *  - 둘 중 하나라도 GPS가 없으면: 시간 간격 ≤ 30분 (시간대 묶음)
 *
 * 이 세션 '내부에서만' 유사 사진 클러스터링(PhotoGrouping)을 수행하므로
 * 다른 장소·다른 시간대의 사진이 같은 추천 묶음에 섞이는 일이 구조적으로 차단된다.
 */
object PhotoSessions {

    /** GPS가 있는 두 사진의 최대 촬영 간격 (같은 날 2시간) */
    const val MAX_GAP_MS = 2 * 3_600_000L

    /** GPS가 없는 사진(또는 한쪽만 GPS)의 최대 촬영 간격 (30분) */
    const val NO_GPS_GAP_MS = 30 * 60_000L

    /** 같은 세션으로 묶을 GPS 최대 거리 (800m) */
    const val MAX_DISTANCE_METERS = 800.0

    private val TIME_FMT = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREA)
    private val SHORT_FMT = DateTimeFormatter.ofPattern("h:mm", Locale.KOREA)

    /** 두 사진이 같은 '장면/나들이 세션'에 속하는지 판정 */
    fun isSameSession(
        prevTimeMs: Long,
        prevLat: Double?,
        prevLon: Double?,
        curTimeMs: Long,
        curLat: Double?,
        curLon: Double?,
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (prevTimeMs <= 0L || curTimeMs <= 0L) return false
        if (curTimeMs < prevTimeMs) return false
        if (Timeline.dateKeyOf(prevTimeMs, zone) != Timeline.dateKeyOf(curTimeMs, zone)) return false
        val dt = curTimeMs - prevTimeMs
        val pLoc = PlaceLabeler.sanitize(prevLat, prevLon)
        val cLoc = PlaceLabeler.sanitize(curLat, curLon)
        return if (pLoc != null && cLoc != null) {
            dt <= MAX_GAP_MS &&
                PlaceLabeler.haversineMeters(pLoc.first, pLoc.second, cLoc.first, cLoc.second) <= MAX_DISTANCE_METERS
        } else {
            dt <= NO_GPS_GAP_MS
        }
    }

    private fun timeOfDay(ms: Long, zone: ZoneId): LocalTime =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()

    private fun timeLabel(startMs: Long, endMs: Long, zone: ZoneId): String {
        if (startMs <= 0L) return ""
        if (endMs <= startMs) return timeOfDay(startMs, zone).format(TIME_FMT)
        val s = timeOfDay(startMs, zone).format(TIME_FMT)
        val eClock = timeOfDay(endMs, zone)
        val e = if (timeOfDay(startMs, zone).hour < 12 == (eClock.hour < 12)) eClock.format(SHORT_FMT) else eClock.format(TIME_FMT)
        return "$s~$e"
    }

    /** 세션의 대표 장소 라벨 — GPS가 있는 첫 사진 기준(없으면 "시간대 묶음", 해외 등은 "위치 정보 있음") */
    private fun placeLabelOf(latLon: List<Pair<Double?, Double?>>): String {
        for ((lat, lon) in latLon) {
            val loc = PlaceLabeler.sanitize(lat, lon) ?: continue
            return PlaceLabeler.labelFor(loc.first, loc.second)
        }
        return PlaceLabeler.NO_GPS_LABEL
    }

    /**
     * 사진 목록을 시간순으로 정렬해 세션으로 나눈다.
     * 반환 순서는 시간 오름차순이며, 각 세션의 key는 "날짜#순번(3자리)"로 정렬 가능하다.
     */
    fun <T> group(
        items: List<T>,
        timeOf: (T) -> Long,
        latOf: (T) -> Double?,
        lonOf: (T) -> Double?,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<PhotoSession<T>> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedWith(
            compareBy<T> { t -> val ms = timeOf(t); if (ms > 0L) ms else Long.MAX_VALUE }
        )
        val buckets = ArrayList<MutableList<T>>()
        var current: MutableList<T>? = null
        var prevTime = 0L
        var prevLat: Double? = null
        var prevLon: Double? = null
        for (item in sorted) {
            val t = timeOf(item)
            val lat = latOf(item)
            val lon = lonOf(item)
            val cur = current
            if (cur == null || !isSameSession(prevTime, prevLat, prevLon, t, lat, lon, zone)) {
                val fresh = ArrayList<T>()
                fresh.add(item)
                buckets.add(fresh)
                current = fresh
            } else {
                cur.add(item)
            }
            prevTime = t
            prevLat = lat
            prevLon = lon
        }
        val perDateOrdinal = HashMap<String, Int>()
        val out = ArrayList<PhotoSession<T>>(buckets.size)
        for (bucket in buckets) {
            val start = timeOf(bucket.first())
            val end = timeOf(bucket.last())
            val dateKey = Timeline.dateKeyOf(if (start > 0L) start else 0L, zone)
            val ordinal = (perDateOrdinal[dateKey] ?: 0) + 1
            perDateOrdinal[dateKey] = ordinal
            val key = "$dateKey#" + String.format(Locale.US, "%03d", ordinal)
            val place = placeLabelOf(bucket.map { latOf(it) to lonOf(it) })
            val dateTitle = Timeline.dateTitleOf(if (start > 0L) start else 0L, zone)
            val label = timeLabel(start, end, zone)
            val title = if (label.isEmpty()) "$dateTitle · $place" else "$dateTitle · $place · $label"
            out.add(
                PhotoSession(
                    key = key,
                    dateKey = dateKey,
                    title = title,
                    placeLabel = place,
                    timeLabel = label,
                    startMs = start,
                    endMs = end,
                    items = bucket
                )
            )
        }
        return out
    }
}
