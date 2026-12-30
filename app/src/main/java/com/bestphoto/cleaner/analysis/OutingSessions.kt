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
 * - [title]: "📍 전북 익산시 부근 · 10:15~12:20 (84장)" ·
 *            "🕒 12월 20일 오전 · 10:15~10:35 (위치 없음 · 42장)" ·
 *            "📱 화면 캡처 · 12월 20일 오후 · 13:40~13:45 (4장)" (v1.8.9)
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
 * 🎈 나들이·장소 세션 나누기 (순수 Kotlin · v1.8.9 정밀 분리)
 *
 * 같은 날짜 안에서 시간순으로 이어 가며, 아래를 모두 만족할 때만 같은 세션으로 묶는다.
 *  ① **같은 출처**(`sourceOf`) — 카메라 / 화면 캡처 / 앱·다운로드(폴더별)가 서로 섞이지 않는다. (규칙 A)
 *  ② **GPS 유무가 같을 것** — GPS 있는 사진과 GPS 없는 사진은 절대 한 세션에 섞지 않는다. (규칙 B)
 *  ③ **GPS가 있는 사진끼리**: 연속 간격 ≤ [OutingStrength.maxGapMs] AND 세션 시작점(GPS)과의 거리
 *     ≤ [OutingStrength.maxDistanceMeters] AND 직전 GPS 사진과의 거리도 ≤ [OutingStrength.maxDistanceMeters].
 *     → 앵커 원 안의 반대편으로 건너뛰는 '징검다리' 이동도 막는다.
 *  ④ **GPS가 없는 사진끼리**: 연속 간격 ≤ [OutingStrength.noGpsMaxGapMs] AND 세션 시작부터
 *     ≤ [OutingStrength.noGpsMaxTotalMs] AND 5분 이상 갭에서 배경 색감·dHash가 극단적으로 다르면
 *     장면 전환으로 분리(규칙 C). 1~2분 연사는 나누지 않는다.
 *  ⑤ 날짜가 다르거나 세션 장수가 [OutingStrength.maxSessionPhotos]에 닿으면 새 세션.
 *
 * 결과 세션 중 4장 미만은 [OutingSession.recommendable] = false (낱장 컷으로 다룬다).
 */
object OutingSessions {

    /** 세션으로 추천하고 정리 후보를 나누는 최소 장수 */
    const val MIN_SESSION_PHOTOS = 4

    private val CLOCK_FMT = DateTimeFormatter.ofPattern("H:mm", Locale.KOREA)

    private class Bucket<T>(val startMs: Long, val source: String) {
        val items = ArrayList<T>()
        var prevTimeMs: Long = startMs
        var anchorLat: Double? = null
        var anchorLon: Double? = null
        var anchorLabel: String? = null
        var lastLat: Double? = null
        var lastLon: Double? = null
        var lastScene: PhotoScene? = null
    }

