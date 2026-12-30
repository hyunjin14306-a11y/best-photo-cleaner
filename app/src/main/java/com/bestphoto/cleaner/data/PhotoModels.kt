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

/**
 * 유사 사진 묶기 민감도 (v1.4.1 — 시간 창 + 색상 분포 AND 게이트)
 *
 * - [exactMax]: 시간과 무관하게 '완전 동일·재저장본'으로 볼 64-bit dHash 해밍 거리 상한
 * - [burstMax]: 연사 창([burstWindowMs] 30초 / LOOSE 60초) 안에서 허용할 해밍 상한
 * - [nearTimeMax]: 같은 촬영 시간대([nearWindowMs] 15분 / LOOSE 30분) 안에서 허용할 해밍 상한
 * - [colorMax]: 4×4 색상 분포 평균 차이(|ΔRGB|/255) 상한 — 모든 매칭 경로에 공통으로 적용
 * 그보다 오래 떨어진 사진은 [exactMax] 수준(거의 똑같은 컷)만 묶는다.
 */
enum class Sensitivity(
    val key: String,
    val label: String,
    val exactMax: Int,
    val burstMax: Int,
    val nearTimeMax: Int,
    val burstWindowMs: Long,
    val nearWindowMs: Long,
    val colorMax: Float,
    val desc: String
) {
    STRICT(
        "strict", "엄격",
        exactMax = 3, burstMax = 7, nearTimeMax = 5,
        burstWindowMs = 30_000L, nearWindowMs = 15 * 60_000L, colorMax = 0.030f,
        desc = "거의 똑같은 컷만 · 동일≤3 · 연사(30초)≤7 · 같은 시간대(15분)≤5 · 색상 일치 필수"
    ),
    NORMAL(
        "normal", "보통",
        exactMax = 4, burstMax = 10, nearTimeMax = 6,
        burstWindowMs = 30_000L, nearWindowMs = 15 * 60_000L, colorMax = 0.050f,
        desc = "비슷한 연사·중복 컷 · 동일≤4 · 연사(30초)≤10 · 같은 시간대(15분)≤6 · 색상 일치 필수"
    ),
    LOOSE(
        "loose", "느슨",
        exactMax = 5, burstMax = 12, nearTimeMax = 8,
        burstWindowMs = 60_000L, nearWindowMs = 30 * 60_000L, colorMax = 0.075f,
        desc = "조금 다른 구도까지 · 동일≤5 · 연사(60초)≤12 · 같은 시간대(30분)≤8 · 색상 일치 필수"
    );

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
    Y2(730, "최근 2년")
}

/** 앨범(버킷) 요약 — 앨범 필터 드롭다운에 사용 */
data class AlbumSummary(
    val bucketId: String,
    val name: String,
    val count: Int
)

/**
 * 추억 추천(비슷한 사진 묶음)을 보여 주는 기준 (v1.5.0 — 📍 시간·장소별이 기본값)
 * - [TIME_PLACE]: 같은 날짜 · 시간 간격 2시간 이내 · GPS 800m 이내(또는 GPS 없으면 30분) 세션을 먼저 나누고,
 *   그 세션 '내부에서만' 유사 사진을 묶는다. 다른 장소·시간대 사진이 섞이는 현상을 원천 차단한다.
 * - [DATE]: 날짜별 묶음 (세션 구분 없이 전체 유사 사진 묶음)
 * - [FOLDER]: 폴더(앨범)별 묶음
 */
enum class GroupBasis(val key: String, val label: String, val icon: String, val shortLabel: String) {
    TIME_PLACE("place_time", "시간·장소별 묶음", "📍", "📍 시간·장소별"),
    DATE("date", "날짜별 묶음", "📅", "📅 날짜별"),
    FOLDER("folder", "폴더(앨범)별 묶음", "📁", "📁 폴더별");

    companion object {
        /** v1.5.0 기본값은 📍 시간·장소별 (옛 세션에 저장된 date/folder는 그대로 유지) */
        fun fromKey(key: String?): GroupBasis = entries.firstOrNull { it.key == key } ?: TIME_PLACE
    }
}

/**
 * v1.6.0 스마트 추천·묶기 2계층 모드
 * - [OUTING]: 🎈 나들이·장소 세션 — 같은 날짜·시간·장소(GPS 1.5km 이내, 2시간 이내)의 대량 사진을
 *   한 세션으로 묶고 '밝고·선명하고·귀엽게 나온' 베스트 컷을 여러 장 추천한다 (새 기본값).
 * - [PRECISE]: 🎯 정밀 중복·연사 — v1.4.1/v1.5.0 의 4중 게이트(Anchor·Complete-Linkage) 클러스터링.
 */
enum class GroupingMode(val key: String, val label: String, val shortLabel: String) {
    OUTING("outing", "나들이·장소 세션", "🎈 나들이·장소 세션"),
    PRECISE("precise", "정밀 중복·연사", "🎯 정밀 중복·연사");

    companion object {
        fun fromKey(key: String?): GroupingMode = entries.firstOrNull { it.key == key } ?: OUTING
    }
}

