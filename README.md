# 베스트 사진 정리기 (Best Photo Cleaner)

폰 갤러리 전체를 자동으로 불러와, 비슷한 연사·중복 사진(아기·인물·가족·여행)을 묶고
**'귀엽고 추억이 될 만한 컷'을 추천**해 드리며, 정리는 사용자가 직접 골라 실제로 정리(휴지통/삭제)하는 네이티브 안드로이드 앱입니다.

- Kotlin + Jetpack Compose + Material 3
- Google ML Kit Face Detection (번들 모델 · 오프라인)
- 100% 온디바이스 · **네트워크 권한 없음**

> **현재 버전: v1.8.9 (versionCode 21)** — 🎈 장소별·시간별 정밀 분리: ① **촬영 출처 분리** — 카메라 사진 / 화면 캡처(`Screenshots`·`Screenshot_*`) / 앱·다운로드 이미지를 절대 한 세션에 섞지 않는다 ② **GPS 있는 사진과 GPS 없는 사진 혼합 금지** ③ 강도 3단계 **`🎯 꼼꼼(300m·20분)` / `🎈 보통(500m·40분)`(새 기본값) / `🎈 느슨하게(1km·90분)`** + 직전 GPS 사진과의 거리까지 검사(원 반대편 점프 차단) ④ GPS 없는 사진은 강도별 더 짧은 간격(15/20/30분·총 40/60/90분)과 **5분 이상 갭 + 배경 극단 장면 전환** 분리(1~2분 연사는 유지) ⑤ 세션 제목 `📍 장소 · 시간` / `🕒 … (위치 없음)` / `📱 화면 캡처 · …` ⑥ 요약 카드 **위치 권한 상태 1줄 배지 + `📍 위치 허용` 버튼**, EXIF GPS 읽기 원본 URI 실패 시 일반 URI 폴백 ⑦ `SessionStore` v7(저장된 옛 `relaxed` 1회 → `normal` 정밀화, 하위 호환) · 자가 점검 **81항목 PASS** · 완전 오프라인 유지 · 서명·R8 설정 동일 · 고유 파일명 `best-photo-cleaner-v1.8.9.apk` 병행 배포

---

## 🎈 v1.8.9 — 장소별·시간별 정밀 분리 (카메라·화면 캡처 혼합 방지 · GPS 보강 점검)

### 왜 자전거 셀카·회전목마·Strava 기록 캡처가 한 세션에 묶였나 (근본 원인)
사용자 실기기 캡처(v1.8.8): 같은 날 **잔디밭 그란폰도 메달 셀카 2장 + 딸 회전목마 사진 2장 + Strava 기록 화면 캡처 2장**이 모두 하나의 나들이 세션 '정리 후보 6장'으로 묶임.
1. `data/PhotoModels.kt` `OutingStrength.RELAXED`(당시 기본값) — `maxDistanceMeters = 1_500`(반경 1.5km) · `maxGapMs = 2시간` · `noGpsMaxGapMs = 45분` · `noGpsMaxTotalMs = 2시간`으로 너무 넓었다.
2. `analysis/OutingSessions.kt` `fits()`의 `else` 분기 — 세션 시작 사진에 GPS가 있어도 다음 사진(스크린샷·GPS 없는 회전목마 등)에 GPS가 없으면 거리 검사 없이 시간 조건(45분·총 2시간)만으로 같은 세션에 넣었다 → **카메라 사진과 GPS 없는 스크린샷이 한 세션에 섞임**.
3. `OutingSessions.group()`이 `bucketName`/파일명(촬영 출처)을 아예 받지 않아 **카메라와 화면 캡처를 구분할 수 없었다**.
4. 거리 검사를 세션 시작점(anchor)에만 해서, 직전 GPS 사진과 멀리 점프하는 이동을 막지 못했고 GPS 없는 사진끼리는 다른 장소라도 45분 간격·2시간 이내면 시간만으로 합쳐졌다.
5. 세션 제목이 GPS 없는 사진을 모두 '나들이'로 표기해 화면 캡처·위치 없음 여부가 드러나지 않았다.

### 수정 내용
1. **촬영 출처 분리 (규칙 A)** — 새 `analysis/PhotoSourceRules.kt`: `Camera`(DCIM/Camera 등) → `camera`, `Screenshots` 폴더 또는 `Screenshot_*`/`screen_shot`/`스크린샷` 파일명 → `screenshot`, 그 밖의 앱·다운로드 폴더(`Download`·`KakaoTalk` 등) → `app:<폴더>` 별도 출처. 같은 출처끼리만 한 세션으로 묶는다. `OutingSessions.group(..., sourceOf = { "" }, sceneOf = { null })` 기본 파라미터로 기존 호출부 하위 호환.
2. **GPS 유무 혼합 금지 (규칙 B)** — GPS 있는 사진과 GPS 없는 사진은 절대 한 세션에 섞지 않는다. 출처와 GPS 유무가 같은 사진끼리 먼저 나눠 묶으므로, 중간에 끼어든 스크린샷 하나 때문에 카메라 세션이 조각나지 않는다.
3. **강도 3단계 + 거리·시간 정밀화 (규칙 C)** — `STRICT`(🎯 꼼꼼 300m·20분, GPS 없음 15분/40분, 최대 150장) / `NORMAL`(🎈 보통 500m·40분, GPS 없음 20분/60분, 최대 200장 · **v1.8.9 새 기본값**) / `RELAXED`(🎈 느슨하게 1km·90분, GPS 없음 30분/90분, 최대 300장). GPS 사진끼리는 세션 시작점과 **직전 GPS 사진** 모두 `maxDistanceMeters` 이내여야 한다(앵커 원 안 반대편 점프 차단).
4. **GPS 없는 사진 장면 전환 분리** — 5분 이상 갭에서 4×4 색상 격자 차이 ≥ 0.20 또는 64-bit dHash 해밍 ≥ 28이면 다른 장소/장면으로 분리. 1~2분 연사는 장면이 달라도 나누지 않는다.
5. **세션 제목 표기** — GPS 있음 `📍 경기 과천시 부근 · 10:15~12:20 (84장)` / GPS 없음 `🕒 12월 30일 오전 · 10:15~10:35 (위치 없음 · 42장)` / 화면 캡처 `📱 화면 캡처 · 12월 30일 오후 · 13:40~13:45 (4장)` / 앱 저장 `🗂 앱 저장 이미지 · …`.
6. **위치 권한 상태 배지** — ✨ 추천 탭 요약 카드에 `📍 위치 기준 분리 켜짐` / `📍 위치 권한 꺼짐 → 시간·장면으로만 분리 중` / `📍 사진 촬영 위치(GPS) 확인 중…` 1줄 표시. 꺼져 있으면 작은 `📍 위치 허용` 버튼(OS 권한 팝업, '다시 묻지 않음'이면 앱 권한 설정 화면으로 안내).
7. **GPS 보강 점검** — `PhotoAnalyzer.readLocationBlocking`이 `MediaStore.setRequireOriginal(uri)` 실패·읽기 실패 시 일반 `uri`로 한 번 더 시도하도록 폴백 추가. `enrichGpsIfPermitted`는 캐시의 `lat == null` 사진 중 미시도 사진을 모두 읽고, 새 GPS가 1장이라도 채워지면 `regroup()`을 1회 실행(기존 동작 확인) · `FeatureCacheStore`의 lat/lon 직렬화·R8(JSON 리터럴 키) 안전 확인.
8. **`SessionStore` v7** — v6 이하에서 저장된 `relaxed`(당시 기본값 1.5km·2시간)는 한 번만 `normal`로 정밀화, v7부터는 사용자가 고른 강도를 그대로 유지. `PersistedSession` 기본값 version 7 · outingStrength `normal`.
9. **기존 안전 장치 100% 유지** — v1.8.8 수정(타임라인 스와이프 누수 차단·`afterFinishDelete` 모순 제거·NBSP·버전 배지 `v1.8.9`·`keptAfterRegroupV2`·`explicitDropIds`·`🧪 자가 점검`), 완전 오프라인(`INTERNET`·`ACCESS_NETWORK_STATE` 0개, `allowBackup="false"`, ML Kit 오프라인 모델 16종).

### ✅ 검증
- **🧪 자가 점검 81항목 PASS** (기존 75 + 신규 6: 76 사용자 재현 3묶음 분리 / 77 출처 분류·GPS 혼합 금지 / 78 장소·시간 경계·직전 GPS 거리 / 79 GPS 없는 간격·장면 전환 / 80 과분리 방지 / 81 강도 표·SessionStore v7·제목·BuildConfig v1.8.9).
- 강도 기준이 바뀐 기존 항목(40·41·43·60·71)의 기대값만 v1.8.9 기준으로 갱신.
- `package='com.bestphoto.cleaner'` · `versionCode=21` · `versionName='1.8.9'` · 서명 SHA-256 `c5cb25c82fb71bf047dea7bfd81391f6e7d0b4bd6f1e4c3e7c2d284a0a76f8d4`(동일 키 · 덮어쓰기 업데이트) · `INTERNET`·`ACCESS_NETWORK_STATE` 권한 0개.

---

## 🛡 v1.8.8 — 스킬 전수 검증·교차 탭 누수 수정·버전 배지

### 1. 🏷 상단 제목 옆 `v1.8.8` 버전 배지 (`PhotoCleanerApp.kt` `TopBarTitle`·`VersionBadge`, `data/AppVersion.kt`)
- 제목 바로 옆(큰 글꼴 두 줄 배치) 또는 제목 아래(한 줄 배치)에 10sp 회색 캡슐 `v1.8.8`을 표시한다. 설치 직후 새 버전인지 0.5초 만에 구분할 수 있다.
- 버전 값은 `app/build.gradle.kts`의 `versionName` → `BuildConfig.VERSION_NAME`(`buildFeatures { buildConfig = true }`)을 읽어 `AppVersion.badge()`로 만든다. **소스에 버전 문자열을 하드코딩하지 않는다.**
- v1.8.7까지 APK `classes.dex`에 `1.8.7` 문자열이 없던 이유: `BuildConfig` 미생성 + 버전을 참조하는 코드가 없어 R8이 제거했기 때문. 이제 배지가 실제로 참조한다.

### 2. 🛡 교차 탭 누수 — 타임라인 스와이프 '정리'가 메모리 탭 추천 컷 보호를 풀던 버그 (`PhotoCleanerViewModel.applySwipe/undoSwipe`, `SafeDelete.kt` `SwipeUndoRules.touchesMemoryReview/dropsAfter/dropsAfterUndo`)
- `applySwipe`가 `origin`과 상관없이 `explicitDropIds`·`reviewedKeepIds`를 바꿨다. 타임라인 스와이프(`SwipeOrigin.TIMELINE`)에서 왼쪽으로 넘긴 '정리'는 `timelineSelectedIds`에만 넣어야 하는데 `explicitDropIds`에도 들어가, 그 사진이 메모리 탭의 추천 컷이면 `keptAfterRegroupV2`의 추천 보호가 해제돼 '모두 정리 대상' 세션이 생길 수 있었다. `undo`도 같은 누수를 되돌리지 못했다.
- 이제 `reviewedKeepIds`·`explicitDropIds`는 `SwipeOrigin.MEMORY`일 때만 바뀐다.

### 3. 🛡 삭제 후 생존 형제 보호와 `explicitDropIds`의 모순 제거 (`ReviewHistoryRules.afterFinishDelete`)
- 삭제 완료 뒤 살아남은 형제를 `keptIds`·`reviewedKeepIds`에 넣으면서 `explicitDropIds`에서는 빼지 않아, 같은 사진이 '보호(reviewedKeepIds)'와 '정리 대상(explicitDropIds)'에 동시에 들어갔다. 다음 `regroup`에서 `keptAfterRegroupV2`의 '명시적 해제 우선' 규칙이 이겨 보호가 곧바로 취소됐다.
- 이제 `afterFinishDelete`도 `keptAfterRegroupV2`와 같은 규칙을 따른다: 유저가 명시적으로 '정리 대상'으로 둔 사진은 생존 형제 자동 보호에서 제외한다(명시적 해제 의도 존중, 모순 상태 제거).

### 4. 🩹 용량 표시 줄바꿈 원천 수정 (`ui/CommonUi.kt` `formatBytes`, `analysis/JpgOptimizeRules.kt` `formatSaved`)
- v1.8.7은 하단 CTA 한 곳만 NBSP로 바꿨다. 이제 `formatBytes`·`formatSaved`가 만드는 모든 용량 문자열(카드·시트·다이얼로그·요약·진행률 전부)이 숫자와 단위 사이에 줄바꿈 없는 공백(NBSP)을 쓴다. `10.37\nGB`처럼 갈라지지 않는다.

### 5. 📦 고유 파일명 배포
- 릴리스 `apk-latest`에 **`best-photo-cleaner-v1.8.8.apk`** 를 새 이름으로 올리고 `app-debug.apk`도 v1.8.8 동일 파일로 교체한다(같은 파일명 덮어쓰기 시 Chrome/Android 다운로드 캐시로 구버전이 받아지는 일 방지).
- `dopamine-detox-*.apk` 5개 자산은 그대로 유지(총 7개).

### 6. 🧪 자가 점검 75항목 PASS
- 추가: 73) 타임라인 스와이프 cross-tab 누수 74) afterFinishDelete × explicitDropIds 모순 75) 버전 배지 문구. 56)의 용량 문구 기대값은 NBSP 기준으로 갱신.

---

## 🩹 v1.8.7 핫픽스 (문구 버그 2건 — 기능·동작 변경 없음)