    /**
     * 같은 날짜의 두 사진이 한 세션으로 이어지는지 (구 시그니처 그대로 · 직전 GPS = 세션 시작점으로 간주).
     * v1.8.9부터 GPS 유무가 섞인 두 사진은 절대 이어지지 않는다.
     */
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
    ): Boolean = canJoin(
        startMs = startMs,
        prevTimeMs = prevTimeMs,
        anchorLat = anchorLat,
        anchorLon = anchorLon,
        prevLat = anchorLat,
        prevLon = anchorLon,
        count = count,
        curTimeMs = curTimeMs,
        curLat = curLat,
        curLon = curLon,
        strength = strength,
        zone = zone,
        prevSource = "",
        curSource = "",
        sceneBreak = false
    )

    private fun canJoin(
        startMs: Long,
        prevTimeMs: Long,
        anchorLat: Double?,
        anchorLon: Double?,
        prevLat: Double?,
        prevLon: Double?,
        count: Int,
        curTimeMs: Long,
        curLat: Double?,
        curLon: Double?,
        strength: OutingStrength,
        zone: ZoneId,
        prevSource: String,
        curSource: String,
        sceneBreak: Boolean
    ): Boolean {
        if (startMs <= 0L || curTimeMs <= 0L) return false
        if (count >= strength.maxSessionPhotos) return false
        if (curTimeMs < prevTimeMs) return false
        if (Timeline.dateKeyOf(startMs, zone) != Timeline.dateKeyOf(curTimeMs, zone)) return false
        // ① 규칙 A — 촬영 출처(카메라 / 화면 캡처 / 앱 저장)가 다르면 절대 같은 세션으로 묶지 않는다
        if (prevSource != curSource) return false
        val gap = curTimeMs - prevTimeMs
        val aLoc = PlaceLabeler.sanitize(anchorLat, anchorLon)
        val cLoc = PlaceLabeler.sanitize(curLat, curLon)
        // ② 규칙 B — GPS 있는 사진과 GPS 없는 사진은 섞지 않는다
        if (aLoc == null && cLoc == null) {
            // ④ GPS가 없는 사진끼리 — 더 짧은 시간 간격·총 길이 + 장면 전환 보조 분리
            if (gap > strength.noGpsMaxGapMs) return false
            if (curTimeMs - startMs > strength.noGpsMaxTotalMs) return false
            if (sceneBreak) return false
            return true
        }
        if (aLoc == null || cLoc == null) return false
        // ③ GPS가 있는 사진끼리 — 간격 · 세션 시작점 거리 · 직전 GPS 사진 거리
        if (gap > strength.maxGapMs) return false
        val distAnchor = PlaceLabeler.haversineMeters(aLoc.first, aLoc.second, cLoc.first, cLoc.second)
        if (distAnchor > strength.maxDistanceMeters) return false
        val pLoc = PlaceLabeler.sanitize(prevLat, prevLon)
        if (pLoc != null) {
            val distPrev = PlaceLabeler.haversineMeters(pLoc.first, pLoc.second, cLoc.first, cLoc.second)
            if (distPrev > strength.maxDistanceMeters) return false
        }
        return true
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

    /**
     * 📋 세션 제목 (v1.8.9)
     * - GPS 있음: "📍 전북 익산시 부근 · 10:15~12:20 (84장)"
     * - GPS 없음(카메라): "🕒 12월 20일 오전 · 10:15~10:35 (위치 없음 · 42장)"
     * - 화면 캡처: "📱 화면 캡처 · 12월 20일 오후 · 13:40~13:45 (4장)"
     * - 앱 저장 이미지: "🗂 앱 저장 이미지 · 12월 20일 오후 · 13:40~13:45 (4장)"
     */
    private fun titleOf(
        startMs: Long,
        endMs: Long,
        count: Int,
        placeLabel: String?,
        sourceKind: PhotoSourceKind,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val time = timeLabel(startMs, endMs, zone)
        if (startMs <= 0L) return "🕒 날짜 정보 없음 · ${count}장"
        val zdt = Instant.ofEpochMilli(startMs).atZone(zone)
        val md = "${zdt.monthValue}월 ${zdt.dayOfMonth}일 ${dayPartWord(zdt.hour)}"
        return when {
            sourceKind == PhotoSourceKind.SCREENSHOT && placeLabel == null ->
                "📱 화면 캡처 · $md · $time (${count}장)"
            sourceKind == PhotoSourceKind.SCREENSHOT ->
                "📱 화면 캡처 · $placeLabel · $time (${count}장)"
            placeLabel != null -> "📍 $placeLabel · $time (${count}장)"
            sourceKind == PhotoSourceKind.OTHER ->
                "🗂 앱 저장 이미지 · $md · $time (${count}장)"
            else -> "🕒 $md · $time (위치 없음 · ${count}장)"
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

    /**
     * 사진 목록을 시간순으로 정렬해 나들이·장소 세션으로 나눈다.
     * - [sourceOf]: 촬영 출처 키 (기본 "" → 모두 같은 출처로 보고 예전처럼 동작)
     * - [sceneOf]: 위치 없는 사진의 장면 서명 (기본 null → 장면 전환 분리 없음)
     */
    fun <T> group(
        items: List<T>,
        timeOf: (T) -> Long,
        latOf: (T) -> Double?,
        lonOf: (T) -> Double?,
        strength: OutingStrength = OutingStrength.NORMAL,
        zone: ZoneId = ZoneId.systemDefault(),
        sourceOf: (T) -> String = { "" },
        sceneOf: (T) -> PhotoScene? = { null }
    ): List<OutingSession<T>> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedWith(
            compareBy<T> { t -> val ms = timeOf(t); if (ms > 0L) ms else Long.MAX_VALUE }
        )
        // ①·② 규칙 A/B — 출처(카메라 / 화면 캡처 / 앱 저장)와 GPS 유무가 같은 사진끼리만 먼저 나눠 묶는다.
        // (중간에 끼어든 스크린샷 하나 때문에 카메라 세션이 조각나는 일을 막는다)
        val partitions = LinkedHashMap<String, ArrayList<T>>()
        for (item in sorted) {
            val hasGps = PlaceLabeler.sanitize(latOf(item), lonOf(item)) != null
            val pk = sourceOf(item) + "|" + (if (hasGps) "gps" else "nogps")
            partitions.getOrPut(pk) { ArrayList() }.add(item)
        }
        val buckets = ArrayList<Bucket<T>>()
        for (part in partitions.values) {
            var current: Bucket<T>? = null
            for (item in part) {
                val t = timeOf(item)
                val loc = PlaceLabeler.sanitize(latOf(item), lonOf(item))
                val src = sourceOf(item)
                val scene = sceneOf(item)
                val cur = current
                val fitsNow = if (cur == null) false else {
                    val gap = t - cur.prevTimeMs
                    // 장면 전환 보조 분리는 GPS가 없는 사진끼리일 때만 본다
                    val sceneBreak = loc == null && cur.lastLat == null && cur.lastLon == null &&
                        PhotoSourceRules.isSceneBreak(cur.lastScene, scene, gap)
                    canJoin(
                        startMs = cur.startMs,
                        prevTimeMs = cur.prevTimeMs,
                        anchorLat = cur.anchorLat,
                        anchorLon = cur.anchorLon,
                        prevLat = cur.lastLat,
                        prevLon = cur.lastLon,
                        count = cur.items.size,
                        curTimeMs = t,
                        curLat = latOf(item),
                        curLon = lonOf(item),
                        strength = strength,
                        zone = zone,
                        prevSource = cur.source,
                        curSource = src,
                        sceneBreak = sceneBreak
                    )
                }
                if (!fitsNow) {
                    val fresh = Bucket<T>(t, src)
                    fresh.items.add(item)
                    fresh.prevTimeMs = t
                    if (loc != null) {
                        fresh.anchorLat = loc.first
                        fresh.anchorLon = loc.second
                        fresh.anchorLabel = PlaceLabeler.labelFor(loc.first, loc.second)
                        fresh.lastLat = loc.first
                        fresh.lastLon = loc.second
                    }
                    fresh.lastScene = scene
                    buckets.add(fresh)
                    current = fresh
                } else {
                    val b = cur!!
                    b.items.add(item)
                    if (t > 0L) b.prevTimeMs = t
                    if (loc != null) {
                        if (b.anchorLat == null) {
                            b.anchorLat = loc.first
                            b.anchorLon = loc.second
                            b.anchorLabel = PlaceLabeler.labelFor(loc.first, loc.second)
                        }
                        b.lastLat = loc.first
                        b.lastLon = loc.second
                    }
                    b.lastScene = scene
                }
            }
        }
        buckets.sortWith(compareBy<Bucket<T>> { it.startMs }.thenBy { it.prevTimeMs })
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
            val kind = PhotoSourceRules.kindOfSource(b.source)
            val title = titleOf(start, end, b.items.size, if (hasGps) place else null, kind, zone)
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
