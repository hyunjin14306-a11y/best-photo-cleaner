# 🪶 베스트 사진 정리기 v1.8.6 — R8 규칙 (기능 변경 0 · 완전 오프라인)
#
# 원칙: 라이브러리 AAR/JAR에 들어 있는 컨슈머 규칙을 먼저 믿고, 컨슈머 규칙이 닿지 않는
#       "이름/리플렉션/JNI 경계"만 좁게 유지한다. `-keep class ** { *; }` 같은 통째 유지는 하지 않는다
#       (그렇게 하면 R8 축소 효과가 사라진다).
#
# 빌드: assembleRelease (R8 full mode · isMinifyEnabled=true · isShrinkResources=true)
# 맵:   app/build/outputs/mapping/release/mapping.txt (크래시 스택 복원용)

# ── 공통 속성 ────────────────────────────────────────────────────────────────
# 스택트레이스 줄 번호·어노테이션(Compose/Kotlin 메타데이터가 참조)·시그니처 정보만 남긴다.
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# 라이브러리 선택적 의존성(컴파일 시에만 존재) 경고 억제
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.debug.**
-dontwarn com.google.auto.value.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ── 앱 코드 (com.bestphoto.cleaner.**) ──────────────────────────────────────
# 앱은 리플렉션·직렬화 라이브러리를 쓰지 않는다.
#  - 세션/노트/특징 캐시는 org.json(안드로이드 플랫폼 클래스)으로 키-값 수동 저장 → 모델 keep 불필요
#  - enum 도 fromKey() 의 when 분기로만 변환(valueOf/Class.forName 없음) → 이름 유지 불필요
#  - Compose 컴포저블·ViewModel 은 직접 호출 → R8 낙수 축소·난독화에 안전
#  - MainActivity·서비스 등 매니페스트 컴포넌트는 AGP 가 자동으로 유지하지만 명시해 둔다
-keep class com.bestphoto.cleaner.MainActivity { *; }
# SelfCheck 는 앱 안 🧪 자가 점검 버튼이 직접 호출한다(이름이 아닌 참조) — 별도 keep 불필요.

# ── ML Kit 얼굴 감지 (번들 · 오프라인, libface_detector_v2_jni.so + assets/models_bundled) ──
# face-detection AAR 이 컨슈머 규칙으로 아래를 이미 넣어 준다:
#   -keepclasseswithmembernames class * { native <methods>; }
#   -keepclassmembers class * extends ...mlkit_vision_face_bundled.zzuw { <fields>; }
#   -dontwarn dalvik.system.VMStack
# 거기에 더해, JNI(네이티브 모델)·컴포넌트 발견(reflection) 경계만 좁게 유지한다.
#  · 얼굴 감지 공개 API + 구현(FaceDetectorImpl / FaceRegistrar / ThickFaceDetectorCreator)
-keep class com.google.mlkit.vision.face.** { *; }
#  · InputImage 와 ODML 이미지 변환(image-1.0.0-beta1)
-keep class com.google.mlkit.vision.common.** { *; }
-keep class com.google.android.odml.** { *; }
#  · 번들 얼굴 감지 protobuf 메시지(네이티브가 클래스 이름으로 접근할 수 있는 경계, 653개)
-keep class com.google.android.gms.internal.mlkit_vision_face_bundled.** { *; }
#  · ML Kit 컨텍스트/컴포넌트 발견처럼 이름으로 로딩되는 경계
-keep class com.google.mlkit.common.sdkinternal.** { *; }
#  · 여기 없는 나머지 ML Kit/Play Services 내부(mlkit_vision_face·mlkit_vision_common·mlkit_common·
#    datatransport 등)는 직접 참조되는 것만 R8 이 남기고 나머지(원격 모델 다운로드·로깅 등)는 줄인다.
#  · firebase-components 컨슈머 규칙이 ComponentRegistrar 구현을 유지하고,
#    UsedBy 어노테이션·@Keep·Parcelable CREATOR 는 common/play-services-basement 컨슈머 규칙이 유지한다.

# ── Kotlin coroutines ───────────────────────────────────────────────────────
# kotlinx-coroutines-core/android JAR 에 coroutines.pro 컨슈머 규칙이 들어 있어 추가 규칙 없음.
# 디버그 전용 클래스만 경고 억제(-dontwarn kotlinx.coroutines.debug.**).

# ── ExifInterface (androidx.exifinterface 1.3.7) ─────────────────────────────
# 리플렉션 없이 직접 호출만 한다 — keep 규칙 불필요. (JPEG/HEIC 절·방향 태그 상수도 직접 참조)

# ── org.json ────────────────────────────────────────────────────────────────
# 안드로이드 플랫폼 클래스(android.jar)라 R8 이 건드리지 않는다 — 별도 규칙 없음.

# ── Coil 2.7 (coil-compose / coil-base) ──────────────────────────────────────
# AAR 에 컨슈머 규칙이 없다. AsyncImage→ImageLoader 기본 싱글턴·OkHttp 컴포넌트 등록은 직접 참조라
# 대부분 자동 유지되지만, ImageLoaderFactory(서비스 로더로 찾는 확장 지점)만 이름을 유지한다.
-keep class * implements coil.ImageLoaderFactory { *; }
# OkHttp 4.12 / Okio 는 JAR 에 META-INF/proguard/okhttp3.pro 규칙을 포함한다(Platform 탐색·속성 유지).
# Coil 은 content://·파일 Uri 를 로딩하지만 내부적으로 기본 OkHttp 컴포넌트를 등록하므로
# okhttp3 의존성은 빼지 않는다 — 쓰지 않는 okhttp 내부는 R8 이 제거한다.

# ── Compose ─────────────────────────────────────────────────────────────────
# compose ui/foundation/runtime/material3 AAR 이 컨슈머 규칙을 포함한다(Compose 컴파일러 메타데이터·
# @Composable 호출부 유지). 추가 규칙 없음.

# ── 리소스 축소 보조 ─────────────────────────────────────────────────────────
# isShrinkResources=true 가 앱/라이브러리 res/ 의 미사용 리소스를 제거한다.
# (AndroidManifest · Compose 에서 실제로 참조하는 런처 아이콘·테마·문자열은 참조 추적으로 자동 유지)