1. **나들이 세션 경고 문구 오타** — `MemoryTabScreen.kt` `OutingSessionHeaderCard`: `추천 컷 $picks.size장이 …` → `추천 컷 ${picks.size}장이 …`. Kotlin 문자열 템플릿에서 `$picks`만 치환돼 `ScoredPhoto(photo=GalleryPhoto(id=…))` 내부 데이터가 화면에 그대로 출력되던 문제 수정. (`$식별자.속성` 형태 전수 grep — 해당 1건뿐, 나머지는 `$id.jpg`·`$FILE_NAME.tmp`처럼 정상.)
2. **하단 CTA 줄바꿈** — `PhotoCleanerApp.kt` `DeleteBottomBar` 호출부에서 `formatBytes(deleteBytes)`의 공백을 NBSP(`\u00A0`)로 바꿔 `10.36\nGB`처럼 숫자와 단위가 갈라지지 않고 `🧐 정리할 N장 최종 검토 ·` / `10.36 GB` 두 줄로 깔끔하게 나뉘게 함.

- **`allDropped`(세션 사진 4장이 모두 정리 대상) 안내** — `explicitDropIds`에 추가되는 경로는 사용자 동작(`toggleKeep`, `keepOnly`, `keepPicks`, 스와이프 정리 `applySwipe(DELETE)`)뿐이며 자동으로 채우는 코드 경로는 없음(코드 점검). 추천 컷은 v1.8.5 선정 불변식으로 보호되므로, 그 세션의 사진 4장이 모두 `explicitDropIds`에 들어간 것은 이전에 사용자가 정리 대상으로 지정한 기록이 남아 있기 때문 — 임의로 지우지 않고 그대로 둠.

---

## 🪶 v1.8.6 업데이트 (포니테일 경량화 — 기능 변경 0 · R8 코드 축소 · 중복 통합 · 파일 분리)

기능·동작 변경 0으로 코드 무게만 줄였습니다. v1.8.5의 추천 사진 보호 복구(`keptAfterRegroupV2`·`explicitDropIds`·`isRecommendedOnly`·`SummaryCard` 복구 안내), v1.8.4 JPG 원본 휴지통 기억·사후 정리·최적화 원본 찾기·`reviewedKeepIds`, v1.8.3 380ms 롱프레스 패스트 스크롤·빠진 사진 바로 정리, 앱 안 `🧪 자가 점검` 버튼 모두 그대로입니다.

### 전/후 비교
| 항목 | v1.8.5 (versionCode 17) | v1.8.6 (versionCode 18) | 변화 |
|---|---:|---:|---:|
| APK 전체 | 25,028,554 bytes (25.03 MB) | 15,018,726 bytes (15.02 MB) | **−10,009,828 bytes (−40.0%)** |
| dex (`classes*.dex`, 압축) | 11,525,741 B (6개 덱스) | 2,021,491 B (1개 덱스) | **−82.5%** |
| dex 클래스 정의 수 | 18,307 | 5,884 | −67.9% |
| `resources.arsc` + `res/` | 931,582 B | 536,265 B | −42.4% |
| `libface_detector_v2_jni.so` + `assets/models_bundled/*` (오프라인 얼굴 감지 번들) | 12,396,073 B | 12,370,152 B | 그대로 유지(모델 16종 전부 포함) |
| `okhttp3/internal/publicsuffix/*` | 41,543 B | 0 B | 제거 |
| `PhotoCleanerApp.kt` | 8,145줄 (컴포저블 64개) | 1,440줄 | 5개 응집 파일 + 공통 UI/시트 분리 |

### 1. 🪶 R8 코드·리소스 축소 (`app/build.gradle.kts` · `app/proguard-rules.pro`)
- `release` 빌드 타입: `isMinifyEnabled = true` · `isShrinkResources = true` · `proguard-android-optimize.txt` + `proguard-rules.pro`.
- **같은 debug keystore 로 서명**(`signingConfig = signingConfigs.getByName("debug")`) → 기존 v1.8.5 위에 덮어쓰기 업데이트됩니다. 서명 SHA-256 `c5cb25c8…76f8d4` 동일 · 패키지 `com.bestphoto.cleaner` · `versionCode 18` · `versionName 1.8.6`.
- `proguard-rules.pro` — 통째 `-keep class ** { *; }` 없이 JNI·리플렉션 경계만 좁게 유지:
  - ML Kit 얼굴 감지(번들): `com.google.mlkit.vision.face.**`, `com.google.mlkit.vision.common.**`, `com.google.android.odml.**`, 번들 protobuf `com.google.android.gms.internal.mlkit_vision_face_bundled.**`, `com.google.mlkit.common.sdkinternal.**` + AAR 동봉 컨슈머 규칙(네이티브 메서드·`zzuw` 필드·`ComponentRegistrar`).
  - Coil 2.7: `ImageLoaderFactory` 구현만 유지. Kotlin coroutines·OkHttp 4.12·Compose·play-services·ExifInterface·org.json 은 라이브러리 동봉(컨슈머) 규칙으로 충분해 추가 keep 없음.
  - ML Kit 번들 오프라인 유지 확인: `lib/arm64-v8a/libface_detector_v2_jni.so`·`assets/models_bundled/*`(tflite·emd·pb 16종) 그대로, `FaceRegistrar`·`ThickFaceDetectorCreator`·`MlKitContext`·매니페스트 컴포넌트 이름 유지(mapping.txt 확인).
  - `packaging.resources.excludes += "okhttp3/internal/publicsuffix/*"` — 네트워크 권한 0개라 쓰이지 않는 접미사 목록 41.5KB 제거. Coil 기본 ImageLoader 가 OkHttp 컴포넌트를 등록하므로 `okhttp3` 의존성은 빼지 않았고 미사용 내부는 R8 이 제거했습니다.
  - 크래시 스택 복원용 매핑: `app/build/outputs/mapping/release/mapping.txt`.

### 2. 🧹 죽은 코드 삭제 + 남김/정리 판정 단일화
- 삭제: `keptCustomized` 메모리 변수(쓰기만 하고 읽기 0회 — SessionStore 형식 호환 필드 `PersistedSession.keptCustomized` 는 유지하고 항상 false 기록), `GroupComputation.keptIds`(계산만 하고 미사용 → regroup 마다 Set 구성 낭비 제거, `computeGroups` 의 `favorites`·`reviewedKeep` 파라미터도 제거), 구 v1.8.4 함수 `ReviewHistoryRules.keptAfterRegroup()`·`KeptResult`·`withReviewedKeep()`·`MissingDirectRules.preservedKeptIds()`.
- 판정 단일화: `MemoryRecommendation.isKept()` / `keptCount()` / `deleteCandidateCount()` / `deleteCandidates()` / `isAllDelete()` 한 기준으로 UI 13곳 교체(배지·개수·문구·삭제 후보·최종 검토). 중복이던 `ReviewHistoryRules.isGroupAllDropped()`·`cleanupCandidateIds()`·`cleanupCandidateCount()` 제거(같은 기준으로 위임 → 제거).
- `SelfCheck` 63·65 테스트는 v1.8.5 단일 경로(`keptAfterRegroupV2`)로 같은 시나리오(복원 대기·캐시 재확인·직접 남김·새 추천·구버전 kept 보존·v1.8.4 누락 재현)를 검증하도록 옮겼고, 판정 단일화 검증(72) 추가 → **72항목 PASS**.
- 파일 밖에서 안 쓰던 공개 헬퍼 15개(`Growth.ageMonths/ageDays`, `Timeline.monthLabel`, `MissingGridRules.captionWidthDp/overlayCoverageRatio`, `PlaceLabeler.round5/nearest`, `OutingSessions.dayPartWord/titleOf`, `JpgOptimizeRules.isSupportedImage/matchesFilter`, `PhotoSessions.placeLabelOf`, `StorageCleanup.isOlderThan`, `PhotoGrouping.sameOrientation`, `YearAlbumExporter.relativePathFor`)를 `private`로 좁혔습니다.

### 3. 🧩 UI 중복 통합 · 파일 분리 (`ui/`)
- 바텀시트/전체화면 시트 뼈대 5중 복사 → `SheetScaffold`(SheetScaffold.kt) 하나로 통합: `AutoCullSheet` · `JpgOptimizeSheet` · `MissingPhotoViewer`(MissingTabScreen) · `DeleteReviewDialog` · `TrashDialog`. (compact: Dialog+24dp Surface+14dp Column / fullScreen: Dialog+fillMaxSize Surface+safeDrawingPadding)
- `⚖ 나란히 비교 / 🔓 그룹 풀기` 2중 복사 → `CompareActionsRow` 로 통합(`OutingSessionFooter`·`GroupCard`).
- `PhotoCleanerApp.kt` 8,145줄(컴포저블 64개)을 역할별로 순수 이동:
  - `PhotoCleanerApp.kt` 1,440줄 — 메인 셸·권한 화면·홈·상단바·하단바·폴더 제외 다이얼로그
  - `MemoryTabScreen.kt` 2,431줄 — 추억 추천 탭(섹션·나들이 세션 카드·그룹 카드·성장 프로필·정리 뷰·스캔/요약 카드)
  - `PhotoCards.kt` 675줄 — 사진 타일/카드(추천 카드·메모리 타일·타임라인 셀·즐겨찾기 타일·픽 타일·나란히 타일)
  - `PhotoSheets.kt` 438줄 — 삭제 전 최종 검토 시트·휴지통 복원 시트
  - `PhotoDialogs.kt` 1,757줄 — 비교·타임라인 미리보기·스와이프 검토·500장 앨범·연도 추가·취향·프로필·자가 점검 다이얼로그
  - `TimelineTabScreen.kt` 1,213줄 — 타임라인·달력·즐겨찾기 탭
  - `CommonUi.kt` 468줄 — 공용 소형 UI(포맷터·필·토글·탭 전환·줌 사진·대시보드 바)
  - `SheetScaffold.kt` 73줄 — 시트 공통 뼈대
- 동작·UI 텍스트·상태 흐름 변경 없음(순수 이동 + 통합 · 패키지 `com.bestphoto.cleaner.ui` 공유).

### 4. 검증
- `versionCode=18` `versionName=1.8.6`, 패키지 `com.bestphoto.cleaner`, 서명 SHA-256 `c5cb25c8…76f8d4`(v1.8.5와 동일 · 덮어쓰기 업데이트), `INTERNET`·`ACCESS_NETWORK_STATE` **0개**, `allowBackup="false"`, APK **15,018,726 bytes**, SHA-256 `8fd016e2…628f38c7`.
- SelfCheck **72/72 PASS**(v1.8.5 71항목 + v1.8.6 판정 단일화 1항목).
- ⚠ 실기기(Galaxy S23 FE) 설치 후 R8 빌드 1회 확인 필요: 얼굴 감지(추천 분석)·EXIF 정방향·Coil 썸네일·JPG 최적화·30일 휴지통·🧪 자가 점검. 문제가 생기면 `mapping.txt` 로 스택을 복원해 `proguard-rules.pro` 에 규칙을 보태면 됩니다.
- `apk-latest` 릴리스 자산: `app-debug.apk`(v1.8.6) + 기존 `dopamine-detox-*.apk` 5개 유지 = 6개.

---

## 🛡 v1.8.5 업데이트 (추천 사진이 정리 대상에 포함되던 선정 버그 근본 수정 + 문구·줄바꿈)

### 제보 (2026-12-30 09:03 캡처)
- 화면: `🎈 나들이 세션 · 사진 8장` 옆 배지 **`💛 추천 0장 · 정리 후보 8장`** 인데, 안내 문구는 **`💛 추천 컷 3장만 남기고 나머지 5장을 정리 후보로 골랐어요.`** — 서로 모순.
- 사진 카드에 **`💛 추억 추천`** 배지와 **`정리 대상`** 빨간 배지가 동시에 표시 → 추천 컷이 정리 대상으로 잡힘. 하단 `🧐 정리할 3723장 최종 검토 · 1…` 처럼 정리 후보가 폭증.
- 유저 말: "왜 추천사진도 정리대상에 포함되지 ~?" · "사진 선정에 오류 없게 다시 해".

### 근본 원인
1. **`regroup`이 추천 컷을 버렸다** — `ReviewHistoryRules.keptAfterRegroup()`이 `pendingRestoreKept != null` 또는 `keptCustomized`/`analysisDoneBefore == true`이면 `defaultKeptIds`(= 새 추천 컷)를 **통째로 버리고** 기존 `keptIds`만 돌려줬습니다. 캐시 재확인·필터 전환·새 사진 추가·그룹 재편성·v1.8.4 덮어쓰기 직후처럼 `keptIds`에 없던 그룹(또는 비어 버린 그룹)의 추천 컷이 전부 `정리 대상`으로 빠졌습니다(App 4,052~4,071줄 판정 · View 1,232~1,248줄 계산).
2. **`picksOnly` 판정이 반대 방향만 봤다** — `PhotoCleanerApp.kt:4052`가 `candidates.none { 남김 }`만 확인해, 추천 컷이 남김에 **하나도 없어도** `'추천만 남김'` 칩이 선택된 것으로 보이고 `'💛 추천 컷 3장만 남기고…'` 문구가 떴습니다. 배지·문구·선택 상태가 서로 다른 기준을 쓰고 있었습니다.
3. **레이아웃** — 나들이 세션 제목과 우측 배지가 한 `Row`에 있어 360dp·큰 글꼴에서 제목이 3줄로 꺾였고(캡처), 하단 CTA는 `maxLines = 1`에 `formatBytes` 원문(`1.2 GB`)을 붙여 `1...`로 잘렸습니다.
4. **선정 안전성** — `OutingPicker`가 `score`가 NaN인 후보를 그대로 정렬·선정에 넣었고(정렬 규칙 위반 가능), `PhotoScoring.score()`는 합계 NaN을 `coerceIn`으로 막지 못했습니다(예전 `memorableScore`·`outingPickScore`는 clamp01로 방어).

