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
