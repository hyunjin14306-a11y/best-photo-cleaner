package com.bestphoto.cleaner.analysis

/**
 * 🧠 내 취향 학습 프로필 (v1.7.0 · 순수 Kotlin · 기기 안에서만 저장)
 *
 * 사용자가 사진을 남김(KEEP/⭐즐겨찾기)하거나 정리 후보로 보낼 때마다
 * 그 사진의 5축 특성(밝기 · 선명도 · 얼굴/표정 · 따뜻한 색감 · 구도/안정)을 누적한다.
 * - [learnedCount]: 학습에 반영된 선택 총 횟수 (남김 + 정리)
 * - [keepSum] / [deleteSum]: 축별 누적 합 (평균 = 합 / 횟수)
 * - [weights]: 보정된 가중치 5개(합 = 1). 비어 있으면 기본 가중치를 쓴다.
 * 추천 순서에만 반영하며, 학습 결과로 사진을 자동 삭제하지 않는다.
 */
data class TasteProfile(
    val learnedCount: Int = 0,
    val keepCount: Int = 0,
    val deleteCount: Int = 0,
    val keepSum: List<Float> = emptyList(),
    val deleteSum: List<Float> = emptyList(),
    val weights: List<Float> = emptyList()
) {
    val active: Boolean get() = learnedCount >= TasteLearner.MIN_SAMPLES
}

/**
 * 🧠 v1.7.0 내 취향 학습기 (아이디어만 참고한 자체 구현 · 네트워크 없음)
 *
 * 학습 [MIN_SAMPLES]건 이상이 모이면 축별 '남긴 사진 평균 − 정리한 사진 평균' 차이를
 * -1..1 신호로 보고, 기본 가중치를 최대 ±25%([MAX_ADJUST]) 안에서만 부드럽게 조정한다.
 */
object TasteLearner {
    const val MIN_SAMPLES = 5
    const val MAX_ADJUST = 0.25f
    const val AXIS_COUNT = 5
    const val AXIS_SHARP = 1
    const val AXIS_FACE = 2
    const val AXIS_WARM = 3

    val AXIS_LABELS = listOf("밝기", "선명도", "얼굴·표정", "따뜻한 색감", "구도·안정")

    /** 자동 장르의 기본 가중치 (합 = 1) */
    val BASE_WEIGHTS = floatArrayOf(0.15f, 0.25f, 0.30f, 0.15f, 0.15f)

    /** 사진 한 장의 5축 특성 (각 0..1) */
    fun axes(f: PhotoFeatures): FloatArray {
        val crisp = if (f.hasFace) {
            PhotoScoring.clamp01(0.6f * f.sharpPerson + 0.4f * f.faceSharpNorm)
        } else {
            PhotoScoring.clamp01(f.sharpTravel)
        }
        val face = if (f.hasFace) {
            val smile = PhotoScoring.clamp01(f.smileAvg ?: 0.35f)
            val eyes = PhotoScoring.clamp01(f.eyeOpenAvg ?: 0.70f)
            val facing = PhotoScoring.clamp01(f.faceFacingFront)
            val size = PhotoScoring.clamp01(f.faceAreaRatio / 0.16f)
            PhotoScoring.clamp01(0.40f * smile + 0.30f * eyes + 0.15f * facing + 0.15f * size)
        } else {
            0f
        }
        val comp = if (f.hasFace) {
            PhotoScoring.clamp01(0.5f * f.thirds + 0.5f * (1f - PhotoScoring.clamp01(f.faceClipped)))
        } else {
            PhotoScoring.clamp01(f.thirds)
        }
        return floatArrayOf(
            PhotoScoring.clamp01(f.expo),
            crisp,
            face,
            PhotoScoring.warmScore(f),
            comp
        )
    }

    /** 선택 한 건을 누적한다. learnedCount가 [MIN_SAMPLES] 이상이면 [weights]를 다시 계산한다. */
    fun record(profile: TasteProfile, f: PhotoFeatures, kept: Boolean): TasteProfile {
        val a = axes(f)
        val keepSum = FloatArray(AXIS_COUNT) { i -> profile.keepSum.getOrElse(i) { 0f } }
        val deleteSum = FloatArray(AXIS_COUNT) { i -> profile.deleteSum.getOrElse(i) { 0f } }
        if (kept) for (i in 0 until AXIS_COUNT) keepSum[i] += a[i]
        else for (i in 0 until AXIS_COUNT) deleteSum[i] += a[i]
        val next = profile.copy(
            learnedCount = profile.learnedCount + 1,
            keepCount = profile.keepCount + (if (kept) 1 else 0),
            deleteCount = profile.deleteCount + (if (kept) 0 else 1),
            keepSum = keepSum.toList(),
            deleteSum = deleteSum.toList()
        )
        return next.copy(weights = adjustedWeights(next).toList())
    }

    /** 학습을 모두 지운다 (초기화 버튼) */
    fun reset(): TasteProfile = TasteProfile()

    /**
     * 기본 가중치 [base]를 취향에 맞게 ±[MAX_ADJUST] 안에서 보정한다.
     * 신호에서 가중평균을 빼서 합을 보존하므로(Σ base·dev = 0) 정규화 없이 합이 정확히 1이고,
     * 모든 가중치는 기본값의 0.75~1.25배 안에 머문다. 학습 [MIN_SAMPLES]건 미만이면 기본값 그대로.
     */
    fun adjustedWeights(profile: TasteProfile, base: FloatArray = BASE_WEIGHTS): FloatArray {
        if (profile.learnedCount < MIN_SAMPLES) return base.copyOf()
        val signal = FloatArray(AXIS_COUNT)
        for (i in 0 until AXIS_COUNT) {
            val keepAvg = if (profile.keepCount > 0) profile.keepSum.getOrElse(i) { 0.5f } / profile.keepCount else 0.5f
            val delAvg = if (profile.deleteCount > 0) profile.deleteSum.getOrElse(i) { 0.5f } / profile.deleteCount else 0.5f
            // 평균 차이 0.5를 최대 신호(±1)로 본다
            signal[i] = ((keepAvg - delAvg) / 0.5f).coerceIn(-1f, 1f)
        }
        var mean = 0f
        for (i in 0 until AXIS_COUNT) mean += base.getOrElse(i) { 0f } * signal[i]
        val dev = FloatArray(AXIS_COUNT) { i -> signal[i] - mean }
        var maxAbs = 0f
        for (v in dev) if (kotlin.math.abs(v) > maxAbs) maxAbs = kotlin.math.abs(v)
        val scale = if (maxAbs > 1f) 1f / maxAbs else 1f
        return FloatArray(AXIS_COUNT) { i ->
            base.getOrElse(i) { 0f } * (1f + MAX_ADJUST * dev[i] * scale)
        }
    }
}
