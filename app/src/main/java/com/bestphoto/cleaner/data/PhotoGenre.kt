package com.bestphoto.cleaner.data

/**
 * 🎨 v1.7.0 장르별 추천 가중치 프리셋 (순수 Kotlin · 자가 점검 가능)
 *
 * 5축(밝기 · 선명도 · 얼굴/표정 · 따뜻한 색감 · 구도/안정) 가중치의 합은 각각 1.0이다.
 * - [AUTO]: 자동(균형 기본값)
 * - [BABY]: 아기·인물 — 얼굴·미소·눈맞춤·따뜻함 강화
 * - [TRAVEL]: 여행·풍경 — 선명도·노출·색감·구도 강화
 * - [EVENT]: 행사·일상 — 균형 + 시간 분산([timeSpread]) 강화
 * 장르를 바꾸면 재스캔 없이 캐시 특징으로 즉시 재점수화한다.
 */
enum class PhotoGenre(
    val key: String,
    val label: String,
    val shortLabel: String,
    val desc: String,
    val wBright: Float,
    val wSharp: Float,
    val wFace: Float,
    val wWarm: Float,
    val wComp: Float,
    /** 추천 선정 시 비슷한 시각 컷에 주는 감점 배율 (EVENT는 시간 분산을 더 챙긴다) */
    val timeSpread: Float = 1f
) {
    AUTO(
        "auto", "자동", "🎯 자동",
        "🎯 자동 — 얼굴·표정·선명도·따뜻한 색감·구도를 균형 있게 봐요.",
        wBright = 0.15f, wSharp = 0.25f, wFace = 0.30f, wWarm = 0.15f, wComp = 0.15f
    ),
    BABY(
        "baby", "아기·인물", "👶 아기·인물",
        "👶 아기·인물 — 얼굴·미소·눈맞춤·따뜻한 색감에 무게를 더해요.",
        wBright = 0.10f, wSharp = 0.20f, wFace = 0.42f, wWarm = 0.20f, wComp = 0.08f
    ),
    TRAVEL(
        "travel", "여행·풍경", "✈️ 여행·풍경",
        "✈️ 여행·풍경 — 선명도·노출·색감·구도(안정)를 강화해요.",
        wBright = 0.24f, wSharp = 0.34f, wFace = 0.10f, wWarm = 0.24f, wComp = 0.08f
    ),
    EVENT(
        "event", "행사·일상", "🎉 행사·일상",
        "🎉 행사·일상 — 고르게 균형 잡고 시간대가 겹치지 않게 골라요.",
        wBright = 0.18f, wSharp = 0.22f, wFace = 0.20f, wWarm = 0.16f, wComp = 0.24f,
        timeSpread = 1.6f
    );

    fun weights(): FloatArray = floatArrayOf(wBright, wSharp, wFace, wWarm, wComp)

    companion object {
        fun fromKey(key: String?): PhotoGenre = entries.firstOrNull { it.key == key } ?: AUTO
    }
}
