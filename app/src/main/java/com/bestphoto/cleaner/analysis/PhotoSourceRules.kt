package com.bestphoto.cleaner.analysis

import com.bestphoto.cleaner.data.GalleryPhoto
import java.util.Locale
import kotlin.math.abs

/**
 * 📷 사진 촬영 출처 (v1.8.9 — 장소별·시간별 정밀 분리 · 순수 Kotlin)
 * - [CAMERA]: 직접 촬영한 카메라 사진 (DCIM/Camera 등)
 * - [SCREENSHOT]: 화면 캡처 (Screenshots 폴더 또는 Screenshot_*.png 파일명)
 * - [OTHER]: 다운로드·메신저·앱이 저장한 이미지
 */
enum class PhotoSourceKind(val key: String, val label: String) {
    CAMERA("camera", "카메라 촬영"),
    SCREENSHOT("screenshot", "화면 캡처"),
    OTHER("other", "앱 저장 이미지")
}

/**
 * 장면 전환 판정에 쓰는 한 장의 장면 서명 (4×4 색상 격자 + 64-bit dHash).
 * 위치(GPS)가 없는 사진끼리 배경이 완전히 다른 장면인지 비교하는 용도로만 쓴다.
 */
class PhotoScene(val colorGrid: FloatArray?, val dHash: Long)

/**
 * 📷 v1.8.9 촬영 출처 분류 · 장면 전환 규칙 (순수 Kotlin · 네트워크 없음)
 *
 * 나들이 세션에서 카메라로 찍은 사진과 스크린샷(기록 화면 캡처)·앱 저장 이미지가
 * 한 묶음에 섞이던 문제를 막기 위해, 폴더명(bucketName)과 파일명(displayName)만으로
 * 출처를 나눈다. 같은 출처 키끼리만 한 세션으로 이어 붙인다.
 */
object PhotoSourceRules {

    const val SOURCE_CAMERA = "camera"
    const val SOURCE_SCREENSHOT = "screenshot"
    const val SOURCE_OTHER = "other"

    /** 위치(GPS)가 없는 사진끼리 장면 전환으로 나누는 최소 시간 간격 — 5분 이상 (1~2분 연사는 나누지 않는다) */
    const val SCENE_BREAK_MIN_GAP_MS = 5 * 60_000L

    /** 4×4 색상 격자 평균 채널 차이(0..1) 극단값 — 예: 잔디밭 야외 vs 실내 놀이공원 */
    const val SCENE_BREAK_COLOR_DIFF = 0.20f

    /** 64-bit dHash 해밍 거리 극단값 — 거의 겹치는 부분이 없는 다른 장면 */
    const val SCENE_BREAK_HAMMING = 28

    private val SAMSUNG_CAMERA_NAME = Regex("^\\d{8}[_-]\\d{6}")

    private fun normalizeBucket(raw: String): String = raw.trim().lowercase(Locale.ROOT)

    /** 폴더명 비교용 — 공백·밑줄·하이픈·슬래시를 뺀 소문자 */
    private fun squashBucket(b: String): String =
        b.filter { !it.isWhitespace() && it != '_' && it != '-' && it != '/' }

    private fun isScreenshotName(n: String): Boolean =
        n.startsWith("screenshot") || n.startsWith("screen_shot") || n.startsWith("screen-shot") ||
            n.startsWith("screencap") || n.startsWith("screen capture") ||
            n.startsWith("스크린샷") || n.contains("스크린샷")

