package com.bestphoto.cleaner.analysis

/**
 * 한 장의 사진에서 기기 내부에서만 추출한 특징(feature) 묶음.
 * - dHash: 64-bit difference hash (9×8 그레이 격자 가로 비교)
 * - colorGrid: 4×4 평균 RGB 48개 값 (중복 판별 보조 신호)
 * - 선명도: 라플라시안 분산(전체/중앙/절반 해상도 멀티스케일)
 * - 노출: 과노출·저노출 클리핑 비율 + 평균 밝기
 * - 색감: Hasan–Süsstrunk colorfulness M
 * - 구도: 그라디언트 무게중심의 삼분할 근접도
 * - 표정: Google ML Kit 얼굴 감지의 눈 뜸 확률 · 웃음 확률 (얼굴이 없으면 피부톤 휴리스틱)
 */
data class PhotoFeatures(
    val dHash: Long,
    val colorGrid: FloatArray,

    // 선명도 (정규화 0..1)
    val sharpCenter: Float,
    val sharpWhole: Float,
    val sharpHalf: Float,
    val sharpPerson: Float,
    val sharpGroup: Float,
    val sharpTravel: Float,

    // 색감 · 구도
    val colorfulness: Float,
    val thirds: Float,

    // 노출
    val expo: Float,
    val expoGroup: Float,
    val balance: Float,

    // 표정 / 얼굴
    val mood: Float,
    val groupMood: Float,
    val faceCount: Int,
    val hasFace: Boolean,
    val eyeOpenAvg: Float?,
    val smileAvg: Float?,
    val faceSharpNorm: Float,

    // 추억 추천(귀엽고 추억이 될 만한 컷) 신호
    /** 가장 큰 얼굴 박스 면적 / 사진 전체 면적 (0..1) — 아기·인물이 화면에 크게 담길수록 높다 */
    val faceAreaRatio: Float,
    /** 정면 응시도 (0..1) — headEulerAngleY(좌우) · Z(기울기)가 작을수록 1에 가깝다 */
    val faceFacingFront: Float,
    /** 따뜻한 색감 (0..1) — R-B 평균 차이를 0.5 중심으로 정규화. 노을·살구빛·아기 피부톤에 높다 */
    val warmth: Float,
    /** 얼굴이 사진 가장자리에서 잘렸는지 (0..1) — 경계에 닿은 얼굴의 비율. v1.4.1 추천 감점용, 옛 캐시는 0 */
    val faceClipped: Float = 0f,
    /**
     * 사진 EXIF의 GPS 위도·경도 (v1.5.0 · 기기 안에서만 읽고 저장, 외부 전송 절대 없음).
     * 위치 권한(ACCESS_MEDIA_LOCATION)이 없거나 GPS 태그가 없는 사진·v1.4.1 이전 캐시는 null.
     */
    val lat: Double? = null,
    val lon: Double? = null
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}
