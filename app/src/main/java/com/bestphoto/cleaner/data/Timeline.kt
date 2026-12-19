package com.bestphoto.cleaner.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 베베메모 스타일 날짜별 타임라인을 만들기 위한 순수 계산.
 * 촬영 시각(가장 최근 → 오래된 순)으로 날짜 머리글 + 사진 항목을 번갈아 나열하고,
 * 월별 빠른 점프(월 칩 → 첫 항목 인덱스)와 스크롤 위치별 월 키를 함께 계산한다.
 */
object Timeline {

    sealed interface Entry {
        data class Header(
            val dateKey: String,
            val title: String,
            val monthKey: String,
            val monthLabel: String,
            val count: Int,
            val photoIds: List<Long>
        ) : Entry

        data class Photo(val photo: GalleryPhoto) : Entry
    }

    data class MonthJump(
        val monthKey: String,
        val label: String,
        val firstIndex: Int,
        val count: Int
    )

    data class Built(
        val entries: List<Entry>,
        val months: List<MonthJump>,
        val monthAt: Array<String>
    ) {
        val photoCount: Int get() = entries.count { it is Entry.Photo }
    }

    const val UNKNOWN_KEY = "unknown"
    const val UNKNOWN_TITLE = "날짜 정보 없음"

    private val TITLE_FORMAT = DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREA)
    private val MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM", Locale.US)

    fun title(date: LocalDate): String = date.format(TITLE_FORMAT)
    fun monthLabel(date: LocalDate): String = date.format(MONTH_FORMAT)

    fun sortedPhotos(photos: List<GalleryPhoto>): List<GalleryPhoto> =
        photos.sortedWith(
            compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id }
        )

    private fun dateOf(ms: Long, zone: ZoneId): LocalDate? =
        if (ms > 0L) Instant.ofEpochMilli(ms).atZone(zone).toLocalDate() else null

    /** 촬영 시각 → 날짜 키("2026-12-18") 또는 UNKNOWN_KEY */
    fun dateKeyOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dateOf(ms, zone)?.toString() ?: UNKNOWN_KEY

    /** 촬영 시각 → "2026년 12월 18일 (금)" 또는 UNKNOWN_TITLE */
    fun dateTitleOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dateOf(ms, zone)?.let { title(it) } ?: UNKNOWN_TITLE

    /** 날짜 키("2026-12-18") → "2026년 12월 18일 (금)" (달력 날짜 필터 안내용) */
    fun dateTitleFromKey(key: String?): String =
        key?.let { runCatching { LocalDate.parse(it).format(TITLE_FORMAT) }.getOrNull() } ?: UNKNOWN_TITLE

    /** 달력 날짜 필터 — dateKey가 null이면 전체, 아니면 그 날 사진만 */
    fun photosOnDate(
        photos: List<GalleryPhoto>,
        dateKey: String?,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<GalleryPhoto> =
        if (dateKey == null) photos else photos.filter { dateKeyOf(it.dateTakenMs, zone) == dateKey }

    /** 달력 월 필터 — year년 month월 사진만 */
    fun photosInMonth(
        photos: List<GalleryPhoto>,
        year: Int,
        month: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<GalleryPhoto> {
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month)
        return photos.filter { dateKeyOf(it.dateTakenMs, zone).startsWith(prefix) }
    }

    /** 달력 42칸 중 그 달의 날짜가 들어 있는 마지막 주까지의 주 목록 (4~6주) */
    fun calendarWeeks(cells: List<LocalDate>, year: Int, month: Int): List<List<LocalDate>> {
        val weeks = cells.chunked(7)
        val lastIdx = weeks.indexOfLast { w -> w.any { it.year == year && it.monthValue == month } }
        return if (lastIdx < 0) weeks else weeks.take(lastIdx + 1)
    }

    /** 날짜 키("2026-12-18") → 사진 장수 (달력 점·장수 표시용) */
    fun dayCounts(photos: List<GalleryPhoto>, zone: ZoneId = ZoneId.systemDefault()): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (p in photos) {
            val key = dateKeyOf(p.dateTakenMs, zone)
            if (key == UNKNOWN_KEY) continue
            out[key] = (out[key] ?: 0) + 1
        }
        return out
    }

    /**
     * 월간 달력 42칸(일요일 시작 6주). 1일이 속한 주의 일요일부터 41일 뒤까지의 날짜를 돌려준다.
     * 앞·뒤 달의 날짜도 실제 LocalDate로 들어 있어 달력 UI에서 흐리게 보여 줄 수 있다.
     */
    fun calendarCells(year: Int, month: Int): List<LocalDate> {
        val first = LocalDate.of(year, month, 1)
        val offset = first.dayOfWeek.value % 7 // 월=1 … 토=6, 일=0
        val start = first.minusDays(offset.toLong())
        return (0 until 42).map { start.plusDays(it.toLong()) }
    }

    /** built.entries에서 해당 날짜 머리글의 인덱스 (없으면 -1). 달력 날짜 점프에 사용 */
    fun headerIndex(built: Built, dateKey: String): Int =
        built.entries.indexOfFirst { it is Entry.Header && it.dateKey == dateKey }

    fun build(photos: List<GalleryPhoto>, zone: ZoneId = ZoneId.systemDefault()): Built {
        val sorted = sortedPhotos(photos)
        val entries = ArrayList<Entry>(sorted.size + 16)
        val months = ArrayList<MonthJump>()
        val monthAt = ArrayList<String>(sorted.size + 16)

        var i = 0
        while (i < sorted.size) {
            val date = dateOf(sorted[i].dateTakenMs, zone)
            val dateKey = date?.toString() ?: UNKNOWN_KEY
            val dayPhotos = ArrayList<GalleryPhoto>()
            while (i < sorted.size) {
                val d = dateOf(sorted[i].dateTakenMs, zone)
                val k = d?.toString() ?: UNKNOWN_KEY
                if (k != dateKey) break
                dayPhotos.add(sorted[i])
                i++
            }
            val title = date?.let { title(it) } ?: UNKNOWN_TITLE
            val monthKey = date?.let { monthLabel(it) } ?: UNKNOWN_KEY
            val headerIndex = entries.size
            entries.add(
                Entry.Header(
                    dateKey = dateKey,
                    title = title,
                    monthKey = monthKey,
                    monthLabel = monthKey,
                    count = dayPhotos.size,
                    photoIds = dayPhotos.map { it.id }
                )
            )
            monthAt.add(monthKey)
            if (monthKey != UNKNOWN_KEY) {
                val idx = months.indexOfFirst { it.monthKey == monthKey }
                if (idx >= 0) {
                    months[idx] = months[idx].copy(count = months[idx].count + dayPhotos.size)
                } else {
                    months.add(MonthJump(monthKey, monthKey, headerIndex, dayPhotos.size))
                }
            }
            for (p in dayPhotos) {
                entries.add(Entry.Photo(p))
                monthAt.add(monthKey)
            }
        }
        return Built(entries, months, monthAt.toTypedArray())
    }
}