/**
 * 🎈 나들이·장소 세션 강도 (v1.8.9 — 장소별·시간별 정밀 분리)
 * - [STRICT]  "꼼꼼 (300m·20분)": 같은 장소 300m 이내에서 20분 이내로 이어진 사진만 한 세션.
 * - [NORMAL]  "보통 (500m·40분)" (v1.8.9 새 기본값): 같은 장소 500m 이내 · 40분 이내.
 * - [RELAXED] "느슨하게 (1km·90분)": 같은 장소 1km 이내 · 90분 이내.
 * GPS가 없는 사진은 강도별로 더 짧은 시간 간격(15/20/30분)과 총 길이(40/60/90분)를 따르며,
 * GPS가 있는 사진과는 절대 섞지 않고, 같은 출처(카메라 / 화면 캡처 / 앱 저장)끼리만 묶는다.
 */
enum class OutingStrength(
    val key: String,
    val label: String,
    val shortLabel: String,
    /** GPS가 있는 사진끼리 같은 세션으로 이어 붙일 최대 촬영 간격 */
    val maxGapMs: Long,
    /** 세션 시작(GPS)과 직전 GPS 사진 기준으로 같은 장소로 볼 최대 거리 */
    val maxDistanceMeters: Double,
    /** GPS가 없는 사진의 연속 촬영 간격 상한 */
    val noGpsMaxGapMs: Long,
    /** GPS가 없는 사진 세션의 최대 총 길이 */
    val noGpsMaxTotalMs: Long,
    /** 한 세션에 담을 수 있는 최대 사진 수 */
    val maxSessionPhotos: Int,
    val desc: String
) {
    STRICT(
        "strict", "🎯 꼼꼼 (300m·20분)", "🎯 꼼꼼 (300m·20분)",
        maxGapMs = 20 * 60_000L,
        maxDistanceMeters = 300.0,
        noGpsMaxGapMs = 15 * 60_000L,
        noGpsMaxTotalMs = 40 * 60_000L,
        maxSessionPhotos = 150,
        desc = "🎯 같은 날 · 같은 장소(300m 이내) · 20분 이내로 이어진 사진만 한 세션으로 묶어요. GPS가 없으면 15분 간격·40분 이내이며, 카메라와 화면 캡처는 섞지 않고 배경이 완전히 바뀌면(5분 이상) 나눠요."
    ),
    NORMAL(
        "normal", "🎈 보통 (500m·40분)", "🎈 보통 (500m·40분)",
        maxGapMs = 40 * 60_000L,
        maxDistanceMeters = 500.0,
        noGpsMaxGapMs = 20 * 60_000L,
        noGpsMaxTotalMs = 60 * 60_000L,
        maxSessionPhotos = 200,
        desc = "🎈 같은 날 · 같은 장소(500m 이내) · 40분 이내로 이어진 사진을 한 세션으로 묶어요. GPS가 없으면 20분 간격·1시간 이내이며, 카메라와 화면 캡처는 섞지 않고 배경이 완전히 바뀌면(5분 이상) 나눠요."
    ),
    RELAXED(
        "relaxed", "🎈 느슨하게 (1km·90분)", "🎈 느슨하게 (1km·90분)",
        maxGapMs = 90 * 60_000L,
        maxDistanceMeters = 1_000.0,
        noGpsMaxGapMs = 30 * 60_000L,
        noGpsMaxTotalMs = 90 * 60_000L,
        maxSessionPhotos = 300,
        desc = "🎈 같은 날 · 같은 장소(1km 이내) · 90분 이내로 이어진 사진을 한 세션으로 묶어요. GPS가 없으면 30분 간격·90분 이내이며, 카메라와 화면 캡처는 섞지 않고 배경이 완전히 바뀌면(5분 이상) 나눠요."
    );

    companion object {
        /** 키가 없거나 모르는 값이면 v1.8.9 새 기본값 NORMAL(500m·40분) */
        fun fromKey(key: String?): OutingStrength = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

/** 🎈 v1.6.0 세션당 추천 컷 수 선택 (자동 / 1장 / 3장 / 5장) */
enum class PickCountPref(val key: String, val label: String, val fixed: Int) {
    AUTO("auto", "자동", 0),
    ONE("one", "1장", 1),
    THREE("three", "3장", 3),
    FIVE("five", "5장", 5);

    companion object {
        fun fromKey(key: String?): PickCountPref = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/**
 * 🎬 v1.8.0 MediaStore에서 읽어온 기기 내 동영상 한 개의 메타데이터.
 * 사진과 달리 용량·재생 시간이 정리의 핵심 기준이 된다(인터넷 권한 없이 기기 안에서만 조회).
 */
data class GalleryVideo(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    /** 촬영 시각(밀리초). DATE_TAKEN이 없으면 DATE_MODIFIED(초 → 밀리초)로 대체 */
    val dateTakenMs: Long,
    val dateModifiedMs: Long,
    val bucketId: String,
    val bucketName: String,
    val width: Int,
    val height: Int,
    /** 재생 시간(밀리초). 알 수 없으면 0 */
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String
)

/** MediaStore OS 휴지통에 들어 있는 사진(또는 동영상) 한 건 (v1.5.0 · Android 11/API 30+ 전용) */
data class TrashedPhoto(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    /** 촬영 시각(밀리초). 없으면 수정 시각 */
    val dateTakenMs: Long,
    val sizeBytes: Long,
    /** 자동 완전 삭제까지 남은 만료 시각(밀리초, DATE_EXPIRES). 0이면 알 수 없음 */
    val expiresAtMs: Long,
    /** 🎬 v1.8.0 동영상이면 true. 동영상은 사진 id와 겹치지 않게 id를 음수로 저장한다 */
    val isVideo: Boolean = false
)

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