### 1. 🛡 선정 불변식 — 추천 컷은 절대 자동으로 정리 대상이 되지 않는다 (`ReviewHistoryRules.kt` · `PhotoCleanerViewModel.kt`)
- 신규 `ReviewHistoryRules.keptAfterRegroupV2()` — regroup의 남김 계산을 **추천 컷 기준**으로 다시 설계했습니다.
  - ⭐ 즐겨찾기, 🛡 검토 완료 남김(`reviewedKeepIds`), **모든 그룹의 💛 추천 컷**(`GroupPicks.pickIds`)을 합집합으로 보호. 그룹 전체 사진(`photoIds`)에 실제로 속한 추천 컷만 인정합니다.
  - `explicitDropIds`(유저가 명시적으로 '정리 대상'으로 둔 사진)에 있는 추천 컷만 제외 → **유저 의도는 100% 보존**.
  - `regroup`은 `computeGroups`가 만든 그룹에서 추천 컷을 모아 이 규칙으로 kept를 계산합니다. 그룹이 새로 생기거나 추천이 바뀌어도, 캐시를 다시 확인해도, v1.8.4에서 오염된 `photo_session.json`을 들고 덮어쓰기 업데이트해도 **별도 초기화 없이 추천 컷이 자동 복구**됩니다.
- `explicitDropIds` 기록 지점: `toggleKeep(false)`·스와이프 정리·`keepOnly`(그룹 내 나머지)·`keepPicks`(추천·즐겨찾기 외). 해제 지점: 남김/즐겨찾기/보관/스와이프 되돌리기·`keepAllInGroup`.
- 모드·강도·추천 수·장르 변경(`resetCustomKeptForRegroup`)과 `releaseReviewedKeeps()`는 `explicitDropIds`를 비우고 새 추천으로 다시 계산합니다(재추천 정합성).
- `loadGallery`·`resetForFilter`의 `pendingRestoreKept`(오염된 keptIds 복원) 경로를 없애고, 대신 결과 화면에 **`🛡 추천 사진 N장 자동 보호 복구 — 추천 컷이 정리 대상에서 빠졌어요.`** 한 줄(SummaryCard)로 복구 장수를 알려 줍니다(팝업 없음).
- 하위 호환: v1.8.3 이하 세션(v<6)은 `keptIds`를 `reviewedKeepIds`로 합쳐 보존하고, v1.8.4(v6) 파일은 이미 있는 `reviewedKeepIds`를 기준으로 다시 계산합니다. `SessionStore` 형식 v6 유지 + `explicitDropIds` 선택 필드 추가(없으면 빈 목록 → 자동 복구).

### 2. 🛡 문구·배지 판정 일치 (`MemoryRecommendation.kt` · `PhotoCleanerApp.kt`)
- 신규 `MemoryRecommendation.isRecommendedOnly()` — **추천 컷 전부가 실제 남김이고, 추천이 아닌 사진은 하나도 남김이 아닐 때만** true. 나들이 세션 `picksOnly`가 이 판정을 씁니다. 추천 0장 상태에서 `'추천만 남김'` 선택·`'추천 컷 3장만 남기고…'` 문구가 나오는 경로를 원천 차단.
- 신규 `ReviewHistoryRules.isGroupAllDropped()` / `MemoryRecommendation.isAllDelete()` — 그룹 사진이 모두 정리 대상이면 배지를 **`⚠ 모두 정리 대상 · 남긴 사진 0장`**(빨간색)으로, 안내 문구를 **`⚠ 이 세션은 사진 N장이 모두 정리 대상이에요… '💛 추천만 남김'을 눌러 주세요.`** 로 바꿔 솔직하게 알립니다('직접 고르는 중'으로 얼버무리지 않음). 일반 그룹 카드도 같은 규칙(배지 `⚠ 0장 남김 · N장 정리`).

### 3. 📱 모바일 레이아웃·가독성 (Galaxy S23 FE 360dp · 큰 글꼴 1.3x)
- 나들이 세션 헤더를 `Row(제목+배지)` → **`Column(제목 → 배지 → 칩)`** 으로 바꿔 제목이 3줄로 꺾이지 않게 했습니다(제목 `maxLines = 2`, 배지 `maxLines = 2`).
- 하단 `🧐 정리할 N장 최종 검토 · X.X GB` — `maxLines = 2`·가운데 정렬·`contentPadding` 12/8dp로 `1...` 처럼 끝이 잘리지 않게 했습니다(52dp 최소 높이 유지).
- 추천 카드 하단(`✓ 남길 사진` + `사진을 누르면 크게 비교`)은 남는 폭 안에서 2줄 줄바꿈(`weight(1f)`·`textAlign = End`)으로 겹침을 막았습니다.

### 4. 🛡 선정 자체의 안전성 (`OutingPicker.kt` · `PhotoScoring.kt`)
- `OutingPicker`: NaN·무한대 점수를 0점으로 다루고, 동점이면 원래 순서, NaN 감점 배율은 1.0으로 대체. 감점은 `0..MAX_PENALTY`로 제한.
- `PhotoScoring.score()`: 합계 NaN을 `clamp01`로 0 처리(0~100 보장). 흐림·눈 감음·얼굴 잘림 감점과 `최적화_JPG` 변환본 제외는 그대로.
- 최종 검토·정리 후보는 `keptIds`·`favoriteIds`·변환본을 0건 누수로 재확인(자가 점검 69).

### 5. 검증
- `versionCode=17` `versionName=1.8.5`, 서명 SHA-256 `c5cb25c8…76f8d4` 동일(같은 키 · 덮어쓰기 업데이트), `INTERNET`·`ACCESS_NETWORK_STATE` 0개, `allowBackup="false"`, APK 25,028,554 bytes.
- 자가 점검 **71항목**(신규 64~71): v1.8.4 오염 세션 자동 복구, 새 그룹·추천 변경 regroup 보호, `picksOnly` 모순 문구 차단, 명시적 해제·그룹 선택 의도 보존(해제 1장/모두·이 사진만·추천만·모두 남김), 모드·추천 수 변경 정합성, 최종 검토 누수 0, `OutingPicker`/`PhotoScoring` NaN·동점·감점 안전성, `SessionStore` `explicitDropIds` 왕복·v1.8.4 파일 하위 호환.

---

## ♻️🛡 v1.8.4 업데이트 (JPG 원본 휴지통 설정·사후 정리 + 과거 사진 재편입 버그 수정)

### 원인
- `trashOriginals` 기본값이 `false`(원본 유지)이고 저장되지 않아, 시트를 열 때마다 원본 유지로 돌아갔어요. 완료 화면에 원본을 사후에 휴지통으로 보내는 버튼도 없었고, 이미 변환본과 원본이 공존해 용량이 늘어난 기기에서 원본만 찾아 정리하는 기능도 없었습니다.
- `Pictures/최적화_JPG/*_opt.jpg`가 `batchCandidates`에서만 빠지고 `computeGroups`·`MissingPhotos`에서는 빠지지 않아, `DATE_TAKEN`을 그대로 복사한 변환본이 원본과 같은 날짜·나들이·중복 그룹에 섞였습니다.
- `finishDelete`·`finishJpgTrash`가 남은 형제를 보호 집합에 남기지 않고, `regroup`이 `groupIds` 안의 사진만 복원했으며 `resetForFilter`·`resetCustomKeptForRegroup`이 `keptIds`를 비웠습니다. 그래서 앱을 다시 열어 캐시를 재확인하면 이미 정리·남김을 마친 과거 사진이 다시 정리 후보로 잡혔습니다.

### 1. ♻️ JPG 원본 휴지통 설정 기억 · 사후 정리 (`SessionStore` v6 · `PhotoCleanerViewModel` · `JpgOptimizeSheet`)
- `♻️ JPG 변환 후 원본을 30일 휴지통으로 보내기 (기억됨)` 스위치 — **API 30+ 기본 ON**, API 29 이하 기본 OFF(영구 삭제 위험 방지), 마지막으로 고른 값을 `SessionStore` v6에 저장(v1~v5 하위 호환).
- 안전 가드 유지: **변환 성공 + 3% 이상 작아진 사진만** OS `MediaStore.createTrashRequest(..., true)` 확인창에 올립니다. 실패·건너뜀 원본은 절대 넣지 않아요.
- 완료 화면에 `♻️ 변환된 원본 N장 지금 휴지통으로 보내기` 사후 버튼 — 원본 유지로 돌렸거나 OS 확인창을 취소·실패했을 때 다시 보낼 수 있어요.
- 🔎 `이미 최적화된 원본 찾아 휴지통 (N장 · X MB)` — `최적화_JPG`의 `*_opt.jpg`·`*_opt_2.jpg`와 다른 폴더 원본을 정규화 stem + 촬영 시각 2초 이내(없으면 원본이 더 클 때만)로 짝지어 **확인 목록**(썸네일·파일명·원본→최적화 용량·선택 해제)을 보여 주고, 유저가 확인한 원본만 OS 30일 휴지통으로 보냅니다. 자동 삭제 없음.
- 솔직한 안내: `30일 휴지통으로 옮겨야 중복이 사라지며, 휴지통 안 파일은 30일 뒤 자동 삭제됩니다. 지금 바로 용량을 비우려면 삼성 갤러리 → ≡ → 휴지통 → 비우기를 눌러 주세요.`
- 변환본(`최적화_JPG`)은 `allPhotos`에는 남기고, `computeGroups`(나들이·중복 정리 그룹)·`MissingPhotos` 정리 대상 풀에서는 자동 제외합니다.

### 2. 🛡 캐시 재확인 때 과거 사진이 다시 정리 대상으로 잡히는 문제 근본 수정 (`ReviewHistoryRules` · `SessionStore` v6 · `PhotoCleanerViewModel` · `PhotoCleanerApp`)
- `reviewedKeepIds`(SessionStore v6) — 검토를 마친 남김 사진을 저장해 `computeGroups`에서 항상 kept로 보호합니다.
- `finishDelete`: 삭제된 사진이 속했던 그룹의 **살아남은 형제 사진**을 자동으로 `keptIds` + `reviewedKeepIds`에 추가하고 `keptCustomized = true`로 저장 뒤 `regroup()`.
- `finishJpgTrash`: 기존 `keptIds`·`reviewedKeepIds`를 보존.
- 남김으로 바꾸면(`toggleKeep`·`keepOnly`·`keepAllInGroup`·`keepPicks`·`toggleFavorite`·`keepTimelineMany`·`keepMissingMany`·스와이프) `reviewedKeepIds`에 반영, 유저가 직접 남김을 해제하면 그 사진만 `reviewedKeepIds`에서 제거.
- `regroup`: 복원 기준을 그룹 안 → `allPhotos`의 모든 유효 id로 넓히고, `analysisDone == true` & `keptCustomized == false`여도 저장된 `keptIds`·`reviewedKeepIds`를 보존합니다. `resetForFilter`는 `keptIds`·`reviewedKeepIds`를 지우지 않고, `resetCustomKeptForRegroup`(모드·강도·추천 수·장르 변경)은 미검토 사진만 새로 추천하고 `favoriteIds` + `reviewedKeepIds`는 항상 보호합니다.
- 이미 검토를 마친 사진만 남은 과거 그룹은 정리 후보 0장(`🙆 모두 남김`)으로 처리되어 '정리 대상' 카운트에서 빠집니다.
- 결과 화면에 `🛡 과거 보호 N장` 표시 + `🛡 과거 보호 해제(전체 다시 보기)` 버튼(2단계 확인) — 유저가 원할 때만 해제합니다.

### 3. 검증
- `versionCode=16` `versionName=1.8.4`, 서명 SHA-256 `c5cb25c8…76f8d4` 동일(같은 키 · 덮어쓰기 업데이트), `INTERNET`·`ACCESS_NETWORK_STATE` 0개, `allowBackup="false"`.
- 자가 점검 **63항목**(신규 60~63): JPG 원본 휴지통 기본값·기억(SessionStore v6 왕복·v1~v5 하위 호환)·사후 정리 대상·안내 문구, 변환본 정리 풀 제외, 이미 최적화된 원본 매칭 정확도, 생존 형제 보호·regroup 보존·과거 보호 그룹 정리 후보 0장·직접 남김 해제.

---

## 📦⚡ v1.8.3 업데이트 (빠진 사진 바로 정리 + 패스트 스크롤 길게 누르기)

### 원인 — 왜 `정리`/`남김`을 누르면 화면이 움직였나
- `FastScroller.kt`가 목록 오른쪽 **36dp** 폭을 `fillMaxHeight()`로 덮고(목록보다 나중에 그려져 터치를 먼저 받음), `awaitFirstDown` 직후 **`onJump(start)` + `down.consume()`**을 실행했습니다. 그래서 그 띠 안에 있던 추천 타일의 `정리` / `✓ 남김` 버튼(`MemoryPhotoTile`의 `KeepStatePill`, 하단 오른쪽), 타임라인·달력·즐겨찾기의 `✓` 토글(3·4열 상단 오른쪽), 빠진 사진 체크 원을 누르면 버튼 클릭 대신 목록이 그 위치로 점프해 화면이 움직였습니다.
- 빠진 사진을 정리하려면 `📌 정리 대상에 포함`(수동 정리 큐)에 담은 뒤에야 `🧐 정리 포함 N장 검토`로 갈 수 있었고, 🚫 제외 폴더 사진은 `missingSelectedPhotos`·`startDeleteIds` 필터 때문에 선택·삭제가 아예 막혀 있었습니다.

### 1. 📦 빠진 사진 바로 정리·남김 (`MissingTabScreen.kt` · `MissingPhotos.kt` · `PhotoCleanerViewModel.kt`)
- **목록 타일**: 사진 정사각형 **아래** 32dp 버튼 줄에 `🗑 정리` / `🙆 남김` — 사진 위에 겹치지 않아 v1.8.1의 '사진 85% 노출' 규칙 유지. `🙆 남김`을 누르면 `✓ 남김`으로 바뀌고 캡션에 `🙆`가 붙습니다. 4열 좁은 타일에서는 `정리`/`남김` 글자만.
- **전체 화면 뷰어**: 하단에 빨간 `🗑 이 사진 정리` 버튼 추가(⭐ 즐겨찾기는 보호 중이라 버튼 숨김).
- **다중 선택 바**: 주 버튼을 `🗑 선택한 N장 정리 · 용량`으로 바꿔 최종 검토 시트로 바로 연결. 🚫 제외 폴더 사진이 섞이면 안내 문구를 띄웁니다.
- **안전장치 그대로**: `🧐 삭제 전 최종 검토` 시트 → OS `MediaStore.createTrashRequest(..., true)` 30일 휴지통 → `♻️ 휴지통 복원`. ⭐ 즐겨찾기는 직접 정리 대상에서 제외.
- **제외 폴더 사진도 직접 정리 가능**: 빠진 사진 탭에서 사용자가 직접 고른 경우엔 `startDeleteIds(MISSING)`가 그 사진만 휴지통으로 옮기고 **폴더 제외 설정(`excludedBuckets`)은 그대로 유지**합니다. 리뷰 시트·선택 바에 `🚫 제외 폴더 사진 N장 — 지금 고른 사진만 옮기고 폴더 제외 설정은 그대로 유지돼요` 안내.
- **즉시 일관성**: 삭제 시 `finishDelete`가 사진·특징 캐시·선택·수동 큐를 정리하고 `regroup()`; `regroup()`이 이제 그룹 밖 사진(빠진 사진·제외 폴더)의 `남김`(`keptIds`)도 유지합니다(`MissingDirectRules.preservedKeptIds`).

