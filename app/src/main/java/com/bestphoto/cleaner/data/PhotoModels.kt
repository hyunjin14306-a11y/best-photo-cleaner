package com.bestphoto.cleaner.data

import android.net.Uri

/** MediaStore에서 읽어온 갤러리 사진 한 장의 메타데이터 */
data class GalleryPhoto(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    /** 촬영 시각(밀리초). DATE_TAKEN이 없으면 DATE_MODIFIED(초 → 밀리초)로 대체 */
    val dateTakenMs: Long,
    /** MediaStore DATE_MODIFIED(밀리초). 분석 캐시 유효성(id + dateModifiedMs) 판정에 사용 */
    val dateModifiedMs: Long,
    val bucketId: String,
    val bucketName: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String
)

/**
 * 촬영 모드 3종.
 * weights의 합은 각각 1.0이며, 점수 = Σ(가중치 × 지표) × 100 (100점 만점).
 */
enum class ShootMode(
    val key: String,
    val label: String,
    val icon: String,
    val desc: String,
    val wSharp: Float,
    val wExpo: Float,
    val wMood: Float,
    val wColor: Float,
    val wThirds: Float
) {
    PERSON(
        key = "person",
        label = "아기·인물",
        icon = "👶",
        desc = "눈 뜸·웃는 표정(ML Kit)과 중앙부 선명도에 가중치",
        wSharp = 0.40f, wExpo = 0.10f, wMood = 0.50f, wColor = 0f, wThirds = 0f
    ),
    GROUP(
        key = "group",
        label = "가족·단체",
        icon = "👨‍👩‍👧‍👦",
        desc = "다인 얼굴 평균 표정 · 멀티스케일 선명도 · 노출 클리핑 방지",
        wSharp = 0.42f, wExpo = 0.30f, wMood = 0.28f, wColor = 0f, wThirds = 0f
    ),
    TRAVEL(
        key = "travel",
        label = "여행·풍경",
        icon = "✈️",
        desc = "선명도 · 노출 · 색감(Hasan–Süsstrunk) · 삼분할 구도",
        wSharp = 0.34f, wExpo = 0.20f, wMood = 0f, wColor = 0.28f, wThirds = 0.18f
    );

    /** 화면에 보여 줄 가중치 설명 한 줄 */
    fun weightsText(): String {
        val parts = ArrayList<String>()
        parts.add("선명도 ${Math.round(wSharp * 100)}%")
        parts.add("노출 ${Math.round(wExpo * 100)}%")
        if (wMood > 0f) parts.add((if (this == GROUP) "인물 균형 " else "얼굴·표정 ") + "${Math.round(wMood * 100)}%")
        if (wColor > 0f) parts.add("색감 ${Math.round(wColor * 100)}%")
        if (wThirds > 0f) parts.add("삼분할 구도 ${Math.round(wThirds * 100)}%")
        return "$icon $label 모드 · 점수 = ${parts.joinToString(" + ")} (100점 만점)"
    }

    companion object {
        fun fromKey(key: String?): ShootMode = entries.firstOrNull { it.key == key } ?: PERSON
    }
}

/** 유사 사진 묶기 민감도 (64-bit dHash 해밍 거리 · 연사 창 30초) */
enum class Sensitivity(
    val key: String,
    val label: String,
    val globalMax: Int,
    val burstMax: Int,
    val desc: String
) {
    STRICT("strict", "엄격", 8, 20, "거의 똑같은 사진만 · 해밍 ≤8 · 연사 ≤20"),
    NORMAL("normal", "보통", 10, 22, "비슷한 연사·중복 컷 · 해밍 ≤10 · 연사 ≤22"),
    LOOSE("loose", "느슨", 12, 24, "조금 다른 구도까지 · 해밍 ≤12 · 연사 ≤24");

    companion object {
        fun fromKey(key: String?): Sensitivity = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

/** 갤러리 날짜 범위 필터 (최근 N일, 0이면 전체) */
enum class DatePeriod(val days: Int, val label: String) {
    ALL(0, "전체"),
    D30(30, "최근 30일"),
    D90(90, "최근 90일"),
    Y1(365, "최근 1년"),
    Y2(730, "최근 2년");

    companion object {
        fun fromDays(days: Int): DatePeriod = entries.firstOrNull { it.days == days } ?: ALL
    }
}

/** 앨범(버킷) 요약 — 앨범 필터 드롭다운에 사용 */
data class AlbumSummary(
    val bucketId: String,
    val name: String,
    val count: Int
)

/** 추억 추천(비슷한 사진 묶음)을 보여 주는 기준: 날짜별 / 폴더(앨범)별 */
enum class GroupBasis(val key: String, val label: String, val icon: String) {
    DATE("date", "날짜별 묶음", "📅"),
    FOLDER("folder", "폴더(앨범)별 묶음", "📁");

    companion object {
        fun fromKey(key: String?): GroupBasis = entries.firstOrNull { it.key == key } ?: DATE
    }
}

/** 사진 보기 크기: 1열 큰 피드 / 2열 큰 카드 / 3열 모아보기 / 4열 모아보기(v1.4.0) */
enum class ViewSize(val key: String, val label: String, val shortLabel: String, val columns: Int) {
    FEED("feed", "1열 피드", "🖼 1열", 1),
    TWO("two", "2열 큰 카드", "▣ 2열", 2),
    THREE("three", "3열 모아보기", "⊞ 3열", 3),
    FOUR("four", "4열 모아보기", "▦ 4열", 4);

    companion object {
        fun fromKey(key: String?): ViewSize = entries.firstOrNull { it.key == key } ?: TWO
    }
}
