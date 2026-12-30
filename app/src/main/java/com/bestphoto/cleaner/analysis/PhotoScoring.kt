package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.PhotoGenre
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
        // 🛡 v1.8.5 — 특징값에 NaN 이 섞여도 정렬이 무너지지 않게 clamp01(NaN→0)
        return 100f * clamp01(total)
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

    // ── v1.2.0: '귀엽고 추억이 될 만한 컷' 추억 추천 점수와 감성 배지 ─────────────

    /** 선명도가 이 값보다 낮은 컷은 흔들림·초점 이탈로 보고 추천 점수를 깎는다 (v1.4.1) */
    const val BLUR_FLOOR = 0.30f

    /**
     * 귀엽고 추억이 될 만한 컷 점수 (0..100).
     * 인물이 있는 사진: 얼굴 크기(면적 비율) · 환한 미소 · 또렷한 눈 · 정면 응시 · 선명도 · 노출 · 따뜻한 색감.
     * 인물이 없는 사진(풍경·사물): 선명도 · 노출 · 따뜻한 색감·색감 · 삼분할 구도.
     * 각 분기의 가중치 합은 정확히 1.0이다.
     * v1.4.1 — 심하게 흔들리거나 초점이 나간 컷(선명도 < BLUR_FLOOR), 눈 감은 인물 컷,
     *           얼굴이 가장자리에서 잘린 컷은 감점해 추천 1순위가 되지 않도록 한다.
     */
    fun memorableScore(f: PhotoFeatures): Float {
        val base: Float
        val crisp: Float
        if (f.hasFace) {
            val size = clamp01(f.faceAreaRatio / 0.16f)
            val smile = clamp01(f.smileAvg ?: 0.35f)
            val eyes = clamp01(f.eyeOpenAvg ?: 0.70f)
            val facing = clamp01(f.faceFacingFront)
            crisp = clamp01(0.6f * f.sharpPerson + 0.4f * f.faceSharpNorm)
            val warm = warmScore(f)
            base = 0.24f * size + 0.20f * smile + 0.14f * eyes + 0.12f * facing +
                0.12f * crisp + 0.06f * clamp01(f.expo) + 0.12f * warm
        } else {
            crisp = clamp01(f.sharpTravel)
            val warm = warmScore(f)
            base = 0.34f * crisp + 0.20f * clamp01(f.expo) + 0.26f * warm + 0.20f * clamp01(f.thirds)
        }
        var total = clamp01(base)
        // 흔들림·초점 이탈 감점 (최대 45%)
        if (crisp < BLUR_FLOOR) {
            val blur = (BLUR_FLOOR - crisp) / BLUR_FLOOR
            total *= 1f - 0.45f * blur
        }
        if (f.hasFace) {
            // 눈 감은 컷 감점 (최대 22%)
            val eye = f.eyeOpenAvg
            if (eye != null && eye < 0.40f) {
                total *= 1f - 0.22f * ((0.40f - eye) / 0.40f).coerceIn(0f, 1f)
            }
            // 얼굴이 가장자리에서 잘린 컷 감점 (최대 15%)
            if (f.faceClipped > 0f) {
                total *= 1f - 0.15f * clamp01(f.faceClipped)
            }
        }
        return 100f * clamp01(total)
    }

    /** 따뜻한 색감 + 색감 종합 (0..1) */
    fun warmScore(f: PhotoFeatures): Float = clamp01(0.55f * clamp01(f.warmth) + 0.45f * clamp01(f.colorfulness))

    /**
     * 🎈 v1.6.0/v1.7.0 추천 점수 (0..100) — 🧠 취향 학습 프로필과 🎨 장르 가중치를 함께 반영한다.
     * 5축(밝기·선명도·얼굴/표정·따뜻한 색감·구도/안정)에 [genre] 기본 가중치(취향 학습 ±25% 보정)를 곱하고,
     * 인물이 없으면 얼굴 축을 빼고 나머지 가중치를 다시 정규화한다.
     *  - 흔들림·눈 감음·얼굴 잘림 감점은 memorableScore와 동일
     *  - 노출이 고르고 밝으면(≥0.70) 최대 +6점 / 어둡거나 날아간 컷(<0.50)은 최대 -10점
     */
    fun outingPickScore(
        f: PhotoFeatures,
        profile: TasteProfile = TasteProfile(),
        genre: PhotoGenre = PhotoGenre.AUTO
    ): Float {
        val weights = TasteLearner.adjustedWeights(profile, genre.weights())
        val a = TasteLearner.axes(f)
        var sum = 0f
        var wSum = 0f
        for (i in 0 until TasteLearner.AXIS_COUNT) {
            val w = if (i == TasteLearner.AXIS_FACE && !f.hasFace) 0f else weights.getOrElse(i) { 0f }
            if (w <= 0f) continue
            sum += w * a[i]
            wSum += w
        }
        var total = clamp01(if (wSum > 0f) sum / wSum else 0f)
        val crisp = a[TasteLearner.AXIS_SHARP]
        if (crisp < BLUR_FLOOR) total *= 1f - 0.45f * ((BLUR_FLOOR - crisp) / BLUR_FLOOR)
        if (f.hasFace) {
            val eye = f.eyeOpenAvg
            if (eye != null && eye < 0.40f) {
                total *= 1f - 0.22f * ((0.40f - eye) / 0.40f).coerceIn(0f, 1f)
            }
            if (f.faceClipped > 0f) total *= 1f - 0.15f * clamp01(f.faceClipped)
        }
        val expo = clamp01(f.expo)
        val adjust = when {
            expo >= 0.70f -> 6f * ((expo - 0.70f) / 0.30f)
            expo < 0.50f -> -10f * ((0.50f - expo) / 0.50f)
            else -> 0f
        }
        return (100f * clamp01(total) + adjust).coerceIn(0f, 100f)
    }

    /**
     * 직관적인 추억 배지 (숫자 점수 대신 이모지 + 짧은 말).
     * @param sharpest 이 그룹에서 선명도가 가장 높은 컷인지
     * @param isTop 이 그룹의 '💛 추억 추천 컷'인지
     */
    fun memoryBadges(f: PhotoFeatures, sharpest: Boolean, isTop: Boolean): List<String> {
        val out = ArrayList<String>(5)
        if (isTop) out.add("💛 추억 추천")
        val smile = f.smileAvg
        val eye = f.eyeOpenAvg
        if (f.hasFace) {
            if (smile != null) {
                if (smile >= 0.60f) out.add("😊 환한 미소")
                else if (smile >= 0.35f) out.add("🙂 부드러운 미소")
            }
            if (eye != null) {
                when {
                    eye < 0.40f -> out.add("😴 눈 감음")
                    eye >= 0.65f && f.faceFacingFront >= 0.55f -> out.add("👀 또렷한 눈 맞춤")
                    eye >= 0.65f -> out.add("👀 또렷한 눈")
                }
            }
        }
        if (sharpest) out.add("✨ 가장 또렷해요")
        else if (sharp(f, ShootMode.PERSON) >= 0.5f) out.add("🔍 또렷한 디테일")
        if (warmScore(f) >= 0.60f) out.add("🌈 화사한 색감")
        if (f.hasFace) {
            if (f.faceAreaRatio >= 0.10f) out.add("🍼 큼직한 얼굴")
            else if (f.faceCount >= 2) out.add("👨‍👩‍👧 함께한 얼굴 ${f.faceCount}명")
        }
        if (f.expo >= 0.70f) out.add("☀️ 밝고 고른 빛")
        if (!f.hasFace && f.thirds >= 0.5f) out.add("📐 안정된 구도")
        if (out.isEmpty()) out.add("🙂 무난한 컷")
        if (!isTop && out.size > 4) return out.take(4)
        return out.take(5)
    }

    fun memoryReasonLine(f: PhotoFeatures, sharpest: Boolean, isTop: Boolean): String =
        memoryBadges(f, sharpest, isTop).joinToString(" · ")
}