### 2. ⚡ 패스트 스크롤 길게 누르기 가드 (`FastScroller.kt` · `FastScrollMath.kt` · 사용처 여백)
- **380ms 길게 누르기**: 손가락이 터치 슬롭 안에서 380ms 머물러야 활성화(`FastScrollMath.LONG_PRESS_MS`). 짧게 탭하거나 옆으로 살짝 밀면 아무것도 소비하지 않고 끝납니다.
- **활성화 피드백**: 햅틱 `HapticFeedbackType.LongPress` + 손잡이 7dp→11dp·진한 색·흰 테두리 + 말풍선 `길게 누르기 활성화 — 위아래로 끌어 이동` + 날짜·위치 라벨.
- **히트 띠 36dp → 14dp**: 목록 오른쪽 가장자리 14dp만 터치를 받고(시각 요소는 터치 없는 별도 레이어), 목록·그리드 오른쪽 여백을 16dp로 늘려 `정리`/`남김`·`✓` 토글·체크 원이 띠 밖(가장자리에서 16dp 이상 안쪽)에 있습니다. 타임라인 길게 눌러 드래그 선택의 제외 폭도 40dp → 14dp로 일치.
- 좌우 스와이프(`HorizontalPager` 뷰어·비교, `SwipeReviewDialog` 카드 드래그)는 버튼 영역 밖에서만 동작해 충돌 없음(코드 확인).

### 3. 검증
- `versionCode=15` `versionName=1.8.3`, 서명 인증서 SHA-256 `c5cb25c8…76f8d4` 동일(같은 키 · 덮어쓰기 업데이트), `INTERNET`·`ACCESS_NETWORK_STATE` 0개, `allowBackup="false"`, 개인정보 0건.
- 자가 점검 **59항목**(신규 58~59): 패스트 스크롤 길게 누르기 380ms·가장자리 14dp 히트 띠·버튼 여백(예전 36dp 띠 안에 있던 3곳이 이제 띠 밖), 빠진 사진 바로 정리·남김 규칙(제외 폴더 포함·즐겨찾기 보호·폴더 설정 유지·상태 일관성·360dp 4열 버튼 폭).
- `apk-latest` 릴리스 제목·본문을 v1.8.3으로 동기화(이전 `v1.8.0` 표기 불일치 해소), `app-debug.apk`만 교체(도파민 회복 APK 5개 유지).

---

## 🗜 v1.8.2 업데이트 (JPG 용량 최적화 — 해상도는 크게 변하지 않고 가볍게 변환)

### 1. 두 가지 진입·선택 방식
- **① 선택한 사진만 변환** — `📦 빠진 사진` 선택 바 · `MissingPhotoViewer` 전체 화면 뷰어 · `✨ 추천 / 정리 보기` · `📅 달력`·`🕒 타임라인` 선택 바 · `⭐ 즐겨찾기` 헤더의 **`🗜 JPG 최적화`** 버튼으로 시트를 바로 엽니다.
- **② 대용량 일괄 추천 변환** — 상단 대시보드 `🗜 용량 줄이기` · `✨ 추천` 도구함 `🗜 용량 줄이기 (JPG 최적화)` · `정리 보기(🖼️ 스크린샷 / 📦 대용량)` 카드에서 열고, 조건 필터 **`3MB+` / `5MB+` / `PNG·HEIC만` / `전체 대상`** 으로 후보를 모아 다중 선택·후보 전체 선택 후 한 번에 변환합니다. **⭐ 즐겨찾기 보호 토글(기본 ON)** · 🚫 제외 폴더 · 이미 변환한 `최적화_JPG` 폴더 사진은 후보에서 빠집니다.

### 2. 화질·해상도 프리셋 3종 (사용자가 직접 선택) — `JpgOptimizeRules.kt`
- **해상도 그대로 · 화질 85% (기본 추천)** — 눈으로 구분 거의 안 되고 보통 40~70% 절감
- **해상도 그대로 · 화질 90% (초고화질 유지)**
- **긴 변 최대 2560px · 화질 82% (더 가볍게)**

### 3. 원본 처리 방식 (사용자가 직접 선택)
- **🛡️ 원본 유지 · 변환본 새로 저장 (기본)** — `Pictures/최적화_JPG/`에 새 JPG로 저장하고 원본은 전혀 건드리지 않습니다.
- **♻️ 원본을 OS 30일 휴지통으로 이동** — **실제로 변환에 성공하고 용량이 더 작아진 사진만** 모아 `MediaStore.createTrashRequest(..., true)` OS 확인창을 띄웁니다. 변환 실패·건너뜀 사진은 절대 휴지통에 넣지 않으며, 기존 v1.5.0 `♻️ 휴지통 복원`과 호환됩니다.

### 4. 안전·품질 가드 — `JpgOptimizer.kt` · `JpgOptimizeSheet.kt`
- **3% 절감 가드**: 압축 결과가 원본의 97% 미만(`newBytes * 100 < originalBytes * 97`)일 때만 새 파일을 저장하고, 아니면 **`이미 최적화됨(건너뜀)`** 처리합니다.
- **EXIF 정방향 보존**: `androidx.exifinterface.media.ExifInterface`로 원본 방향값을 풀어 정방향으로 디코딩(API 28+ `ImageDecoder` 자동 회전 / API 26~27 Matrix 회전·반전)하고 저장본은 `ORIENTATION_NORMAL` — 90도 돌아감 버그 방지. `DATETIME_ORIGINAL`·`DATETIME`·GPS 좌표(`ACCESS_MEDIA_LOCATION` 호환)·`MAKE`/`MODEL`·`SUBSEC_TIME`·노출/조리개/ISO/렌즈 등 메타데이터를 최대한 복사합니다.
- **MediaStore 날짜 보존**: `DATE_TAKEN`을 원본 값으로 넣어 타임라인 순서가 섞이지 않습니다.
- **OOM 방지**: 한 장씩 순차 처리 + 완료 즉시 `bitmap.recycle()`, 큰 사진은 `inSampleSize`·`setTargetSize`·32MP 상한(`safeTargetSize`)으로 안전하게 디코딩(1억 화소 사진도 32MP 이하로 제한).
- **진행률·취소·리포트**: 진행 중 `N / M장 · 현재 절감 X MB` + `⏹ 중단`, 완료 시 `변환 완료 N장 · 건너뜀 M장 · 실패 K장 · 총 절감 X.XX GB (YY%)` 요약과 사진별 결과.
- **중복 파일명 방지**: `원본명_opt.jpg` → 이미 있으면 `_opt_2.jpg`, `_opt_3.jpg`… 로 번호를 올립니다.
- 큰 글꼴(≥1.15) 배율에서도 버튼·칩·문구가 잘리지 않도록 `FlowRow`·`maxLines=2`로 배치합니다.

### 5. 검증
- `versionCode=14` `versionName=1.8.2`, 서명 인증서 SHA-256 `c5cb25c8…76f8d4` 동일(같은 키 · 덮어쓰기 업데이트), `INTERNET`·`ACCESS_NETWORK_STATE` 권한 0개, `allowBackup="false"`, 개인정보 0건.
- 자가 점검 **57항목**(신규 55~57): 프리셋 3종·긴 변 스케일·OOM 안전 디코딩(108MP 32MP 상한), 3% 절감 가드 경계(970,000 불가 / 969,999 가능)·완료 리포트 문구, EXIF 정방향 회전·반전·가로세로 교환 계산·원본 휴지통 필터(실패·건너뜀 제외)·중복 파일명·일괄 후보 필터.

---

## 🔧 v1.8.1 업데이트 (빠진 사진 썸네일·크게 보기 수정)

### 원인 (v1.8.0 스크린샷 회귀)
- `MissingTabScreen.kt`가 `LazyVerticalGrid(GridCells.Fixed(3))` 안에 `items(shown.chunked(3))`로 **3장 `Row`를 또 넣는 이중 중첩** → 3×3 = **9열**, 타일이 ~33dp로 쪼그라들었습니다.
- 그 33dp 타일 위에 `softWrap=false` 배지(사유·`＋ 선택`·용량·`✅ 정리 포함`, 9sp + 패딩 + 999dp 둥근 모서리)를 `Box`로 겹쳐 놓아, 배지가 타일보다 커진 채 `clip()`에 잘려 **사진 중앙을 회색 원형 블롭(숫자 `3.`만 보임)으로 덮었습니다**.
- `보이는 N장 · 용량` 문구가 `width(132.dp)` 고정 폭이라 `5.83`(GB)에서 잘렸고, 사유 칩 행이 가로 스크롤이라 큰 글꼴에서 오른쪽 칩이 잘려 보였습니다.
- 같은 이중 중첩이 **⭐ 즐겨찾기 탭**(`FavoritesScreen`)에도 있어 함께 수정했습니다. (`GridCells.Adaptive`는 앱 전체에 없음 — grep 확인)

### 수정
1. **📦 빠진 사진 그리드 (`MissingTabScreen.kt` · `MissingGridRules.kt`)**
   - 단일 단계 그리드(사진 1장 = 그리드 아이템 1개), **기본 3열** + 상단 **`2열 / 3열 / 4열` 보기 전환 칩**.
   - 타일은 정사각형·라운드 9dp. 사진 위에는 **우상단 24dp 체크 원**(터치 영역 34dp, 길게 누르기도 선택 토글)과 **하단 얇은 캡션**(사유 아이콘 + 용량, 예: `🖼 3.2 MB`)만. 글자 크기는 dp 고정(`toSp`)이라 큰 글꼴 배율에서도 배지가 커지지 않습니다(393dp 화면 기준 사진 노출 2열 96% · 3열 92% · 4열 86% ≥ 85%).
   - **사진 탭 = 전체 화면 크게 보기 뷰어**: 좌우 스와이프(이전/다음) · 두 번 탭 확대 / **핀치 줌(1x~5x)·확대 중 드래그 이동** · 파일명·촬영일·용량·해상도·폴더·빠진 사유 표시 · **`◀ 이전` / `다음 ▶`** · **`📌 정리 대상에 포함`(포함 시 `빼기`) · `⭐ 즐겨찾기` · `🙆 보관(남김)` · `🔓 '폴더' 제외 해제`** 버튼.
   - 필터 칩·보기 칩은 **`FlowRow`**로 줄바꿈, `보이는 사진 전체 선택`은 전체 폭 버튼 + 요약 `보이는 1,753장 · 5.83 GB`는 전체 폭 문구로 바꿔 큰 글꼴에서도 잘리지 않습니다(천 단위 쉼표 포함).
   - 오른쪽 패스트 스크롤 말풍선은 사진 1장 단위 아이템 인덱스에 맞춰 촬영 날짜를 표시합니다.
2. **⭐ 즐겨찾기 탭**: `gridItems(favorites.chunked(columns))` 이중 중첩 → `gridItems(favorites)` 단일 단계로 수정(키 `fr-{id}` 유지).
3. **상단 앱바 (`CompactTopBar`)**: 큰 글꼴 배율(≥1.15)에서 제목이 `베스트 ...`로 잘리지 않게 **제목·♻️ / 🧪·🔄·📷 사진만 두 줄**로 나눠 배치. 탭 스위처 라벨은 두 줄 허용.
4. **자가 점검 54항목** (신규 53~54): 그리드 열 옵션·타일 크기·사진 노출률(≥85%)·요약 문구, 뷰어 시작 페이지·이전/다음 경계·카운터·앱바 2줄 기준.
5. **검증**: `versionCode=13` `versionName=1.8.1`, 서명 인증서 SHA-256 `c5cb25c8…76f8d4` 동일(덮어쓰기 업데이트), `INTERNET`·`ACCESS_NETWORK_STATE` 권한 0개, `allowBackup=false`, 자가 점검 `TOTAL=54 FAILED=0`.

---

## ⚡ v1.8.0 업데이트 (패스트 스크롤 · 빠진 사진 모아보기 · 동영상 정리)

### 1. ⚡ 오른쪽 패스트 스크롤바 (`FastScroller.kt` · `FastScrollMath.kt`)
- ✨ 추천(정리 보기 포함) · 📅 달력 · 🕒 타임라인 · ⭐ 즐겨찾기 · 📦 빠진 사진 · 🎬 동영상 — 스크롤이 긴 모든 목록의 오른쪽 가장자리에 터치·드래그로 바로 위·아래 이동하는 패스트 스크롤바를 추가했습니다.
- 터치 영역 36dp, 손잡이 최소 길이 44dp(목록이 길수록 짧아지되 손에 잡히는 크기 유지). **목록이 한 화면보다 길 때만** 나타납니다.
- 끄는 동안 손잡이 옆 말풍선에 현재 위치의 **날짜/월·세션 제목**(예: `2026년 12월`, `📍 익산시 부근 · 10:15~12:20 (84장)`)과 **`34 / 120`** 위치를 함께 띄웁니다.
- 타임라인 그리드의 길게 눌러 드래그 다중 선택은 오른쪽 40dp 스크롤바 영역을 건드리지 않도록 분리했고, 기존 월 점프 칩·큰 글꼴 배율과 충돌하지 않게 배치했습니다.