    /**
     * 폴더명·파일명으로 촬영 출처를 판정한다.
     * ① 화면 캡처 폴더/파일명 → [PhotoSourceKind.SCREENSHOT]
     * ② 카메라 폴더(DCIM/Camera 등) → [PhotoSourceKind.CAMERA]
     * ③ 그 밖의 폴더(Download·KakaoTalk·Pictures 등) → [PhotoSourceKind.OTHER]
     * ④ 폴더명이 비어 있을 때만 파일명 패턴(IMG_, PXL_, 20261230_141502)으로 카메라 추정
     */
    fun kindOf(bucketName: String, displayName: String): PhotoSourceKind {
        val b = normalizeBucket(bucketName)
        val bs = squashBucket(b)
        val n = displayName.trim().lowercase(Locale.ROOT)
        // ① 화면 캡처 — 폴더명 또는 파일명
        if (bs.contains("screenshot") || bs.contains("screencapture") || bs.contains("screencap") ||
            bs.contains("스크린샷") || bs.contains("화면캡처") ||
            bs == "capture" || bs == "captures" || bs == "screenrecord"
        ) return PhotoSourceKind.SCREENSHOT
        if (isScreenshotName(n)) return PhotoSourceKind.SCREENSHOT
        // ② 카메라 폴더
        if (bs == "camera" || bs == "카메라" || bs.contains("camera") || bs == "dcim" ||
            bs == "100andro" || bs == "100media"
        ) return PhotoSourceKind.CAMERA
        // ③ 알려진 다른 폴더(다운로드·메신저·앱 저장)는 다른 출처
        if (b.isNotEmpty()) return PhotoSourceKind.OTHER
        // ④ 폴더명이 비어 있을 때만 파일명으로 추정
        if (n.startsWith("img_") || n.startsWith("img-") || n.startsWith("pxl_") ||
            n.startsWith("dsc_") || n.startsWith("dscf") || SAMSUNG_CAMERA_NAME.containsMatchIn(n)
        ) return PhotoSourceKind.CAMERA
        return PhotoSourceKind.OTHER
    }

    fun kindOf(photo: GalleryPhoto): PhotoSourceKind = kindOf(photo.bucketName, photo.displayName)

    /**
     * 세션 분리에 쓰는 출처 키.
     * - 카메라 → "camera" · 화면 캡처 → "screenshot"
     * - 그 밖의 앱/다운로드 → "app:<폴더명>" (서로 다른 앱끼리도 섞지 않는다)
     */
    fun sourceKeyOf(bucketName: String, displayName: String): String =
        when (kindOf(bucketName, displayName)) {
            PhotoSourceKind.SCREENSHOT -> SOURCE_SCREENSHOT
            PhotoSourceKind.CAMERA -> SOURCE_CAMERA
            PhotoSourceKind.OTHER -> {
                val b = normalizeBucket(bucketName)
                if (b.isEmpty()) SOURCE_OTHER else "app:$b"
            }
        }

    fun sourceKeyOf(photo: GalleryPhoto): String = sourceKeyOf(photo.bucketName, photo.displayName)

    /** 출처 키 → 표시용 종류 (빈 키는 카메라처럼 다룬다 — 구 호출 하위 호환) */
    fun kindOfSource(sourceKey: String): PhotoSourceKind = when {
        sourceKey == SOURCE_SCREENSHOT -> PhotoSourceKind.SCREENSHOT
        sourceKey == SOURCE_CAMERA || sourceKey.isEmpty() -> PhotoSourceKind.CAMERA
        else -> PhotoSourceKind.OTHER
    }

    /** 4×4 색상 격자 평균 채널 차이 (0..1) */
    fun colorGridDiff(a: FloatArray?, b: FloatArray?): Float {
        if (a == null || b == null) return 0f
        val n = minOf(a.size, b.size)
        if (n <= 0) return 0f
        var sum = 0f
        for (i in 0 until n) sum += abs(a[i] - b[i])
        return (sum / n) / 255f
    }

    /** 두 장면 서명의 dHash 해밍 거리 (0..64) */
    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * 위치(GPS)가 없는 연속 사진이 '다른 장소/장면 전환'인지.
     * - 시간 갭이 [SCENE_BREAK_MIN_GAP_MS] (5분) 미만이면 절대 나누지 않는다 (같은 장소 연사 보호)
     * - 4×4 색상 격자 차이가 [SCENE_BREAK_COLOR_DIFF] 이상이거나 dHash 해밍이 [SCENE_BREAK_HAMMING] 이상일 때만 나눈다
     */
    fun isSceneBreak(prev: PhotoScene?, cur: PhotoScene?, gapMs: Long): Boolean {
        if (prev == null || cur == null) return false
        if (gapMs < SCENE_BREAK_MIN_GAP_MS) return false
        val diff = colorGridDiff(prev.colorGrid, cur.colorGrid)
        val ham = hamming(prev.dHash, cur.dHash)
        return diff >= SCENE_BREAK_COLOR_DIFF || ham >= SCENE_BREAK_HAMMING
    }
}
