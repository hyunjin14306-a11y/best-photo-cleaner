package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.ShootMode

/** 모드별 점수 계산 · 지표 · 추천 이유 배지 (순수 Kotlin, 테스트/자가 점검 가능) */
object PhotoScoring {

    data class Metric(val label: String, val value: Float)

    /**
     * ML Kit 얼굴 신호(눈 뜸 확률 · 웃음 확률)로 아기·인물 표정 점수를 계산한다.
     * 눈 감음(0.45 미만)은 최대 -0.35 큰 감점, 활짝 웃음(≥0.60) + 눈 뜸(≥0.70)은 +0.06 가산.
     */
    fun expressionMood(eyeOpenAvg: Float?, smileAvg: Float?, faceSharpNorm: Float): Float {
        val eV = eyeOpenAvg ?: 0.70f
        val sV = smileAvg ?: 0.30f
        val eyePenalty = 0.35f * clamp01((0.45f - eV) / 0.45f)
        val smileBonus = if (sV >= 0.60f && eV >= 0.70f) 0.06f else 0f
        return clamp01(0.50f * eV + 0.35f * sV + 0.15f * clamp01(faceSharpNorm) - eyePenalty + smileBonus)
    }

    /** 가족·단체: 인물 노출 균형(0.55) + 다인 얼굴 평균 눈 뜸/미소(0.45) */
    fun groupExpressionMood(balance: Float, eyeOpenAvg: Float?, smileAvg: Float?): Float {
        val eV = eyeOpenAvg ?: 0.70f
        val sV = smileAvg ?: 0.30f
        val exprAvg = clamp01(0.60f * eV + 0.40f * sV)
        return clamp01(0.55f * clamp01(balance) + 0.45f * exprAvg)
    }

    fun clamp01(v: Float): Float = when {
        v.isNaN() -> 0f
        v < 0f -> 0f
        v > 1f -> 1f
        else -> v
    }

    fun sharp(f: PhotoFeatures, mode: ShootMode): Float = when (mode) {
        ShootMode.PERSON -> f.sharpPerson
        ShootMode.GROUP -> f.sharpGroup
        ShootMode.TRAVEL -> f.sharpTravel
    }

    fun expo(f: PhotoFeatures, mode: ShootMode): Float =
        if (mode == ShootMode.GROUP) f.expoGroup else f.expo

    fun mood(f: PhotoFeatures, mode: ShootMode): Float = when (mode) {
        ShootMode.PERSON -> f.mood
        ShootMode.GROUP -> f.groupMood
        ShootMode.TRAVEL -> 0f
    }

    /** 0..100점 */
    fun score(f: PhotoFeatures, mode: ShootMode): Float {
        // 가중치 합이 1.0이므로 단순 가중합을 100점 만점으로 환산
        val total = mode.wSharp * sharp(f, mode) +
            mode.wExpo * expo(f, mode) +
            mode.wMood * mood(f, mode) +
            mode.wColor * f.colorfulness +
            mode.wThirds * f.thirds
        return 100f * total.coerceIn(0f, 1f)
    }

    fun metrics(f: PhotoFeatures, mode: ShootMode): List<Metric> = when (mode) {
        ShootMode.PERSON -> listOf(
            Metric("선명도(중앙)", sharp(f, mode)),
            Metric("노출·밝기", expo(f, mode)),
            Metric("얼굴·표정", f.mood)
        )
        ShootMode.GROUP -> listOf(
            Metric("멀티 선명도", sharp(f, mode)),
            Metric("노출 균형", f.expoGroup),
            Metric("인물 균형", f.groupMood)
        )
        ShootMode.TRAVEL -> listOf(
            Metric("선명도", sharp(f, mode)),
            Metric("노출·밝기", f.expo),
            Metric("색감", f.colorfulness),
            Metric("삼분할 구도", f.thirds)
        )
    }

    /**
     * 사진 한 장의 추천 이유 배지. 예: "환하게 웃음 · 눈 뜸 · 가장 또렷함"
     * @param bestSharp 이 그룹에서 가장 높은 선명도 값 (그룹 내 최고 컷 판별용)
     */
    fun badges(f: PhotoFeatures, mode: ShootMode, bestSharp: Float): List<String> {
        val out = ArrayList<String>(4)
        val s = sharp(f, mode)
        val sharpest = s >= bestSharp - 0.0005f
        val eye = f.eyeOpenAvg
        val smile = f.smileAvg

        when (mode) {
            ShootMode.PERSON -> {
                if (f.hasFace) {
                    if (smile != null) {
                        if (smile >= 0.75f) out.add("환하게 웃음")
                        else if (smile >= 0.55f) out.add("웃는 표정")
                    }
                    if (eye != null) {
                        if (eye >= 0.65f) out.add("눈 뜸")
                        else if (eye < 0.40f) out.add("눈 감음")
                    }
                    if (f.faceCount >= 2) out.add("얼굴 ${f.faceCount}명")
                } else {
                    out.add("얼굴 미검출 · 피부톤 추정")
                }
                if (sharpest) out.add("가장 또렷함") else if (s >= 0.5f) out.add("또렷함")
                if (f.expo >= 0.7f) out.add("밝기 균형")
            }

            ShootMode.GROUP -> {
                if (eye != null && eye < 0.40f) out.add("일부 눈 감음")
                if (smile != null && smile >= 0.50f) out.add("단체 미소")
                if (f.faceCount >= 2) out.add("얼굴 ${f.faceCount}명")
                if (sharpest) out.add("가장 또렷함") else if (s >= 0.5f) out.add("또렷함")
                if (f.balance >= 0.55f) out.add("인물 노출 균형")
                if (f.expoGroup >= 0.6f) out.add("클리핑 없음")
            }

            ShootMode.TRAVEL -> {
                if (sharpest) out.add("가장 또렷함") else if (s >= 0.5f) out.add("또렷함")
                if (f.colorfulness >= 0.45f) out.add("색감 우수")
                if (f.thirds >= 0.5f) out.add("삼분할 구도")
                if (f.expo >= 0.7f) out.add("밝기 균형")
            }
        }
        if (out.isEmpty()) out.add("무난한 컷")
        return out.take(4)
    }

    fun reasonLine(f: PhotoFeatures, mode: ShootMode, bestSharp: Float): String =
        "추천 이유 · " + badges(f, mode, bestSharp).joinToString(" · ")
}