### 2. 📦 `빠진 사진` 탭 (`MissingPhotos.kt` · `MissingTabScreen.kt`)
- 추천(정리 대상) 그룹에 들어가지 못한 사진을 따로 모아 보여 줍니다. 사유 배지·필터 칩: **⏳ 분석 전 / 🚫 제외 폴더 / 🔓 그룹 풀기 / 🖼 단독·유사 없음**(단독 촬영, 4장 미만 나들이 세션 등).
- 🚫 제외 폴더 사진은 `🔓 '폴더명' 제외 풀기` 칩으로 그 자리에서 제외를 풀 수 있고, 폴더 제외를 풀기 전에는 정리 대상에 넣지 않습니다(영구 제외 보호 유지).
- 사진을 탭해 고르면 아래 선택 바에서 **⭐ 즐겨찾기 · 🙆 보관(남김) · 📌 정리 대상에 포함 · 🧐 최종 검토 후 정리**.
- **📌 정리 대상에 포함**은 수동 정리 큐(세션 v5 `manualQueueIds`)에 담아 두고, `🧐 정리 포함 N장 검토` 버튼으로 한 번에 `🧐 삭제 전 최종 검토` → OS 30일 휴지통으로 보냅니다. ⭐ 즐겨찾기는 항상 보호, 자동 삭제 없음.

### 3. 🎬 `동영상` 탭 (`VideoCleanup.kt` · `VideoTabScreen.kt` · `GalleryRepository.loadAllVideos`)
- `MediaStore.Video`를 기기 안에서만 읽습니다(Android 13+ `READ_MEDIA_VIDEO`, Android 12 이하 `READ_EXTERNAL_STORAGE`, **인터넷 권한 0개 유지**). 전용 권한을 허용하지 않아도 사진 정리는 그대로 동작합니다.
- 카드에 256px 썸네일(`ContentResolver.loadThumbnail`, 8MB LRU 캐시) · **재생 시간 `MM:SS`** · **용량** · 촬영 날짜 · 📁 폴더명을 표시합니다.
- 정렬 **용량 큰 순 / 최신 순 / 오래된 순 / 긴 영상 순** + 최소 용량 칩 **전체 / 50MB+ / 200MB+**.
- 카드를 탭하면 **기기 기본 플레이어(`Intent.ACTION_VIEW` + `video/*`)**로 바로 재생(외부 라이브러리 없음). `＋ 선택`으로 다중 선택 → 선택 바에 **예상 확보 용량 합계** 실시간 표시 → `🧐 최종 검토 후 정리` → `MediaStore.createTrashRequest` OS 30일 휴지통.
- `♻️ 휴지통 복원`에서 사진과 함께 **삭제한 동영상도 복원**됩니다(동영상은 id를 음수로 구분).

### 4. 💾 SessionStore v5 · 🔄 호환성
- `manualQueueIds`(수동 정리 큐) · `videoSort` · `videoMinSize`를 저장합니다. v1~v4 세션은 기본값으로 안전하게 불러오고, 기존 `keptIds` · `excludedBuckets` · 즐겨찾기 보호 · 나들이·정밀 묶기 · Auto-Cull · 취향 학습은 그대로입니다.

### 5. 🧪 자가 점검 52항목 (v1.8.0 신규 4항목 — 49~52)
- ⚡ 패스트 스크롤 위치·손잡이 길이·말풍선 문구 계산
- 📦 빠진 사진 분류(제외 폴더·그룹 풀기·단독·분석 전) · 수동 정리 큐 포함/제외
- 🎬 동영상 정렬 4종 · 용량 칩 · 용량 합계 · 재생 시간 · API별 권한 체크
- 💾 SessionStore v5 왕복 · v4/v1 하위 호환

### 6. 🪶 Ponytail 감사 · 보안
- 미사용 `deleteOrigin` 필드 제거, `GalleryRepository` 휴지통 조회를 사진·동영상 공용 함수로 정리, 새 화면 문구·버튼 `maxLines`·`weight`로 큰 글꼴 대응.
- `INTERNET` · `ACCESS_NETWORK_STATE` 권한 0개, `allowBackup="false"`, 기존 서명 키 그대로(덮어쓰기 업데이트 가능). `READ_MEDIA_VIDEO`만 정상 추가.

---

## 🆕 v1.7.0 업데이트 (취향 학습 · Auto-Cull · 장르 프리셋 · 스크린샷/대용량 정리)

### 1. 🧠 내 취향 학습 (`TasteLearner.kt`)
- 사진을 **남김(KEEP / ⭐즐겨찾기)** 하거나 **정리 후보로 보냄 / 휴지통 이동**할 때, 그 사진의 5축 특성(**밝기 · 선명도 · 얼굴/표정 · 따뜻한 색감 · 구도/안정**)을 기기 안에서만 누적합니다.
- **5건 이상** 모이면 축별 `남긴 사진 평균 − 정리한 사진 평균` 차이를 신호로 삼아 기본 가중치를 **최대 ±25%** 안에서 부드럽게 보정하고, `outingPickScore()`(추천 순서)에 반영합니다.
- 상단 간편 조절 칩 카드에 **`🧠 내 취향 학습 중 (N건 반영)`** 배지가 표시되고, 탭하면 축별 가중치 상세와 **`초기화`** 버튼 팝업이 열립니다.
- 학습 결과로 사진을 **자동 삭제하지 않으며** 추천 순서에만 반영합니다.

### 2. ✂️ 예산형 Auto-Cull 드라이런 미리보기 (`AutoCull.kt` + `AutoCullSheet.kt`)
- 나들이 세션 카드의 `✂️ 상위 N장만 남기기 (이 세션)` 또는 상단 `✂️ 상위 N장만 남기기 (전체)`를 누르면 **지우기 전 미리보기 시트**가 열립니다.
- 예산 칩: **`3장 / 5장 / 10장 / 20장 / 비율 20%`**.
- ① **남길 사진**(베스트 컷 + ⭐ 즐겨찾기 무조건 보호 — 즐겨찾기가 예산보다 많으면 즐겨찾기만 남김), ② **정리 후보 M장**, ③ **확보 예상 용량(MB/GB)**을 먼저 보여 줍니다. 사진을 탭해 포함/제외를 직접 바꿀 수 있습니다.
- 확인을 누르면 기존 `MediaStore.createTrashRequest(..., true)` **OS 30일 휴지통**으로 안전 이동하며, `♻️ 휴지통 복원`을 그대로 쓸 수 있습니다.

### 3. 🎨 장르별 가중치 프리셋 (`PhotoGenre.kt`)
- 상단 칩: **`🎯 자동` / `👶 아기·인물`**(얼굴·미소·눈맞춤·따뜻함 강화) / **`✈️ 여행·풍경`**(선명도·노출·색감·구도 강화) / **`🎉 행사·일상`**(균형 + 시간 분산 감점 1.6배).
- 장르를 바꾸면 **재스캔 없이 캐시 특징으로 즉시 재점수화·재추천**합니다.

### 4. 🧹 오래된 스크린샷 · 대용량 정리 (`StorageCleanup.kt`)
- ✨ 추천 탭 상단 보기 칩 **`📸 나들이 세션 | 🖼️ 스크린샷 | 📦 대용량`**.
- **🖼️ 스크린샷**: 30일 / 90일 이상 지난 스크린샷(폴더·파일명 기준)을 모아 보여 주고, 체크박스 다중 선택 → `🧐 삭제 전 최종 검토` → OS 30일 휴지통.
- **📦 대용량**: 5MB 이상 큰 사진부터(없으면 용량 상위) 최대 50장. ⭐ 즐겨찾기와 🚫 제외 폴더 사진은 자동으로 빠집니다.

### 5. 💾 SessionStore v4 · 🔄 호환성
- `photoGenre` · `tasteProfile`(학습 횟수·축별 누적 합·가중치)을 세션에 저장합니다.
- v1~v3 세션 파일은 `AUTO` · 빈 취향 프로필 기본값으로 안전하게 불러옵니다.
- 기존 v1.6.0 나들이·장소 세션, 🎯 정밀 (중복·연사), ♻️ 휴지통 복원 기능은 그대로 유지합니다.

### 6. 🧪 자가 점검 48항목 (v1.7.0 신규 5항목)
- 🧠 내 취향 학습: 5건부터 ±25% 보정·점수 반영·초기화
- ✂️ Auto-Cull 예산 선정: 즐겨찾기 보호·N장·확보 용량·토글
- 🎨 장르 프리셋 3종: 가중치 차이·재점수화·시간 분산
- 🧹 오래된 스크린샷(30/90일)·대용량(5MB)·즐겨찾기 보호
- 💾 SessionStore v4 왕복(장르·취향) · v3 하위 호환

### 7. 🪶 Ponytail 감사 (불필요 코드 제거 · 잠재 버그 수정)
- 미사용 함수·상수·필드·import 제거: `PhotoScoring.badges/reasonLine`, `YearAlbumExporter.relativePath`, `Growth.normalize`, `GrowthProfile.hasBirthday`, `DatePeriod.fromDays`, `PhotoGrouping.BURST_WINDOW_MILLIS/NEAR_TIME_WINDOW_MILLIS`, ViewModel의 미사용 스와이프 보조 함수(`markKeep/markDelete/markTimelineSelected/markTimelineUnselected`)·`startDelete/startTimelineDelete/deleteTargets`·`startYearExport`·`needsLocationPermission`, `PhotoGroupUi.sessionTimeLabel/sessionPlaceLabel/isMulti/bestSharpPhoto`, `SessionTag` 불필요 필드, `YearAlbumExporter.exportQ` 미사용 인자.
- `PhotoAnalyzer.faceDetector()` / `close()` 동기화(`@Synchronized`)로 병렬 분석 시 ML Kit 감지기 중복 생성 경합 방지.
- 큰 글꼴 배율에서 새 버튼·배지가 잘리지 않도록 `ActionPill`·취향 배지 `maxLines=2`, 칩 가로 스크롤 유지.

### 8. 🔄 유지 · 보안
- `INTERNET` · `ACCESS_NETWORK_STATE` 권한 0개, `allowBackup="false"`, 개인정보 외부 전송 0건, 기존 서명 키 그대로(덮어쓰기 업데이트 가능).

---

## 🎈 v1.6.0 업데이트 (나들이·장소 세션 묶기 + 다중 베스트 추천)

### 1. 두 가지 스마트 묶기 모드 (상단 칩으로 즉시 전환, 재스캔 없음)
- **🎈 나들이·장소 세션 (새 기본값)** — "하루 200장 찍은 나들이·동물원 사진"을 위해 만든 모드입니다.
  - **세션 묶기 기준**: 같은 날짜(`YYYY-MM-DD`) 안에서
    - GPS가 있는 사진: 세션 시작점 기준 **거리 1.5km 이내** & 직전 사진과 **시간 간격 2시간 이내** → 한 세션 (느슨하게). `보통 (1시간)`은 간격 1시간.
    - GPS가 없는 사진: 연속 촬영 간격 **45분 이내** & 세션 총 길이 **2시간 이내** → 시간대 세션 (`보통`: 30분·1시간).
    - 세션 최대 **300장**까지 수용(보통 200장). 날짜가 다르거나, 시간 갭·거리 기준을 넘거나, 상한에 닿으면 새 세션으로 분리합니다.
    - **4장 미만 세션은 묶지 않고** 낱장 컷(정리 대상 아님)으로 둡니다.
  - **다중 베스트 추천**: 세션 사진 수에 비례해 `밝고·선명하고·귀엽게(얼굴·미소·눈맞춤·따뜻한 색감) 나온 컷`을 여러 장 KEEP으로 자동 추천합니다.
    - 자동 기준: 4~6장→1 · 7~10장→2 · 11~30장→3 · 31~80장→5 · 81~200장→8 · 201장 이상→10장(최대).
    - 상단 `세션당 추천 컷 수` 칩으로 `자동 / 1장 / 3장 / 5장`을 바로 바꿀 수 있습니다.
    - `OutingPicker`: 이미 뽑힌 컷과 비슷한 장면(dHash·색감·비슷한 시각)에는 감점을 주어 **시간대·장면이 다양한 베스트 컷**을 뽑습니다.
  - **나머지 정리 후보**: 베스트 컷 외 사진은 `🧹 정리 후보 N장`으로 묶어 보여 주고, 기존 `🧐 정리 전 최종 검토` 시트 → OS 30일 휴지통으로 안전하게 보냅니다. `♻️ 휴지통 복원` 유지.
  - **세션 제목**: `📍 경기 과천시 부근 · 10:15~12:20 (200장)` → `💛 추천 8장 · 정리 후보 192장` / GPS 없으면 `🕒 12월 20일 오전 나들이 · 10:00~11:49 (42장)`.
- **🎯 정밀 중복·연사** — 기존 v1.4.1/v1.5.0 의 4중 게이트(방향·인물 유무·4×4 색상·시간 창 Anchor·Complete-Linkage)와 `📍 시간·장소별(800m/2시간) · 📅 날짜별 · 📁 폴더별` 기준·민감도(엄격/보통/느슨)를 그대로 유지합니다. 상단 `🎯 정밀 (중복·연사)` 칩 또는 설정에서 전환.
- 모든 모드/강도/추천 개수 변경은 **기기 안 특징 캐시로 즉시 재그룹핑**(재분석 없음). 세션 형식 v3에 저장되며 v1·v2 세션은 `나들이·느슨·자동` 기본값으로 안전하게 불러옵니다.

### 2. 🧪 자가 점검 43항목 (v1.6.0 신규 4항목)
- 🎈 나들이·장소 세션: 동물원 2시간 GPS 200장 → 1세션 · 추천 8장 · 정리 후보 192장
- 🎈 세션 분리: 날짜·2시간 갭·1.5km 거리·300장 상한·GPS 없음(45분/2시간)·최소 4장
- 🎈 다중 베스트 선정: 자동 개수표·수동 1/3/5장·장면 분산·밝고 귀엽게 나온 컷 우선
- 🎈 모드 전환·정밀 게이트 유지·세션 v3 저장 왕복(v2 하위 호환)

