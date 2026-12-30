package com.bestphoto.cleaner.data

/**
 * 🏷 v1.8.8 앱 버전 표시 문구 (순수 Kotlin · 자가 점검 가능)
 *
 * 화면 상단에 `v1.8.9` 처럼 보여 줄 배지 문구를 만든다.
 * 버전 값은 여기 하드코딩하지 않고 빌드 설정의 `BuildConfig.VERSION_NAME` 을 넣는다.
 * (구버전 APK 가 깔린 채 "업데이트했다"고 착각하는 일을 막기 위해 설치 직후 버전을 눈으로 확인한다)
 */
object AppVersion {
    fun badge(versionName: String): String {
        val clean = versionName.trim().removePrefix("v").removePrefix("V")
        return if (clean.isEmpty()) "v?" else "v$clean"
    }
}
