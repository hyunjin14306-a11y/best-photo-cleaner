# 베스트 사진 정리기 (Best Photo Cleaner)

폰 갤러리 전체를 자동으로 불러와, 비슷한 연사·중복 사진(아기·인물·가족·여행)을 묶고
**가장 잘 나온 베스트 컷만 남겨** 나머지를 실제로 정리(휴지통/삭제)하는 네이티브 안드로이드 앱입니다.

- Kotlin + Jetpack Compose + Material 3
- Google ML Kit Face Detection (번들 모델 · 오프라인)
- 100% 온디바이스 · **네트워크 권한 없음**

---

## ✨ 핵심 기능

### 1. 갤러리 전체 자동 접근 (100장 제한 없음)
- `READ_MEDIA_IMAGES`(Android 13+) / `READ_EXTERNAL_STORAGE`(Android 12 이하) 런타임 권한 요청
- 권한 거부 시 안내 + 설정 화면 이동 버튼
- `MediaStore` 쿼리로 **앨범(버킷) 필터 · 날짜 범위 필터(최근 30일/90일/1년/2년)** 제공

### 2. 유사·중복 사진 그룹핑 & 베스트 컷 채점
- **64-bit dHash + Union-Find 클러스터링**
  - 촬영 시각(`DATE_TAKEN`, 없으면 `DATE_MODIFIED`)과 해밍 거리로 연사·유사 사진 묶기
  - 민감도 3단계: 엄격(≤8 · 연사 ≤20) / 보통(≤10 · 연사 ≤22) / 느슨(≤12 · 연사 ≤24)
  - 연사 창 30초, 4×4 색상 그리드 보조 판정
- **촬영 모드 3종**
  | 모드 | 가중치 | 사용 지표 |
  | --- | --- | --- |
  | 👶 아기·인물 | 선명도 40% · 노출 10% · 얼굴·표정 50% | ML Kit **눈 뜸 확률 · 웃음 확률** (눈 감으면 큰 감점, 활짝 웃으면 가산점) + 중앙부 라플라시안 선명도 |
  | 👨‍👩‍👧‍👦 가족·단체 | 선명도 42% · 노출 30% · 인물 균형 28% | 다인 얼굴 평균 눈 뜸/미소 + 멀티스케일 라플라시안 + 노출 클리핑 방지 |
  | ✈️ 여행·풍경 | 선명도 34% · 노출 20% · 색감 28% · 삼분할 18% | 라플라시안 선명도 + 노출 클리핑 + 색감(Hasan–Süsstrunk M) + 삼분할 구도 |
- **추천 이유 배지**: "환하게 웃음 · 눈 뜸 · 가장 또렷함" 같은 한 줄 이유를 그룹마다 표시
- 모드·민감도를 바꾸면 캐시된 특징으로 **즉시 재채점** (재분석 없음)

### 3. 실제 갤러리 정리 & 비교 UI
- 그룹별 카드, 타일 점수 배지, `남김 / 지움` 토글
- 사진을 누르면 **전체 화면 비교**(좌우 스와이프, 두 번 탭 확대, 지표 막대, "이 사진만 남기기")
- **실제 삭제**
  - Android 11+(API 30+): `MediaStore.createDeleteRequest()`로 시스템 공식 삭제 확인 다이얼로그 → 휴지통/삭제
  - Android 10(API 29): `RecoverableSecurityException` 복구 권한 요청으로 건별 승인
  - Android 9 이하(API 28-): `WRITE_EXTERNAL_STORAGE` 권한 후 직접 삭제

### 4. 🧪 자가 점검
앱 오른쪽 위 `🧪` 버튼으로 dHash 해밍 거리, 연사 창, 민감도 경계, Union-Find 그룹핑,
눈 뜸·웃음 채점, 모드별 가중치 합(1.0)을 앱 안에서 바로 확인할 수 있습니다.

---

## 🔒 보안 · 개인정보 (온디바이스)

- **`INTERNET` 권한을 넣지 않습니다.** 매니페스트에서 `tools:node="remove"`로 명시적으로 제거해,
  라이브러리가 합쳐 넣더라도 최종 APK에 네트워크 권한이 남지 않습니다. (빌드 워크플로가 병합 매니페스트를 검사)
- `android:allowBackup="false"` — 사진·앱 데이터가 클라우드 백업으로 나가지 않습니다.
- 사진 분석(ML Kit 얼굴 감지 포함)은 모두 **기기 안에서만** 실행됩니다. 번들 ML Kit 모델을 사용해 런타임 다운로드도 없습니다.
- `ACCESS_MEDIA_LOCATION`(사진 위치 정보) 권한은 요청하지 않습니다. (최소 권한)
- 삭제는 반드시 앱 확인창 → **안드로이드 시스템 확인창**을 거쳐야 실행됩니다.
- 소스·README·커밋 메시지에 개인 식별 정보를 포함하지 않습니다.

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
3. 폰에서 APK를 열고 "출처를 알 수 없는 앱 설치"를 허용한 뒤 설치합니다.
4. 앱을 열고 **사진 접근 권한 허용** → 갤러리 자동 로딩 → **사진 분석해서 베스트 컷 찾기**.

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
│   ├── PhotoModels.kt              # GalleryPhoto, ShootMode, Sensitivity, DatePeriod
│   └── GalleryRepository.kt        # MediaStore 전체 사진 쿼리 (앨범·날짜 메타)
├── analysis/
│   ├── PhotoFeatures.kt            # 특징 데이터 클래스
│   ├── PhotoAnalyzer.kt            # 256px 썸네일 디코딩 + ML Kit 얼굴 + 픽셀 특징
│   ├── PhotoScoring.kt             # 모드별 점수·지표·추천 이유 배지
│   ├── PhotoGrouping.kt            # 64-bit dHash + Union-Find 클러스터링
│   └── SelfCheck.kt                # 🧪 자가 점검
└── ui/
    ├── Theme.kt                    # 라이트/다크 Material 3 테마
    ├── PhotoCleanerViewModel.kt    # 상태·분석 파이프라인·삭제 흐름
    └── PhotoCleanerApp.kt          # 권한 화면·메인·비교 다이얼로그·자가 점검
```

## ⚠️ 참고

- 추천 점수와 배지는 **참고용**입니다. 마음에 드는 컷은 언제든 토글로 남길 사진/지울 사진을 바꿀 수 있습니다.
- 삭제 승인창에서 "취소"를 누르면 아무 사진도 지워지지 않습니다.
- 기기에서 휴지통이 켜져 있으면 삭제한 사진은 휴지통에 머문 뒤 기간이 지나면 완전히 삭제됩니다.