### 3. 🔄 유지 · 보안
- `INTERNET` · `ACCESS_NETWORK_STATE` 권한 0개, `allowBackup="false"`, 개인정보 외부 전송 0건, 기존 서명 키 그대로(덮어쓰기 업데이트 가능).

---

## ♻️ v1.5.0 업데이트 (복원 · 삭제 전 최종 검토 · 날짜·시간·장소별 추천)

### 1. ♻️ 앱 안에서 휴지통 복원
- 상단 앱바 `♻️` · 대시보드 `♻️ 휴지통 복원 (N)` · 설정 안내의 버튼으로 **OS 30일 휴지통 모달**을 엽니다(Android 11/API 30+).
- `GalleryRepository.loadTrashedImages()`가 `QUERY_ARG_MATCH_TRASHED = MATCH_ONLY`로 휴지통 사진(썸네일·이름·남은 일수)을 읽고, 기기 호환을 위해 `MATCH_INCLUDE` 후 `IS_TRASHED == 1`로 거르는 폴백도 둡니다.
- 휴지통 화면에서 썸네일을 골라 **선택 복원 / 전체 복원** 을 누르면 `MediaStore.createTrashRequest(resolver, uris, false)` → OS 확인창 → 승인 시 원래 갤러리로 즉시 복원되고, 갤러리·휴지통 목록을 자동으로 새로고침합니다.
- 다른 앱(삼성 갤러리 등)에서 삭제한 사진은 OS 정책상 목록에 보이지 않을 수 있어 화면 하단에 "여기서 보이지 않는 사진은 삼성 갤러리 → ≡ → 휴지통에서 복구할 수 있습니다" 안내를 띄웁니다.

### 2. 🧐 삭제 전 최종 검토 시트
- 하단 `🧐 정리할 N장 최종 검토` 버튼을 누르면 바로 OS 휴지통 요청을 띄우지 않고 **삭제 예정 사진 썸네일 그리드**를 먼저 보여 줍니다.
- 사진을 탭하면 즉시 제외(→ 남김)되고 다시 탭하면 돌아옵니다. 남은 사진만 `선택한 M장 휴지통으로 보내기` → OS 확인창으로 넘어갑니다. 타임라인·달력에서 체크한 삭제도 같은 검토 시트를 거칩니다.
- ⭐ 즐겨찾기와 🚫 제외 폴더 사진은 검토 단계에서도 삭제 대상에 남지 않습니다(`DeleteReviewRules`).

### 3. 📍 날짜 · 시간 · 장소(GPS)별 사진 묶기 & 추천
- **`📍 시간·장소별`이 기본 묶음 기준**(`📅 날짜별`, `📁 폴더별` 유지).
- 먼저 **같은 날짜 · 시간 간격 2시간 이내 · GPS 거리 800m 이내**(둘 중 하나라도 GPS가 없으면 30분 이내)로 **장면/나들이 세션**을 나누고, **그 세션 안에서만** v1.4.1 `PhotoGrouping`(Anchor·Complete-Linkage + 방향·인물유무·4×4 색상·시간 창 AND 게이트)으로 유사 사진을 묶어 베스트 컷을 추천합니다. 다른 장소·시간대 사진이 섞이는 현상을 구조적으로 차단합니다.
- **100% 오프라인 장소 라벨**: 대한민국 주요 시·군·구(광역시 주요 구·제주 여행지 포함) 대표 좌표표 234곳을 앱에 내장해 Haversine 거리로 가장 가까운 곳을 `전북 익산시 부근`, `제주 제주시 부근`, `서울 강남구 부근`처럼 표시합니다. GPS가 없으면 `시간대 묶음`, 표 범위 밖(해외 등)이면 `위치 정보 있음`으로 표시합니다.
- **GPS는 기기 안에서만**: `ACCESS_MEDIA_LOCATION` 선택 권한으로 사진 EXIF의 위·경도만 읽어(Android 10+ `MediaStore.setRequireOriginal`) 앱 내부 캐시(`photo_feature_cache.jsonl`)에만 저장합니다. 위치 권한을 거부해도 날짜·시간 기준으로 정상 동작하며, 권한을 허용하면 기존 캐시 사진도 재분석 없이 EXIF 위치만 읽어 장소별 묶음을 보강합니다.
- `lat`/`lon`이 없는 v1.4.1 캐시도 그대로 로드됩니다(null/NaN 처리, 시간 기반 묶음 유지). v1.4.1 세션의 기본값 `date`는 새 기본값 `📍 시간·장소별`로 한 번만 이전합니다(세션 형식 v2).

### 4. 🔄 유지 · 보안
- v1.4.1 기능 전부 유지: 베베메모 스타일 대시보드·성장 타임라인·월령 배지·그해 오늘·달력 탭·드래그 다중 선택·메모·⚖ 나란히 비교·스와이프 실행취소·📚 500/300장 앨범·EPIK 제외·20장 증분 캐시 이어하기.
- `INTERNET` · `ACCESS_NETWORK_STATE` 권한 0개 유지(`tools:node="remove"`), `allowBackup="false"` 유지. `ACCESS_MEDIA_LOCATION`은 읽기 전용 위치 권한이며 네트워크 전송 코드·위치 로그 출력·주소 하드코딩은 없습니다.
- 🧪 자가 점검 — 총 39항목(v1.5.0 신규 5항목: 📍 Haversine 거리·800m/2시간 세션 분리 · 📍 오프라인 장소 라벨 · ♻️ 휴지통 복원 규칙(`setTrash=false`) · 🧐 삭제 전 최종 검토 제외 규칙 · 📍 캐시 GPS 왕복·v1.4.1 하위 호환).

---

## 🔧 v1.4.1 업데이트 (매칭 정확도·오류 수정)

### 1. 🎯 무관한 사진이 한 그룹으로 묶이던 문제 근본 수정
- **원인**: v1.4.0까지 `PhotoGrouping.isMatch()`가 **dHash 해밍 거리 ≤10이면 시간·색상과 무관하게 전역 매칭**했고, Union-Find가 A~B, B~C, C~D처럼 조금씩 닮은 사진을 **연쇄 합병(Chaining)**해 야외 아기 사진과 실내 문 사진이 한 묶음이 되고 정리 대상이 1,900장 넘게 폭증할 수 있었습니다. 가로/세로 방향·색상 유효성 검사도 없었습니다.
- **Anchor(대표 시드) · Complete-Linkage 클러스터링**: 새 사진은 클러스터의 **대표(시드)와 기존 멤버 전원에게 각각 매칭**될 때만 들어갑니다. 연쇄 합병이 원천적으로 불가능하며, 안전 상한(연사로 이어진 그룹 **최대 12장**, 연사가 아닌 그룹 **최대 6장**)을 둡니다.
- **다중 조건 AND 게이트**:
  - **가로/세로 방향 일치 필수**(width/height가 0인 경우만 예외)
  - **인물(얼굴 검출) 유무 일치** — 인물 사진과 인물 없는 사진은 절대 같은 그룹이 되지 않습니다
  - **4×4 색상 분포(colorGrid) 차이 ≤ colorMax(엄격 0.030 · 보통 0.050 · 느슨 0.075)** — 어떤 매칭 경로든 반드시 통과하며 야외↔실내처럼 색이 다른 사진은 여기서 걸러집니다
  - **시간 창별 dHash 해밍 상한**: 완전 동일·재저장본 `동일≤3/4/5`(시간 무관) · 연사 `30초(느슨 60초) 안 ≤7/10/12` · 같은 촬영 시간대 `15분(느슨 30분) 안 ≤5/6/8` · 그보다 떨어진 사진은 `동일` 수준만 묶음

### 2. 🎯 추천 선정(추억 추천 컷) 정확도 보강
- 심하게 흔들리거나 초점이 나간 컷(선명도 < 0.30)은 추천 점수를 최대 45% 깎고, **눈 감은 인물 컷**(최대 22% 감점), **얼굴이 사진 가장자리에서 잘린 컷**(ML Kit 얼굴 박스가 경계에 닿은 비율, 최대 15% 감점)이 추천 1순위가 되지 않도록 했습니다.
- `PhotoFeatures.faceClipped` 추가(옛 캐시는 0으로 안전 복원).

### 3. 🔄 덮어쓰기 업데이트 호환성
- `FeatureCacheStore`: `colorGrid`가 없거나 전부 0인 손상·옛 캐시는 **무효 처리해 재분석 대상**으로 돌리고, v1.2 이전 캐시는 보수적 기본값으로 안전하게 복원합니다.
- `PhotoCleanerViewModel.regroup`: 새 그룹핑에서도 사용자가 직접 바꿔 둔 **남김(keptIds)을 유지**하고(세션의 keptIds 중 새 그룹에 남아 있는 것만 보존), 새 그룹에 없는 옛 keptIds는 무시되어 안전합니다.
- ⭐ 즐겨찾기·🚫 제외 폴더 보호, 1.0~1.4.0 세션 하위 호환은 그대로 유지됩니다.

### 4. 🧪 자가 점검 — 총 34항목
- v1.4.1 신규 7항목: 🚫 야외 아기 vs 실내 문 오매칭 방지 · 🔗 연쇄 합병(Chaining) 방지 · ⏱ 시간 간격 분리 · ↔ 방향 일치 게이트 · 📦 클러스터 안전 상한 · 🔄 업데이트 호환(손상 캐시·keptIds) · 🎯 추천 감점(흔들림·눈 감음·얼굴 잘림)
- v1.4.0까지 실패하던 「날짜 타임라인 그룹·월 점프」 테스트의 기대값을 최신순 정렬(10시 사진이 9시 사진보다 먼저)에 맞게 바로잡아 **34/34 전부 통과**합니다.

---

## 🆕 v1.4.0 업데이트 (베베메모 스타일 대시보드 · 성장 타임라인 · 나란히 비교 · 30일 안전 삭제)

### 1. 👶 베베메모 스타일 대시보드 개편 (통합 스크롤 유지)
- v1.3.1의 **통합 스크롤**(스크롤하면 대시보드·달력이 사진과 함께 말려 올라감)과 `📷 사진만` 토글을 그대로 유지하면서 상단 대시보드를 세련되고 컴팩트하게 재구성했습니다.
- **성장 프로필 카드(선택 입력)**: `✎ 프로필` 또는 `🎂 생일 설정하고 월령 보기` 칩을 눌러 애칭(기본 "우리 아이")과 생일을 직접 입력·수정합니다. 입력값은 기기 로컬(SharedPreferences)에만 저장되며, 생일을 입력하면 대시보드에 오늘 기준 `🍼 생후 N개월` (12개월 이상은 `N살 M개월`) 배지가 표시됩니다. 코드에 어떤 개인정보나 특정 생일도 하드코딩되어 있지 않습니다.
- **🕰️ 그해 오늘 추억 카드**: 1년·2년·N년 전 같은 달·일(±1일)에 찍은 사진이 있으면 대시보드에 가로 스크롤 미니 카드로 띄웁니다. 카드를 누르면 바로 크게 감상하고, 카드의 ☆/⭐로 바로 즐겨찾기할 수 있습니다.
- **📊 요약 지표 바**: 전체 사진 수 · 정리로 확보 가능한 용량 · 정리 진행률(남김/묶음 사진) · `✨ EPIK 제외`와 `🚫 폴더 제외` 상태를 2×2 타일로 한눈에 보여 줍니다.

### 2. 🕒 베베메모 + Chronicle/Arijit-05 스타일 타임라인 & 성장 기록
- **월령 배지**: 생일이 설정되어 있으면 타임라인 날짜(월/연) 헤더·사진 상세 뷰어에 촬영일 기준 `생후 N개월` / `N살 M개월` 배지를 함께 표시합니다.
- **일 / 월 / 연 묶기 + 1·2·3·4열 보기**: 타임라인 상단에서 `일별/월별/연별 보기`와 `1열/2열/3열/4열`을 전환하고, 월/연도 빠른 점프 칩으로 바로 이동합니다.
- **길게 눌러 드래그 다중 선택**: 사진을 길게 누른 채 드래그하면 지나가는 사진이 차례로 정리 대상에 선택됩니다. 선택 후 하단 바에서 `⭐ 즐겨찾기` · `🙆 보관(남김)` · `🗑 휴지통으로`를 한 번에 적용합니다.
- **💬 성장 메모 & ⭐ 중요 순간**: 사진 상세 뷰어에서 짧은 메모를 적고 중요 순간으로 표시할 수 있으며, 앱 내부 `photo_notes.json`에 영구 저장됩니다. 타임라인의 `💬 메모로 사진 찾기` 검색창으로 메모가 있는 사진만 모아 볼 수 있고, 타임라인 타일에 ⭐중요/💬 배지가 붙습니다.

### 3. ⚖ PhotoSort / SwipePix / swipr 스타일 비교 & 30일 안전 삭제
- **나란히 비교**: 유사 사진 그룹 카드의 `⚖ 나란히 비교`로 2~4장을 크게 나란히 배치해 추천 이유 배지와 남김/즐겨찾기 상태를 보며 직접 고릅니다. 타일을 누르면 크게 확대(ZoomablePhoto)로 이어지고, 썸네일 스트립으로 사진 사이를 오가며 비교할 수 있습니다.
- **↩ 스와이프 실행 취소(Undo)**: 스와이프 정리 모드에 최대 30단계 실행 취소 스택을 추가했습니다. 남김/정리/즐겨찾기 결정을 이전 상태 그대로 되돌립니다.
- **🗑 2단계 안전 삭제**: Android 11(API 30)+에서는 `MediaStore.createTrashRequest()`로 OS 30일 휴지통에 안전하게 옮기는 것을 기본으로 합니다(휴지통 요청이 실패하면 `createDeleteRequest()`로 폴백). Android 10 이하에서는 기존 `RecoverableSecurityException`/직접 삭제 폴백을 유지합니다.

### 4. 🔄 기존 v1.3.1 기능 완전 유지
- 4탭(`✨ 추천` / `📅 달력` / `🕒 타임라인` / `⭐ 즐겨찾기`), 독립 달력 탭, `📚 1년 500/300장 앨범 추천`과 `Pictures/베스트앨범_{연도}/` 내보내기, `🚫 폴더 제외`(EPIK 원탭), 20장마다 분석 캐시 자동 저장, `🧪 자가 점검`(v1.4.0 신규 7항목 포함 총 27항목).
- 100% 오프라인: `INTERNET`·`ACCESS_NETWORK_STATE` 권한 0개 · `allowBackup="false"` 유지.
- 큰 글꼴·높은 배율에서도 버튼이 화면 밖으로 나가거나 글자가 세로로 깨지지 않도록 `heightIn(min)`, `maxLines`, `TextOverflow.Ellipsis`, `weight(1f)`, `verticalScroll`을 점검했습니다.

---

## 🆕 v1.3.1 업데이트 (통합 스크롤 · 사진만 보기 · 메인 대시보드 달력)

### 1. 📜 통합 스크롤 — 스크롤하면 상단 UI가 사진과 함께 말려 올라감
- 고정 상단 영역을 **1줄짜리 앱바**(제목 · `🧪` 자가점검 · 새로고침 · `📷 사진만`)만 남겼습니다.
- 탭 전환 바 · 대시보드 요약(연도 ▾ · 장수/정리 요약 · 🚫 폴더 제외 · 📚 500장) · **월별 달력** · 보기 크기(`1열/2열/3열`) · `🃏 큰 사진으로 하나씩` · 월 칩이 모두 사진 `LazyVerticalGrid` 안의 **전체 폭 헤더 아이템**(`GridItemSpan(maxLineSpan)`)으로 들어가, 아래로 스크롤하면 자연스럽게 위로 사라지며 **사진만 화면 가득** 보입니다.
- `✨ 추천` 탭의 대시보드·달력·요약·도구도 같은 스크롤 안에 넣어 고정 영역을 없앴습니다.

### 2. 📷 사진만 보기 토글
- 앱바 오른쪽 `📷 사진만` 버튼을 누르면 탭·대시보드·달력·필터·안내 헤더를 **즉시 접어** 그리드만 100% 보여 줍니다. 다시 누르면(`📷 사진만 ✓` 해제) 헤더가 펼쳐지며 맨 위 달력으로 돌아갑니다.

### 3. 📅 메인 대시보드 첫 화면에 월별 달력
- 별도 달력 탭에 들어가야 보이던 달력을 **메인 대시보드 상단**에 컴팩트하게 바로 배치했습니다(`◀ 2024년 12월 ▶` 이동, 주(週) 수에 맞춘 4~6주 표시, 날짜 칸에 `● N` 장수).
- **날짜를 누르면 그 날 사진만 필터링**되고, 같은 날짜를 다시 누르거나 달력 아래 `전체 보기 ✕`를 누르면 전체로 돌아갑니다. 연도 필터를 바꾸면 달력도 그 해 사진이 있는 달로 이동합니다.
- `📅 달력` 탭도 통합 스크롤로 바꿔 선택한 날짜(없으면 그 달)의 사진을 스크롤과 함께 크게 보여 주고, `이날 전체 선택`/`이 달 전체 선택`을 지원합니다.

### 4. 🔄 유지 항목
- v1.3.0 기능 그대로: 4탭, 1·2·3열 보기, 스와이프 정리, `📚 연도 500/300장 베스트 앨범` 추천과 `Pictures/베스트앨범_{연도}_500/` 내보내기, `🚫 폴더 제외`(EPIK 원탭), ⭐ 즐겨찾기 삭제 보호, 20장 단위 증분 분석 캐시.
- 100% 오프라인: 네트워크 권한 0개 · `allowBackup="false"` · 256px 썸네일.
- 🧪 자가 점검에 `📅 달력 날짜·월 필터(v1.3.1)` 항목 추가(총 20항목).

---

## 🆕 v1.3.0 업데이트 (달력 탭 · 500장 앨범 추천 · 폴더 제외 · 넓은 사진 영역)

### 1. 4탭 구조 + 독립 `📅 달력` 탭
- 탭: `✨ 추천` / `📅 달력` / `🕒 타임라인` / `⭐ 즐겨찾기` (4개가 한 줄에 깔끔하게).
- **📅 달력 탭**: 열면 바로 월간 달력. 사진이 있는 날짜 칸에 `● N`(장수)과 하이라이트가 표시되고, 날짜를 누르면 **그 아래에 그 날 사진이 큰 그리드로 펼쳐집니다**. `◀ 2024년 12월 ▾ ▶` 이동 + 연/월 빠른 선택, `이날 전체 선택`, 사진 위 ☆·✓ 토글, 사진을 누르면 크게 보기.
- 달력에서 체크한 사진은 타임라인과 같은 정리 선택으로 합쳐져 하단 버튼으로 삭제할 수 있습니다.

### 2. 📚 1년 단위 500장 앨범 추천 (300장 선택 가능)
- 연도를 고르면 대시보드에 `📚 2024년 500장` 버튼이 나타납니다. 누르면 `YearAlbumPicker`가 그 해 사진 중 **최대 500장**(또는 300장)을 고릅니다.
  1. ⭐ 즐겨찾기 최우선 포함
  2. 비슷한 사진 묶음에서는 대표 1장만(중복 제거) — 즐겨찾기가 있는 묶음은 즐겨찾기가 대표
  3. 1~12월 월별 균형 배분(각 월 최소 할당량 확보 후 남은 슬롯을 `memorable` 점수 순으로 채움)
  4. 총 최대 500장
- 결과 화면은 월별 구분 + 선정 이유 배지(`⭐` 즐겨찾기 · `💛` 묶음 대표 · `📅` 월별 균형 · `✨` 점수 상위)를 붙인 큰 그리드. 개별 체크로 빼거나 `➕ 다른 사진`으로 추가할 수 있고, **`📚 500장 앨범 폴더로 저장`** 을 누르면 `Pictures/베스트앨범_{연도}_500/` 폴더로 원본 화질 그대로 복사합니다.

### 3. 🚫 폴더 제외 설정 (EPIK 원탭)
- 대시보드/달력의 `🚫 폴더 제외`(제외 중이면 `🚫 제외 N개`) 버튼 → 폴더 목록 체크박스.
- **`✨ EPIK 폴더 정리 제외`** 카드가 맨 위에 있어 `epik`(대소문자 무관) 폴더를 **탭 한 번에 제외/해제**할 수 있습니다.
- 제외한 폴더의 사진은 추천·타임라인·달력·500장 앨범·삭제 후보에서 **완전히 빠지고**, `photo_session.json`의 `excludedBuckets`로 영구 저장됩니다.

### 4. 넓은 사진 영역 · 세련된 테마
- 연도 칩·용량 요약·1년 앨범 카드를 상단에 고정하지 않고 **1줄짜리 컴팩트 대시보드 바**(연도 ▾ · 장수 · 정리 장수/용량 · 🚫 폴더 제외 · 📚 500장)로 압축해 스크롤과 함께 사라집니다. 설정(촬영 모드·민감도·묶음 기준·앨범)은 `⚙ 설정`으로 접어 두었습니다.
- 그룹 카드의 세로로 찢어지던 긴 안내 문구를 없애고 `[🔓 그룹 풀기]` 아웃라인 칩 하나로 정리했습니다.
- 다크 모드: 깊은 슬레이트 카드(`#1E222B` / `#262B36`) + 선명한 코랄/골드 액센트, 라이트 모드: 깨끗한 화이트/웜그레이.
- 버튼 문구 축약 + `maxLines = 1` 처리로 잘림 방지, 사진 타일 간격/코너 배지 정돈.

### 5. 🔄 유지 항목
- 네트워크 권한 0개, `allowBackup="false"`, 256px 썸네일, 20장 단위 증분 캐시(`photo_feature_cache.jsonl`), `photo_session.json` 하위 호환(v1.1.0 세션 → `excludedBuckets` 빈 값).
- 🧪 자가 점검에 `📚 연도 균형 앨범 추천`·`📚 500장 앨범 폴더 경로` 항목 추가(총 19항목).

---

## 🆕 v1.2.0 업데이트 (큰 사진 · 추억 추천 · 캘린더 · 즐겨찾기 · 1년 앨범)

### 1. 상단 3개 탭 — `✨ 추억 추천` / `📅 타임라인` / `⭐ 즐겨찾기`
- **✨ 추억 추천**: 비슷한 사진 그룹을 **큰 카드**로 비교하며 정리합니다. 그룹마다 `💛 추천만` / `🙆 모두 남김` / `✋ 직접` 중 하나를 고를 수 있어 **기계적·임의 삭제가 아니라 사용자가 보고 고릅니다**.
- **📅 타임라인**: 베베메모 성장기록 + 인스타형 타임라인. 상단에서 보기 크기(`🖼 1열` / `▣ 2열` / `⊞ 3열`)를 바꾸고 **📅 달력 보기**로 날짜를 누르면 그 날 사진으로 바로 점프합니다.
- **⭐ 즐겨찾기**: 별(⭐)을 누른 사진만 따로 모아 큰 카드로 봅니다. 즐겨찾기한 사진은 **어떤 경우에도 삭제 대상에 자동 포함되지 않도록 보호**됩니다(⭐를 해제하기 전까지는 '정리 대상' 선택·삭제 후보 모두에서 제외).

### 2. 👀 가독성·편의성 대폭 향상 — 사진이 훨씬 크게
- 보기 크기 전환: `🖼 1열 피드` / `▣ 2열 큰 카드(기본)` / `⊞ 3열 모아보기` — 타임라인·추천·즐겨찾기에 모두 적용, 선택값은 세션에 저장.
- 글자 크기·대비·여백을 키워 가독성을 높이고, 복잡한 숫자 점수 대신 직관적인 배지(`💛 추억 추천`, `😊 환한 미소`, `👀 또렷한 눈 맞춤`, `🌈 화사한 색감`, `✨ 가장 또렷해요`, `🍼 큼직한 얼굴`).
- **🃏 스와이프 정리 모드**: 추천 그룹·타임라인의 사진을 한 장씩 큼직한 전체 카드에 띄워 **왼쪽(정리) · 오른쪽(남김) · 위(⭐ 즐겨찾기)** 스와이프 또는 큰 하단 버튼으로 빠르게 고를 수 있습니다. (오픈소스 `Cleanify`, `PhotoSorter`, `clearit-phone-cleaner`의 스와이프·길게눌러 정리·안전한 확인 UX 패턴 참고)

### 3. 💛 '귀엽고 추억이 될 만한 컷' 추천 알고리즘 (100% 온디바이스)
- ML Kit 얼굴 감지의 `boundingBox` 면적 비율(아기·인물이 클수록 가산), `smilingProbability`(환한 미소), `eyeOpenProbability`(두 눈 또렷), `headEulerAngleY/Z`(정면 응시 보너스) + 따뜻한 색감(R-B)·선명·노출을 종합한 **추억 추천 점수(`PhotoScoring.memorableScore`)** 로 그룹의 1순위 `💛 추억 추천 컷`을 선정합니다.
- **묶음 기준 칩**: `📅 날짜별 묶음` vs `📁 폴더(앨범)별 묶음`을 바로 고를 수 있고, 섹션 머리글에 날짜/폴더명과 사진 장수·비슷한 묶음 수를 선명히 표시합니다.
- **🔓 비슷한 사진 아님(그룹 풀기)**: 잘못 묶인 사진 그룹을 누르면 낱장 컷으로 풀립니다.
- 새 신호(`faceAreaRatio`, `faceFacingFront`, `warmth`)는 기존 `photo_feature_cache.jsonl`(v=1)에 없는 경우 보수적 기본값으로 복원해 **재분석 없이** 이어서 동작합니다.

### 4. 📅 달력 날짜 점프 & ⭐ 즐겨찾기 영구 보호
- 타임라인 상단 **📅 달력 보기**: 월간 달력(일요일 시작, 앞뒤 달 이동)에서 사진이 있는 날짜에 점과 장수가 표시되고, 날짜를 누르면 그 날 사진으로 바로 스크롤합니다.
- 카드·큰 보기·비교 화면 어디서나 ⭐ 토글 → `photo_session.json`에 `favoriteIds`로 저장. 즐겨찾기를 추가하면 타임라인 선택에서도 빠지고, `이날 전체`·정리 후보 계산(`MemoryRecommendation.deleteCandidates`)에서도 항상 제외됩니다.

### 5. 📅 연도(1년) 단위 분류 & 📚 1년 베스트 앨범 폴더 담기
- 상단 **연도 칩**(`전체`, `2026년 · N장`, `2025년 · N장`…)으로 추천·타임라인·즐겨찾기를 **1년 단위**로 한 번에 추려 봅니다. 연도를 고르면 배너에 `📅 2026년 앨범 · 전체 N장 · ⭐ 즐겨찾기 N장 · 💛 추억 추천 N장` 요약이 표시됩니다.
- **📚 N년 베스트 앨범 폴더로 담기**: 그 해의 ⭐ 즐겨찾기 + 💛 남긴 베스트 컷을 미리보기로 확인하고, 버튼 한 번으로 폰 갤러리 `Pictures/베스트앨범_{연도}/` 폴더에 **원본 화질 그대로 복사**합니다.
  - API 29+: `MediaStore.Images.Media` + `RELATIVE_PATH`(`IS_PENDING` 1→복사→0)
  - API 28 이하: `Pictures/베스트앨범_{연도}` 폴더 파일 복사 + `MediaScannerConnection`으로 갤러리 반영
  - 원본은 읽기만 하고 건드리지 않으며, 이미 같은 이름·크기로 담긴 사진은 건너뜁니다(이름이 겹치면 `_1`, `_2` 보정). 100% 온디바이스·오프라인.

### 6. 🔄 v1.1.0 유지 항목
- 2탭 → 3탭으로 확장되었지만 기존 세션(`tab: BEST` → `MEMORY`)·캐시·keptIds·타임라인 선택은 그대로 이어받습니다.
- 네트워크 권한 0개 / `allowBackup="false"` / 256px 이하 썸네일 / 20장 단위 증분 캐시 / 이어하기 그대로 유지.

---

## ✨ 핵심 기능

### 1. 갤러리 전체 자동 접근 (100장 제한 없음)
- `READ_MEDIA_IMAGES`(Android 13+) / `READ_EXTERNAL_STORAGE`(Android 12 이하) 런타임 권한 요청
- 권한 거부 시 안내 + 설정 화면 이동 버튼
- `MediaStore` 쿼리로 **앨범(버킷) 필터 · 날짜 범위 필터(최근 30일/90일/1년/2년) · 연도(1년) 필터** 제공

### 2. 유사·중복 사진 그룹핑 & 베스트 컷 채점
- **64-bit dHash + Anchor·Complete-Linkage 클러스터링 (v1.4.1)** — 방향·인물유무·4×4 색상·시간 창 AND 게이트, 연쇄 합병 차단, 그룹 상한(연사 12장·그 외 6장)
  - 촬영 시각(`DATE_TAKEN`, 없으면 `DATE_MODIFIED`)과 해밍 거리로 연사·유사 사진 묶기
  - 민감도 3단계: 엄격(≤8 · 연사 ≤20) / 보통(≤10 · 연사 ≤22) / 느슨(≤12 · 연사 ≤24)
  - 연사 창 30초, 4×4 색상 그리드 보조 판정
- **촬영 모드 3종**
  | 모드 | 가중치 | 사용 지표 |
  | --- | --- | --- |
  | 👶 아기·인물 | 선명도 40% · 노출 10% · 얼굴·표정 50% | ML Kit **눈 뜸 확률 · 웃음 확률** (눈 감으면 큰 감점, 활짝 웃으면 가산점) + 중앙부 라플라시안 선명도 |
  | 👨‍👩‍👧‍👦 가족·단체 | 선명도 42% · 노출 30% · 인물 균형 28% | 다인 얼굴 평균 눈 뜸/미소 + 멀티스케일 라플라시안 + 노출 클리핑 방지 |
  | ✈️ 여행·풍경 | 선명도 34% · 노출 20% · 색감 28% · 삼분할 18% | 라플라시안 선명도 + 노출 클리핑 + 색감(Hasan–Süsstrunk M) + 삼분할 구도 |
- **💛 추억 추천 점수**: 얼굴 크기(면적 비율 24%) · 환한 미소(20%) · 또렷한 눈(14%) · 정면 응시(12%) · 선명도(12%) · 밝기(6%) · 따뜻한 색감(12%) — 각 그룹의 1순위 추천 컷 선정
- **직관적 감성 배지**: "💛 추억 추천 · 😊 환한 미소 · 👀 또렷한 눈 맞춤" 같은 이모지 배지로 표시
- 모드·민감도를 바꾸면 캐시된 특징으로 **즉시 재채점** (재분석 없음)

### 3. 실제 갤러리 정리 & 비교 UI
- 그룹별 큰 카드(추천 컷 4:3 크게 + 다른 컷 타일), `남김 / 정리` 토글, `💛 추천만 / 🙆 모두 남김 / ✋ 직접` 그룹 선택
- 사진을 누르면 **전체 화면 비교**(좌우 스와이프, 두 번 탭 확대, 지표 막대, "이 사진만 남기기", ⭐) · `⚖ 나란히 비교`(v1.4.0)
- **실제 삭제**
  - Android 11+(API 30+): `MediaStore.createTrashRequest()`로 OS **30일 휴지통**으로 안전하게 이동(기본) — 실패 시 `createDeleteRequest()` 폴백
  - Android 10(API 29): `RecoverableSecurityException` 복구 권한 요청으로 건별 승인
  - Android 9 이하(API 28-): `WRITE_EXTERNAL_STORAGE` 권한 후 직접 삭제

### 4. 🧪 자가 점검
앱 오른쪽 위 `🧪` 버튼으로 dHash 해밍 거리, 연사 창, 민감도 경계, Anchor·Complete-Linkage 그룹핑,
눈 뜸·웃음 채점, 모드별 가중치 합(1.0), 분석 캐시 직렬화 왕복, 이어하기 세션 직렬화 왕복·v1.1.0 하위 호환,
날짜 타임라인 그룹·월 점프, **추억 추천 점수·감성 배지, ⭐ 즐겨찾기 삭제 보호·그룹 선택 상태, 🔓 그룹 풀기, 📅 달력 날짜 점프, 📚 연도별 분류·베스트앨범 폴더 규칙, 📚 연도 균형 앨범 추천·500장 폴더 경로, 📅 달력 날짜·월 필터(v1.3.1), 👶 성장 월령 배지·🕰️ 그해 오늘 추억 카드·🕒 타임라인 일/월/연 묶기·💬 성장 메모·4열 보기·👶 성장 프로필 저장·🗑 30일 휴지통 우선 삭제·↩ 스와이프 실행 취소 스택(v1.4.0), 🚫 야외 아기 vs 실내 문 오매칭 방지·🔗 연쇄 합병 방지·⏱ 시간 간격 분리·↔ 방향 게이트·📦 클러스터 안전 상한·🔄 업데이트 호환·🎯 추천 감점(v1.4.1), 📍 Haversine 거리·800m/2시간 세션 분리·📍 오프라인 장소 라벨·♻️ 휴지통 복원 규칙·🧐 삭제 전 최종 검토·📍 캐시 GPS 왕복(v1.5.0)**과 v1.7.0의 **🧠 내 취향 학습·✂️ Auto-Cull 예산 선정·🎨 장르 프리셋·🧹 오래된 스크린샷/대용량·💾 SessionStore v4**을 앱 안에서 바로 확인합니다(총 48항목).

---

## 🔒 보안 · 개인정보 (온디바이스)

- **`INTERNET` 권한을 넣지 않습니다.** 매니페스트에서 `tools:node="remove"`로 명시적으로 제거해,
  라이브러리가 합쳐 넣더라도 최종 APK에 네트워크 권한이 남지 않습니다. (빌드 워크플로가 병합 매니페스트를 검사)
- `android:allowBackup="false"` — 사진·앱 데이터가 클라우드 백업으로 나가지 않습니다.
- 사진 분석(ML Kit 얼굴 감지 포함)은 모두 **기기 안에서만** 실행됩니다. 번들 ML Kit 모델을 사용해 런타임 다운로드도 없습니다.
- `ACCESS_MEDIA_LOCATION`(사진 EXIF 위치)은 v1.5.0에서 **선택 권한**으로만 요청하며, 날짜·시간·장소별 묶음 계산에 기기 안에서만 쓰입니다. 위·경도는 앱 내부 캐시(`photo_feature_cache.jsonl`)에만 저장되고 외부 전송·로그 출력·주소 하드코딩은 없습니다. 권한을 거부해도 앱은 날짜·시간 기준으로 정상 동작합니다.
- 삭제는 반드시 앱 확인창 → **안드로이드 시스템 확인창**을 거쳐야 실행됩니다.
- 📚 1년 베스트 앨범 내보내기는 원본을 **읽기만** 하고 `Pictures/베스트앨범_{연도}/`로 복사만 합니다. ⭐ 즐겨찾기 사진은 삭제·정리 대상 계산에서 항상 제외됩니다.
- 소스·README·커밋 메시지에 개인 식별 정보를 포함하지 않습니다.
- 분석 캐시·세션 파일은 `context.filesDir` 내부에만 저장하며 네트워크 전송 코드가 없습니다.

## 🪶 경량화

- 분석용 이미지는 `ContentResolver.loadThumbnail`(Android 10+) 또는 `BitmapFactory.Options.inSampleSize`(Android 8~9)로
  **256px 이하 썸네일만 디코딩**하고, 특징 계산은 160px 스케일에서 수행합니다.
- 사진마다 분석 직후 `bitmap.recycle()`로 즉시 메모리를 해제하고, 동시 분석은 3장으로 제한해 OOM·발열을 줄입니다.
- 리스트 썸네일은 Coil의 다운샘플링·메모리 캐시를 사용합니다.
- `arm64-v8a`(64비트 ARM) 네이티브 라이브러리만 포함해 APK 크기를 줄였습니다.
- 불필요한 라이브러리(ExifInterface, Compose UI Tooling 등)를 제외했습니다.

---

## 📦 APK 받기 & 설치

1. GitHub 저장소의 **Actions** 탭에서 `Build Debug APK` 워크플로가 성공했는지 확인합니다.
2. **Releases** 탭의 `apk-latest` 릴리스에서 `app-debug.apk`를 내려받습니다.
   (또는 Actions 실행 화면의 Artifacts에서 `best-photo-cleaner-debug-apk` 다운로드)
3. 폰에서 APK를 열고 "출처를 알 수 없는 앱 설치"를 허용한 뒤 업데이트 설치합니다(같은 서명이라 기존 데이터 유지).
4. 앱을 열고 **사진 접근 권한 허용** → 갤러리 자동 로딩 → **사진 분석해서 추억 컷 추천받기**.

## 🛠 직접 빌드하기

요구 사항: JDK 17, Android SDK Platform 35, Build-Tools 35.0.0

```bash
./gradlew assembleDebug
# 결과물: app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions(`.github/workflows/build-apk.yml`)는 `main`/`master` 푸시 또는 수동 실행(`workflow_dispatch`) 시
자동으로 디버그 APK를 빌드해 Artifact 업로드, `apk-latest` 릴리스 갱신, Workflow Summary 기록까지 수행합니다.

## 📁 프로젝트 구조

```
app/src/main/java/com/bestphoto/cleaner/
├── MainActivity.kt                 # Compose 진입점 (edge-to-edge)
├── data/
│   ├── PhotoModels.kt              # GalleryPhoto, ShootMode, Sensitivity, DatePeriod, GroupBasis, ViewSize
│   ├── GalleryRepository.kt        # MediaStore 전체 사진 쿼리 (앨범·날짜·수정시각 메타)
│   ├── FeatureCacheStore.kt        # 파일별 분석 특징 증분 캐시 (filesDir JSON Lines)
│   ├── SessionStore.kt             # 마지막 탭·모드·수동 선택·⭐즐겨찾기·연도 필터·분석 진행 상태 저장
│   ├── Timeline.kt                 # 날짜별 타임라인 그룹·월 점프·달력 42칸·날짜별 장수 계산
│   ├── SafeDelete.kt               # 2단계 안전 삭제 정책 · ♻️ 휴지통 복원 규칙 · 🧐 삭제 전 최종 검토 규칙
│   ├── PhotoGenre.kt               # 🎨 v1.7.0 장르별 가중치 프리셋 (자동/아기·인물/여행·풍경/행사·일상)
│   └── YearAlbumExporter.kt        # 📚 Pictures/베스트앨범_{연도}/ 원본 복사 내보내기 (MediaStore/레거시)
├── analysis/
│   ├── PhotoFeatures.kt            # 특징 데이터 클래스 (얼굴 면적·정면 응시·따뜻한 색감·잘림 포함)
│   ├── PhotoAnalyzer.kt            # 256px 썸네일 디코딩 + ML Kit 얼굴 + 픽셀 특징
│   ├── PhotoScoring.kt             # 모드별 점수·지표·추천 이유 배지 + 💛 추억 추천 점수·감성 배지
│   ├── PhotoGrouping.kt            # 64-bit dHash + Anchor·Complete-Linkage 클러스터링 + 🔓 그룹 풀기
│   ├── MemoryRecommendation.kt     # 그룹 선택 상태(추천만/모두 남김/직접) · ⭐ 즐겨찾기 삭제 보호 규칙
│   ├── PhotoSessions.kt            # 📍 날짜·2시간·800m(또는 GPS 없으면 30분) 장면/나들이 세션 분리
│   ├── PlaceLabeler.kt             # 📍 오프라인 장소 라벨러 (234개 지역표 · Haversine)
│   ├── OutingSessions.kt           # 🎈 v1.6.0 나들이·장소 세션 나누기 · 자동 추천 장수
│   ├── OutingPicker.kt             # 🎈 v1.6.0 다중 베스트 선정 (장면·시간 분산 감점)
│   ├── TasteLearner.kt             # 🧠 v1.7.0 내 취향 학습 (5축 누적 · ±25% 가중치 보정)
│   ├── AutoCull.kt                 # ✂️ v1.7.0 예산형 Auto-Cull 규칙 (즐겨찾기 보호 · 확보 용량)
│   ├── StorageCleanup.kt           # 🧹 v1.7.0 오래된 스크린샷 · 대용량 사진 필터
│   └── SelfCheck.kt                # 🧪 자가 점검 (48항목)
└── ui/
    ├── Theme.kt                    # 따뜻한 화이트·소프트 옐로우·코랄 라이트/다크 테마
    ├── PhotoCleanerViewModel.kt    # 상태·분석 파이프라인·증분 캐시·이어하기·삭제·📚 연도 앨범 내보내기·취향 학습 누적
    ├── AutoCullSheet.kt            # ✂️ v1.7.0 Auto-Cull 드라이런 미리보기 시트
    └── PhotoCleanerApp.kt          # 권한 화면·4탭(추천/달력/타임라인/즐겨찾기)·장르·취향·정리 보기·스와이프·자가 점검
```

## ⚠️ 참고

- 추천 점수와 배지는 **참고용**입니다. 마음에 드는 컷은 언제든 토글로 남길 사진/지울 사진을 바꿀 수 있습니다.
- 삭제 승인창에서 "취소"를 누르면 아무 사진도 지워지지 않습니다.
- 기기에서 휴지통이 켜져 있으면 삭제한 사진은 휴지통에 머문 뒤 기간이 지나면 완전히 삭제됩니다.
- 새로 내보낸 `Pictures/베스트앨범_{연도}` 앨범은 폰 갤러리 앱에서 보이며, 앱의 앨범 목록에는 새로고침(`↻`) 후 나타납니다.
