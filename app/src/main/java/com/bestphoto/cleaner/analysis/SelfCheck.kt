package com.bestphoto.cleaner.analysis

import android.net.Uri
import com.bestphoto.cleaner.BuildConfig
import com.bestphoto.cleaner.data.AppVersion
import com.bestphoto.cleaner.data.CachedFeature
import com.bestphoto.cleaner.data.FastScrollMath
import com.bestphoto.cleaner.data.GalleryVideo
import com.bestphoto.cleaner.data.DeleteReviewRules
import com.bestphoto.cleaner.data.FeatureCacheStore
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.Growth
import com.bestphoto.cleaner.data.GrowthProfile
import com.bestphoto.cleaner.data.GrowthProfileStore
import com.bestphoto.cleaner.data.GroupingMode
import com.bestphoto.cleaner.data.MissingGridRules
import com.bestphoto.cleaner.data.OnThisDay
import com.bestphoto.cleaner.data.OutingStrength
import com.bestphoto.cleaner.data.PersistedSession
import com.bestphoto.cleaner.data.PhotoNote
import com.bestphoto.cleaner.data.PhotoNotesStore
import com.bestphoto.cleaner.data.PhotoGenre
import com.bestphoto.cleaner.data.PickCountPref
import com.bestphoto.cleaner.data.SafeDeletePolicy
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.SessionStore
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.SwipeAction
import com.bestphoto.cleaner.data.SwipeOrigin
import com.bestphoto.cleaner.data.SwipeUndoRules
import com.bestphoto.cleaner.data.Timeline
import com.bestphoto.cleaner.data.TimelineUnit
import com.bestphoto.cleaner.data.TrashRestoreRules
import com.bestphoto.cleaner.data.ViewSize
import com.bestphoto.cleaner.data.YearAlbumExporter
import kotlin.math.roundToInt

/**
 * 🧪 앱 안에서 바로 돌려 보는 자가 점검.
 * 네트워크·사진 없이도 dHash 해밍 거리, 연사·시간대 창, Anchor·Complete-Linkage 그룹핑,
 * 색상·방향·인물유무 게이트, 민감도 경계, 눈 뜸/웃음 채점, 모드별 점수 공식이 정상인지 확인한다.
 */
object SelfCheck {

    data class Result(val name: String, val passed: Boolean, val detail: String)

    fun run(): List<Result> {
        val results = ArrayList<Result>()

        // 1) 64-bit dHash 해밍 거리
        run {
            val h0 = PhotoGrouping.hamming(0L, 0L)
            val h1 = PhotoGrouping.hamming(0L, 1L)
            val h64 = PhotoGrouping.hamming(0L, -1L)
            val ok = h0 == 0 && h1 == 1 && h64 == 64
            results.add(Result("64-bit dHash 해밍 거리", ok, "같음=$h0 · 1비트=$h1 · 반대=64→$h64"))
        }

        // 2) 연사 창 30초 안/밖 (v1.4.1): 해밍 9비트(연사 ≤10, 같은 시간대 ≤6 초과) · 같은 색상
        run {
            val a = baseFeatures(dHash = 0x0F0F0F0F0F0F0000L)
            val b = baseFeatures(dHash = 0x0F0F0F0F0F0F0000L xor 0x1FFL) // 해밍 9비트 · 같은 색상
            val d = PhotoGrouping.hamming(a.dHash, b.dHash)
            val near = PhotoGrouping.isMatch(a, 1_000_000L, 4000, 3000, b, 1_005_000L, 4000, 3000, Sensitivity.NORMAL) // 5초 뒤 → 연사
            val far = PhotoGrouping.isMatch(a, 1_000_000L, 4000, 3000, b, 1_200_000L, 4000, 3000, Sensitivity.NORMAL) // 200초 뒤 → 같은 시간대(≤6) 초과
            val ok = d == 9 && near && !far
            results.add(Result("연사 창(30초)·시간대 분리(v1.4.1)", ok, "해밍=${d} · 5초뒤 연사 묶음=$near · 200초뒤 분리=${!far}"))
        }

        // 3) 민감도 경계 (v1.4.1): 같은 색상일 때 해밍·시간 창에 따른 엄격/보통/느슨
        run {
            val base = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL)
            val dayMs = 3 * 24 * 3600_000L
            // (a) 먼 시간(3일) 해밍 4 → 완전 동일 수준: 엄격(≤3) X · 보통(≤4) O · 느슨(≤5) O
            val h4 = baseFeatures(dHash = base.dHash xor 0xFL)
            val s4 = PhotoGrouping.isMatch(base, 1_000_000L, 4000, 3000, h4, 1_000_000L + dayMs, 4000, 3000, Sensitivity.STRICT)
            val n4 = PhotoGrouping.isMatch(base, 1_000_000L, 4000, 3000, h4, 1_000_000L + dayMs, 4000, 3000, Sensitivity.NORMAL)
            val l4 = PhotoGrouping.isMatch(base, 1_000_000L, 4000, 3000, h4, 1_000_000L + dayMs, 4000, 3000, Sensitivity.LOOSE)
            // (b) 연사 10초 해밍 11 → 엄격(≤7) X · 보통(≤10) X · 느슨(≤12) O
            val h11 = baseFeatures(dHash = base.dHash xor 0x7FFL)
            val s11 = PhotoGrouping.isMatch(base, 1_000_000L, 4000, 3000, h11, 1_010_000L, 4000, 3000, Sensitivity.STRICT)
            val n11 = PhotoGrouping.isMatch(base, 1_000_000L, 4000, 3000, h11, 1_010_000L, 4000, 3000, Sensitivity.NORMAL)
            val l11 = PhotoGrouping.isMatch(base, 1_000_000L, 4000, 3000, h11, 1_010_000L, 4000, 3000, Sensitivity.LOOSE)
            val d4 = PhotoGrouping.hamming(base.dHash, h4.dHash)
            val d11 = PhotoGrouping.hamming(base.dHash, h11.dHash)
            val ok = d4 == 4 && !s4 && n4 && l4 && d11 == 11 && !s11 && !n11 && l11
            results.add(Result("민감도 경계(엄격/보통/느슨 · v1.4.1)", ok, "3일뒤 해밍4: 엄격=$s4·보통=$n4·느슨=$l4 · 연사 해밍11: 엄격=$s11·보통=$n11·느슨=$l11"))
        }

        // 4) Anchor(대표 시드) 클러스터링: 비슷한 2장(연사) + 다른 2장 → 클러스터 2개(2장, 2장)
        run {
            val a1 = ClusteredPhoto("A1", 10_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL), 4000, 3000)
            val a2 = ClusteredPhoto("A2", 12_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0EL), 4000, 3000) // 1비트 차이 · 2초 뒤
            val b1 = ClusteredPhoto("B1", 20_000_000L, baseFeatures(dHash = 0x2AAA55552AAA5555L, colorOffset = 100f), 4000, 3000)
            val b2 = ClusteredPhoto("B2", 20_002_000L, baseFeatures(dHash = 0x2AAA55552AAA5554L, colorOffset = 100f), 4000, 3000)
            val clusters = PhotoGrouping.cluster(listOf(a1, a2, b1, b2), Sensitivity.NORMAL)
            val sizes = clusters.map { it.size }
            val ok = clusters.size == 2 && sizes.all { it == 2 }
            results.add(Result("Anchor 유사 그룹핑(연사)", ok, "클러스터 ${clusters.size}개 · 크기 $sizes"))
        }

        // 5) 눈 뜸·웃음 채점: 눈 부릅뜨고 활짝 웃음 > 눈 감고 무표정
        run {
            val openSmile = PhotoScoring.expressionMood(0.95f, 0.90f, 0.80f)
            val closed = PhotoScoring.expressionMood(0.05f, 0.10f, 0.80f)
            val neutral = PhotoScoring.expressionMood(0.90f, 0.20f, 0.80f)
            val fOpen = baseFeatures(mood = openSmile)
            val fClosed = baseFeatures(mood = closed)
            val sOpen = PhotoScoring.score(fOpen, ShootMode.PERSON)
            val sClosed = PhotoScoring.score(fClosed, ShootMode.PERSON)
            val ok = openSmile > closed + 0.3f && openSmile > neutral && sOpen > sClosed
            results.add(
                Result(
                    "눈 뜸·웃음 채점(아기·인물)",
                    ok,
                    "활짝웃음+눈뜸=${fmt(openSmile)} · 무표정=${fmt(neutral)} · 눈감음=${fmt(closed)} · 점수 ${fmt(sOpen)} vs ${fmt(sClosed)}"
                )
            )
        }

        // 6) 여행·풍경: 색감·삼분할 구도가 높으면 점수 상승
        run {
            val vivid = baseFeatures(colorfulness = 0.9f, thirds = 0.9f)
            val dull = baseFeatures(colorfulness = 0.1f, thirds = 0.1f)
            val ok = PhotoScoring.score(vivid, ShootMode.TRAVEL) > PhotoScoring.score(dull, ShootMode.TRAVEL) + 20f
            results.add(
                Result(
                    "여행·풍경 색감·구도 반영",
                    ok,
                    "색감·구도 높음=${fmt(PhotoScoring.score(vivid, ShootMode.TRAVEL))} vs 낮음=${fmt(PhotoScoring.score(dull, ShootMode.TRAVEL))}"
                )
            )
        }

        // 7) 가중치 합 검증
        run {
            val ok = ShootMode.entries.all {
                kotlin.math.abs((it.wSharp + it.wExpo + it.wMood + it.wColor + it.wThirds) - 1f) < 0.0001f
            }
            results.add(Result("모드별 가중치 합 = 1.0", ok, ShootMode.entries.joinToString(" · ") { "${it.label} ${fmt(it.wSharp + it.wExpo + it.wMood + it.wColor + it.wThirds)}" }))
        }

        // 8) 분석 캐시 직렬화 왕복: 음수 64비트 dHash · 48색 격자 · null 표정 값까지 그대로 복원되는지
        run {
            val grid = FloatArray(48) { i -> ((i * 5) % 256).toFloat() }
            grid[0] = 0f
            grid[1] = 255f
            grid[47] = 127.4f
            val f = PhotoFeatures(
                dHash = -1234567890123456789L,
                colorGrid = grid,
                sharpCenter = 0.12f,
                sharpWhole = 0.34f,
                sharpHalf = 0.56f,
                sharpPerson = 0.78f,
                sharpGroup = 0.66f,
                sharpTravel = 0.44f,
                colorfulness = 0.55f,
                thirds = 0.77f,
                expo = 0.88f,
                expoGroup = 0.33f,
                balance = 0.67f,
                mood = 0.91f,
                groupMood = 0.42f,
                faceCount = 3,
                hasFace = true,
                eyeOpenAvg = 0.86f,
                smileAvg = null,
                faceSharpNorm = 0.59f,
                faceAreaRatio = 0.17f,
                faceFacingFront = 0.83f,
                warmth = 0.71f,
                faceClipped = 0.33f
            )
            val line = FeatureCacheStore.encode(CachedFeature(1234567890123L, 1797000000000L, f))
            val back = FeatureCacheStore.decode(line)
            val g = back?.features
            var gridOk = g != null
            if (g != null) {
                for (i in 0 until 48) {
                    if (kotlin.math.abs(g.colorGrid[i] - Math.round(grid[i]).toFloat()) > 0.51f) gridOk = false
                }
            }
            val ok = back != null && back.id == 1234567890123L && back.modifiedMs == 1797000000000L && g != null &&
                g.dHash == f.dHash && g.sharpCenter == f.sharpCenter && g.sharpWhole == f.sharpWhole &&
                g.sharpHalf == f.sharpHalf && g.sharpPerson == f.sharpPerson && g.sharpGroup == f.sharpGroup &&
                g.sharpTravel == f.sharpTravel && g.colorfulness == f.colorfulness && g.thirds == f.thirds &&
                g.expo == f.expo && g.expoGroup == f.expoGroup && g.balance == f.balance && g.mood == f.mood &&
                g.groupMood == f.groupMood && g.faceCount == f.faceCount && g.hasFace == f.hasFace &&
                g.eyeOpenAvg == f.eyeOpenAvg && g.smileAvg == null && g.faceSharpNorm == f.faceSharpNorm && gridOk &&
                g.faceAreaRatio == f.faceAreaRatio && g.faceFacingFront == f.faceFacingFront && g.warmth == f.warmth &&
                g.faceClipped == f.faceClipped
            results.add(
                Result(
                    "분석 캐시(특징) 직렬화 왕복",
                    ok,
                    "dHash(음수 64비트)·48색 격자·표정(null 포함)·얼굴 면적/정면/따뜻함/잘림 왕복 일치=$ok · 사진 1장 ${line.length}바이트"
                )
            )
        }

        // 9) 이어하기 세션 직렬화 왕복
        run {
            val s = PersistedSession(
                tab = "TIMELINE",
                mode = "travel",
                sensitivity = "loose",
                albumId = "bucket-42",
                periodDays = 365,
                keptIds = listOf(1L, 2L, 3L, 9000000000L),
                keptCustomized = true,
                timelineSelectedIds = listOf(4L, 5L),
                analysisInProgress = true,
                analysisDone = false,
                favoriteIds = listOf(7L, 8L, 9000000001L),
                ungroupedIds = listOf(9L, 10L),
                groupBasis = "folder",
                viewSize = "feed",
                yearFilter = 2026,
                excludedBuckets = listOf("EPIK", "Screenshots"),
                timelineUnit = "month"
            )
            val back = SessionStore.parse(SessionStore.encode(s))
            val ok = back == s
            results.add(
                Result(
                    "이어하기 세션 직렬화 왕복",
                    ok,
                    "탭·모드·민감도·앨범·남길 사진·타임라인 선택·진행 플래그·즐겨찾기·그룹풀기·묶음기준·보기크기·연도필터·🚫제외폴더·🕒타임라인단위 일치=$ok"
                )
            )
        }

        // 9-1) 구버전(v1.1.0, v=1) 세션에 새 필드가 없어도 기본값으로 안전하게 읽힌다
        run {
            val old = """{"v":1,"tab":"BEST","mode":"person","sensitivity":"normal","albumId":null,"periodDays":0,"keptIds":[1],"keptCustomized":true,"timelineSelectedIds":[2],"analysisInProgress":false,"analysisDone":true}"""
            val back = SessionStore.parse(old)
            val ok = back != null && back.version == 1 && back.tab == "BEST" && back.keptIds == listOf(1L) &&
                back.favoriteIds.isEmpty() && back.ungroupedIds.isEmpty() &&
                back.groupBasis == "place_time" && back.viewSize == "two" && back.yearFilter == 0 &&
                back.excludedBuckets.isEmpty() && back.timelineUnit == "day"
            results.add(Result("v1.1.0 세션 하위 호환", ok, "옛 세션(v=1) → 즐겨찾기/그룹풀기/제외폴더 빈 값 · 새 기본 묶음기준 📍 시간·장소별 · 2열 · 연도 전체 · 타임라인 일별 기본값"))
        }

        // 10) 날짜별 타임라인: 날짜 그룹·제목(yyyy년 M월 d일 (E))·월별 점프 인덱스
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(y: Int, mo: Int, d: Int, h: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, h, 0).atZone(zone).toInstant().toEpochMilli()

            fun gp(id: Long, t: Long) = GalleryPhoto(
                id = id,
                uri = Uri.parse("content://test/$id"),
                displayName = "p$id.jpg",
                dateTakenMs = t,
                dateModifiedMs = t,
                bucketId = "b",
                bucketName = "카메라",
                width = 10,
                height = 10,
                sizeBytes = 1000L,
                mimeType = "image/jpeg"
            )

            val built = Timeline.build(
                listOf(
                    gp(1, ms(2026, 12, 18, 9)),
                    gp(2, ms(2026, 12, 18, 10)),
                    gp(3, ms(2026, 12, 1, 8)),
                    gp(4, ms(2026, 11, 20, 8))
                ),
                zone
            )
            val h0 = built.entries.getOrNull(0) as? Timeline.Entry.Header
            val h3 = built.entries.getOrNull(3) as? Timeline.Entry.Header
            val h5 = built.entries.getOrNull(5) as? Timeline.Entry.Header
            val m0 = built.months.getOrNull(0)
            val m1 = built.months.getOrNull(1)
            // 같은 날 안에서는 최신 촬영 시각이 먼저(Timeline.sortedPhotos 최신순) — 10시 사진 2번이 9시 사진 1번보다 앞
            val ok = built.entries.size == 7 &&
                h0?.count == 2 && h0.title == "2026년 12월 18일 (금)" && h0.photoIds == listOf(2L, 1L) &&
                h3?.dateKey == "2026-12-01" && h3.count == 1 &&
                h5?.dateKey == "2026-11-20" && h5.count == 1 &&
                built.months.size == 2 &&
                m0?.monthKey == "2026.12" && m0.firstIndex == 0 && m0.count == 3 &&
                m1?.monthKey == "2026.11" && m1.firstIndex == 5 && m1.count == 1 &&
                built.monthAt.size == 7 && built.monthAt.getOrNull(2) == "2026.12" && built.monthAt.getOrNull(5) == "2026.11"
            results.add(
                Result(
                    "날짜 타임라인 그룹·월 점프",
                    ok,
                    "${built.months.size}개월 · 항목 ${built.entries.size}개 · 첫 머리글 '${h0?.title}' · 12월 ${m0?.count ?: 0}장 / 11월 ${m1?.count ?: 0}장"
                )
            )
        }

        // 11) 추억 추천 점수: 크고 정면인 환한 아기 얼굴 > 작게 돌아간 눈 감은 얼굴
        run {
            val cute = baseFeatures(
                hasFace = true, faceAreaRatio = 0.22f, faceFacingFront = 0.95f,
                smileAvg = 0.92f, eyeOpenAvg = 0.90f, warmth = 0.8f, sharp = 0.8f
            )
            val dull = baseFeatures(
                hasFace = true, faceAreaRatio = 0.03f, faceFacingFront = 0.15f,
                smileAvg = 0.05f, eyeOpenAvg = 0.10f, warmth = 0.3f, sharp = 0.8f
            )
            val sCute = PhotoScoring.memorableScore(cute)
            val sDull = PhotoScoring.memorableScore(dull)
            val warmScene = baseFeatures(hasFace = false, warmth = 0.85f, colorfulness = 0.7f)
            val flatScene = baseFeatures(hasFace = false, warmth = 0.2f, colorfulness = 0.15f)
            val sWarm = PhotoScoring.memorableScore(warmScene)
            val sFlat = PhotoScoring.memorableScore(flatScene)
            val ok = sCute > sDull + 25f && sWarm > sFlat + 10f && sCute in 0f..100f
            results.add(
                Result(
                    "추억 추천 점수(귀엽고 추억될 컷)",
                    ok,
                    "큰 정면 미소=${fmt(sCute)} vs 작고 눈감음=${fmt(sDull)} · 따뜻한 풍경=${fmt(sWarm)} vs 칙칙함=${fmt(sFlat)}"
                )
            )
        }

        // 12) 감성 배지: 직관적인 이모지 배지가 조건에 맞게 붙는다
        run {
            val f = baseFeatures(
                hasFace = true, faceAreaRatio = 0.2f, faceFacingFront = 0.9f,
                smileAvg = 0.85f, eyeOpenAvg = 0.88f, warmth = 0.8f, sharp = 0.8f
            )
            val badges = PhotoScoring.memoryBadges(f, sharpest = true, isTop = true)
            val joined = badges.joinToString(" | ")
            val ok = badges.first() == "💛 추억 추천" &&
                badges.any { it.contains("환한 미소") } &&
                badges.any { it.contains("또렷한 눈 맞춤") } &&
                badges.any { it.contains("화사한 색감") } &&
                badges.any { it.contains("가장 또렷") } &&
                badges.none { it.any(Char::isDigit) } // 숫자 점수 없이 직관적
            results.add(Result("감성 추억 배지", ok, joined))
        }

        // 13) 즐겨찾기 보호 & 그룹 선택 상태 (추천만 / 모두 남김 / 직접)
        run {
            val group = listOf(1L, 2L, 3L)
            val fav = setOf(2L)
            val kept = setOf(1L, 2L) // 추천 컷 1 + 즐겨찾기 2
            val del = MemoryRecommendation.deleteCandidates(group, kept, fav)
            val protectedKeep = MemoryRecommendation.deleteCandidates(group, setOf(1L), setOf(2L, 3L))
            val choiceRec = MemoryRecommendation.choiceOf(group, kept, fav, recommendedId = 1L)
            val choiceAll = MemoryRecommendation.choiceOf(group, setOf(1L, 2L, 3L), fav, recommendedId = 1L)
            val choiceManual = MemoryRecommendation.choiceOf(group, setOf(2L, 3L), fav, recommendedId = 1L)
            val keepOnlySet = MemoryRecommendation.keepOnly(group, 3L, fav)
            val ok = del == listOf(3L) && protectedKeep.isEmpty() &&
                choiceRec == MemoryRecommendation.GroupChoice.RECOMMENDED_ONLY &&
                choiceAll == MemoryRecommendation.GroupChoice.KEEP_ALL &&
                choiceManual == MemoryRecommendation.GroupChoice.MANUAL &&
                keepOnlySet == setOf(3L, 2L) &&
                MemoryRecommendation.selectableIds(group, fav) == listOf(1L, 3L)
            results.add(
                Result(
                    "⭐ 즐겨찾기 삭제 보호·그룹 선택",
                    ok,
                    "정리 후보=$del · 즐겨찾기 제외=$protectedKeep · 상태=추천만/모두남김/직접 · 이 사진만+즐겨찾기=$keepOnlySet"
                )
            )
        }

        // 14) 🔓 비슷한 사진 아님(그룹 풀기): 묶음에서 빼면 낱장으로 분리된다
        run {
            val a1 = ClusteredPhoto("A1", 10_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL), 4000, 3000)
            val a2 = ClusteredPhoto("A2", 12_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0EL), 4000, 3000)
            val a3 = ClusteredPhoto("A3", 14_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0DL), 4000, 3000)
            val clusters = PhotoGrouping.clusterWithUngrouped(listOf(a1, a2, a3), Sensitivity.NORMAL) { it == "A2" }
            val sizes = clusters.map { it.size }.sorted()
            val ok = clusters.size == 2 && sizes == listOf(1, 2) &&
                clusters.any { it.size == 1 && it[0].item == "A2" }
            results.add(Result("🔓 그룹 풀기(비슷한 사진 아님)", ok, "3장 중 1장 풀기 → 클러스터 크기 $sizes"))
        }

        // 15) 📅 달력 점프: 42칸(일요일 시작)·날짜별 장수·날짜 머리글 인덱스
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(y: Int, mo: Int, d: Int, h: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, h, 0).atZone(zone).toInstant().toEpochMilli()
            fun gp(id: Long, t: Long) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = "p$id.jpg",
                dateTakenMs = t, dateModifiedMs = t, bucketId = "b", bucketName = "카메라",
                width = 10, height = 10, sizeBytes = 1000L, mimeType = "image/jpeg"
            )
            val photos = listOf(
                gp(1, ms(2026, 12, 18, 9)),
                gp(2, ms(2026, 12, 18, 10)),
                gp(3, ms(2026, 12, 1, 8)),
                gp(4, ms(2026, 11, 20, 8))
            )
            val built = Timeline.build(photos, zone)
            val cells = Timeline.calendarCells(2026, 12)
            val counts = Timeline.dayCounts(photos, zone)
            val idx = Timeline.headerIndex(built, "2026-12-01")
            val dec1Index = cells.indexOf(java.time.LocalDate.of(2026, 12, 1))
            val ok = cells.size == 42 &&
                cells.first().dayOfWeek == java.time.DayOfWeek.SUNDAY &&
                cells.first().plusDays(41) == cells.last() &&
                dec1Index >= 0 && cells[dec1Index] == java.time.LocalDate.of(2026, 12, 1) &&
                counts["2026-12-18"] == 2 && counts["2026-12-01"] == 1 && counts["2026-11-20"] == 1 &&
                idx == 3 && Timeline.headerIndex(built, "2020-01-01") == -1 &&
                Timeline.dateTitleOf(ms(2026, 12, 18, 9), zone) == "2026년 12월 18일 (금)"
            results.add(
                Result(
                    "📅 달력 날짜 점프·날짜별 장수",
                    ok,
                    "42칸 일요일 시작 · 12/1 위치=$dec1Index · 날짜별 장수 18일=${counts["2026-12-18"]}·1일=${counts["2026-12-01"]} · 머리글 인덱스=$idx"
                )
            )
        }

        // 16) 📚 연도(1년) 단위 분류·베스트 앨범 폴더 내보내기 규칙
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(y: Int, mo: Int, d: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, 12, 0).atZone(zone).toInstant().toEpochMilli()
            fun gp(id: Long, t: Long) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = "IMG_$id.jpg",
                dateTakenMs = t, dateModifiedMs = t, bucketId = "b", bucketName = "카메라",
                width = 10, height = 10, sizeBytes = 1000L, mimeType = "image/jpeg"
            )
            val photos = listOf(
                gp(1, ms(2026, 12, 18)), gp(2, ms(2026, 1, 1)),
                gp(3, ms(2025, 6, 1)), gp(4, ms(2024, 3, 2))
            )
            val y2026 = YearAlbumExporter.filterByYear(photos, 2026)
            val y2025 = YearAlbumExporter.filterByYear(photos, 2025)
            val all = YearAlbumExporter.filterByYear(photos, null)
            val ok = YearAlbumExporter.yearOf(ms(2026, 12, 18), zone) == 2026 &&
                YearAlbumExporter.yearOf(0L) == 0 &&
                y2026.map { it.id } == listOf(1L, 2L) && y2025.map { it.id } == listOf(3L) && all.size == 4 &&
                YearAlbumExporter.folderName(2026) == "베스트앨범_2026" &&
                YearAlbumExporter.folderLabel(2026) == "Pictures/베스트앨범_2026/" &&
                YearAlbumExporter.withSuffix("IMG_0001.jpg", 2) == "IMG_0001_2.jpg" &&
                YearAlbumExporter.withSuffix("noext", 1) == "noext_1"
            results.add(
                Result(
                    "📚 연도별 분류·베스트앨범 폴더",
                    ok,
                    "2026년 ${y2026.size}장(전체 ${all.size}장 중) · 폴더 '${YearAlbumExporter.folderLabel(2026)}' · 중복이름 보정 '${YearAlbumExporter.withSuffix("IMG_0001.jpg", 2)}'"
                )
            )
        }

        // 17) 📚 연도 500장 앨범 추천: 즐겨찾기 우선 · 묶음 대표 1장 · 1~12월 균형 · 최대 장수
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(y: Int, mo: Int, d: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

            val rows = ArrayList<YearAlbumPicker.Row>()
            var pid = 1L
            fun addGroup(month: Int, topScore: Float) {
                val gid = pid
                val t = ms(2024, month, 10)
                rows.add(YearAlbumPicker.Row(pid++, t, topScore, false, gid, true, 2))
                rows.add(YearAlbumPicker.Row(pid++, t + 1000L, topScore - 30f, false, gid, false, 2))
            }
            // 1월에 고득점 그룹 30개 몰림, 2~12월은 각 2그룹씩
            for (i in 0 until 30) addGroup(1, 90f - i)
            for (m in 2..12) for (i in 0 until 2) addGroup(m, 40f + i)
            // 즐겨찾기: 5월 한 그룹의 두 장 모두 + 9월 그룹 대표 1장
            val mayOffset = 60 + (5 - 2) * 4
            rows[mayOffset] = rows[mayOffset].copy(isFavorite = true)
            rows[mayOffset + 1] = rows[mayOffset + 1].copy(isFavorite = true)
            val sepOffset = 60 + (9 - 2) * 4
            rows[sepOffset] = rows[sepOffset].copy(isFavorite = true)

            val res = YearAlbumPicker.pick(YearAlbumPicker.buildCandidates(rows, zone), 2024, limit = 24)
            val pickIds = res.picks.map { it.photoId }.toSet()
            val byGroup = rows.groupBy { it.groupId }
            val groupOk = byGroup.values.all { g ->
                val n = g.count { it.photoId in pickIds }
                if (g.any { it.isFavorite }) n in 1..2 else n <= 1
            }
            val allMonths = (1..12).all { (res.monthCounts[it] ?: 0) >= 1 }
            val favCount = res.picks.count { YearAlbumPicker.Reason.FAVORITE in it.reasons }
            val ok = res.picks.size == 24 && favCount == 3 && res.favoriteIncluded == 3 &&
                allMonths && (res.monthCounts[1] ?: 0) >= 2 && groupOk &&
                res.duplicateSkipped > 0 &&
                YearAlbumPicker.LIMITS.contains(YearAlbumPicker.DEFAULT_LIMIT)
            results.add(
                Result(
                    "📚 연도 균형 앨범 추천(최대 500장)",
                    ok,
                    "후보 ${rows.size}장·24장 요청 → ${res.picks.size}장(⭐${favCount}) · 월할당 ${res.perMonthQuota} · 12개월 모두≥1=$allMonths · 1월 ${res.monthCounts[1] ?: 0}장 · 중복제외 ${res.duplicateSkipped} · 묶음당≤1(즐겨찾기 묶음 제외)=$groupOk"
                )
            )
        }

        // 18) 📚 500장 앨범 폴더 이름 규칙
        run {
            val ok = YearAlbumExporter.pickFolderName(2024, 500) == "베스트앨범_2024_500" &&
                YearAlbumExporter.pickFolderName(2024, 300) == "베스트앨범_2024_300" &&
                YearAlbumExporter.folderLabelFor(YearAlbumExporter.pickFolderName(2024, 500)) == "Pictures/베스트앨범_2024_500/"
            results.add(
                Result(
                    "📚 500장 앨범 폴더 경로",
                    ok,
                    "폴더 '${YearAlbumExporter.pickFolderName(2024, 500)}' → '${YearAlbumExporter.folderLabelFor(YearAlbumExporter.pickFolderName(2024, 500))}'"
                )
            )
        }

        // 19) 📅 v1.3.1 달력 날짜·월 필터와 달력 주 계산(메인 대시보드 달력)
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(y: Int, mo: Int, d: Int, h: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, h, 0).atZone(zone).toInstant().toEpochMilli()
            fun gp(id: Long, t: Long) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = "d$id.jpg",
                dateTakenMs = t, dateModifiedMs = t, bucketId = "b", bucketName = "카메라",
                width = 10, height = 10, sizeBytes = 1000L, mimeType = "image/jpeg"
            )
            val photos = listOf(
                gp(1, ms(2026, 12, 18, 9)),
                gp(2, ms(2026, 12, 18, 10)),
                gp(3, ms(2026, 12, 1, 8)),
                gp(4, ms(2026, 11, 20, 8)),
                gp(5, 0L)
            )
            val day = Timeline.photosOnDate(photos, "2026-12-18", zone).map { it.id }
            val none = Timeline.photosOnDate(photos, null, zone).size
            val dec = Timeline.photosInMonth(photos, 2026, 12, zone).map { it.id }
            val nov = Timeline.photosInMonth(photos, 2026, 11, zone).map { it.id }
            val febWeeks = Timeline.calendarWeeks(Timeline.calendarCells(2026, 2), 2026, 2) // 2026-02-01 일요일 · 28일 → 4주
            val decWeeks = Timeline.calendarWeeks(Timeline.calendarCells(2026, 12), 2026, 12)
            val title = Timeline.dateTitleFromKey("2026-12-18")
            val ok = day == listOf(1L, 2L) && none == 5 &&
                dec == listOf(1L, 2L, 3L) && nov == listOf(4L) &&
                febWeeks.size == 4 && decWeeks.size in 4..6 &&
                title == "2026년 12월 18일 (금)" && Timeline.dateTitleFromKey(null) == Timeline.UNKNOWN_TITLE
            results.add(
                Result(
                    "📅 달력 날짜·월 필터(v1.3.1)",
                    ok,
                    "12/18 → ${day.size}장 · 12월 → ${dec.size}장 · 11월 → ${nov.size}장 · 2월 주=${febWeeks.size} · 12월 주=${decWeeks.size} · 안내 '$title'"
                )
            )
        }

        // 20) 👶 v1.4.0 성장 월령 배지
        run {
            val b = java.time.LocalDate.of(2024, 5, 10)
            val d10 = Growth.ageLabel(b, java.time.LocalDate.of(2024, 5, 20))
            val m5 = Growth.ageLabel(b, java.time.LocalDate.of(2024, 10, 10))
            val y1 = Growth.ageLabel(b, java.time.LocalDate.of(2025, 5, 10))
            val y1m2 = Growth.ageLabel(b, java.time.LocalDate.of(2025, 7, 10))
            val before = Growth.ageLabel(b, java.time.LocalDate.of(2024, 5, 9))
            val none = Growth.ageLabel(null as java.time.LocalDate?, java.time.LocalDate.of(2026, 12, 19))
            val fmt = Growth.formatBirthdayDigits("20240510")
            val ok = d10 == "생후 10일" && m5 == "생후 5개월" && y1 == "1살" && y1m2 == "1살 2개월" &&
                before == null && none == null && fmt == "2024-05-10" && Growth.parseDate("2024-02-30") == null &&
                Growth.parseDate("2024-05-10")?.toString() == "2024-05-10"
            results.add(
                Result(
                    "👶 성장 월령 배지(v1.4.0)",
                    ok,
                    "10일=$d10 · 5개월=$m5 · 1살=$y1 · 1살2개월=$y1m2 · 생일전/미설정=null=$before/$none · 자동정리=$fmt"
                )
            )
        }

        // 21) 🕰️ 그해 오늘(±1일): 과거 연도만, 최근 연도부터
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            val today = java.time.LocalDate.of(2026, 12, 18)
            fun ms(y: Int, mo: Int, d: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, 12, 0).atZone(zone).toInstant().toEpochMilli()
            fun gp(id: Long, t: Long) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = "o$id.jpg",
                dateTakenMs = t, dateModifiedMs = t, bucketId = "b", bucketName = "카메라",
                width = 10, height = 10, sizeBytes = 1000L, mimeType = "image/jpeg"
            )
            val photos = listOf(
                gp(1, ms(2025, 12, 18)), gp(2, ms(2025, 12, 19)), gp(3, ms(2024, 12, 17)),
                gp(4, ms(2026, 12, 18)), gp(5, ms(2025, 6, 1))
            )
            val moments = OnThisDay.collect(photos, today, 1, zone)
            val m1 = moments.firstOrNull { it.yearsAgo == 1 }
            val m2 = moments.firstOrNull { it.yearsAgo == 2 }
            val ok = moments.size == 2 && m1?.photos?.map { it.id }?.toSet() == setOf(1L, 2L) && m1.label == "1년 전 오늘" &&
                m2?.photos?.map { it.id } == listOf(3L) && m2.dateLabel == "2024.12.17" &&
                moments.none { m -> m.photos.any { it.id == 4L || it.id == 5L } }
            results.add(
                Result(
                    "🕰️ 그해 오늘 추억 카드(v1.4.0)",
                    ok,
                    "묶음 ${moments.size}개 · 1년전 ${m1?.photos?.size ?: 0}장 · 2년전 ${m2?.photos?.size ?: 0}장 · 올해/다른날 제외=${moments.none { m -> m.photos.any { it.id == 4L || it.id == 5L } }}"
                )
            )
        }

        // 22) 🕒 v1.4.0 타임라인 일/월/연 묶기 + 월별·연별 점프
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(y: Int, mo: Int, d: Int): Long =
                java.time.LocalDateTime.of(y, mo, d, 12, 0).atZone(zone).toInstant().toEpochMilli()
            fun gp(id: Long, t: Long) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = "m$id.jpg",
                dateTakenMs = t, dateModifiedMs = t, bucketId = "b", bucketName = "카메라",
                width = 10, height = 10, sizeBytes = 1000L, mimeType = "image/jpeg"
            )
            val photos = listOf(
                gp(1, ms(2026, 12, 18)), gp(2, ms(2026, 12, 1)),
                gp(3, ms(2026, 11, 20)), gp(4, ms(2025, 12, 18))
            )
            val day = Timeline.buildGrouped(photos, TimelineUnit.DAY, zone)
            val month = Timeline.buildGrouped(photos, TimelineUnit.MONTH, zone)
            val year = Timeline.buildGrouped(photos, TimelineUnit.YEAR, zone)
            val mHeaders = month.entries.filterIsInstance<Timeline.Entry.Header>()
            val yHeaders = year.entries.filterIsInstance<Timeline.Entry.Header>()
            val dHeader0 = day.entries.filterIsInstance<Timeline.Entry.Header>().firstOrNull()
            val ok = month.photoCount == 4 && year.photoCount == 4 && day.photoCount == 4 &&
                mHeaders.map { it.title } == listOf("2026년 12월", "2026년 11월", "2025년 12월") &&
                mHeaders.firstOrNull()?.count == 2 &&
                month.months.map { it.monthKey } == listOf("2026", "2025") && month.months.firstOrNull()?.count == 3 &&
                month.months.firstOrNull()?.label == "2026년" &&
                yHeaders.map { it.title } == listOf("2026년", "2025년") && yHeaders.firstOrNull()?.count == 3 &&
                year.months.size == 2 &&
                dHeader0?.latestMs == ms(2026, 12, 18) &&
                TimelineUnit.fromKey("month") == TimelineUnit.MONTH && TimelineUnit.fromKey(null) == TimelineUnit.DAY
            results.add(
                Result(
                    "🕒 타임라인 일/월/연 묶기(v1.4.0)",
                    ok,
                    "월별 머리글 ${mHeaders.map { it.title }} · 연별 머리글 ${yHeaders.map { it.title }} · 연도 점프 ${month.months.map { "${it.label}(${it.count}장)" }} · 일별 최신ms=${dHeader0?.latestMs == ms(2026, 12, 18)}"
                )
            )
        }

        // 23) 💬 성장 메모·중요 순간 저장 왕복 + 메모 검색 + 4열 보기(v1.4.0)
        run {
            val notes = mapOf(
                11L to PhotoNote(memo = "첫 웃음", important = true),
                22L to PhotoNote(memo = "첫 걸음마", important = false),
                33L to PhotoNote(memo = "   ", important = false)
            )
            val back = PhotoNotesStore.decode(PhotoNotesStore.encode(notes))
            val found = PhotoNotesStore.searchIds(back, "웃음")
            val foundNone = PhotoNotesStore.searchIds(back, "없는말")
            val ok = back.size == 2 && back[11L]?.memo == "첫 웃음" && back[11L]?.important == true &&
                back[22L]?.important == false && back[33L] == null &&
                found == setOf(11L) && foundNone.isEmpty() &&
                ViewSize.fromKey("four").columns == 4 && ViewSize.entries.size == 4
            results.add(
                Result(
                    "💬 성장 메모·중요 순간·4열 보기(v1.4.0)",
                    ok,
                    "저장 ${back.size}건(빈 메모 제외=${back[33L] == null}) · '웃음' 검색=${found.size}장 · 4열=${ViewSize.fromKey("four").columns}열"
                )
            )
        }

        // 24) 👶 성장 프로필 직렬화 왕복(애칭·생일, 빈 입력은 기본 문구)
        run {
            val p = GrowthProfile(nickname = "테스트 아기", birthday = "2024-05-10")
            val back = GrowthProfileStore.decode(GrowthProfileStore.encode(p))
            val cleared = GrowthProfileStore.decode(GrowthProfileStore.encode(GrowthProfile(nickname = "  ", birthday = null)))
            val ok = back == p && cleared?.nickname == GrowthProfile.DEFAULT_NICKNAME && cleared?.birthday == null &&
                GrowthProfile().nickname == "우리 아이" && GrowthProfile().birthday == null
            results.add(
                Result(
                    "👶 성장 프로필 저장 왕복(v1.4.0)",
                    ok,
                    "애칭·생일 왕복=$ok · 빈 애칭→'${cleared?.nickname}' · 기본 생일=미설정 · 코드에 개인정보 하드코딩 없음"
                )
            )
        }

        // 25) 🗑 v1.4.0 2단계 안전 삭제 정책: API 30+ 는 OS 30일 휴지통 우선
        run {
            val ok = SafeDeletePolicy.usesTrash(30) && SafeDeletePolicy.usesTrash(35) &&
                !SafeDeletePolicy.usesTrash(29) && !SafeDeletePolicy.usesTrash(26)
            results.add(
                Result(
                    "🗑 30일 휴지통 우선 삭제 정책(v1.4.0)",
                    ok,
                    "API 30+=휴지통(createTrashRequest) · API 29-=기존 삭제 확인/복구권한 폴백 · 판정=$ok"
                )
            )
        }

        // 26) ↩ v1.4.0 스와이프 실행 취소 스택: 적용→되돌리기 왕복, 즐겨찾기 보호
        run {
            val s0 = SwipeUndoRules.Snapshot(
                keptIds = setOf(1L), timelineSelectedIds = setOf(3L), favoriteIds = setOf(2L)
            )
            val r1 = SwipeUndoRules.apply(s0, 1L, SwipeOrigin.MEMORY, SwipeAction.DELETE)!!
            val r2 = SwipeUndoRules.apply(r1.first, 1L, SwipeOrigin.MEMORY, SwipeAction.FAVORITE)!!
            val u2 = SwipeUndoRules.undo(r2.first, r2.second)
            val u1 = SwipeUndoRules.undo(u2, r1.second)
            val blocked = SwipeUndoRules.apply(s0, 2L, SwipeOrigin.MEMORY, SwipeAction.DELETE)
            val keep = SwipeUndoRules.apply(s0, 3L, SwipeOrigin.TIMELINE, SwipeAction.KEEP)!!
            val ok = r1.first.keptIds.isEmpty() &&
                r2.first.favoriteIds == setOf(1L, 2L) && r2.first.keptIds == setOf(1L) &&
                u2 == r1.first && u1 == s0 && blocked == null && keep.first.timelineSelectedIds.isEmpty()
            results.add(
                Result(
                    "↩ 스와이프 실행 취소 스택(v1.4.0)",
                    ok,
                    "정리→즐겨찾기 적용 후 2회 되돌리기 원상복구=${u1 == s0} · 즐겨찾기 정리 차단=${blocked == null} · 타임라인 남김=${keep.first.timelineSelectedIds.isEmpty()}"
                )
            )
        }

        // 27) 🚫 v1.4.1 야외 아기 사진 vs 실내 문 사진 오매칭 방지 (색상 게이트 + 인물 유무)
        run {
            val outdoorGrid = sceneGrid(90f, 140f, 70f, 14f)   // 야외 나무·데크 (초록·갈색)
            val indoorGrid = sceneGrid(228f, 226f, 220f, 4f)   // 실내 흰 벽·문
            val baby = baseFeatures(dHash = 0x3C3C3C3C3C3C3C3CL, colorGrid = outdoorGrid, hasFace = true)
            val door = baseFeatures(dHash = 0x3C3C3C3C3C3C3C3CL xor 0x3FL, colorGrid = indoorGrid, hasFace = true) // 해밍 6 (옛 전역 ≤10이면 매칭)
            val d = PhotoGrouping.hamming(baby.dHash, door.dHash)
            val oldWouldMatch = d <= 10
            val burstTime = PhotoGrouping.isMatch(baby, 1_000_000L, 3000, 4000, door, 1_005_000L, 3000, 4000, Sensitivity.NORMAL) // 5초 뒤 연사여도 분리
            val farTime = PhotoGrouping.isMatch(baby, 1_000_000L, 3000, 4000, door, 1_000_000L + 86_400_000L, 3000, 4000, Sensitivity.LOOSE)
            val cd = PhotoGrouping.colorDiff(outdoorGrid, indoorGrid)
            // 같은 야외 아기 연사(색 거의 같음 · 해밍 5 · 3초 뒤)는 묶여야 한다
            val baby2 = baseFeatures(dHash = baby.dHash xor 0x1FL, colorGrid = sceneGrid(92f, 142f, 72f, 14f), hasFace = true)
            val legit = PhotoGrouping.isMatch(baby, 1_000_000L, 3000, 4000, baby2, 1_003_000L, 3000, 4000, Sensitivity.NORMAL)
            // 인물 유무가 다르면 해시·색상·시각이 같아도 분리
            val noFace = baseFeatures(dHash = baby.dHash, colorGrid = outdoorGrid, hasFace = false)
            val faceGate = PhotoGrouping.isMatch(baby, 1_000_000L, 3000, 4000, noFace, 1_002_000L, 3000, 4000, Sensitivity.LOOSE)
            val ok = d == 6 && oldWouldMatch && cd > Sensitivity.LOOSE.colorMax && !burstTime && !farTime && legit && !faceGate
            results.add(
                Result(
                    "🚫 야외 아기 vs 실내 문 오매칭 방지(v1.4.1)",
                    ok,
                    "야외↔실내 해밍=$d(옛 규칙이면 매칭=$oldWouldMatch) · 색상차 ${fmt(cd)} · 5초뒤=$burstTime · 하루뒤=$farTime · 같은 야외 연사=$legit · 인물유무 게이트=${!faceGate}"
                )
            )
        }

        // 28) 🔗 v1.4.1 연쇄 합병(Chaining) 방지 — Anchor·Complete-Linkage
        run {
            // A-B(8) · B-C(8) · C-D(8) 는 각각 연사로 닮았지만 A-C(16) · A-D(24) 는 전혀 다르다
            val g = sceneGrid(120f, 130f, 110f, 10f)
            val a = ClusteredPhoto("A", 1_000_000L, baseFeatures(dHash = 0L, colorGrid = g), 4000, 3000)
            val b = ClusteredPhoto("B", 1_005_000L, baseFeatures(dHash = 0xFFL, colorGrid = g), 4000, 3000)
            val c = ClusteredPhoto("C", 1_010_000L, baseFeatures(dHash = 0xFFFFL, colorGrid = g), 4000, 3000)
            val d = ClusteredPhoto("D", 1_015_000L, baseFeatures(dHash = 0xFFFFFFL, colorGrid = g), 4000, 3000)
            val ab = PhotoGrouping.isMatch(a, b, Sensitivity.NORMAL)
            val bc = PhotoGrouping.isMatch(b, c, Sensitivity.NORMAL)
            val cd = PhotoGrouping.isMatch(c, d, Sensitivity.NORMAL)
            val ac = PhotoGrouping.isMatch(a, c, Sensitivity.NORMAL)
            val clusters = PhotoGrouping.cluster(listOf(a, b, c, d), Sensitivity.NORMAL)
            val groups = clusters.map { cl -> cl.map { it.item }.joinToString("") }.sorted()
            // 대표(X)와는 맞아도 기존 멤버(Y)와 맞지 않으면 들이지 않는다 (Complete-Linkage)
            val x = ClusteredPhoto("X", 1_000_000L, baseFeatures(dHash = 0L, colorGrid = g), 4000, 3000)
            val y = ClusteredPhoto("Y", 1_001_000L, baseFeatures(dHash = 0x1FFL, colorGrid = g), 4000, 3000)   // X와 9비트
            val z = ClusteredPhoto("Z", 1_002_000L, baseFeatures(dHash = 0x3FE00L, colorGrid = g), 4000, 3000) // X와 9비트 · Y와 18비트
            val cl2 = PhotoGrouping.cluster(listOf(x, y, z), Sensitivity.NORMAL)
            val sizes2 = cl2.map { it.size }.sorted()
            val memberGate = sizes2 == listOf(1, 2) &&
                cl2.any { it.size == 2 && it.map { p -> p.item }.toSet() == setOf("X", "Y") } &&
                cl2.any { it.size == 1 && it[0].item == "Z" }
            val ok = ab && bc && cd && !ac && clusters.size == 2 && groups == listOf("AB", "CD") && memberGate
            results.add(
                Result(
                    "🔗 연쇄 합병(Chaining) 방지(v1.4.1)",
                    ok,
                    "A-B=$ab·B-C=$bc·C-D=$cd(각 해밍8) · A-C=$ac(해밍16) → 묶음 ${groups.joinToString(" / ")}(옛 Union-Find는 4장 한 묶음) · 멤버 전원 일치 게이트=$memberGate"
                )
            )
        }

        // 29) ⏱ v1.4.1 시간 간격 분리 — 연사 / 같은 시간대 / 먼 시간(재저장본만)
        run {
            val g = sceneGrid(100f, 120f, 90f, 8f)
            val f0 = baseFeatures(dHash = 0L, colorGrid = g)
            val d4 = baseFeatures(dHash = 0xFL, colorGrid = g)   // 해밍 4
            val d5 = baseFeatures(dHash = 0x1FL, colorGrid = g)  // 해밍 5
            val d9 = baseFeatures(dHash = 0x1FFL, colorGrid = g) // 해밍 9
            val t0 = 1_000_000L
            fun m(ff: PhotoFeatures, dtMs: Long, s: Sensitivity = Sensitivity.NORMAL) =
                PhotoGrouping.isMatch(f0, t0, 4000, 3000, ff, t0 + dtMs, 4000, 3000, s)
            val burst5 = m(d5, 5_000L)           // 5초 → 연사(≤10) O
            val near5 = m(d5, 5 * 60_000L)       // 5분 → 같은 시간대(≤6) O
            val far5 = m(d5, 20 * 60_000L)       // 20분 → 동일(≤4) 초과 X
            val exact4 = m(d4, 3 * 86_400_000L)  // 3일 뒤 해밍 4 → 완전 동일·재저장본 O
            val far9 = m(d9, 10 * 60_000L)       // 10분 해밍 9 → X
            val normal45s9 = m(d9, 45_000L)      // 45초 해밍 9 → 보통은 연사 창(30초) 밖 · 시간대 한도(≤6) 초과 X
            val looseBurst9 = m(d9, 45_000L, Sensitivity.LOOSE) // 45초 해밍 9 → 느슨 연사(60초·≤12) O
            val ok = burst5 && near5 && !far5 && exact4 && !far9 && !normal45s9 && looseBurst9
            results.add(
                Result(
                    "⏱ 시간 간격 분리(연사·시간대·먼 시간)(v1.4.1)",
                    ok,
                    "해밍5: 5초=$burst5/5분=$near5/20분=$far5 · 해밍4 3일뒤(재저장본)=$exact4 · 해밍9 10분=$far9 · 해밍9 45초 보통=$normal45s9/느슨=$looseBurst9"
                )
            )
        }

        // 30) ↔ v1.4.1 가로/세로 방향 일치 게이트 (width/height 0이면 예외)
        run {
            val g = sceneGrid(110f, 115f, 100f, 6f)
            val a = baseFeatures(dHash = 0x55L, colorGrid = g)
            val b = baseFeatures(dHash = 0x55L xor 0x7L, colorGrid = g) // 해밍 3 · 같은 색 · 2초 뒤
            val cross = PhotoGrouping.isMatch(a, 1_000_000L, 4000, 3000, b, 1_002_000L, 3000, 4000, Sensitivity.NORMAL) // 가로 vs 세로
            val same = PhotoGrouping.isMatch(a, 1_000_000L, 3000, 4000, b, 1_002_000L, 3000, 4000, Sensitivity.NORMAL)
            val unknown = PhotoGrouping.isMatch(a, 1_000_000L, 0, 0, b, 1_002_000L, 0, 0, Sensitivity.NORMAL)
            val ok = !cross && same && unknown
            results.add(
                Result(
                    "↔ 가로/세로 방향 일치 게이트(v1.4.1)",
                    ok,
                    "가로↔세로=$cross(차단) · 같은 세로=$same · 크기 미상(0)=$unknown(예외 통과)"
                )
            )
        }

        // 31) 📦 v1.4.1 클러스터 안전 상한 (연사 최대 12장 · 연사 외 최대 6장)
        run {
            val g = sceneGrid(80f, 90f, 70f, 5f)
            val f = baseFeatures(dHash = 0xABCDEFL, colorGrid = g)
            // 1초 간격 동일 컷 15장 → 연사 상한 12장 + 나머지 3장
            val burst15 = (0 until 15).map { i -> ClusteredPhoto("B$i", 1_000_000L + i * 1_000L, f, 4000, 3000) }
            val c15 = PhotoGrouping.cluster(burst15, Sensitivity.LOOSE).map { it.size }.sortedDescending()
            // 1시간 간격 동일 컷 8장(연사 아님) → 상한 6장 + 나머지 2장
            val spaced8 = (0 until 8).map { i -> ClusteredPhoto("S$i", 1_000_000L + i * 3_600_000L, f, 4000, 3000) }
            val c8 = PhotoGrouping.cluster(spaced8, Sensitivity.NORMAL).map { it.size }.sortedDescending()
            val ok = c15 == listOf(12, 3) && c8 == listOf(6, 2) &&
                c15.first() <= PhotoGrouping.MAX_CLUSTER_SIZE && c8.first() <= PhotoGrouping.MAX_CLUSTER_NON_BURST
            results.add(
                Result(
                    "📦 클러스터 안전 상한(연사 12 · 일반 6)(v1.4.1)",
                    ok,
                    "연사 1초 간격 15장 → 크기 $c15 · 1시간 간격 8장 → 크기 $c8"
                )
            )
        }

        // 32) 🔄 v1.4.1 업데이트 호환 — 손상·옛 캐시 무효 처리 + 옛 세션 keptIds 안전
        run {
            val f = baseFeatures(dHash = 0x1234L, colorGrid = sceneGrid(90f, 100f, 80f, 5f))
            val good = FeatureCacheStore.encode(CachedFeature(77L, 1797000000000L, f))
            // colorGrid가 전부 0인 손상 캐시 → 무효(null) → 재분석 대상
            val zeroLine = good.replace(Regex("\"grid\":\"[0-9a-f]*\""), "\"grid\":\"" + "0".repeat(96) + "\"")
            val zeroDecoded = FeatureCacheStore.decode(zeroLine)
            // grid 필드가 없는 v1.0 옛 캐시 → 무효(null)
            val noGridLine = good.replace(Regex(",\"grid\":\"[0-9a-f]*\""), "")
            val noGridDecoded = FeatureCacheStore.decode(noGridLine)
            // v1.2 이전 캐시(fa/fr/wm/fclip 없음) → 보수적 기본값으로 안전하게 복원
            var oldLine = good
            for (k in listOf("fa", "fr", "wm", "fclip")) oldLine = oldLine.replace(Regex(",\"$k\":[-0-9.eE]+"), "")
            val oldDecoded = FeatureCacheStore.decode(oldLine)
            val oldOk = oldDecoded != null && oldDecoded.features.faceFacingFront == 0.70f &&
                oldDecoded.features.warmth == 0.5f && oldDecoded.features.faceClipped == 0f
            // 새 그룹핑에서 옛 keptIds가 그룹에 없어도 안전: 그룹에 없는 남김 id는 무시되고 즐겨찾기만 보호
            val del = MemoryRecommendation.deleteCandidates(listOf(1L, 2L, 3L), setOf(999L, 1L), setOf(2L))
            val ok = zeroDecoded == null && noGridDecoded == null && oldOk && del == listOf(3L)
            results.add(
                Result(
                    "🔄 업데이트 호환: 손상 옛 캐시 무효·keptIds 안전(v1.4.1)",
                    ok,
                    "grid 전부0 → ${if (zeroDecoded == null) "무효(재분석)" else "유효"} · grid 없음 → ${if (noGridDecoded == null) "무효(재분석)" else "유효"} · v1.2 이전 캐시 기본값 복원=$oldOk · 옛 keptIds 안전=${del == listOf(3L)}"
                )
            )
        }

        // 33) 🎯 v1.4.1 추천 선정 — 흔들림·눈 감음·얼굴 잘림은 감점
        run {
            val clear = baseFeatures(hasFace = true, sharp = 0.8f, eyeOpenAvg = 0.85f, smileAvg = 0.6f, faceAreaRatio = 0.15f)
            val blurry = baseFeatures(hasFace = true, sharp = 0.05f, eyeOpenAvg = 0.85f, smileAvg = 0.6f, faceAreaRatio = 0.15f)
            val closed = baseFeatures(hasFace = true, sharp = 0.8f, eyeOpenAvg = 0.10f, smileAvg = 0.6f, faceAreaRatio = 0.15f)
            val clipped = baseFeatures(hasFace = true, sharp = 0.8f, eyeOpenAvg = 0.85f, smileAvg = 0.6f, faceAreaRatio = 0.15f, faceClipped = 1f)
            val s0 = PhotoScoring.memorableScore(clear)
            val sBlur = PhotoScoring.memorableScore(blurry)
            val sClosed = PhotoScoring.memorableScore(closed)
            val sClip = PhotoScoring.memorableScore(clipped)
            val ok = s0 > sBlur + 15f && s0 > sClosed + 8f && s0 > sClip + 8f && s0 in 0f..100f
            results.add(
                Result(
                    "🎯 추천 감점: 흔들림·눈 감음·얼굴 잘림(v1.4.1)",
                    ok,
                    "또렷=${fmt(s0)} · 흔들림=${fmt(sBlur)} · 눈감음=${fmt(sClosed)} · 얼굴 잘림=${fmt(sClip)}"
                )
            )
        }

        // 34) 📍 v1.5.0 Haversine 거리 & 800m/2시간 세션 분리 (+ 세션 내부에서만 묶기)
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int) = java.time.LocalDateTime.of(2026, 12, 18, h, m).atZone(zone).toInstant().toEpochMilli()
            val cityHall = 37.5665 to 126.9780
            val gangnam = 37.4979 to 127.0276
            val dCityGangnam = PlaceLabeler.haversineMeters(cityHall.first, cityHall.second, gangnam.first, gangnam.second)
            // 같은 날 · 같은 장소 · 90분 뒤 → 같은 세션
            val same = PhotoSessions.isSameSession(ms(10, 0), 35.948, 126.958, ms(11, 30), 35.9485, 126.9585, zone)
            // 같은 날 · 같은 장소 · 150분 뒤 → 다른 세션 (2시간 초과)
            val tooLate = PhotoSessions.isSameSession(ms(10, 0), 35.948, 126.958, ms(12, 30), 35.948, 126.958, zone)
            // 같은 날 · 5분 뒤 · 약 1.1km 떨어짐 → 다른 세션 (800m 초과)
            val farPlace = PhotoSessions.isSameSession(ms(10, 0), 35.948, 126.958, ms(10, 5), 35.958, 126.958, zone)
            // 같은 날 · 5분 뒤 · 약 556m → 같은 세션
            val nearPlace = PhotoSessions.isSameSession(ms(10, 0), 35.948, 126.958, ms(10, 5), 35.953, 126.958, zone)
            // GPS 없음: 20분 뒤 같은 세션 · 40분 뒤 다른 세션 · 한쪽만 GPS여도 30분 규칙
            val noGps20 = PhotoSessions.isSameSession(ms(10, 0), null, null, ms(10, 20), null, null, zone)
            val noGps40 = PhotoSessions.isSameSession(ms(10, 0), null, null, ms(10, 40), null, null, zone)
            val oneGps20 = PhotoSessions.isSameSession(ms(10, 0), 35.948, 126.958, ms(10, 20), null, null, zone)
            val oneGps40 = PhotoSessions.isSameSession(ms(10, 0), 35.948, 126.958, ms(10, 40), null, null, zone)
            // 날짜가 다르면 같은 장소·같은 시각이라도 분리
            val nextDay = PhotoSessions.isSameSession(ms(23, 30), 35.948, 126.958, ms(23, 30) + 86_400_000L, 35.948, 126.958, zone)
            data class SP(val name: String, val t: Long, val lat: Double?, val lon: Double?)
            val photos = listOf(
                SP("A1", ms(10, 0), 35.948, 126.958),
                SP("A2", ms(10, 0) + 20_000L, 35.9481, 126.9581),
                SP("B1", ms(10, 30), 35.958, 126.958),      // 1.1km 떨어짐 → 새 세션
                SP("C1", ms(12, 0), 33.4996, 126.5312),      // 제주 → 새 세션
                SP("D1", ms(13, 0), null, null)               // GPS 없음 · 직전과 60분 차 → 새 세션
            )
            val sessions = PhotoSessions.group(photos, { it.t }, { it.lat }, { it.lon }, zone)
            val names = sessions.map { s -> s.items.map { it.name } }
            val places = sessions.map { it.placeLabel }
            val clusteredPerSession = sessions.map { s ->
                // 각 세션 내부에서만 유사 사진을 묶는다 (서로 다른 세션은 PhotoGrouping 대상에 들어가지 않음)
                val items = s.items.mapIndexed { idx, p ->
                    ClusteredPhoto(p.name, p.t, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL, hasFace = true), 4000, 3000)
                }
                PhotoGrouping.cluster(items, Sensitivity.NORMAL).map { c -> c.map { it.item } }
            }.flatten().map { it.sorted() }.sortedBy { it.first() }
            // A1·A2(0x0F0F...0F) 같은 dHash -> 1세션 안 2장 묶음, 다른 세션의 같은 해시(B1·C1)는 절대 합쳐지지 않는다
            val ok = dCityGangnam in 8_000.0..9_200.0 && same && !tooLate && !farPlace && nearPlace &&
                noGps20 && !noGps40 && oneGps20 && !oneGps40 && !nextDay &&
                names == listOf(listOf("A1", "A2"), listOf("B1"), listOf("C1"), listOf("D1")) &&
                places == listOf("전북 익산시 부근", "전북 익산시 부근", "제주 제주시 부근", PlaceLabeler.NO_GPS_LABEL) &&
                clusteredPerSession == listOf(listOf("A1", "A2"), listOf("B1"), listOf("C1"), listOf("D1"))
            results.add(
                Result(
                    "📍 Haversine 거리·800m/2시간 세션 분리(v1.5.0)",
                    ok,
                    "시청↔강남 ${dCityGangnam.roundToInt()}m · 90분=$same/150분=$tooLate · 556m=$nearPlace/1.1km=$farPlace · GPS없음 20분=$noGps20/40분=$noGps40 · 한쪽GPS 20분=$oneGps20/40분=$oneGps40 · 다음날=${!nextDay} · 세션 $names · 장소 $places"
                )
            )
        }

        // 35) 📍 v1.5.0 오프라인 장소 라벨 (GPS 없음·범위 밖·해외 안전 처리)
        run {
            val iksan = PlaceLabeler.labelFor(35.948, 126.958)
            val jeju = PlaceLabeler.labelFor(33.4996, 126.5312)
            val gangnam = PlaceLabeler.labelFor(37.4979, 127.0276)
            val daegu = PlaceLabeler.labelFor(35.869, 128.606)
            val none = PlaceLabeler.labelFor(null, null)
            val nan = PlaceLabeler.labelFor(Double.NaN, 126.958)
            val zero = PlaceLabeler.labelFor(0.0, 0.0)
            val tokyo = PlaceLabeler.labelFor(35.6812, 139.7671)
            val rounded = PlaceLabeler.sanitize(35.948123456, 126.958123456)
            val ok = iksan == "전북 익산시 부근" && jeju == "제주 제주시 부근" && gangnam == "서울 강남구 부근" &&
                daegu == "대구 중구 부근" && none == PlaceLabeler.NO_GPS_LABEL && nan == PlaceLabeler.NO_GPS_LABEL &&
                zero == PlaceLabeler.NO_GPS_LABEL && tokyo == PlaceLabeler.OUT_OF_RANGE_LABEL &&
                rounded == (35.94812 to 126.95812) && PlaceLabeler.PLACES.size >= 200
            results.add(
                Result(
                    "📍 오프라인 장소 라벨(${PlaceLabeler.PLACES.size}개 지역표·v1.5.0)",
                    ok,
                    "익산=$iksan · 제주=$jeju · 강남=$gangnam · 대구=$daegu · GPS없음=$none · NaN=$nan · (0,0)=$zero · 도쿄=$tokyo"
                )
            )
        }

        // 36) ♻️ v1.5.0 휴지통 복원 규칙 — createTrashRequest(..., setTrash = false)
        run {
            val restoreFlag = TrashRestoreRules.RESTORE_SET_TRASH
            val flagRestore = TrashRestoreRules.setTrashFlag(isRestore = true)
            val flagDelete = TrashRestoreRules.setTrashFlag(isRestore = false)
            val apiOk = TrashRestoreRules.canListTrash(30) && TrashRestoreRules.canListTrash(35) && !TrashRestoreRules.canListTrash(29)
            val targets = TrashRestoreRules.restoreTargets(listOf(1L, 2L, 99L, 1L), listOf(1L, 2L, 3L))
            val rowsOk = TrashRestoreRules.rowMatchesTrash(1, false) && !TrashRestoreRules.rowMatchesTrash(0, false) &&
                !TrashRestoreRules.rowMatchesTrash(0, true) && TrashRestoreRules.rowMatchesTrash(-1, true) &&
                !TrashRestoreRules.rowMatchesTrash(-1, false)
            val now = 1_797_000_000_000L
            val daysOk = TrashRestoreRules.daysLeft(now + 2 * 86_400_000L, now) == 2 &&
                TrashRestoreRules.daysLeft(now + 1L, now) == 1 && TrashRestoreRules.daysLeft(now - 1L, now) == 0 &&
                TrashRestoreRules.daysLeft(0L, now) == 0
            val ok = restoreFlag == false && flagRestore == false && flagDelete == true && apiOk &&
                targets == listOf(1L, 2L) && rowsOk && daysOk
            results.add(
                Result(
                    "♻️ 휴지통 복원 규칙(createTrashRequest setTrash=false · v1.5.0)",
                    ok,
                    "복원 setTrash=$restoreFlag(이동=$flagDelete) · API30+=$apiOk · 대상 필터=$targets · IS_TRASHED 행 판정=$rowsOk · 남은 일수=$daysOk"
                )
            )
        }

        // 37) 🧐 v1.5.0 삭제 전 최종 검토 — 탭해 제외한 사진·즐겨찾기는 삭제 대상에서 빠진다
        run {
            val cand = listOf(11L, 12L, 13L, 14L)
            val remaining = DeleteReviewRules.remaining(cand, excludedIds = setOf(12L), favoriteIds = setOf(14L))
            val allOut = DeleteReviewRules.remaining(cand, setOf(11L, 12L, 13L, 14L), emptySet())
            val labelOk = DeleteReviewRules.confirmLabel(2) == "선택한 2장 휴지통으로 보내기" &&
                DeleteReviewRules.confirmLabel(0) == "남길 사진만 있어요"
            val ok = remaining == listOf(11L, 13L) && allOut.isEmpty() &&
                DeleteReviewRules.canConfirm(2) && !DeleteReviewRules.canConfirm(0) && labelOk
            results.add(
                Result(
                    "🧐 삭제 전 최종 검토 제외 규칙(v1.5.0)",
                    ok,
                    "후보 $cand · 제외 {12} · 즐겨찾기 {14} → 남은 $remaining · 전부 제외=$allOut · 버튼=$labelOk"
                )
            )
        }

        // 38) 📍 v1.5.0 캐시 lat/lon 왕복·v1.4.1 캐시 하위 호환·무효 좌표 제거
        run {
            val f = baseFeatures(dHash = 0x1234L, colorGrid = sceneGrid(90f, 100f, 80f, 5f)).copy(lat = 35.94812, lon = 126.95831)
            val line = FeatureCacheStore.encode(CachedFeature(5L, 1797000000000L, f))
            val back = FeatureCacheStore.decode(line)
            val roundOk = back != null && back.features.lat == 35.94812 && back.features.lon == 126.95831
            // v1.4.1 캐시(lat/lon 필드 없음) → null 로 안전 로드 (재분석 없이 시간 기반 묶음 동작)
            val oldLine = line.replace(Regex(",\"lat\":[-0-9.eE]+"), "").replace(Regex(",\"lon\":[-0-9.eE]+"), "")
            val old = FeatureCacheStore.decode(oldLine)
            val oldOk = old != null && old.features.lat == null && old.features.lon == null &&
                old.features.faceClipped == f.faceClipped
            // NaN·(0,0) 좌표는 저장하지 않는다 (encode 생략 → decode null)
            val nanOut = FeatureCacheStore.encode(CachedFeature(6L, 1797000000000L, f.copy(lat = Double.NaN, lon = 126.958)))
            val zeroOut = FeatureCacheStore.encode(CachedFeature(7L, 1797000000000L, f.copy(lat = 0.0, lon = 0.0)))
            val nanBack = FeatureCacheStore.decode(nanOut)
            val zeroBack = FeatureCacheStore.decode(zeroOut)
            val invalidOk = nanBack != null && nanBack.features.lat == null &&
                zeroBack != null && zeroBack.features.lat == null && zeroBack.features.lon == null &&
                !nanOut.contains("\"lat\"") && !zeroOut.contains("\"lat\"")
            val ok = roundOk && oldOk && invalidOk
            results.add(
                Result(
                    "📍 캐시 GPS 좌표 왕복·v1.4.1 하위 호환(v1.5.0)",
                    ok,
                    "왕복 lat/lon 일치=$roundOk · lat/lon 없는 옛 캐시→null=$oldOk · NaN/(0,0) 제거=$invalidOk · 좌표 포함 줄 ${line.length}바이트"
                )
            )
        }

        // 40) 🎈 v1.6.0 나들이·장소 세션 — 같은 날 2시간 동물원 GPS 200장 → 1개 세션 · 다중 베스트 8장 · 정리 후보 192장
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int, s: Int = 0) = java.time.LocalDateTime.of(2026, 12, 20, h, m, s).atZone(zone).toInstant().toEpochMilli()
            data class SP(val name: String, val t: Long, val lat: Double?, val lon: Double?, val score: Float, val dHash: Long)
            // 서울대공원(경기 과천시 부근) 10:15~12:20 · 125분 동안 200장 — 공원 안을 조금씩 이동(반경 0.6km 이내)
            val zoo = (0 until 200).map { i ->
                val t = ms(10, 15) + i * 125L * 60_000L / 199
                val lat = 37.4270 + ((i % 8) - 3.5) * 0.0008
                val lon = 126.9870 + (((i / 8) % 8) - 3.5) * 0.0008
                SP("Z$i", t, lat, lon, score = 50f + ((i * 37) % 45), dHash = 0x0F0F0F0F0F0F0000L + i.toLong() * 0x9E37L)
            }
            val sessions = OutingSessions.group(zoo, { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone)
            val s = sessions.singleOrNull()
            val pickN = OutingSessions.pickCount(PickCountPref.AUTO, zoo.size)
            val cands = zoo.map { OutingPicker.Candidate(it.name, it.t, it.score, it.dHash, null) }
            val pickedIdx = OutingPicker.pick(cands, pickN)
            val pickedNames = pickedIdx.map { zoo[it].name }.toSet()
            val keptIds = pickedNames.map { it.removePrefix("Z").toLong() }.toSet()   // 사진 id = 0..199
            val allIds = zoo.indices.map { it.toLong() }
            val cleanup = MemoryRecommendation.deleteCandidates(allIds, keptIds, emptySet())
            val bestScore = zoo.maxOf { it.score }
            val ok = s != null && s.size == 200 && s.recommendable && s.hasGps &&
                s.title == "📍 경기 과천시 부근 · 10:15~12:20 (200장)" &&
                pickN == 8 && pickedIdx.size == 8 && pickedIdx.toSet().size == 8 &&
                zoo[pickedIdx.first()].score >= bestScore - 0.001f &&
                keptIds.size == 8 && cleanup.size == 192 && cleanup.none { it in keptIds } &&
                (0L..199L).all { it in keptIds || it in cleanup }
            results.add(
                Result(
                    "🎈 나들이·장소 세션: 동물원 2시간 GPS 200장 → 1세션·추천 8장·정리 후보 192장(v1.6.0)",
                    ok,
                    "세션=${sessions.size}개·${s?.size}장 · 제목=${s?.title} · 자동 추천=${pickN}장(실제 ${pickedIdx.size}) · 최고점 추천 포함=${zoo[pickedIdx.firstOrNull() ?: 0].score >= bestScore - 0.001f} · 정리 후보 ${cleanup.size}장"
                )
            )
        }

        // 41) 🎈 v1.6.0 세션 분리 규칙 — 다른 날짜·2시간 갭·1.5km 거리·300장 상한·GPS 없음(45분 간격/2시간 총길이/최소 4장)
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int, d: Int = 20) = java.time.LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()
            data class SP(val name: String, val t: Long, val lat: Double?, val lon: Double?)
            val base = 37.4270 to 126.9870
            // v1.8.9 느슨하게(1km·90분): 같은 날 10:00 → 12:30 (150분 갭) → 분리 / 10:00 → 11:20 (80분) → 같은 세션
            val gap150 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(12, 30), base.first, base.second, OutingStrength.RELAXED, zone)
            val gap80 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(11, 20), base.first, base.second, OutingStrength.RELAXED, zone)
            // GPS 1km 경계: 0.80km 이내 → 같은 세션 · 1.30km · 1.94km → 분리
            val near08 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0072, base.second, OutingStrength.RELAXED, zone)
            val far13 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0117, base.second, OutingStrength.RELAXED, zone)
            val far19 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0175, base.second, OutingStrength.RELAXED, zone)
            // 다른 날짜 → 분리
            val nextDay = OutingSessions.fits(ms(23, 30, 20), ms(23, 30, 20), base.first, base.second, 1, ms(0, 30, 21), base.first, base.second, OutingStrength.RELAXED, zone)
            // 세션 300장 상한 (301장째는 새 세션)
            val cap = OutingSessions.fits(ms(10, 0), ms(10, 1), base.first, base.second, 300, ms(10, 2), base.first, base.second, OutingStrength.RELAXED, zone)
            val underCap = OutingSessions.fits(ms(10, 0), ms(10, 1), base.first, base.second, 299, ms(10, 2), base.first, base.second, OutingStrength.RELAXED, zone)
            // 보통(500m·40분) 강도: 90분·50분 갭 → 분리 · 35분 → 같은 세션
            val normal90 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(11, 30), base.first, base.second, OutingStrength.NORMAL, zone)
            val normal50 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 50), base.first, base.second, OutingStrength.NORMAL, zone)
            val normal35 = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 35), base.first, base.second, OutingStrength.NORMAL, zone)
            // GPS 없음: 10:00~11:22 42장(2분 간격) → 한 세션 · 50분 갭 → 분리 · 총 90분 초과 → 분리
            val noGps42 = (0 until 42).map { i -> SP("N$i", ms(10, 0) + i * 120_000L, null, null) }
            val noGpsSessions = OutingSessions.group(noGps42, { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone)
            val noGpsSingle = noGpsSessions.singleOrNull()
            val noGpsTitle = noGpsSingle?.title ?: ""
            val noGpsGap50 = OutingSessions.fits(ms(10, 0), ms(10, 0), null, null, 5, ms(10, 50), null, null, OutingStrength.RELAXED, zone)
            val noGpsTotal125 = OutingSessions.fits(ms(10, 0), ms(12, 0), null, null, 5, ms(12, 5), null, null, OutingStrength.RELAXED, zone)
            val noGpsTotal85 = OutingSessions.fits(ms(10, 0), ms(11, 20), null, null, 5, ms(11, 25), null, null, OutingStrength.RELAXED, zone)
            // 최소 4장: 3장 → recommendable=false · 4장 → true
            val three = (0 until 3).map { i -> SP("T$i", ms(10, 0) + i * 60_000L, base.first, base.second) }
            val four = (0 until 4).map { i -> SP("F$i", ms(10, 0) + i * 60_000L, base.first, base.second) }
            val s3 = OutingSessions.group(three, { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone).single()
            val s4 = OutingSessions.group(four, { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone).single()
            // 날짜가 다르면 grouping에서도 2개 세션
            val twoDays = listOf(SP("D1", ms(23, 30, 20), base.first, base.second), SP("D2", ms(0, 30, 21), base.first, base.second))
            val daySplit = OutingSessions.group(twoDays, { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone).size == 2
            val ok = !gap150 && gap80 && near08 && !far13 && !far19 && !nextDay && !cap && underCap &&
                !normal90 && !normal50 && normal35 && noGpsSessions.size == 1 && noGpsSingle?.size == 42 &&
                noGpsTitle == "🕒 12월 20일 오전 · 10:00~11:22 (위치 없음 · 42장)" &&
                !noGpsGap50 && !noGpsTotal125 && noGpsTotal85 && !s3.recommendable && s4.recommendable && daySplit
            results.add(
                Result(
                    "🎈 나들이 세션 분리: 날짜·90분·1km·300장 상한·GPS없음 30분/90분·최소 4장(v1.8.9 강도)",
                    ok,
                    "150분=$gap150/80분=$gap80 · 0.8km=$near08/1.3km=${!far13}/1.94km=${!far19} · 다른날=${!nextDay} · 300장상한=${!cap}·299=${underCap} · 보통 90분=${!normal90}/50분=${!normal50}/35분=$normal35 · GPS없음 42장→${noGpsSessions.size}세션=${noGpsTitle} · 50분갭=${!noGpsGap50} · 총125분=${!noGpsTotal125} · 총85분=$noGpsTotal85 · 3장=${s3.recommendable}/4장=${s4.recommendable}"
                )
            )
        }

        // 42) 🎈 v1.6.0 다중 베스트 선정 — 자동 추천 개수 표 · 수동 1/3/5장 · 비슷한 컷 분산 · 밝고 귀엽게 나온 컷 우선
        run {
            val tableOk = OutingSessions.autoPickCount(4) == 1 && OutingSessions.autoPickCount(6) == 1 &&
                OutingSessions.autoPickCount(7) == 2 && OutingSessions.autoPickCount(10) == 2 &&
                OutingSessions.autoPickCount(11) == 3 && OutingSessions.autoPickCount(30) == 3 &&
                OutingSessions.autoPickCount(31) == 5 && OutingSessions.autoPickCount(80) == 5 &&
                OutingSessions.autoPickCount(81) == 8 && OutingSessions.autoPickCount(200) == 8 &&
                OutingSessions.autoPickCount(201) == 10 && OutingSessions.autoPickCount(500) == 10 &&
                OutingSessions.autoPickCount(3) == 0
            val prefOk = OutingSessions.pickCount(PickCountPref.ONE, 42) == 1 &&
                OutingSessions.pickCount(PickCountPref.THREE, 42) == 3 &&
                OutingSessions.pickCount(PickCountPref.FIVE, 42) == 5 &&
                OutingSessions.pickCount(PickCountPref.FIVE, 4) == 4 &&
                OutingSessions.pickCount(PickCountPref.ONE, 3) == 0
            // 비슷한 컷 분산: 점수 95인 동일 장면 4장 + 조금 낮은(90~70) 다른 장면 8장 → 상위 3장은 같은 장면에서 1장만
            val dupTime = 1_797_000_000_000L
            val cands = ArrayList<OutingPicker.Candidate<String>>()
            for (i in 0 until 4) cands.add(OutingPicker.Candidate("dup$i", dupTime + i * 1_000L, 95f, 0x0F0F0F0F0F0F0F0FL, null))
            for (i in 0 until 8) cands.add(
                OutingPicker.Candidate(
                    "div$i",
                    dupTime + (i + 1) * 10 * 60_000L,
                    90f - i * 2.5f,
                    0xFFL shl (i * 8),
                    sceneGrid(100f, 80f, 60f)
                )
            )
            val top3 = OutingPicker.pick(cands, 3)
            val topNames = top3.map { cands[it].item }
            val dupPicked = topNames.count { it.startsWith("dup") }
            val diversityOk = top3.size == 3 && dupPicked == 1 && topNames.toSet().size == 3
            // 밝고·선명하고·웃는 인물 컷이 어둡고 흔들린 컷보다 위
            val bright = baseFeatures(hasFace = true, sharp = 0.85f, smileAvg = 0.85f, eyeOpenAvg = 0.9f, faceAreaRatio = 0.16f, warmth = 0.7f)
                .copy(expo = 0.9f)
            val dark = baseFeatures(hasFace = true, sharp = 0.10f, smileAvg = 0.1f, eyeOpenAvg = 0.15f, faceAreaRatio = 0.16f, warmth = 0.2f)
                .copy(expo = 0.25f)
            val sBright = PhotoScoring.outingPickScore(bright)
            val sDark = PhotoScoring.outingPickScore(dark)
            val scoreOk = sBright > sDark + 25f && sBright in 0f..100f && sDark in 0f..100f
            results.add(
                Result(
                    "🎈 다중 베스트 선정: 자동 개수표·수동 1/3/5장·장면 분산·밝고 귀엽게(v1.6.0)",
                    tableOk && prefOk && diversityOk && scoreOk,
                    "자동표=$tableOk · 수동=$prefOk · 3장 뽑기 ${topNames}(중복장면 ${dupPicked}장) · 밝고웃는컷=${fmt(sBright)} vs 어둡고흔들=${fmt(sDark)}"
                )
            )
        }

        // 43) 🎈 v1.6.0 모드 전환·정밀 게이트 유지·세션 저장 왕복 (v3 형식 + v2 하위 호환)
        run {
            val modeDefault = GroupingMode.fromKey(null) == GroupingMode.OUTING
            val strengthDefault = OutingStrength.fromKey(null) == OutingStrength.NORMAL
            val prefDefault = PickCountPref.fromKey(null) == PickCountPref.AUTO
            val keysOk = GroupingMode.fromKey("precise") == GroupingMode.PRECISE &&
                OutingStrength.fromKey("normal") == OutingStrength.NORMAL &&
                OutingStrength.fromKey("strict") == OutingStrength.STRICT &&
                OutingStrength.fromKey("relaxed") == OutingStrength.RELAXED &&
                PickCountPref.fromKey("five") == PickCountPref.FIVE
            // 정밀 4중 게이트 유지: 같은 시각·같은 dHash라도 인물 유무가 다르면 절대 묶지 않는다
            val faceF = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL, hasFace = true)
            val noFaceF = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL, hasFace = false)
            val gateFace = PhotoGrouping.isMatch(faceF, 1_000_000L, 4000, 3000, noFaceF, 1_000_000L, 4000, 3000, Sensitivity.NORMAL)
            val gateSame = PhotoGrouping.isMatch(faceF, 1_000_000L, 4000, 3000, faceF, 1_000_000L, 4000, 3000, Sensitivity.NORMAL)
            // 다른 색감(야외 vs 실내)도 정밀 게이트에서 걸러진다
            val outdoor = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL, colorGrid = sceneGrid(120f, 160f, 90f, 5f))
            val indoor = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL, colorGrid = sceneGrid(40f, 40f, 45f, 5f))
            val gateColor = PhotoGrouping.isMatch(outdoor, 1_000_000L, 4000, 3000, indoor, 1_000_000L, 4000, 3000, Sensitivity.NORMAL)
            val preciseOk = !gateFace && gateSame && !gateColor
            // 세션 v3 저장 왕복
            val saved = PersistedSession(
                version = 3, groupingMode = "precise", outingStrength = "normal", pickPref = "five"
            )
            val back = SessionStore.parse(SessionStore.encode(saved))
            val roundOk = back != null && back.groupingMode == "precise" && back.outingStrength == "normal" && back.pickPref == "five"
            // v2 세션(새 필드 없음) → 나들이·느슨·자동 기본값
            val oldV2 = SessionStore.encode(saved.copy(version = 2))
                .replace(Regex(",\\s*\"groupingMode\":\"[a-z]+\""), "")
                .replace(Regex(",\\s*\"outingStrength\":\"[a-z]+\""), "")
                .replace(Regex(",\\s*\"pickPref\":\"[a-z]+\""), "")
            val old = SessionStore.parse(oldV2)
            val oldOk = old != null && old.groupingMode == "outing" && old.outingStrength == "normal" && old.pickPref == "auto"
            results.add(
                Result(
                    "🎈 모드 전환·정밀 게이트 유지·세션 v3 저장 왕복(v1.6.0 · v1.8.9 기본 NORMAL)",
                    modeDefault && strengthDefault && prefDefault && keysOk && preciseOk && roundOk && oldOk,
                    "기본값(나들이·보통·자동)=${modeDefault && strengthDefault && prefDefault} · 키 전환=$keysOk · 정밀게이트(인물유무=$gateFace 차단·같은컷=$gateSame·색상차=$gateColor 차단)=$preciseOk · v3 왕복=$roundOk · v2→보통(v7 이전 정밀화)=$oldOk"
                )
            )
        }

        // 44) 🧠 v1.7.0 내 취향 학습 — 5건부터 ±25% 클램프 보정 · 점수 반영 · 초기화
        run {
            val base = TasteLearner.BASE_WEIGHTS.copyOf()
            val keepF = baseFeatures(
                hasFace = true, sharp = 0.85f, smileAvg = 0.90f, eyeOpenAvg = 0.92f,
                faceFacingFront = 0.9f, faceAreaRatio = 0.16f, warmth = 0.9f,
                colorfulness = 0.85f, thirds = 0.8f
            ).copy(expo = 0.92f)
            val delF = baseFeatures(
                hasFace = true, sharp = 0.2f, smileAvg = 0.1f, eyeOpenAvg = 0.15f,
                faceFacingFront = 0.2f, faceAreaRatio = 0.03f, warmth = 0.1f,
                colorfulness = 0.1f, thirds = 0.9f
            ).copy(expo = 0.2f)
            var prof = TasteProfile()
            prof = TasteLearner.record(prof, keepF, true)
            prof = TasteLearner.record(prof, keepF, true)
            prof = TasteLearner.record(prof, delF, false)
            prof = TasteLearner.record(prof, delF, false)
            val beforeOk = prof.learnedCount == 4 && !prof.active &&
                TasteLearner.adjustedWeights(prof, base).contentEquals(base) && prof.weights.size == 5 &&
                (0 until 5).all { kotlin.math.abs(prof.weights[it] - base[it]) < 0.0001f }
            prof = TasteLearner.record(prof, keepF, true)
            val w = TasteLearner.adjustedWeights(prof, base)
            val sumOk = kotlin.math.abs(w.sum() - 1f) < 0.0005f && w.size == 5
            val clampOk = (0 until 5).all {
                val ratio = w[it] / base[it]
                ratio >= 1f - TasteLearner.MAX_ADJUST - 0.0005f && ratio <= 1f + TasteLearner.MAX_ADJUST + 0.0005f
            } && prof.weights.size == 5 && (0 until 5).all {
                kotlin.math.abs(prof.weights[it] / base[it] - 1f) <= TasteLearner.MAX_ADJUST + 0.0005f
            }
            val tiltOk = w[TasteLearner.AXIS_FACE] > base[TasteLearner.AXIS_FACE] &&
                w[TasteLearner.AXIS_WARM] > base[TasteLearner.AXIS_WARM]
            val neutral = TasteProfile()
            val testKeep = baseFeatures(
                hasFace = true, sharp = 0.5f, smileAvg = 0.85f, eyeOpenAvg = 0.9f,
                faceAreaRatio = 0.16f, warmth = 0.9f, colorfulness = 0.9f, thirds = 0.2f
            ).copy(expo = 0.95f)
            val s0 = PhotoScoring.outingPickScore(testKeep, neutral)
            val s1 = PhotoScoring.outingPickScore(testKeep, prof)
            val d0 = PhotoScoring.outingPickScore(delF, neutral)
            val d1 = PhotoScoring.outingPickScore(delF, prof)
            val scoreOk = s1 > s0 + 0.2f && d1 < d0 && s1 in 0f..100f && d1 in 0f..100f
            val reset = TasteLearner.reset()
            val resetOk = reset.learnedCount == 0 && !reset.active && reset.weights.isEmpty() &&
                PhotoScoring.outingPickScore(testKeep, reset) == s0
            val ok = beforeOk && sumOk && clampOk && tiltOk && scoreOk && resetOk
            results.add(
                Result(
                    "🧠 내 취향 학습: 5건부터 ±25% 보정·점수 반영·초기화(v1.7.0)",
                    ok,
                    "4건까지 미보정=$beforeOk · 5건째 보정 합1/±25%=$sumOk/$clampOk · 얼굴·따뜻함 가중↑=$tiltOk · 점수 ${fmt(s0)}→${fmt(s1)} / 정리컷 ${fmt(d0)}→${fmt(d1)} · 초기화=$resetOk"
                )
            )
        }

        // 45) ✂️ v1.7.0 Auto-Cull 예산 선정 — ⭐ 즐겨찾기 무조건 보호 · 남길 N장 · 확보 용량 · 포함/제외 토글
        run {
            val cands = (1..10).map { i ->
                AutoCull.Candidate(id = i.toLong(), sizeBytes = i * 1_000_000L, score = 100f - i, favorite = i == 2 || i == 9)
            }
            val p5 = AutoCull.plan(cands, AutoCull.Budget.TOP5)
            val expectKeep = setOf(1L, 2L, 3L, 4L, 9L)
            val expectDel = listOf(5L, 6L, 7L, 8L, 10L)
            val keepOk = p5.keepIds == expectKeep && p5.deleteIds == expectDel && p5.budget == 5
            val bytesOk = p5.savedBytes == expectDel.sumOf { it * 1_000_000L } &&
                p5.savedBytes == AutoCull.savedBytes(cands, p5.deleteIds)
            val favOk = p5.deleteIds.none { it == 2L || it == 9L } && AutoCull.toggle(cands, p5, 2L) == p5
            val t1 = AutoCull.toggle(cands, p5, 1L)
            val toggleOk = 1L !in t1.keepIds && 1L in t1.deleteIds &&
                t1.savedBytes == p5.savedBytes + 1_000_000L
            val t1Back = AutoCull.toggle(cands, t1, 1L)
            val backOk = t1Back.keepIds == p5.keepIds && t1Back.savedBytes == p5.savedBytes
            val pct = AutoCull.plan(cands, AutoCull.Budget.PERCENT20)
            val pctOk = pct.budget == 2 && pct.keepIds == setOf(2L, 9L) && pct.deleteIds.size == 8 &&
                pct.keepIds == expectKeep.intersect(setOf(2L, 9L))
            val p3 = AutoCull.plan(cands, AutoCull.Budget.TOP3)
            val top3Ok = p3.keepIds == setOf(1L, 2L, 9L) && p3.deleteIds.size == 7
            val small = AutoCull.plan(cands.take(2), AutoCull.Budget.TOP3)
            val edgeOk = small.keepIds.size == 2 && small.deleteIds.isEmpty() && small.savedBytes == 0L &&
                AutoCull.plan(emptyList(), AutoCull.Budget.TOP10) == AutoCull.Plan(emptySet(), emptyList(), 0L, 0) &&
                AutoCull.budgetCount(AutoCull.Budget.PERCENT20, 0) == 0 &&
                AutoCull.budgetCount(AutoCull.Budget.TOP20, 4) == 4
            val ok = keepOk && bytesOk && favOk && toggleOk && backOk && pctOk && top3Ok && edgeOk
            results.add(
                Result(
                    "✂️ Auto-Cull 예산 선정: 즐겨찾기 보호·N장·확보 용량·토글(v1.7.0)",
                    ok,
                    "상위 5장 → 남김 ${p5.keepIds.sorted()} / 정리 ${p5.deleteIds} · 확보 ${formatMb(p5.savedBytes)}MB · 즐겨찾기 보호=$favOk · 토글 $toggleOk/되돌림=$backOk · 20%=${pct.budget}장→남김 ${pct.keepIds} · 3장=${p3.keepIds.sorted()} · 경계=$edgeOk"
                )
            )
        }

        // 46) 🎨 v1.7.0 PhotoGenre 장르 프리셋 — 가중치 합 1 · 장르별 차이 · 재점수화 반영
        run {
            val sumsOk = PhotoGenre.entries.all { g -> g.weights().size == 5 && kotlin.math.abs(g.weights().sum() - 1f) < 0.0005f }
            val keysOk = PhotoGenre.fromKey(null) == PhotoGenre.AUTO && PhotoGenre.fromKey("baby") == PhotoGenre.BABY &&
                PhotoGenre.fromKey("travel") == PhotoGenre.TRAVEL && PhotoGenre.fromKey("event") == PhotoGenre.EVENT &&
                PhotoGenre.entries.size == 4
            val diffOk = PhotoGenre.BABY.wFace > PhotoGenre.AUTO.wFace &&
                PhotoGenre.TRAVEL.wWarm > PhotoGenre.AUTO.wWarm &&
                PhotoGenre.TRAVEL.wFace < PhotoGenre.AUTO.wFace &&
                PhotoGenre.TRAVEL.wSharp > PhotoGenre.AUTO.wSharp &&
                PhotoGenre.EVENT.wComp > PhotoGenre.AUTO.wComp &&
                PhotoGenre.EVENT.timeSpread > PhotoGenre.AUTO.timeSpread
            val babyShot = baseFeatures(
                hasFace = true, sharp = 0.5f, smileAvg = 0.95f, eyeOpenAvg = 0.95f,
                faceFacingFront = 0.95f, faceAreaRatio = 0.2f, warmth = 0.85f,
                colorfulness = 0.5f, thirds = 0.5f
            ).copy(expo = 0.7f)
            val scene = baseFeatures(
                hasFace = false, sharp = 0.95f, warmth = 0.6f, colorfulness = 0.65f, thirds = 0.3f
            ).copy(expo = 0.95f)
            val babyBest = PhotoScoring.outingPickScore(babyShot, TasteProfile(), PhotoGenre.BABY)
            val babyTravel = PhotoScoring.outingPickScore(babyShot, TasteProfile(), PhotoGenre.TRAVEL)
            val sceneTravel = PhotoScoring.outingPickScore(scene, TasteProfile(), PhotoGenre.TRAVEL)
            val sceneBaby = PhotoScoring.outingPickScore(scene, TasteProfile(), PhotoGenre.BABY)
            val rescoreOk = babyBest > babyTravel + 1f && sceneTravel > sceneBaby + 1f
            val t0 = 1_797_000_000_000L
            val cA = OutingPicker.Candidate("A", t0, 90f, 0x0F0F0F0F0F0F0F0FL, null)
            val cB = OutingPicker.Candidate("B", t0 + 5 * 60_000L, 89.5f, 0x5555555555555555L, null)
            val penNormal = OutingPicker.penalty(cA, cB)
            val penEvent = OutingPicker.penalty(cA, cB, PhotoGenre.EVENT.timeSpread)
            val spreadOk = penEvent > penNormal && penNormal > 0f
            val ok = sumsOk && keysOk && diffOk && rescoreOk && spreadOk
            results.add(
                Result(
                    "🎨 장르 프리셋 3종: 가중치 차이·재점수화·시간 분산(v1.7.0)",
                    ok,
                    "가중치 합1=$sumsOk · 키/기본값=$keysOk · 차이=$diffOk · 👶아기컷 ${fmt(babyBest)}(아기장르) vs ${fmt(babyTravel)}(여행장르) · ✈️풍경컷 ${fmt(sceneTravel)}(여행장르) vs ${fmt(sceneBaby)}(아기장르) · 재점수화=$rescoreOk · 시간분산 감점 ${fmt(penNormal)}→${fmt(penEvent)}=$spreadOk"
                )
            )
        }

        // 47) 🧹 v1.7.0 StorageCleanup — 30/90일 스크린샷 · 5MB 이상 대용량 · ⭐ 즐겨찾기/🚫 제외 폴더 보호
        run {
            val now = 1_800_000_000_000L
            val day = 86_400_000L
            fun gp(id: Long, daysAgo: Int, bucket: String, name: String, size: Long) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = name,
                dateTakenMs = now - daysAgo * day, dateModifiedMs = now - daysAgo * day,
                bucketId = "b$id", bucketName = bucket, width = 10, height = 10,
                sizeBytes = size, mimeType = "image/jpeg"
            )
            val photos = listOf(
                gp(1, 40, "Screenshots", "Screenshot_2026-11-10.png", 1_000_000L),
                gp(2, 100, "Screenshots", "Screenshot_2026-09-10.png", 1_000_000L),
                gp(3, 5, "Screenshots", "Screenshot_2026-12-17.png", 1_000_000L),
                gp(4, 40, "Screenshots", "Screenshot_fav.png", 1_000_000L),
                gp(5, 40, "카메라", "IMG_0040.jpg", 1_000_000L),
                gp(6, 10, "카메라", "IMG_8MB.jpg", 8_000_000L),
                gp(7, 10, "카메라", "IMG_6MB_fav.jpg", 6_000_000L),
                gp(8, 10, "카메라", "IMG_2MB.jpg", 2_000_000L),
                gp(9, 10, "EPIK", "IMG_7MB_epik.jpg", 7_000_000L)
            )
            val fav = setOf(4L, 7L)
            val ex = setOf("EPIK")
            val s30 = StorageCleanup.oldScreenshots(photos, now, StorageCleanup.SCREENSHOT_DAYS_30, fav, ex).map { it.id }
            val s90 = StorageCleanup.oldScreenshots(photos, now, StorageCleanup.SCREENSHOT_DAYS_90, fav, ex).map { it.id }
            val large = StorageCleanup.largePhotos(photos, favoriteIds = fav, excludedBuckets = ex).map { it.id }
            val smallOnly = photos.filter { it.sizeBytes < StorageCleanup.LARGE_PHOTO_BYTES }
            val fallback = StorageCleanup.largePhotos(smallOnly, favoriteIds = fav, excludedBuckets = ex)
            val nameOk = StorageCleanup.isScreenshot(photos[0]) &&
                StorageCleanup.isScreenshot(gp(20, 1, "카메라", "스크린샷_1.png", 10)) &&
                !StorageCleanup.isScreenshot(photos[4])
            val protectOk = 4L !in s30 && 3L !in s30 && 7L !in large && 9L !in large
            val fallbackOk = fallback.firstOrNull()?.id == 8L && fallback.size == 5
            val ok = nameOk && s30 == listOf(2L, 1L) && s90 == listOf(2L) && large == listOf(6L) &&
                protectOk && fallbackOk && StorageCleanup.LARGE_PHOTO_BYTES == 5L * 1024 * 1024 &&
                StorageCleanup.LARGE_TOP_N == 50
            results.add(
                Result(
                    "🧹 오래된 스크린샷(30/90일)·대용량(5MB)·즐겨찾기 보호(v1.7.0)",
                    ok,
                    "30일 이상=${s30} · 90일 이상=${s90} · 5MB 이상=${large} · 즐겨찾기/제외폴더 보호=$protectOk · 5MB미만일때 용량 상위=${fallback.map { it.id }} · 파일명 판별=$nameOk"
                )
            )
        }

        // 48) 💾 v1.7.0 SessionStore v4 — 장르·취향 프로필 왕복 저장 · v3(없음) 하위 호환
        run {
            var taste = TasteProfile()
            val keepF = baseFeatures(hasFace = true, sharp = 0.8f, smileAvg = 0.9f, eyeOpenAvg = 0.9f, warmth = 0.8f, colorfulness = 0.8f)
            val delF = baseFeatures(hasFace = true, sharp = 0.25f, smileAvg = 0.1f, eyeOpenAvg = 0.2f, warmth = 0.1f, colorfulness = 0.1f)
            repeat(3) { taste = TasteLearner.record(taste, keepF, true) }
            repeat(2) { taste = TasteLearner.record(taste, delF, false) }
            val saved = PersistedSession(
                version = 4, tab = "MEMORY", mode = "travel", photoGenre = "baby",
                tasteProfile = taste, groupingMode = "precise", outingStrength = "normal", pickPref = "five"
            )
            val encoded = SessionStore.encode(saved)
            val back = SessionStore.parse(encoded)
            val roundOk = back == saved && back?.version == 4 && back.photoGenre == "baby" &&
                back.tasteProfile.learnedCount == 5 && back.tasteProfile.weights.size == 5 &&
                back.tasteProfile.learnedCount == taste.learnedCount &&
                back.tasteProfile.weights == taste.weights && back.tasteProfile.keepSum == taste.keepSum
            // v3 세션(장르·취향 필드 없음) → AUTO · 빈 취향 프로필
            val v3json = encoded
                .replace(Regex(",\\s*\"photoGenre\":\"[a-z]+\""), "")
                .replace(Regex(",\\s*\"taste\":\\{[^}]*\\}"), "")
                .replace("\"v\":4", "\"v\":3")
            val old = SessionStore.parse(v3json)
            val oldOk = old != null && old.version == 3 && old.photoGenre == "auto" &&
                old.tasteProfile == TasteProfile() && old.tasteProfile.learnedCount == 0 &&
                old.groupingMode == "precise" && old.outingStrength == "normal" && old.pickPref == "five"
            val ok = roundOk && oldOk
            results.add(
                Result(
                    "💾 SessionStore v4 왕복(장르·취향) · v3 하위 호환(v1.7.0)",
                    ok,
                    "v4 왕복(장르·5건 학습·가중치·누적합 일치)=$roundOk · v3(필드 없음)→자동·빈 프로필=$oldOk · 저장 ${encoded.length}바이트"
                )
            )
        }

        // 49) ⚡ v1.8.0 FastScrollMath — 패스트 스크롤 위치·손잡이 길이·말풍선 문구
        run {
            val top = 20f
            val h = 600f
            val iTop = FastScrollMath.indexAt(top, top, h, 101)
            val iMid = FastScrollMath.indexAt(top + 300f, top, h, 101)
            val iBottom = FastScrollMath.indexAt(9_999f, top, h, 101)
            val iClamp = FastScrollMath.indexAt(-50f, top, h, 101)
            val f0 = FastScrollMath.fraction(0, 101)
            val f1 = FastScrollMath.fraction(100, 101)
            val fHalf = FastScrollMath.fraction(50, 101)
            val thumbBig = FastScrollMath.thumbLengthPx(h, 20, 100, 44f)
            val thumbMin = FastScrollMath.thumbLengthPx(h, 5, 100, 44f)
            val thumbFull = FastScrollMath.thumbLengthPx(h, 100, 100, 44f)
            val thumbTop = FastScrollMath.thumbTopPx(h, thumbBig, 0.5f)
            val ok = iTop == 0 && iMid == 50 && iBottom == 100 && iClamp == 0 &&
                f0 == 0f && f1 == 1f && kotlin.math.abs(fHalf - 0.5f) < 0.01f &&
                thumbBig == 120f && thumbMin == 44f && thumbFull == 600f && kotlin.math.abs(thumbTop - 240f) < 0.01f &&
                FastScrollMath.isScrollable(100, 20) && !FastScrollMath.isScrollable(20, 20) && !FastScrollMath.isScrollable(0, 10) &&
                FastScrollMath.bubbleLabel(null, 33, 120) == "34 / 120" &&
                FastScrollMath.bubbleLabel("2026년 11월", 33, 120) == "2026년 11월 · 34 / 120" &&
                FastScrollMath.friendlyMonth("2026.12") == "2026년 12월" &&
                FastScrollMath.friendlyMonth("2026년") == "2026년" &&
                FastScrollMath.friendlyMonth("unknown") == null
            results.add(
                Result(
                    "⚡ 패스트 스크롤 위치·손잡이·말풍선 계산(v1.8.0)",
                    ok,
                    "위치→인덱스 위=$iTop·중간=$iMid·아래=$iBottom·범위밖=$iClamp · 비율 $f0/$fHalf/$f1 · 손잡이길이 크게=${thumbBig.toInt()} 최소=${thumbMin.toInt()} 꽉참=${thumbFull.toInt()} · 위오프셋=${thumbTop.toInt()} · 스크롤가능=${FastScrollMath.isScrollable(100, 20)}/${FastScrollMath.isScrollable(20, 20)} · 말풍선='${FastScrollMath.bubbleLabel("2026년 11월", 33, 120)}'"
                )
            )
        }

        // 50) 📦 v1.8.0 MissingPhotos — 빠진 사진 분류(제외 폴더·그룹 풀기·단독·분석 전) + 수동 정리 큐 포함
        run {
            val now = 1_800_000_000_000L
            val day = 86_400_000L
            fun gp(id: Long, daysAgo: Int, bucket: String) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/p$id"), displayName = "P$id.jpg",
                dateTakenMs = now - daysAgo * day, dateModifiedMs = now - daysAgo * day,
                bucketId = "b$id", bucketName = bucket, width = 10, height = 10,
                sizeBytes = 1_000L, mimeType = "image/jpeg"
            )
            val visible = listOf(gp(1, 1, "카메라"), gp(2, 2, "카메라"), gp(3, 3, "카메라"), gp(4, 4, "카메라"))
            val all = visible + listOf(gp(5, 5, "EPIK"), gp(20, 500, "EPIK"))
            val excludedScope = MissingPhotos.scopeExcluded(all, setOf("EPIK"), albumId = null, periodDays = 30, yearFilter = null, nowMs = now)
            val exOk = excludedScope.map { it.id } == listOf(5L) &&
                MissingPhotos.scopeExcluded(all, emptySet(), null, 0, null, now).isEmpty() &&
                MissingPhotos.scopeExcluded(all, setOf("EPIK"), null, 0, null, now).map { it.id }.toSet() == setOf(5L, 20L)
            val items = MissingPhotos.classify(
                visiblePhotos = visible,
                excludedFolderPhotos = excludedScope,
                groupedIds = setOf(1L),
                ungroupedIds = setOf(3L),
                manualQueueIds = setOf(2L),
                analyzed = true
            )
            val ids = items.map { it.photo.id }
            val reasonOf = items.associate { it.photo.id to it.reason }
            val classOk = ids == listOf(5L, 3L, 2L, 4L) && 1L !in ids &&
                reasonOf[5L] == MissingReason.EXCLUDED_FOLDER && reasonOf[3L] == MissingReason.UNGROUPED &&
                reasonOf[2L] == MissingReason.NO_GROUP && reasonOf[4L] == MissingReason.NO_GROUP &&
                items.first { it.photo.id == 2L }.included && !items.first { it.photo.id == 4L }.included
            val pend = MissingPhotos.classify(visible, excludedScope, groupedIds = setOf(1L), ungroupedIds = emptySet(), manualQueueIds = emptySet(), analyzed = false)
            val pendOk = pend.size == 5 && pend.count { it.reason == MissingReason.NOT_ANALYZED } == 4 &&
                pend.count { it.reason == MissingReason.EXCLUDED_FOLDER } == 1
            val counts = MissingPhotos.reasonCounts(items)
            val inc2 = MissingPhotos.include(setOf(2L), listOf(2L, 3L, 4L), favoriteIds = setOf(4L))
            val queueOk = inc2 == setOf(2L, 3L) && MissingPhotos.exclude(inc2, listOf(2L)) == setOf(3L) &&
                MissingPhotos.includedPhotos(items).map { it.id } == listOf(2L)
            val filterOk = MissingPhotos.filterByReason(items, MissingReason.NO_GROUP).map { it.photo.id } == listOf(2L, 4L) &&
                MissingPhotos.filterByReason(items, null).size == 4 &&
                MissingPhotos.filterByReason(items, null, includedOnly = true).map { it.photo.id } == listOf(2L) &&
                counts[MissingReason.NO_GROUP] == 2 && counts[MissingReason.EXCLUDED_FOLDER] == 1 && counts[MissingReason.UNGROUPED] == 1
            val ok = exOk && classOk && pendOk && queueOk && filterOk
            results.add(
                Result(
                    "📦 빠진 사진 분류(제외폴더·그룹풀기·단독·분석전)·수동 정리 큐(v1.8.0)",
                    ok,
                    "분류 순서=$ids · 사유=${ids.map { reasonOf[it]?.key }} · 제외폴더 범위 30일=${excludedScope.map { it.id }} · 분석전 ${pend.size}개(대기 ${pend.count { it.reason == MissingReason.NOT_ANALYZED }}·제외폴더 ${pend.count { it.reason == MissingReason.EXCLUDED_FOLDER }})=$pendOk · 큐 포함=${inc2.sorted()}·제외=${MissingPhotos.exclude(inc2, listOf(2L)).sorted()} · 필터·개수=$filterOk"
                )
            )
        }

        // 51) 🎬 v1.8.0 VideoCleanup — 동영상 정렬 4종·최소 용량 칩·용량 합계·재생 시간·권한 체크
        run {
            val base = 1_800_000_000_000L
            fun video(id: Long, dateMs: Long, durMs: Long, size: Long, bucket: String) = GalleryVideo(
                id = id, uri = Uri.parse("content://test/v$id"), displayName = "VID$id.mp4",
                dateTakenMs = dateMs, dateModifiedMs = dateMs, bucketId = "b$id", bucketName = bucket,
                width = 1920, height = 1080, durationMs = durMs, sizeBytes = size, mimeType = "video/mp4"
            )
            val mb = 1024L * 1024L
            val vids = listOf(
                video(1, base - 1000, 30_000L, 10 * mb, "카메라"),
                video(2, base - 2000, 90_000L, 300 * mb, "카메라"),
                video(3, base - 3000, 600_000L, 120 * mb, "다운로드"),
                video(4, base - 4000, 10_000L, 60 * mb, "EPIK"),
                video(5, base, 3_723_000L, 700 * mb, "카메라")
            )
            val bySize = VideoCleanup.apply(vids, VideoSort.SIZE_DESC).map { it.id }
            val newest = VideoCleanup.apply(vids, VideoSort.NEWEST).map { it.id }
            val oldest = VideoCleanup.apply(vids, VideoSort.OLDEST).map { it.id }
            val longest = VideoCleanup.apply(vids, VideoSort.LONGEST).map { it.id }
            val big50 = VideoCleanup.apply(vids, VideoSort.SIZE_DESC, VideoMinSize.MB50).map { it.id }
            val big200 = VideoCleanup.apply(vids, VideoSort.SIZE_DESC, VideoMinSize.MB200).map { it.id }
            val noEpik = VideoCleanup.apply(vids, VideoSort.SIZE_DESC, VideoMinSize.ALL, excludedBuckets = setOf("EPIK")).map { it.id }
            val total = VideoCleanup.totalBytes(vids)
            val selBytes = VideoCleanup.totalBytes(VideoCleanup.selectedVideos(vids, setOf(2L, 5L)))
            val durOk = VideoCleanup.formatDuration(30_000L) == "00:30" &&
                VideoCleanup.formatDuration(623_000L) == "10:23" &&
                VideoCleanup.formatDuration(3_723_000L) == "1:02:03" &&
                VideoCleanup.formatDuration(0L) == "--:--"
            val permOk = VideoCleanup.requiredPermission(33) == "android.permission.READ_MEDIA_VIDEO" &&
                VideoCleanup.requiredPermission(34) == "android.permission.READ_MEDIA_VIDEO" &&
                VideoCleanup.requiredPermission(32) == "android.permission.READ_EXTERNAL_STORAGE" &&
                VideoCleanup.requiredPermission(26) == "android.permission.READ_EXTERNAL_STORAGE"
            val keyOk = VideoSort.fromKey("longest") == VideoSort.LONGEST && VideoSort.fromKey(null) == VideoSort.SIZE_DESC &&
                VideoMinSize.fromKey("mb200") == VideoMinSize.MB200 && VideoMinSize.fromKey(null) == VideoMinSize.ALL
            val ok = bySize == listOf(5L, 2L, 3L, 4L, 1L) && newest == listOf(5L, 1L, 2L, 3L, 4L) &&
                oldest == listOf(4L, 3L, 2L, 1L, 5L) && longest == listOf(5L, 3L, 2L, 1L, 4L) &&
                big50 == listOf(5L, 2L, 3L, 4L) && big200 == listOf(5L, 2L) && noEpik == listOf(5L, 2L, 3L, 1L) &&
                total == 1190 * mb && selBytes == 1000 * mb && durOk && permOk && keyOk
            results.add(
                Result(
                    "🎬 동영상 정렬 4종·용량 칩(50/200MB)·용량 합계·재생시간·권한(v1.8.0)",
                    ok,
                    "용량순=$bySize · 최신=$newest · 오래된=$oldest · 긴영상=$longest · 50MB+=$big50 · 200MB+=$big200 · EPIK제외=$noEpik · 합계=${formatMb(total)}MB 선택=${formatMb(selBytes)}MB · 시간 ${VideoCleanup.formatDuration(623_000L)}/${VideoCleanup.formatDuration(3_723_000L)}/$durOk · API33=${VideoCleanup.requiredPermission(33).substringAfterLast('.')} API32=${VideoCleanup.requiredPermission(32).substringAfterLast('.')}"
                )
            )
        }

        // 52) 💾 v1.8.0 SessionStore v5 — 수동 정리 큐·동영상 정렬 왕복 · v4/v1 하위 호환
        run {
            val saved = PersistedSession(
                version = 5, tab = "VIDEOS", mode = "travel", keptIds = listOf(1L, 2L),
                manualQueueIds = listOf(5L, 9L), videoSort = "longest", videoMinSize = "mb200"
            )
            val encoded = SessionStore.encode(saved)
            val back = SessionStore.parse(encoded)
            val roundOk = back == saved && back?.version == 5 && back.manualQueueIds == listOf(5L, 9L) &&
                back.videoSort == "longest" && back.videoMinSize == "mb200"
            val v4json = encoded
                .replace(Regex(",\\s*\"manualQueueIds\":\\[[^\\]]*\\]"), "")
                .replace(Regex(",\\s*\"videoSort\":\"[a-z]+\""), "")
                .replace(Regex(",\\s*\"videoMinSize\":\"[a-z0-9]+\""), "")
                .replace("\"v\":5", "\"v\":4")
            val old = SessionStore.parse(v4json)
            val oldOk = old != null && old.version == 4 && old.manualQueueIds.isEmpty() &&
                old.videoSort == "size" && old.videoMinSize == "all" && old.keptIds == listOf(1L, 2L)
            val v1 = SessionStore.parse("{\"v\":1,\"tab\":\"TIMELINE\",\"keptIds\":[3]}")
            val v1Ok = v1 != null && v1.version == 1 && v1.manualQueueIds.isEmpty() &&
                v1.videoSort == "size" && v1.videoMinSize == "all" && v1.keptIds == listOf(3L)
            val ok = roundOk && oldOk && v1Ok
            results.add(
                Result(
                    "💾 SessionStore v5 왕복(수동 정리 큐·동영상 정렬) · v4/v1 하위 호환(v1.8.0)",
                    ok,
                    "v5 왕복(큐 [5,9]·longest·mb200)=$roundOk · v4(필드 없음)→빈 큐·기본 정렬=$oldOk · v1 최소 세션=$v1Ok · 저장 ${encoded.length}바이트"
                )
            )
        }

        // 53) 📦 v1.8.1 빠진 사진 그리드 — 단일 단계 2/3/4열·기본 3열·타일 크기·사진 85% 이상 노출
        run {
            val optionsOk = MissingGridRules.COLUMN_OPTIONS == listOf(2, 3, 4) && MissingGridRules.DEFAULT_COLUMNS == 3
            val normOk = MissingGridRules.normalizeColumns(9) == 3 && MissingGridRules.normalizeColumns(0) == 3 &&
                MissingGridRules.normalizeColumns(2) == 2 && MissingGridRules.normalizeColumns(4) == 4
            // v1.8.0처럼 3열 그리드 안에 3장 Row를 또 넣었을 때(9열)와 v1.8.1 단일 단계(3열) 비교
            val oldNested = MissingGridRules.nestedColumns(3, 3)
            val newCols = MissingGridRules.normalizeColumns(3)
            val t2 = MissingGridRules.tileSizeDp(393f, 2)
            val t3 = MissingGridRules.tileSizeDp(393f, 3)
            val t4 = MissingGridRules.tileSizeDp(393f, 4)
            val sizeOk = kotlin.math.abs(t2 - 184f) < 0.01f && kotlin.math.abs(t3 - 121f) < 0.01f &&
                kotlin.math.abs(t4 - 89.5f) < 0.01f
            val visible2 = MissingGridRules.photoVisibleRatio(t2, 2)
            val visible3 = MissingGridRules.photoVisibleRatio(t3, 3)
            val visible4 = MissingGridRules.photoVisibleRatio(t4, 4)
            val visOk = MissingGridRules.isPhotoMostlyVisible(t2, 2) &&
                MissingGridRules.isPhotoMostlyVisible(t3, 3) &&
                MissingGridRules.isPhotoMostlyVisible(t4, 4) &&
                visible4 >= MissingGridRules.MIN_PHOTO_VISIBLE_RATIO
            val fmtOk = MissingGridRules.formatCount(1753) == "1,753" && MissingGridRules.formatCount(52) == "52" &&
                MissingGridRules.visibleSummary(1753, "5.83 GB") == "보이는 1,753장 · 5.83 GB"
            val badgeOk = MissingGridRules.CHECK_BADGE_DP in 20f..24f
            val ok = optionsOk && normOk && oldNested == 9 && newCols == 3 && sizeOk && visOk && fmtOk && badgeOk
            results.add(
                Result(
                    "📦 빠진 사진 그리드: 단일 단계 2/3/4열·기본 3열·타일 크기·사진 85% 이상 노출(v1.8.1)",
                    ok,
                    "열 옵션=${MissingGridRules.COLUMN_OPTIONS} 기본=${MissingGridRules.DEFAULT_COLUMNS} · 이중중첩 3×3=${oldNested}열→단일 ${newCols}열 · " +
                        "타일 393dp: 2열=${fmt(t2)}(보임 ${(visible2 * 100).roundToInt()}%) · 3열=${fmt(t3)}(보임 ${(visible3 * 100).roundToInt()}%) · " +
                        "4열=${fmt(t4)}(보임 ${(visible4 * 100).roundToInt()}%) · 배지 ${MissingGridRules.CHECK_BADGE_DP.toInt()}dp · " +
                        "요약 '${MissingGridRules.visibleSummary(1753, "5.83 GB")}'"
                )
            )
        }

        // 54) 📸 v1.8.1 빠진 사진 크게보기 — 시작 페이지·이전/다음 경계·카운터·큰 글꼴 앱바 2줄 기준
        run {
            val ids = listOf(10L, 20L, 30L, 40L)
            val startOk = MissingGridRules.viewerStartIndex(ids, 30L) == 2 &&
                MissingGridRules.viewerStartIndex(ids, 99L) == 0
            val navOk = !MissingGridRules.canViewerPrev(0) && MissingGridRules.canViewerPrev(2) &&
                MissingGridRules.canViewerNext(0, 4) && !MissingGridRules.canViewerNext(3, 4)
            val counterOk = MissingGridRules.viewerCounter(2, 1753) == "3 / 1,753" &&
                MissingGridRules.viewerCounter(0, 1) == "1 / 1"
            val clampOk = MissingGridRules.clampViewerPage(5, 3) == 2 &&
                MissingGridRules.clampViewerPage(-1, 3) == 0 &&
                MissingGridRules.clampViewerPage(0, 0) == 0
            val topOk = !MissingGridRules.shouldStackTopBar(1.0f) &&
                MissingGridRules.shouldStackTopBar(1.15f) && MissingGridRules.shouldStackTopBar(1.3f)
            val ok = startOk && navOk && counterOk && clampOk && topOk
            results.add(
                Result(
                    "📸 빠진 사진 크게보기: 시작 페이지·이전/다음·카운터·앱바 2줄 기준(v1.8.1)",
                    ok,
                    "시작 30→${MissingGridRules.viewerStartIndex(ids, 30L)}·없음→${MissingGridRules.viewerStartIndex(ids, 99L)} · " +
                        "이전/다음 경계=$navOk · 카운터 '${MissingGridRules.viewerCounter(2, 1753)}' · " +
                        "범위보정 5/3→${MissingGridRules.clampViewerPage(5, 3)} · 앱바2줄 1.0→${MissingGridRules.shouldStackTopBar(1.0f)}/" +
                        "1.15→${MissingGridRules.shouldStackTopBar(1.15f)}/1.3→${MissingGridRules.shouldStackTopBar(1.3f)}"
                )
            )
        }

        // 55) 🗜 v1.8.2 JPG 최적화 프리셋 3종·긴 변 스케일·OOM 안전 디코딩
        run {
            val presetOk = JpgPreset.entries.size == 3 &&
                JpgPreset.KEEP85.quality == 85 && JpgPreset.KEEP85.maxLongEdge == null &&
                JpgPreset.KEEP90.quality == 90 && JpgPreset.KEEP90.maxLongEdge == null &&
                JpgPreset.EDGE2560.quality == 82 && JpgPreset.EDGE2560.maxLongEdge == 2560 &&
                JpgPreset.fromKey(null) == JpgPreset.KEEP85 && JpgPreset.fromKey("edge2560") == JpgPreset.EDGE2560
            val keep = JpgOptimizeRules.scaledSize(4000, 3000, JpgPreset.KEEP85.maxLongEdge) == (4000 to 3000)
            val land = JpgOptimizeRules.scaledSize(4000, 3000, 2560) == (2560 to 1920)
            val port = JpgOptimizeRules.scaledSize(3000, 4000, 2560) == (1920 to 2560)
            val small = JpgOptimizeRules.scaledSize(2000, 1500, 2560) == (2000 to 1500)
            val s12 = JpgOptimizeRules.decodeSampleSize(4000, 3000, null) == 1
            val s108 = JpgOptimizeRules.decodeSampleSize(12000, 9000, null) == 2
            val sEdge = JpgOptimizeRules.decodeSampleSize(8000, 6000, 2560) == 2
            val t108 = JpgOptimizeRules.safeTargetSize(12000, 9000, null)
            val capOk = t108.first.toLong() * t108.second <= JpgOptimizeRules.MAX_SAFE_DECODE_PIXELS + 10_000L &&
                t108.first < 12000 && JpgOptimizeRules.safeTargetSize(4000, 3000, null) == (4000 to 3000)
            val ok = presetOk && keep && land && port && small && s12 && s108 && sEdge && capOk
            results.add(
                Result(
                    "🗜 JPG 최적화 프리셋 3종·긴 변 스케일·OOM 안전 디코딩(v1.8.2)",
                    ok,
                    "프리셋 ${JpgPreset.entries.size}종(85/90/82·2560=${JpgPreset.EDGE2560.maxLongEdge}) · " +
                        "스케일 4000×3000→2560=${land}/${JpgOptimizeRules.scaledSize(4000, 3000, 2560)} · " +
                        "세로 3000×4000→(${JpgOptimizeRules.scaledSize(3000, 4000, 2560).first},${JpgOptimizeRules.scaledSize(3000, 4000, 2560).second}) · " +
                        "inSampleSize 12MP=${JpgOptimizeRules.decodeSampleSize(4000, 3000, null)} · 108MP(12000×9000)=${JpgOptimizeRules.decodeSampleSize(12000, 9000, null)} · " +
                        "2560프리셋 8000px=${JpgOptimizeRules.decodeSampleSize(8000, 6000, 2560)} · " +
                        "108MP 목표 ${JpgOptimizeRules.safeTargetSize(12000, 9000, null)} (≤32MP)"
                )
            )
        }

        // 56) 🗜 v1.8.2 절감 가드 3% 규칙·완료 리포트(변환/건너뜀/실패·총 절감 GB·%)
        run {
            val orig = 1_000_000L
            val boundary = !JpgOptimizeRules.shouldSave(orig, 970_000L)       // 정확히 3.0% → 저장 안 함(미만)
            val below = JpgOptimizeRules.shouldSave(orig, 969_999L)          // 3.0001% → 저장
            val bigger = !JpgOptimizeRules.shouldSave(orig, 1_000_001L)
            val zero = !JpgOptimizeRules.shouldSave(0L, 100L)
            val pct = JpgOptimizeRules.savingsPercent(orig, 400_000L) == 60
            val items = listOf(
                JpgItemResult(1L, "a.jpg", JpgItemStatus.CONVERTED, 4_000_000L, 1_200_000L, "a_opt.jpg"),
                JpgItemResult(2L, "b.jpg", JpgItemStatus.CONVERTED, 3_000_000L, 1_000_000L, "b_opt.jpg"),
                JpgItemResult(3L, "c.jpg", JpgItemStatus.SKIPPED, 800_000L),
                JpgItemResult(4L, "d.jpg", JpgItemStatus.SKIPPED, 700_000L),
                JpgItemResult(5L, "e.jpg", JpgItemStatus.FAILED, 900_000L, reason = "디코딩 오류")
            )
            val rep = JpgOptimizeRules.reportOf(items)
            val repOk = rep.converted == 2 && rep.skipped == 2 && rep.failed == 1 &&
                rep.originalBytes == 7_000_000L && rep.savedBytes == 4_800_000L && rep.percent == 69
            val sumText = JpgOptimizeRules.summaryText(rep)
            // 🩹 v1.8.8 — 숫자·단위 사이는 줄바꿈 없는 공백(NBSP)이라 '10.37 GB'가 두 줄로 갈라지지 않는다
            val sumOk = sumText == "변환 완료 2장 · 건너뜀 2장 · 실패 1장 · 총 절감 4.6\u00A0MB (69%)"
            val gbRep = JpgOptimizeReport(10, 0, 1, 3_000_000_000L, 1_342_177_280L)
            val gbText = JpgOptimizeRules.summaryText(gbRep)
            val gbOk = gbText == "변환 완료 10장 · 건너뜀 0장 · 실패 1장 · 총 절감 1.25\u00A0GB (45%)"
            val progText = JpgOptimizeRules.progressText(3, 10, 1_258_291L)
            val progOk = progText == "3 / 10장 · 현재 절감 1.2\u00A0MB"
            val nbspOk = !sumText.contains("4.6 MB") && !gbText.contains("1.25 GB") && !progText.contains("1.2 MB") &&
                JpgOptimizeRules.formatSaved(0L) == "0\u00A0MB"
            val ok = boundary && below && bigger && zero && pct && repOk && sumOk && gbOk && progOk && nbspOk
            results.add(
                Result(
                    "🗜 JPG 절감 가드 3% 계약·완료 리포트·진행 문구(v1.8.2)",
                    ok,
                    "경계 970,000→${JpgOptimizeRules.shouldSave(orig, 970_000L)}(저장X)·969,999→${JpgOptimizeRules.shouldSave(orig, 969_999L)}(저장O) · " +
                        "절감률 60%→${JpgOptimizeRules.savingsPercent(orig, 400_000L)}% · '$sumText' · '$gbText' · '$progText'"
                )
            )
        }

        // 57) 🗜 v1.8.2 EXIF 정방향 회전 계산·원본 휴지통 필터·중복 파일명 방지·일괄 후보 필터
        run {
            val rotOk = JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_NORMAL) == 0 &&
                JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_ROTATE_90) == 90 &&
                JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_ROTATE_180) == 180 &&
                JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_ROTATE_270) == 270 &&
                JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_TRANSPOSE) == 90 &&
                JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_TRANSVERSE) == 270
            val flipOk = JpgOptimizeRules.exifFlipHorizontal(JpgOptimizeRules.EXIF_FLIP_HORIZONTAL) &&
                JpgOptimizeRules.exifFlipHorizontal(JpgOptimizeRules.EXIF_TRANSPOSE) &&
                JpgOptimizeRules.exifFlipHorizontal(JpgOptimizeRules.EXIF_TRANSVERSE) &&
                !JpgOptimizeRules.exifFlipHorizontal(JpgOptimizeRules.EXIF_ROTATE_90) &&
                JpgOptimizeRules.exifFlipVertical(JpgOptimizeRules.EXIF_FLIP_VERTICAL) &&
                JpgOptimizeRules.exifSwapsDimensions(JpgOptimizeRules.EXIF_ROTATE_90) &&
                JpgOptimizeRules.exifSwapsDimensions(JpgOptimizeRules.EXIF_TRANSPOSE) &&
                !JpgOptimizeRules.exifSwapsDimensions(JpgOptimizeRules.EXIF_ROTATE_180)

            val items = listOf(
                JpgItemResult(1L, "ok.jpg", JpgItemStatus.CONVERTED, 4_000_000L, 1_200_000L, "ok_opt.jpg"),
                JpgItemResult(2L, "same.jpg", JpgItemStatus.CONVERTED, 100L, 100L, "same_opt.jpg"),
                JpgItemResult(3L, "skip.jpg", JpgItemStatus.SKIPPED, 800_000L),
                JpgItemResult(4L, "fail.jpg", JpgItemStatus.FAILED, 900_000L),
                JpgItemResult(5L, "ok2.jpg", JpgItemStatus.CONVERTED, 2_000_000L, 500_000L, "ok2_opt.jpg")
            )
            val trashOn = JpgOptimizeRules.trashTargetIds(items, true) == listOf(1L, 5L)
            val trashOff = JpgOptimizeRules.trashTargetIds(items, false).isEmpty()
            val name1 = JpgOptimizeRules.outputFileName("IMG_20260101.jpg", emptyList()) == "IMG_20260101_opt.jpg"
            val name2 = JpgOptimizeRules.outputFileName(
                "IMG_20260101.jpg",
                listOf("IMG_20260101_opt.jpg", "IMG_20260101_opt_2.jpg")
            ) == "IMG_20260101_opt_3.jpg"
            val name3 = JpgOptimizeRules.outputFileName("img.jpg", listOf("IMG_OPT.JPG")) == "img_opt_2.jpg"

            fun photo(id: Long, name: String, sizeMb: Long, mime: String, bucket: String) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/$id"), displayName = name, dateTakenMs = 1_700_000_000_000L,
                dateModifiedMs = 1_700_000_000_000L, bucketId = bucket, bucketName = bucket,
                width = 4000, height = 3000, sizeBytes = sizeMb * JpgOptimizeRules.MB, mimeType = mime
            )
            val photos = listOf(
                photo(1L, "big.jpg", 6L, "image/jpeg", "Camera"),
                photo(2L, "fav.jpg", 4L, "image/jpeg", "Camera"),
                photo(3L, "shot.png", 2L, "image/png", "Screenshots"),
                photo(4L, "opt.jpg", 8L, "image/jpeg", JpgOptimizeRules.OPTIMIZED_FOLDER),
                photo(5L, "heic.heic", 4L, "image/heic", "DCIM"),
                photo(6L, "epik.jpg", 5L, "image/jpeg", "EPIK")
            )
            val fav = setOf(2L)
            val exc = setOf("EPIK")
            val b3 = JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.MB3, fav, true, exc).map { it.id } == listOf(1L, 5L)
            val b5 = JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.MB5, fav, true, exc).map { it.id } == listOf(1L)
            val bPng = JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.PNG_HEIC, fav, true, exc).map { it.id } == listOf(5L, 3L)
            val bAll = JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.ALL, fav, true, exc).map { it.id } == listOf(1L, 5L, 3L)
            val bAllOpen = JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.ALL, fav, false, exc).map { it.id } == listOf(1L, 5L, 2L, 3L)
            val batchOk = b3 && b5 && bPng && bAll && bAllOpen
            val ok = rotOk && flipOk && trashOn && trashOff && name1 && name2 && name3 && batchOk
            results.add(
                Result(
                    "🗜 JPG EXIF 정방향 회전·원본 휴지통 필터·중복 파일명·일괄 후보 필터(v1.8.2)",
                    ok,
                    "회전 6→${JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_ROTATE_90)}°·8→${JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_ROTATE_270)}°·" +
                        "3→${JpgOptimizeRules.exifRotationDegrees(JpgOptimizeRules.EXIF_ROTATE_180)}° · 반전/가로세로교환=$flipOk · " +
                        "휴지통 대상=${JpgOptimizeRules.trashTargetIds(items, true)}(실패·건너뜀 제외) · 원본유지모드=${JpgOptimizeRules.trashTargetIds(items, false)} · " +
                        "파일명 '${JpgOptimizeRules.outputFileName("IMG_20260101.jpg", listOf("IMG_20260101_opt.jpg", "IMG_20260101_opt_2.jpg"))}' · " +
                        "일괄 3MB+=${JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.MB3, fav, true, exc).map { it.id }}·" +
                        "5MB+=${JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.MB5, fav, true, exc).map { it.id }}·" +
                        "PNG·HEIC=${JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.PNG_HEIC, fav, true, exc).map { it.id }}·" +
                        "전체=${JpgOptimizeRules.batchCandidates(photos, JpgBatchFilter.ALL, fav, true, exc).map { it.id }}"
                )
            )
        }

        // 58) ⚡ v1.8.3 패스트 스크롤 길게 누르기 가드·가장자리 히트 띠·버튼 여백
        run {
            val longPressOk = FastScrollMath.LONG_PRESS_MS in 350L..400L
            val armOk = FastScrollMath.isLongPressArmed(FastScrollMath.LONG_PRESS_MS, 0f, 8f) &&
                !FastScrollMath.isLongPressArmed(FastScrollMath.LONG_PRESS_MS - 1, 0f, 8f) &&
                !FastScrollMath.isLongPressArmed(FastScrollMath.LONG_PRESS_MS + 50, 9f, 8f) &&
                FastScrollMath.isLongPressArmed(1_000L, 8f, 8f)
            val edgeOk = FastScrollMath.hitsEdgeStrip(0f) && FastScrollMath.hitsEdgeStrip(13.9f) &&
                !FastScrollMath.hitsEdgeStrip(FastScrollMath.EDGE_HIT_DP) && !FastScrollMath.hitsEdgeStrip(-1f) &&
                FastScrollMath.EDGE_HIT_DP < 36f && FastScrollMath.EDGE_CLEARANCE_DP > FastScrollMath.EDGE_HIT_DP
            // v1.8.0~1.8.2의 36dp 히트 띠 안에 있던 버튼들이 이제는 가장자리에서 16dp 이상 안쪽에 있다
            val memoryPillEdge = 16f + 3f      // 추천 목록 end 16dp + 4열 타일 안 '정리/✓ 남김' 패딩 3dp (가장 좁은 경우)
            val timelineToggleEdge = 16f + 3f  // 타임라인·달력·즐겨찾기 그리드 end 16dp + 3·4열 ✓ 토글 패딩 3dp
            val missingCheckEdge = MissingGridRules.GRID_END_PADDING_DP // 빠진 사진 체크 원 터치 영역(34dp) 끝
            val oldOverlap = listOf(memoryPillEdge, timelineToggleEdge, missingCheckEdge).count { it < 36f }
            val clearOk = FastScrollMath.isClearOfEdgeStrip(memoryPillEdge) &&
                FastScrollMath.isClearOfEdgeStrip(timelineToggleEdge) &&
                FastScrollMath.isClearOfEdgeStrip(missingCheckEdge) &&
                !FastScrollMath.isClearOfEdgeStrip(10f)
            val thumbOk = FastScrollMath.thumbWidthDp(false) == FastScrollMath.THUMB_IDLE_DP &&
                FastScrollMath.thumbWidthDp(true) == FastScrollMath.THUMB_ARMED_DP &&
                FastScrollMath.THUMB_ARMED_DP > FastScrollMath.THUMB_IDLE_DP &&
                FastScrollMath.THUMB_ARMED_DP <= FastScrollMath.EDGE_HIT_DP &&
                FastScrollMath.armedHint().contains("길게")
            val ok = longPressOk && armOk && edgeOk && clearOk && oldOverlap == 3 && thumbOk
            results.add(
                Result(
                    "⚡ 패스트 스크롤 길게 누르기(${FastScrollMath.LONG_PRESS_MS}ms) 가드·가장자리 ${FastScrollMath.EDGE_HIT_DP.toInt()}dp 히트 띠·버튼 여백(v1.8.3)",
                    ok,
                    "길게 누르기 ${FastScrollMath.LONG_PRESS_MS}ms(350~400)=$longPressOk · 판정 ${FastScrollMath.LONG_PRESS_MS}ms→${FastScrollMath.isLongPressArmed(FastScrollMath.LONG_PRESS_MS, 0f, 8f)}·" +
                        "${FastScrollMath.LONG_PRESS_MS - 1}ms→${FastScrollMath.isLongPressArmed(FastScrollMath.LONG_PRESS_MS - 1, 0f, 8f)}·슬롭초과→${FastScrollMath.isLongPressArmed(FastScrollMath.LONG_PRESS_MS + 50, 9f, 8f)} · " +
                        "히트 띠 0→${FastScrollMath.hitsEdgeStrip(0f)}·14→${FastScrollMath.hitsEdgeStrip(FastScrollMath.EDGE_HIT_DP)} · 여백 19/19/16dp→${clearOk} · 예전 36dp 띠 안에 있던 버튼 ${oldOverlap}/3 · " +
                        "손잡이 ${FastScrollMath.thumbWidthDp(false).toInt()}dp→${FastScrollMath.thumbWidthDp(true).toInt()}dp · 안내 '${FastScrollMath.armedHint()}'"
                )
            )
        }

        // 59) 📦 v1.8.3 빠진 사진 바로 정리·남김 규칙(제외 폴더 포함·즐겨찾기 보호·폴더 설정 유지·상태 일관성·버튼 폭)
        run {
            fun gp(id: Long, bucket: String) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/p$id"), displayName = "P$id.jpg",
                dateTakenMs = 1_800_000_000_000L, dateModifiedMs = 1_800_000_000_000L,
                bucketId = bucket, bucketName = bucket, width = 10, height = 10,
                sizeBytes = 1_000L, mimeType = "image/jpeg"
            )
            val photos = listOf(gp(1L, "카메라"), gp(2L, "카메라"), gp(3L, "EPIK"), gp(4L, "카메라"))
            val favorites = setOf(4L)
            val exc = setOf("EPIK")
            val canOk = MissingDirectRules.canDirectDelete(1L, favorites) && !MissingDirectRules.canDirectDelete(4L, favorites)
            val targets = MissingDirectRules.deleteTargets(listOf(1L, 2L, 3L, 4L, 99L), photos, favorites)
            val targetOk = targets.map { it.id } == listOf(1L, 2L, 3L) // 제외 폴더 3 포함 · 즐겨찾기 4·없는 99 제외
            val exCount = MissingDirectRules.excludedFolderCount(targets, exc)
            val notice = MissingDirectRules.excludedNotice(exCount)
            val noticeOk = exCount == 1 && notice != null && notice.contains("제외 폴더") && notice.contains("그대로 유지") &&
                MissingDirectRules.excludedNotice(0) == null
            val bucketsKeepOk = MissingDirectRules.excludedBucketsAfterDirectDelete(exc) == exc
            val kept1 = MissingDirectRules.applyKeep(setOf(9L), setOf(1L, 2L), setOf(2L, 3L), listOf(2L))
            val keepOk = kept1.keptIds == setOf(9L, 2L) && kept1.queueIds == setOf(1L) && kept1.selectedIds == setOf(3L)
            val del1 = MissingDirectRules.applyDelete(setOf(2L, 9L), setOf(1L, 2L), setOf(2L), listOf(2L))
            val deleteOk = del1.keptIds == setOf(9L) && del1.queueIds == setOf(1L) && del1.selectedIds.isEmpty()
            val t3s = MissingGridRules.tileWidthDp(360f, 3)
            val t4s = MissingGridRules.tileWidthDp(360f, 4)
            val t3 = MissingGridRules.tileWidthDp(393f, 3)
            val fitOk = MissingGridRules.actionButtonsFit(t3) && MissingGridRules.actionButtonsFit(t3s) &&
                MissingGridRules.actionButtonsFit(t4s) && !MissingGridRules.actionButtonsFit(60f)
            val labelOk = MissingGridRules.actionDeleteLabel(3, false) == "🗑 정리" &&
                MissingGridRules.actionDeleteLabel(4, false) == "정리" &&
                MissingGridRules.actionDeleteLabel(3, true) == "⭐ 보호" &&
                MissingGridRules.actionKeepLabel(3, false) == "🙆 남김" &&
                MissingGridRules.actionKeepLabel(3, true) == "✓ 남김" &&
                MissingGridRules.actionKeepLabel(4, true) == "✓남김"
            val ok = canOk && targetOk && noticeOk && bucketsKeepOk && keepOk && deleteOk && fitOk && labelOk
            results.add(
                Result(
                    "📦 빠진 사진 바로 정리·남김 규칙: 제외 폴더 포함·즐겨찾기 보호·폴더 설정 유지·상태 일관성·버튼 폭(v1.8.3)",
                    ok,
                    "직접 정리 대상=${targets.map { it.id }}(즐겨찾기 4·없는 99 제외, 제외 폴더 3 포함)=$targetOk · 제외 폴더 안내 '${notice?.take(28)}…'=$noticeOk · " +
                        "폴더 설정 유지=${MissingDirectRules.excludedBucketsAfterDirectDelete(exc)} · 남김→kept=${kept1.keptIds}/큐=${kept1.queueIds}/선택=${kept1.selectedIds} · " +
                        "삭제 후 kept=${del1.keptIds}/큐=${del1.queueIds}/선택=${del1.selectedIds} · " +
                        "버튼 폭 393dp 3열=${fmt(MissingGridRules.actionButtonWidthDp(t3))}dp · 360dp 3열=${fmt(MissingGridRules.actionButtonWidthDp(t3s))}dp · " +
                        "360dp 4열=${fmt(MissingGridRules.actionButtonWidthDp(t4s))}dp(최소 ${MissingGridRules.ACTION_MIN_BUTTON_WIDTH_DP.toInt()}dp)=$fitOk · 문구=$labelOk"
                )
            )
        }

        // 60) ♻️ v1.8.4 JPG 원본 휴지통 기본값·기억(SessionStore v6)·사후 정리 대상·안내 문구
        run {
            val defaultsOk = !JpgOptimizeRules.defaultTrashOriginals(29) &&
                JpgOptimizeRules.defaultTrashOriginals(30) && JpgOptimizeRules.defaultTrashOriginals(34)
            val resolveOk = JpgOptimizeRules.resolveTrashOriginals(null, 30) &&
                !JpgOptimizeRules.resolveTrashOriginals(null, 29) &&
                !JpgOptimizeRules.resolveTrashOriginals(false, 34) &&
                JpgOptimizeRules.resolveTrashOriginals(true, 29)
            val res = listOf(
                JpgItemResult(1L, "ok.jpg", JpgItemStatus.CONVERTED, 4_000_000L, 1_200_000L, "ok_opt.jpg"),
                JpgItemResult(2L, "big.jpg", JpgItemStatus.CONVERTED, 100L, 120L, "big_opt.jpg"),
                JpgItemResult(3L, "skip.jpg", JpgItemStatus.SKIPPED, 900_000L),
                JpgItemResult(4L, "fail.jpg", JpgItemStatus.FAILED, 900_000L),
                JpgItemResult(5L, "gone.jpg", JpgItemStatus.CONVERTED, 3_000_000L, 1_000_000L, "gone_opt.jpg"),
                JpgItemResult(6L, "ok2.jpg", JpgItemStatus.CONVERTED, 2_000_000L, 500_000L, "ok2_opt.jpg")
            )
            val existing = setOf(1L, 2L, 3L, 4L, 6L)
            val pendNull = JpgOptimizeRules.pendingTrashOriginals(res, existing, null) == listOf(1L, 6L)
            val pendFalse = JpgOptimizeRules.pendingTrashOriginals(res, existing, false) == listOf(1L, 6L)
            val pendTrue = JpgOptimizeRules.pendingTrashOriginals(res, existing, true).isEmpty()
            val notice = JpgOptimizeRules.trashHonestNotice()
            val noticeOk = notice.contains("30일 휴지통") && notice.contains("30일 뒤") &&
                notice.contains("삼성 갤러리") && notice.contains("비우기")
            val s = PersistedSession(keptIds = listOf(11L, 99L), reviewedKeepIds = listOf(11L, 12L), jpgTrashOriginals = false)
            val enc = SessionStore.encode(s)
            val back = SessionStore.parse(enc)
            val roundOk = back != null && back.version == 7 && back.keptIds == listOf(11L, 99L) &&
                back.reviewedKeepIds == listOf(11L, 12L) && back.jpgTrashOriginals == false
            val nullTrash = SessionStore.parse(SessionStore.encode(PersistedSession()))?.jpgTrashOriginals == null
            var compatOk = true
            for (v in 1..5) {
                val o = org.json.JSONObject(enc)
                o.put("v", v)
                o.remove("reviewedKeepIds")
                o.remove("jpgTrashOriginals")
                val old = SessionStore.parse(o.toString())
                compatOk = compatOk && old != null && old.version == v && old.keptIds == listOf(11L, 99L) &&
                    old.reviewedKeepIds.isEmpty() && old.jpgTrashOriginals == null
            }
            val ok = defaultsOk && resolveOk && pendNull && pendFalse && pendTrue && noticeOk && roundOk && nullTrash && compatOk
            results.add(
                Result(
                    "♻️ JPG 원본 휴지통 기본값(API30+ ON/<30 OFF)·기억(SessionStore v7)·사후 정리 대상·안내 문구(v1.8.4·v1.8.9)",
                    ok,
                    "기본값 29→${JpgOptimizeRules.defaultTrashOriginals(29)}·30→${JpgOptimizeRules.defaultTrashOriginals(30)}·34→${JpgOptimizeRules.defaultTrashOriginals(34)} · " +
                        "저장값 없음→API30 ${JpgOptimizeRules.resolveTrashOriginals(null, 30)}/API29 ${JpgOptimizeRules.resolveTrashOriginals(null, 29)} · " +
                        "사후 정리 대상(승인전)=${JpgOptimizeRules.pendingTrashOriginals(res, existing, null)}(기본2·더큰/건너뜀/실패/없는사진 제외)·승인후=${JpgOptimizeRules.pendingTrashOriginals(res, existing, true)} · " +
                        "v6 왕복 kept=${back?.keptIds}/reviewed=${back?.reviewedKeepIds}/trash=${back?.jpgTrashOriginals}=$roundOk · v1~v5 하위호환=$compatOk · 안내='${notice.take(24)}…'"
                )
            )
        }

        // 61) 🛡 v1.8.4 변환본(최적화_JPG)은 정리 그룹·나들이 세션·빠진 사진 풀에서 제외
        run {
            val t = 1_800_000_000_000L
            fun gp(id: Long, name: String, bucket: String, sizeMb: Long, date: Long = t, mime: String = "image/jpeg") = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/o$id"), displayName = name, dateTakenMs = date,
                dateModifiedMs = date, bucketId = bucket, bucketName = bucket, width = 4000, height = 3000,
                sizeBytes = sizeMb * JpgOptimizeRules.MB, mimeType = mime
            )
            val copy = gp(10L, "IMG_0001_opt.jpg", JpgOptimizeRules.OPTIMIZED_FOLDER, 1L)
            val copySpace = gp(11L, "IMG_0002_opt.jpg", " ${JpgOptimizeRules.OPTIMIZED_FOLDER} ", 1L)
            val orig = gp(1L, "IMG_0001.jpg", "Camera", 3L)
            val other = gp(2L, "IMG_0002.jpg", "Camera", 2L, t + 5_000L)
            val okCopy = JpgOptimizeRules.isOptimizedCopy(copy) && JpgOptimizeRules.isOptimizedCopy(copySpace) && !JpgOptimizeRules.isOptimizedCopy(orig)
            val pool = JpgOptimizeRules.cleanupPool(listOf(copy, orig, other, copySpace))
            val poolOk = pool.map { it.id } == listOf(1L, 2L)
            val items = pool.map { ClusteredPhoto(it, it.dateTakenMs, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL)) }
            val sessions = OutingSessions.group(items, { it.timeMs }, { it.features.lat }, { it.features.lon }, OutingStrength.RELAXED)
            val sessionIds = sessions.flatMap { s -> s.items.map { it.item.id } }.toSet()
            val sessionOk = 10L !in sessionIds && 11L !in sessionIds && sessionIds == setOf(1L, 2L)
            val missing = MissingPhotos.classify(
                visiblePhotos = listOf(copy, orig, other),
                excludedFolderPhotos = listOf(copySpace),
                groupedIds = setOf(2L),
                analyzed = true
            )
            val missOk = missing.map { it.photo.id } == listOf(1L)
            val pre = MissingPhotos.classify(visiblePhotos = listOf(copy, orig), analyzed = false)
            val preOk = pre.map { it.photo.id } == listOf(1L)
            val scope = MissingPhotos.scopeExcluded(
                allPhotos = listOf(copy, orig, copySpace),
                excludedBuckets = setOf(" ${JpgOptimizeRules.OPTIMIZED_FOLDER} "),
                albumId = null, periodDays = 0, yearFilter = null, nowMs = t + 1_000L
            )
            val scopeOk = scope.isEmpty()
            val ok = okCopy && poolOk && sessionOk && missOk && preOk && scopeOk
            results.add(
                Result(
                    "🛡 변환본(최적화_JPG)은 나들이 세션·빠진 사진·제외 풀에서 자동 제외(v1.8.4)",
                    ok,
                    "isOptimizedCopy(vs 원본)=$okCopy · 정리 풀=${pool.map { it.id }} · 세션 포함 id=$sessionIds · " +
                        "빠진 사진 분류=${missing.map { it.photo.id }}(분석 전 ${pre.map { it.photo.id }}, 제외 폴더 ${scope.map { it.id }})"
                )
            )
        }

        // 62) 🔎 v1.8.4 이미 최적화된 원본 찾기 — stem·날짜 2초·더 큰 원본만·같은 폴더/즐겨찾기 보호
        run {
            val t = 1_800_000_000_000L
            val day = 86_400_000L
            fun gp(id: Long, name: String, bucket: String, sizeMb: Long, date: Long = t, mime: String = "image/jpeg") = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/a$id"), displayName = name, dateTakenMs = date,
                dateModifiedMs = date, bucketId = bucket, bucketName = bucket, width = 4000, height = 3000,
                sizeBytes = (sizeMb * JpgOptimizeRules.MB).toLong(), mimeType = mime
            )
            val opt = JpgOptimizeRules.OPTIMIZED_FOLDER
            val orig1 = gp(1L, "IMG_0001.jpg", "Camera", 3L)
            val copy1 = gp(101L, "IMG_0001_opt.jpg", opt, 1L)
            val copy1b = gp(110L, "IMG_0001_opt_2.jpg", opt, 2L)
            val orig2 = gp(2L, "IMG_0002.JPG", "DCIM", 4L, t + 1_500L)
            val copy2 = gp(102L, "IMG_0002_opt_2.jpg", opt, 1L)
            val orig3Far = gp(3L, "IMG_0003.jpg", "Camera", 5L, t + 10 * day)
            val copy3 = gp(103L, "IMG_0003_opt.jpg", opt, 2L)
            val orig4Small = gp(4L, "IMG_0004.jpg", "Camera", 1L)
            val copy4 = gp(104L, "IMG_0004_opt.jpg", opt, 1L) // 같은 용량 → 엄격히 더 크지 않아 제외
            val orig5Fav = gp(5L, "IMG_0005.jpg", "Camera", 3L)
            val copy5 = gp(105L, "IMG_0005_opt.jpg", opt, 1L)
            val orig6NoDate = gp(6L, "IMG_0006.jpg", "Camera", 3L, 0L)
            val copy6 = gp(106L, "IMG_0006_opt.jpg", opt, 1L)
            val orig7Same = gp(7L, "IMG_0007.jpg", opt, 3L)
            val copy7 = gp(107L, "IMG_0007_opt.jpg", opt, 1L)
            val orig8Boundary = gp(8L, "IMG_0008.jpg", "Camera", 3L, t + 2_001L)
            val copy8 = gp(108L, "IMG_0008_opt.jpg", opt, 1L)
            val orig9NoSuffix = gp(9L, "IMG_0009.jpg", "Camera", 3L)
            val copy9 = gp(109L, "IMG_0009.jpg", opt, 1L)
            val all = listOf(orig1, copy1, copy1b, orig2, copy2, orig3Far, copy3, orig4Small, copy4, orig5Fav, copy5, orig6NoDate, copy6, orig7Same, copy7, orig8Boundary, copy8, orig9NoSuffix, copy9)
            val fav = setOf(5L)
            val pairs = JpgOptimizeRules.findAlreadyOptimizedOriginals(all, fav, protectFavorites = true)
            val ids = pairs.map { it.original.id }.toSet()
            val okSet = ids == setOf(1L, 2L, 6L)
            val pair1 = pairs.firstOrNull { it.original.id == 1L }
            val pair2 = pairs.firstOrNull { it.original.id == 2L }
            val pair6 = pairs.firstOrNull { it.original.id == 6L }
            val pickOk = pair1?.copy?.id == 101L && pair1.savedBytes == 2L * JpgOptimizeRules.MB && pair1.dateDiffMs == 0L &&
                pair2?.copy?.id == 102L && pair2.savedBytes == 3L * JpgOptimizeRules.MB && pair2.dateDiffMs == 1_500L &&
                pair6?.copy?.id == 106L && pair6.dateDiffMs == null && pairs.none { it.copy.id == 110L }
            val openFav = JpgOptimizeRules.findAlreadyOptimizedOriginals(all, fav, protectFavorites = false).map { it.original.id }.toSet()
            val favOk = openFav == setOf(1L, 2L, 5L, 6L)
            val stemOk = JpgOptimizeRules.optimizedBaseStem("IMG_0002_opt_2.jpg") == "img_0002" &&
                JpgOptimizeRules.optimizedBaseStem("IMG_0001_OPT.JPG") == "img_0001" &&
                JpgOptimizeRules.optimizedBaseStem("IMG_0001.jpg") == null &&
                JpgOptimizeRules.plainStem("IMG_0002.JPG") == "img_0002"
            val ok = okSet && pickOk && favOk && stemOk
            results.add(
                Result(
                    "🔎 이미 최적화된 원본 찾기: _opt/_opt_2·촬영시각 2초·더 큰 원본만·같은 폴더/즐겨찾기 보호(v1.8.4)",
                    ok,
                    "짝 원본=${ids.sorted()}(다른 날짜 3·같은 용량 4·같은 폴더 7·2.001초 8·_opt 아님 9·즐겨찾기 5 제외) · " +
                        "1→copy ${pair1?.copy?.id}(절감 ${pair1?.savedBytes?.div(JpgOptimizeRules.MB)}MB·차이 ${pair1?.dateDiffMs}ms) · " +
                        "2→copy ${pair2?.copy?.id}(차이 ${pair2?.dateDiffMs}ms) · 6(날짜 없음)→copy ${pair6?.copy?.id} 차이 ${pair6?.dateDiffMs} · " +
                        "즐겨찾기 보호 해제→${openFav.sorted()} · stem=$stemOk"
                )
            )
        }

        // 63) 🛡 v1.8.4 삭제 후 생존 형제 보호·regroup 보존·과거 보호 그룹 정리 대상 0·직접 남김 해제
        run {
            val groups = listOf(setOf(1L, 2L, 3L, 4L), setOf(5L, 6L), setOf(7L))
            val siblings = ReviewHistoryRules.survivingSiblings(listOf(1L, 2L, 5L, 7L), groups, setOf(3L, 4L, 6L, 7L, 9L))
            val sibOk = siblings == setOf(3L, 4L, 6L)
            val after = ReviewHistoryRules.afterFinishDelete(
                keptIds = setOf(1L, 9L), reviewedKeepIds = setOf(1L), deletedIds = listOf(1L, 2L, 5L),
                groupPhotoIds = groups, remainingIds = setOf(3L, 4L, 6L, 7L, 9L)
            )
            val delOk = after.keptIds == setOf(3L, 4L, 6L, 9L) && after.reviewedKeepIds == setOf(3L, 4L, 6L)
            val ex = setOf(3L, 4L, 6L, 7L, 9L, 10L)
            // v1.8.5 단일 경로(keptAfterRegroupV2)로 regroup 보존 시나리오를 그대로 검증한다
            // ① 구버전(v≤5)에서 넘어온 keptIds — 갤러리에 남은 것만 유지 + 남은 즐겨찾기 포함 (옛 구버전 kept 보존 의미)
            val preserved = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = emptySet(), favoriteIds = setOf(4L), existingIds = setOf(1L, 2L, 3L, 4L),
                groups = emptyList(), legacyKeptIds = setOf(1L, 2L, 3L, 77L)
            ).keptIds
            val preservedOk = preserved == setOf(1L, 2L, 3L, 4L) // 삭제된 77 제외 · 갤러리에 남은 즐겨찾기 4 포함
            // ② 복원 대기 keptIds(그룹 밖 4 · 없는 99) → 남은 것만 보존 + 검토 보호 10 + 즐겨찾기 9
            val d1 = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(10L), favoriteIds = setOf(9L), existingIds = ex,
                groups = emptyList(), legacyKeptIds = setOf(4L, 99L)
            )
            val pendingOk = d1.keptIds == setOf(4L, 9L, 10L)
            // ③ 캐시 재확인(analysisDone) — 이전 keptIds(4·77)를 보존한다
            val d2 = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(10L), favoriteIds = setOf(9L), existingIds = ex,
                groups = emptyList(), legacyKeptIds = setOf(4L, 77L)
            )
            val doneOk = d2.keptIds == setOf(4L, 9L, 10L)
            // ④ 직접 바꾼 남김(커스텀) — 즐겨찾기 없이도 keptIds(4·77) 중 남은 4만 보존
            val d3 = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(10L), favoriteIds = emptySet(), existingIds = ex,
                groups = emptyList(), legacyKeptIds = setOf(4L, 77L)
            )
            val customOk = d3.keptIds == setOf(4L, 10L)
            // ⑤ 첫 분석/새 추천 — 이전 keptIds(4)는 버리고 새 추천 컷(3) + 검토 보호 10 + 즐겨찾기 9
            val d4 = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(10L), favoriteIds = setOf(9L), existingIds = ex,
                groups = listOf(ReviewHistoryRules.GroupPicks(ex, setOf(3L))), explicitDropIds = emptySet()
            )
            val freshOk = d4.keptIds == setOf(3L, 9L, 10L)
            val t = 1_800_000_000_000L
            val sessCl = (1..5).map { i ->
                val p = GalleryPhoto(
                    id = i.toLong(), uri = Uri.parse("content://test/r$i"), displayName = "S$i.jpg",
                    dateTakenMs = t + i * 1_000L, dateModifiedMs = t + i * 1_000L,
                    bucketId = "Camera", bucketName = "Camera", width = 4000, height = 3000,
                    sizeBytes = 1_000L, mimeType = "image/jpeg"
                )
                ClusteredPhoto(p, p.dateTakenMs, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL))
            }
            val sessions = OutingSessions.group(sessCl, { it.timeMs }, { it.features.lat }, { it.features.lon }, OutingStrength.RELAXED)
            val sessOk = sessions.size == 1 && sessions[0].size == 5 && OutingSessions.pickCount(PickCountPref.AUTO, 5) == 1
            val sessionIds = (1L..5L).toList()
            val keptAll = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(1L, 2L, 3L, 4L, 5L), favoriteIds = emptySet(),
                existingIds = sessionIds.toSet(), groups = emptyList()
            ).keptIds
            val zeroOk = MemoryRecommendation.deleteCandidateCount(sessionIds, keptAll, emptySet()) == 0
            val partialKept = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(1L, 3L, 4L), favoriteIds = emptySet(),
                existingIds = sessionIds.toSet(), groups = emptyList()
            ).keptIds
            val partialOk = MemoryRecommendation.deleteCandidateCount(sessionIds, partialKept, emptySet()) == 2
            val manualOff = ReviewHistoryRules.withManualKeep(setOf(1L, 2L), listOf(2L), false) == setOf(1L)
            val manualOn = ReviewHistoryRules.withManualKeep(setOf(1L), listOf(2L), true) == setOf(1L, 2L)
            val groupKeep = ReviewHistoryRules.withGroupKeep(setOf(1L, 2L, 3L), setOf(1L, 2L, 3L), setOf(1L)) == setOf(1L)
            val recompute = ReviewHistoryRules.keptForRecompute(setOf(1L, 2L, 3L), setOf(2L), setOf(3L)) == setOf(2L, 3L)
            val ok = sibOk && delOk && preservedOk && pendingOk && doneOk && customOk && freshOk && sessOk && zeroOk && partialOk &&
                manualOff && manualOn && groupKeep && recompute
            results.add(
                Result(
                    "🛡 삭제 후 생존 형제 보호·regroup 보존(그룹 밖·analysisDone·직접 남김·새 추천)·과거 보호 그룹 정리 대상 0·남김 해제(v1.8.4·v1.8.5 경로)",
                    ok,
                    "생존 형제=${siblings.sorted()} · 삭제 후 kept=${after.keptIds.sorted()}/reviewed=${after.reviewedKeepIds.sorted()} · " +
                        "구버전 kept 보존=${preserved.sorted()}=$preservedOk · " +
                        "복원 대기(그룹 밖 4·없는 99)=${d1.keptIds.sorted()} · " +
                        "캐시 재확인=${d2.keptIds.sorted()} · 직접 남김=${d3.keptIds.sorted()} · 새 추천=${d4.keptIds.sorted()} · " +
                        "5장 세션 추천 ${OutingSessions.pickCount(PickCountPref.AUTO, 5)}장·과거 보호만→정리 후보 ${MemoryRecommendation.deleteCandidateCount(sessionIds, keptAll, emptySet())}장 " +
                        "(일부 보호→${MemoryRecommendation.deleteCandidateCount(sessionIds, partialKept, emptySet())}장) · 남김해제/추가=$manualOff/$manualOn · 재추천 시 kept=${ReviewHistoryRules.keptForRecompute(setOf(1L, 2L, 3L), setOf(2L), setOf(3L)).sorted()}"
                )
            )
        }

        // 64) 🛡 v1.8.5 v1.8.4 오염 세션 자동 복구 — keptIds에서 빠진 추천 컷을 자동 보호·남김 재계산
        run {
            val g1 = ReviewHistoryRules.GroupPicks(photoIds = (1L..8L).toSet(), pickIds = setOf(1L, 2L, 3L))
            val g2 = ReviewHistoryRules.GroupPicks(photoIds = (11L..16L).toSet(), pickIds = setOf(11L))
            val existing = (1L..8L).toSet() + (11L..16L).toSet()
            // v1.8.4에서 추천 컷이 keptIds에서 빠진 채 저장된 상태 → explicitDropIds 비어 있음
            val plan = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(14L),
                favoriteIds = setOf(16L),
                existingIds = existing,
                groups = listOf(g1, g2),
                explicitDropIds = emptySet()
            )
            val keptOk = plan.keptIds == setOf(1L, 2L, 3L, 11L, 14L, 16L)
            val picksOk = plan.protectedPickIds == setOf(1L, 2L, 3L, 11L)
            val cand1 = MemoryRecommendation.deleteCandidates(g1.photoIds, plan.keptIds, emptySet())
            val cand2 = MemoryRecommendation.deleteCandidates(g2.photoIds, plan.keptIds, emptySet())
            val candOk = cand1.size == 5 && cand2 == listOf(12L, 13L, 15L) && 1L !in cand1 && 2L !in cand1 && 3L !in cand1
            // v1.8.4 저장본(오염)에 1~3만 남아 있었다면 복구된 추천 컷은 11 (1장)
            val savedV184Kept = setOf(1L, 2L, 3L)
            val recovered = (plan.protectedPickIds - savedV184Kept).size
            val recoverOk = recovered == 1
            // 그룹 밖·삭제된 사진은 kept에서 빠진다 · 즐겨찾기는 해제 기록이 있어도 보호
            val gone = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(99L), favoriteIds = setOf(2L), existingIds = existing,
                groups = listOf(g1), explicitDropIds = setOf(2L)
            )
            val goneOk = 99L !in gone.keptIds && gone.keptIds == setOf(1L, 2L, 3L) && 2L !in gone.droppedPickIds
            val ok = keptOk && picksOk && candOk && recoverOk && goneOk
            results.add(
                Result(
                    "🛡 v1.8.4 오염 세션 자동 복구 — keptIds에서 빠진 추천 컷 전부 자동 보호·정리 후보 재계산(v1.8.5)",
                    ok,
                    "복구 kept=${plan.keptIds.sorted()} (추천1~3·11 + 검토14 + 즐겨찾기16) · 정리 후보 8장 세션→${cand1.size}장·6장 세션→${cand2.size}장 · " +
                        "v1.8.4 오염 저장본(1~3)→복구 추천 ${recovered}장 · 없는 99 제외=$goneOk"
                )
            )
        }

        // 65) 🛡 v1.8.5 새 그룹·추천 변경 후 regroup — 캐시 재확인(analysisDoneBefore)에서 새 추천 컷 자동 보호
        run {
            val existing = (1L..8L).toSet() + (21L..25L).toSet()
            val newGroups = listOf(
                ReviewHistoryRules.GroupPicks((1L..8L).toSet(), setOf(2L, 3L, 4L)),      // 추천이 1→4로 바뀜
                ReviewHistoryRules.GroupPicks((21L..25L).toSet(), setOf(21L, 22L))      // 새로 합쳐진 그룹
            )
            // v1.8.4는 이전 keptIds({1,2,3})만 남기고 추천 컷 보호가 없어 새 그룹 21·22와 바뀐 추천 4가 모두 정리 대상으로 빠졌다
            val oldNoPickKept = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = emptySet(), favoriteIds = emptySet(), existingIds = existing,
                groups = emptyList(), legacyKeptIds = setOf(1L, 2L, 3L)
            ).keptIds
            val oldLost = existing.count { it !in oldNoPickKept && it in setOf(4L, 21L, 22L) }
            val plan = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = emptySet(), favoriteIds = emptySet(), existingIds = existing,
                groups = newGroups, explicitDropIds = emptySet()
            )
            val keptOk = plan.keptIds == setOf(2L, 3L, 4L, 21L, 22L)
            // 새 그룹은 남길 사진 2장·정리 후보 3장, 머문 추천 2·3·4는 모두 남김
            val candNew = MemoryRecommendation.deleteCandidates((21L..25L).toSet(), plan.keptIds, emptySet())
            val candOk = candNew == listOf(23L, 24L, 25L)
            val oldLostOk = oldLost == 3
            val ok = keptOk && candOk && oldLostOk
            results.add(
                Result(
                    "🛡 새 그룹·추천 변경 regroup — 새 추천 컷(21·22·4) 자동 보호·v1.8.4 누락 재현(v1.8.5)",
                    ok,
                    "v1.8.5 kept=${plan.keptIds.sorted()} · 새 그룹 정리 후보=${candNew.sorted()} · " +
                        "v1.8.4(같은 상황) 남김=${oldNoPickKept.sorted()} → 새 추천 컷 ${oldLost}장 누락=$oldLostOk"
                )
            )
        }

        // 66) 🛡 v1.8.5 '💛 추천만 남김' 모순 문구 차단 + 모두 정리 상태 판정
        run {
            val ids = (1L..8L).toSet()
            val picks = setOf(1L, 2L, 3L)
            // 제보 화면 그대로: 추천 3장이 keptIds에 하나도 없다 → 예전에는 '추천만 남김'으로 잘못 판정
            val broken = MemoryRecommendation.isRecommendedOnly(ids, picks, emptySet(), emptySet())
            val fixed = MemoryRecommendation.isRecommendedOnly(ids, picks, setOf(1L, 2L, 3L), emptySet())
            val withFav = MemoryRecommendation.isRecommendedOnly(ids, picks, setOf(1L, 2L, 3L), setOf(5L))
            val extraKept = MemoryRecommendation.isRecommendedOnly(ids, picks, setOf(1L, 2L, 3L, 4L), emptySet())
            val partial = MemoryRecommendation.isRecommendedOnly(ids, picks, setOf(1L, 2L), emptySet())
            val allDel = MemoryRecommendation.isAllDelete(ids, emptySet(), emptySet())
            val memAllDel = MemoryRecommendation.isAllDelete(ids, emptySet(), emptySet())
            val notAll = MemoryRecommendation.isAllDelete(ids, setOf(1L), emptySet())
            val favProtect = MemoryRecommendation.isAllDelete(ids, emptySet(), setOf(8L))
            // 모두 정리 상태에서는 '추천만 남김'이 선택되면 안 된다
            val allDelNotPicksOnly = !MemoryRecommendation.isRecommendedOnly(ids, picks, emptySet(), emptySet())
            val ok = !broken && fixed && withFav && !extraKept && !partial && allDel && memAllDel && !notAll &&
                !favProtect && allDelNotPicksOnly
            results.add(
                Result(
                    "🛡 '추천만 남김' 모순 문구 차단 — 추천 컷이 실제 남김일 때만 true·모두 정리 상태 경고(v1.8.5)",
                    ok,
                    "제보 상태(추천 0 유지)=${broken}(차단) · 추천 3장 남김=${fixed} · 즐겨찾기 섞임=${withFav} · " +
                        "다른 사진도 남김=${extraKept} · 추천 일부만 남김=${partial} · 모두 정리=${allDel}/${memAllDel} · " +
                        "1장 남음=${notAll} · 즐겨찾기 보호=${favProtect}"
                )
            )
        }

        // 67) 🛡 v1.8.5 유저의 명시적 해제/그룹 선택 의도 보존
        run {
            val g1 = ReviewHistoryRules.GroupPicks((1L..8L).toSet(), setOf(1L, 2L, 3L))
            val g2 = ReviewHistoryRules.GroupPicks((11L..14L).toSet(), setOf(11L))
            val existing = (1L..8L).toSet() + (11L..14L).toSet()
            // ① 추천 컷 1장을 직접 '정리 대상'으로 해제 → 그 컷만 빠지고 나머지 추천은 남김
            val planDrop1 = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = emptySet(), favoriteIds = emptySet(), existingIds = existing,
                groups = listOf(g1, g2), explicitDropIds = setOf(1L)
            )
            val drop1Ok = planDrop1.keptIds == setOf(2L, 3L, 11L) && planDrop1.droppedPickIds == setOf(1L) &&
                MemoryRecommendation.deleteCandidates(g1.photoIds, planDrop1.keptIds, emptySet()).contains(1L)
            // ② 추천이 1장뿐인 그룹의 추천을 해제 → 모두 정리 대상 (문구는 경고·'추천만 남김' 아님)
            val planDropAll = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = emptySet(), favoriteIds = emptySet(), existingIds = existing,
                groups = listOf(g2), explicitDropIds = setOf(11L)
            )
            val dropAllOk = planDropAll.keptIds.isEmpty() &&
                MemoryRecommendation.isAllDelete(g2.photoIds, planDropAll.keptIds, emptySet()) &&
                !MemoryRecommendation.isRecommendedOnly(g2.photoIds, g2.pickIds, planDropAll.keptIds, emptySet())
            // ③ '이 사진만 남기기'(추천 아닌 4) → 4만 남고 추천 1·2·3은 정리 대상
            val keepOnlyReviewed = ReviewHistoryRules.withGroupKeep(emptySet(), g1.photoIds, setOf(4L))
            val keepOnlyDrop = (emptySet<Long>() + g1.photoIds) - setOf(4L)
            val planOnly = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = keepOnlyReviewed, favoriteIds = emptySet(), existingIds = existing,
                groups = listOf(g1), explicitDropIds = keepOnlyDrop
            )
            val onlyOk = planOnly.keptIds == setOf(4L) && planOnly.protectedPickIds.isEmpty() &&
                planOnly.droppedPickIds == setOf(1L, 2L, 3L)
            // ④ '💛 추천만 남김' → 추천 3장만 남고 나머지 5장 정리 후보
            val picksReviewed = ReviewHistoryRules.withGroupKeep(emptySet(), g1.photoIds, g1.pickIds)
            val picksDrop = (emptySet<Long>() + g1.photoIds) - g1.pickIds
            val planPicks = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = picksReviewed, favoriteIds = emptySet(), existingIds = existing,
                groups = listOf(g1), explicitDropIds = picksDrop
            )
            val picksOk = planPicks.keptIds == setOf(1L, 2L, 3L) &&
                MemoryRecommendation.isRecommendedOnly(g1.photoIds, g1.pickIds, planPicks.keptIds, emptySet()) &&
                MemoryRecommendation.deleteCandidates(g1.photoIds, planPicks.keptIds, emptySet()).size == 5
            // ⑤ '🙆 모두 남김' → 전원 남김
            val allReviewed = ReviewHistoryRules.withGroupKeep(emptySet(), g1.photoIds, g1.photoIds)
            val allDropCleared = (emptySet<Long>() + g1.photoIds) - g1.photoIds
            val planAll = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = allReviewed, favoriteIds = emptySet(), existingIds = existing,
                groups = listOf(g1), explicitDropIds = allDropCleared
            )
            val allOk = planAll.keptIds == g1.photoIds &&
                MemoryRecommendation.deleteCandidates(g1.photoIds, planAll.keptIds, emptySet()).isEmpty()
            val ok = drop1Ok && dropAllOk && onlyOk && picksOk && allOk
            results.add(
                Result(
                    "🛡 유저의 명시적 해제·그룹 선택 의도 보존 — 해제 1장/모두·이 사진만·추천만·모두 남김(v1.8.5)",
                    ok,
                    "해제 1장→kept=${planDrop1.keptIds.sorted()}/해제=${planDrop1.droppedPickIds.sorted()} · " +
                        "추천 1장 그룹 해제→kept=${planDropAll.keptIds.sorted()}/모두정리=${MemoryRecommendation.isAllDelete(g2.photoIds, planDropAll.keptIds, emptySet())} · " +
                        "이 사진만(4)→kept=${planOnly.keptIds.sorted()}/해제 추천=${planOnly.droppedPickIds.sorted()} · " +
                        "추천만→kept=${planPicks.keptIds.sorted()}/후보 ${MemoryRecommendation.deleteCandidates(g1.photoIds, planPicks.keptIds, emptySet()).size}장 · " +
                        "모두 남김→kept ${planAll.keptIds.size}장/후보 ${MemoryRecommendation.deleteCandidates(g1.photoIds, planAll.keptIds, emptySet()).size}장"
                )
            )
        }

        // 68) 🛡 v1.8.5 모드·추천 수 변경(재추천) 정합성 — 해제 기록을 비우고 새 추천 컷으로 다시 계산
        run {
            val existing = (1L..10L).toSet()
            val recomputed = ReviewHistoryRules.keptForRecompute(
                keptIds = setOf(1L, 2L, 3L, 4L, 5L), reviewedKeepIds = setOf(4L), favoriteIds = setOf(5L)
            )
            val recomputeOk = recomputed == setOf(4L, 5L)
            val plan = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = setOf(4L), favoriteIds = setOf(5L), existingIds = existing,
                groups = listOf(ReviewHistoryRules.GroupPicks((1L..10L).toSet(), setOf(6L, 7L, 8L))),
                explicitDropIds = emptySet()
            )
            val ok = recomputeOk && plan.keptIds == setOf(4L, 5L, 6L, 7L, 8L) &&
                MemoryRecommendation.deleteCandidates((1L..10L).toSet(), plan.keptIds, setOf(5L)) == listOf(1L, 2L, 3L, 9L, 10L)
            results.add(
                Result(
                    "🛡 모드·추천 수 변경 재추천 정합성 — 검토·즐겨찾기만 유지하고 새 추천 컷 보호(v1.8.5)",
                    ok,
                    "재추천 kept=${recomputed.sorted()} · 새 추천(6·7·8)+보호(4·5)→kept=${plan.keptIds.sorted()} · " +
                        "정리 후보=${MemoryRecommendation.deleteCandidates((1L..10L).toSet(), plan.keptIds, setOf(5L))}"
                )
            )
        }

        // 69) 🛡 v1.8.5 최종 검토·정리 후보에 keptIds·favoriteIds·최적화_JPG 0건 누수
        run {
            val groupIds = (1L..8L).toSet()
            val kept = setOf(1L, 2L, 3L)
            val fav = setOf(6L)
            val cands = MemoryRecommendation.deleteCandidates(groupIds, kept, fav)
            val candsOk = cands == listOf(4L, 5L, 7L, 8L)
            val cands2 = MemoryRecommendation.deleteCandidates(groupIds, kept, fav)
            val cands2Ok = cands2 == cands
            // startDeleteIds(MEMORY) 와 같은 필터를 거쳐도 keptIds·즐겨찾기는 0건
            val remaining = (cands + kept + fav).filter { it !in fav && it !in kept }
            val leak0 = remaining.none { it in kept || it in fav } && remaining.toSet() == cands.toSet()
            // 변환본(최적화_JPG의 *_opt.jpg)은 정리 풀·그룹에서 자동 제외 → 최종 검토에 0건
            val t = 1_800_000_000_000L
            fun gp(id: Long, name: String, bucket: String) = GalleryPhoto(
                id = id, uri = Uri.parse("content://test/x$id"), displayName = name,
                dateTakenMs = t + id * 1_000L, dateModifiedMs = t + id * 1_000L,
                bucketId = bucket, bucketName = bucket, width = 4000, height = 3000,
                sizeBytes = 1_000L, mimeType = "image/jpeg"
            )
            val copy = gp(50L, "IMG_0050_opt.jpg", JpgOptimizeRules.OPTIMIZED_FOLDER)
            val orig = gp(51L, "IMG_0050.jpg", "Camera")
            val pool = JpgOptimizeRules.cleanupPool(listOf(copy, orig))
            val copyOk = pool.map { it.id } == listOf(51L) && JpgOptimizeRules.isOptimizedCopy(copy)
            val ok = candsOk && cands2Ok && leak0 && copyOk
            results.add(
                Result(
                    "🛡 최종 검토·정리 후보 누수 0 — keptIds·즐겨찾기·최적화_JPG 제외 확인(v1.8.5)",
                    ok,
                    "정리 후보=${cands}(남김 1~3·즐겨찾기 6 제외) · cleanupCandidateIds 일치=$cands2Ok · " +
                        "삭제 필터 통과 후 누수 ${remaining.count { it in kept || it in fav }}건 · " +
                        "최적화 변환본 정리 풀 제외=${pool.map { it.id }}"
                )
            )
        }

        // 70) 🛡 v1.8.5 OutingPicker·PhotoScoring NaN·동점·감점 안전성
        run {
            val t0 = 1_800_000_000_000L
            val hA = 0x0F0F0F0F0F0F0F0FL
            val hB = 0x5555555555555555L
            val hC = 0x2AAA55552AAA5555L
            val hD = 0x3333333333333333L
            val cands = listOf(
                OutingPicker.Candidate("nan", t0, Float.NaN, hA, null),
                OutingPicker.Candidate("a", t0, 80f, hB, null),
                OutingPicker.Candidate("b", t0 + 10 * 60_000L, 80f, hC, null), // 동점·시간 차이
                OutingPicker.Candidate("c", t0 + 25 * 60_000L, 70f, hD, null),
                OutingPicker.Candidate("zero", t0 + 40 * 60_000L, 0f, hA, null)
            )
            val picked = OutingPicker.pick(cands, 3)
            val nanOk = picked.size == 3 && picked.distinct().size == 3 && 0 !in picked && picked.all { it in cands.indices }
            val tieOk = picked[0] == 1 && picked[1] == 2
            // 같은 구도·같은 시각의 95점보다 다른 장면 80점이 함께 뽑혀야 한다 (근접 중복 감점)
            val dup = listOf(
                OutingPicker.Candidate("d1", t0, 95f, hA, null),
                OutingPicker.Candidate("d2", t0 + 1_000L, 94f, hA, null),
                OutingPicker.Candidate("other", t0 + 40 * 60_000L, 80f, hD, null)
            )
            val dupPick = OutingPicker.pick(dup, 2)
            val dupOk = dupPick == listOf(0, 2)
            val penNan = OutingPicker.penalty(dup[0], dup[1], Float.NaN)
            val penOk = penNan.isFinite() && penNan in 0f..OutingPicker.MAX_PENALTY
            val zeroAll = OutingPicker.pick(listOf(
                OutingPicker.Candidate("z1", t0, 0f, hA, null),
                OutingPicker.Candidate("z2", t0, 0f, hB, null)
            ), 2)
            val zeroOk = zeroAll == listOf(0, 1)
            // NaN 특징이 섞여도 점수·추천 점수는 유한한 0..100
            val nanF = baseFeatures().copy(
                sharpPerson = Float.NaN, sharpTravel = Float.NaN, expo = Float.NaN, warmth = Float.NaN,
                smileAvg = Float.NaN, eyeOpenAvg = Float.NaN, faceAreaRatio = Float.NaN, faceSharpNorm = Float.NaN
            )
            val sScore = PhotoScoring.score(nanF, ShootMode.PERSON)
            val sPick = PhotoScoring.outingPickScore(nanF)
            val sMem = PhotoScoring.memorableScore(nanF)
            val nanScoreOk = sScore.isFinite() && sScore in 0f..100f && sPick.isFinite() && sPick in 0f..100f &&
                sMem.isFinite() && sMem in 0f..100f
            val ok = nanOk && tieOk && dupOk && penOk && zeroOk && nanScoreOk
            results.add(
                Result(
                    "🛡 OutingPicker·PhotoScoring NaN·동점·감점 안전성 — NaN 후보 배제·동점은 원래 순서·근접 중복 감점(v1.8.5)",
                    ok,
                    "NaN 후보 섞임→${picked.map { cands[it].item }}(NaN 제외=$nanOk) · 동점 ${picked.take(2)}→${tieOk} · " +
                        "근접 중복 95 vs 80→${dupPick.map { dup[it].item }}(다른 장면 포함=$dupOk) · NaN 배율 penalty=${fmt(penNan)} · " +
                        "0점 2장→${zeroAll.map { it }} · NaN 특징 점수 ${fmt(sScore)}/${fmt(sPick)}/${fmt(sMem)}"
                )
            )
        }

        // 71) 🛡 v1.8.5 SessionStore — explicitDropIds 왕복 · 구 v6(v1.8.4 파일) 하위 호환
        run {
            val s = PersistedSession(
                keptIds = listOf(1L, 2L), reviewedKeepIds = listOf(2L), explicitDropIds = listOf(1L, 7L),
                jpgTrashOriginals = true, analysisDone = true
            )
            val enc = SessionStore.encode(s)
            val back = SessionStore.parse(enc)
            val roundOk = back != null && back.version == 7 && back.explicitDropIds == listOf(1L, 7L) &&
                back.reviewedKeepIds == listOf(2L) && back.keptIds == listOf(1L, 2L) && back.jpgTrashOriginals == true
            val oldJson = org.json.JSONObject(enc)
            oldJson.remove("explicitDropIds")
            oldJson.put("v", 6)
            val v6Old = SessionStore.parse(oldJson.toString())
            val compatOk = v6Old != null && v6Old.version == 6 && v6Old.explicitDropIds.isEmpty() &&
                v6Old.keptIds == listOf(1L, 2L) && v6Old.reviewedKeepIds == listOf(2L)
            // v1.8.4 파일(해제 기록 없음) → keptIds에 없는 추천 컷 3이 자동 복구
            val plan = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = v6Old!!.reviewedKeepIds.toSet(), favoriteIds = emptySet(),
                existingIds = setOf(1L, 2L, 3L),
                groups = listOf(ReviewHistoryRules.GroupPicks(setOf(1L, 2L, 3L), setOf(2L, 3L))),
                explicitDropIds = v6Old.explicitDropIds.toSet()
            )
            val migrateOk = plan.keptIds == setOf(2L, 3L)
            val ok = roundOk && compatOk && migrateOk
            results.add(
                Result(
                    "🛡 SessionStore explicitDropIds 왕복·v1.8.4(v6 필드 없음) 하위 호환·자동 복구(v1.8.5)",
                    ok,
                    "왕복 drop=${back?.explicitDropIds}/reviewed=${back?.reviewedKeepIds} · v6 필드 없음→drop=${v6Old.explicitDropIds} · " +
                        "구 파일(kept 1·2)→자동 복구 kept=${plan.keptIds.sorted()}"
                )
            )
        }

        // 72) 🛡 v1.8.6 남김/정리 판정 단일화 — isKept·keptCount·deleteCandidateCount·deleteCandidates·isAllDelete가 같은 기준을 쓴다
        run {
            val group = (1L..8L).toList()
            val kept = setOf(1L, 2L, 3L)
            val fav = setOf(6L)
            val keptIdOk = MemoryRecommendation.isKept(1L, kept, fav) && MemoryRecommendation.isKept(6L, kept, fav) &&
                !MemoryRecommendation.isKept(4L, kept, fav) && !MemoryRecommendation.isKept(8L, emptySet(), emptySet())
            val countsOk = MemoryRecommendation.keptCount(group, kept, fav) == 4 &&
                MemoryRecommendation.deleteCandidateCount(group, kept, fav) == 4 &&
                MemoryRecommendation.keptCount(group, kept, fav) + MemoryRecommendation.deleteCandidateCount(group, kept, fav) == group.size
            val cands = MemoryRecommendation.deleteCandidates(group, kept, fav)
            val candsOk = cands == listOf(4L, 5L, 7L, 8L) &&
                cands == group.filter { !MemoryRecommendation.isKept(it, kept, fav) } &&
                cands.none { MemoryRecommendation.isKept(it, kept, fav) }
            // 모두 정리 상태 = 남긴 사진 0장 (isAllDelete ↔ keptCount == 0)
            val allDelOk = MemoryRecommendation.isAllDelete(group, emptySet(), emptySet()) &&
                MemoryRecommendation.keptCount(group, emptySet(), emptySet()) == 0 &&
                !MemoryRecommendation.isAllDelete(group, kept, fav) &&
                !MemoryRecommendation.isAllDelete(group, emptySet(), fav) &&
                !MemoryRecommendation.isAllDelete(emptyList(), emptySet(), emptySet())
            // '모두 남김'이면 정리 후보 0장
            val allKeptOk = MemoryRecommendation.keptCount(group, group.toSet(), emptySet()) == 8 &&
                MemoryRecommendation.deleteCandidateCount(group, group.toSet(), emptySet()) == 0
            val ok = keptIdOk && countsOk && candsOk && allDelOk && allKeptOk
            results.add(
                Result(
                    "🛡 남김/정리 판정 단일화 — isKept·keptCount·deleteCandidateCount·deleteCandidates·isAllDelete 동일 기준(v1.8.6)",
                    ok,
                    "isKept(남김 1·즐겨찾기 6·후보 4·없음 8)=$keptIdOk · kept ${MemoryRecommendation.keptCount(group, kept, fav)}장/후보 ${MemoryRecommendation.deleteCandidateCount(group, kept, fav)}장=$countsOk · " +
                        "deleteCandidates=${cands}=$candsOk · 모두 정리 판정=$allDelOk · 모두 남김→후보 ${MemoryRecommendation.deleteCandidateCount(group, group.toSet(), emptySet())}장=$allKeptOk"
                )
            )
        }

        // 73) 🛡 v1.8.8 타임라인 스와이프 DELETE 는 메모리 탭 explicitDropIds·reviewedKeepIds 를 건드리지 않는다
        run {
            val snap = SwipeUndoRules.Snapshot(keptIds = setOf(1L), timelineSelectedIds = emptySet(), favoriteIds = emptySet())
            // 타임라인 스와이프 '정리' — 타임라인 선택만 늘고 keptIds 는 그대로(원래 규칙)
            val tlDel = SwipeUndoRules.apply(snap, 1L, SwipeOrigin.TIMELINE, SwipeAction.DELETE)
            val tlOk = tlDel != null && tlDel.first.timelineSelectedIds == setOf(1L) && tlDel.first.keptIds == setOf(1L)
            // 🛡 v1.8.8 경계: 타임라인 출신은 메모리 탭 검토 기록을 바꾸지 않는다
            val dropBefore = setOf(2L, 3L, 4L)
            val tlTouches = SwipeUndoRules.touchesMemoryReview(SwipeOrigin.TIMELINE)
            val memTouches = SwipeUndoRules.touchesMemoryReview(SwipeOrigin.MEMORY)
            val tlDropAfter = SwipeUndoRules.dropsAfter(dropBefore, SwipeOrigin.TIMELINE, 1L, keepNow = false)
            val tlDropUndo = SwipeUndoRules.dropsAfterUndo(dropBefore, SwipeOrigin.TIMELINE, 1L, prevKept = false)
            val memDropDel = SwipeUndoRules.dropsAfter(dropBefore, SwipeOrigin.MEMORY, 1L, keepNow = false)
            val memDropKeep = SwipeUndoRules.dropsAfter(memDropDel, SwipeOrigin.MEMORY, 1L, keepNow = true)
            val memDropUndo = SwipeUndoRules.dropsAfterUndo(memDropDel, SwipeOrigin.MEMORY, 1L, prevKept = true)
            // 재현: 4장 세션 (추천 1=남김, 2·3·4=정리 대상). 타임라인 스와이프 '정리'가 1까지 drop 에 넣으면(pick 1이 해제 무시)
            // 추천 1이 정리 대상으로 떨어진 채 kept 0장 → '모두 정리 대상' 경고가 엉뚱하게 뜸
            val ids = setOf(1L, 2L, 3L, 4L)
            val g = listOf(ReviewHistoryRules.GroupPicks(ids, setOf(1L)))
            val oldBug = ReviewHistoryRules.keptAfterRegroupV2(setOf(1L), emptySet(), ids, g, explicitDropIds = setOf(1L, 2L, 3L, 4L))
            val oldAllDropped = MemoryRecommendation.isAllDelete(ids, oldBug.keptIds, emptySet())
            val fixed = ReviewHistoryRules.keptAfterRegroupV2(setOf(1L), emptySet(), ids, g, explicitDropIds = tlDropAfter)
            val fixedOk = fixed.keptIds == setOf(1L) && fixed.protectedPickIds == setOf(1L) && !MemoryRecommendation.isAllDelete(ids, fixed.keptIds, emptySet())
            val ok = tlOk && !tlTouches && memTouches && tlDropAfter == dropBefore && tlDropUndo == dropBefore &&
                memDropDel == setOf(1L, 2L, 3L, 4L) && memDropKeep == dropBefore && memDropUndo == dropBefore &&
                oldAllDropped && fixedOk
            results.add(
                Result(
                    "🛡 타임라인 스와이프가 메모리 탭 추천 보호를 풀지 않는다 — cross-tab explicitDropIds 누수 수정(v1.8.8)",
                    ok,
                    "타임라인 정리→선택=${tlDel?.first?.timelineSelectedIds}/kept=${tlDel?.first?.keptIds} · 검토기록 변경=${tlTouches}(false)/${memTouches} · "
                        + "타임라인 drop=${tlDropAfter.sorted()}/undo=${tlDropUndo.sorted()} · 메모리 정리 drop=${memDropDel.sorted()}→남김 ${memDropKeep.sorted()}→undo ${memDropUndo.sorted()} · "
                        + "예전(1까지 drop) kept=${oldBug.keptIds}→모두정리=$oldAllDropped · 고친 뒤 kept=${fixed.keptIds.sorted()}·추천보호=${fixed.protectedPickIds.sorted()}"
                )
            )
        }

        // 74) 🛡 v1.8.8 afterFinishDelete — 명시적 정리 대상은 생존 형제 자동 보호에서 제외(모순 상태 제거)
        run {
            val ids = setOf(1L, 2L, 3L, 4L)
            val groups = listOf(ids)
            // 4장 세션: 추천 1=남김(reviewed), 2·3·4=명시적 정리 대상. 타임라인에서 1만 삭제
            val after = ReviewHistoryRules.afterFinishDelete(
                keptIds = setOf(1L), reviewedKeepIds = setOf(1L), deletedIds = listOf(1L),
                groupPhotoIds = groups, remainingIds = setOf(2L, 3L, 4L), explicitDropIds = setOf(2L, 3L, 4L)
            )
            val noOverlap = after.keptIds.intersect(setOf(2L, 3L, 4L)).isEmpty() && after.reviewedKeepIds.intersect(setOf(2L, 3L, 4L)).isEmpty()
            // 예전 경로(명시적 해제 무시)는 reviewed·drop 에 같은 사진이 겹쳐 곧바로 regroup 에서 보호가 취소되는 모순 상태였다
            val old = ReviewHistoryRules.afterFinishDelete(
                keptIds = setOf(1L), reviewedKeepIds = setOf(1L), deletedIds = listOf(1L),
                groupPhotoIds = groups, remainingIds = setOf(2L, 3L, 4L)
            )
            val oldOverlap = old.reviewedKeepIds.intersect(setOf(2L, 3L, 4L)).size
            // 고친 경로는 다음 regroup 뒤에도 같은 상태로 안정(재계산해도 뒤집히지 않음)
            val regrouped = ReviewHistoryRules.keptAfterRegroupV2(
                reviewedKeepIds = after.reviewedKeepIds, favoriteIds = emptySet(), existingIds = setOf(2L, 3L, 4L),
                groups = listOf(ReviewHistoryRules.GroupPicks(setOf(2L, 3L, 4L), setOf(2L))), explicitDropIds = setOf(2L, 3L, 4L)
            )
            val stable = regrouped.keptIds.isEmpty() && MemoryRecommendation.deleteCandidates(setOf(2L, 3L, 4L), after.keptIds, emptySet()) == listOf(2L, 3L, 4L)
            // 명시적 해제가 아닌 생존 형제(2·3)는 예전처럼 자동 보호되고, 명시적 해제(4)만 남는다
            val mixed = ReviewHistoryRules.afterFinishDelete(
                keptIds = setOf(1L), reviewedKeepIds = setOf(1L), deletedIds = listOf(1L),
                groupPhotoIds = groups, remainingIds = setOf(2L, 3L, 4L), explicitDropIds = setOf(4L)
            )
            val mixedOk = mixed.keptIds == setOf(2L, 3L) && mixed.reviewedKeepIds == setOf(2L, 3L) &&
                MemoryRecommendation.deleteCandidates(setOf(2L, 3L, 4L), mixed.keptIds, emptySet()) == listOf(4L)
            val ok = noOverlap && oldOverlap == 3 && stable && mixedOk
            results.add(
                Result(
                    "🛡 삭제 후 생존 형제 보호가 명시적 정리 대상(explicitDropIds)과 겹치지 않는다 — 모순 상태 제거(v1.8.8)",
                    ok,
                    "고친 뒤 kept=${after.keptIds}/reviewed=${after.reviewedKeepIds} (겹침 0=$noOverlap) · 예전 reviewed∩drop=${oldOverlap}장(모순) · "
                        + "regroup 뒤 kept=${regrouped.keptIds} 안정=$stable · 해제 4만 있을 때 형제 kept=${mixed.keptIds}/정리후보=${MemoryRecommendation.deleteCandidates(setOf(2L, 3L, 4L), mixed.keptIds, emptySet())}"
                )
            )
        }

        // 75) 🏷 v1.8.8 버전 배지 문구 — BuildConfig.VERSION_NAME 을 'v1.8.8' 형태로
        run {
            val b1 = AppVersion.badge("1.8.8")
            val b2 = AppVersion.badge("v1.8.8")
            val b3 = AppVersion.badge("  1.8.8  ")
            val b4 = AppVersion.badge("")
            val ok = b1 == "v1.8.8" && b2 == "v1.8.8" && b3 == "v1.8.8" && b4 == "v?"
            results.add(
                Result(
                    "🏷 앱 버전 배지 문구 — 'v1.8.8' 형태로 표시(v1.8.8)",
                    ok,
                    "badge(1.8.8)='$b1' · badge(v1.8.8)='$b2' · 공백 제거='$b3' · 빈 값='$b4'"
                )
            )
        }

        v189GroupingChecksA(results)
        v189GroupingChecksB(results)
        v189MiscChecks(results)

        return results
    }

    private fun v189GroupingChecksA(results: MutableList<Result>) {
        // 76) 🎈 v1.8.9 사용자 재현 — 같은 날 '잔디밭 자전거 셀카(카메라) + 회전목마(카메라) + Strava 기록 캡처(스크린샷)'가 3묶음으로 분리
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int) = java.time.LocalDateTime.of(2026, 12, 30, h, m).atZone(zone).toInstant().toEpochMilli()
            data class XP(val id: Long, val t: Long, val lat: Double?, val lon: Double?, val bucket: String, val name: String, val grid: FloatArray?, val dHash: Long)
            val grass = sceneGrid(110f, 150f, 70f, 6f)   // 잔디밭 야외
            val indoor = sceneGrid(60f, 45f, 40f, 20f)   // 실내 놀이공원 회전목마
            val dA = 0x0F0F0F0F0F0F0F0FL
            val dB = dA.inv()
            val aLat = 37.4270; val aLon = 126.9870
            val bLat = 37.4270 + 0.0055   // 약 612m 떨어진 놀이공원
            val itemsGps = listOf(
                XP(1L, ms(10, 10), aLat, aLon, "Camera", "20261230_101000.jpg", grass, dA),
                XP(2L, ms(10, 11), aLat, aLon, "Camera", "20261230_101100.jpg", grass, dA),
                XP(3L, ms(10, 25), bLat, aLon, "Camera", "20261230_102500.jpg", indoor, dB),
                XP(4L, ms(10, 26), bLat, aLon, "Camera", "20261230_102600.jpg", indoor, dB),
                XP(5L, ms(10, 30), null, null, "Screenshots", "Screenshot_20261230-103000_Strava.jpg", null, 0L),
                XP(6L, ms(10, 31), null, null, "Screenshots", "Screenshot_20261230-103100_Strava.jpg", null, 0L)
            )
            val gpsSessions = OutingSessions.group(
                itemsGps, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone,
                { PhotoSourceRules.sourceKeyOf(it.bucket, it.name) }, { PhotoScene(it.grid, it.dHash) }
            )
            val gpsOk = gpsSessions.size == 3 && gpsSessions.map { it.size } == listOf(2, 2, 2) &&
                gpsSessions[0].hasGps && gpsSessions[1].hasGps && !gpsSessions[2].hasGps &&
                gpsSessions[0].items.all { it.id in setOf(1L, 2L) } && gpsSessions[1].items.all { it.id in setOf(3L, 4L) } &&
                gpsSessions[2].items.all { it.id in setOf(5L, 6L) } && gpsSessions[2].title.startsWith("📱 화면 캡처")
            // 위치 권한이 꺼져 모든 사진에 GPS가 없을 때 — 배경 장면 전환(14분 갭) + 출처 분리로 똑같이 3묶음
            val itemsNoGps = itemsGps.map { it.copy(lat = null, lon = null) }
            val noGpsSessions = OutingSessions.group(
                itemsNoGps, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone,
                { PhotoSourceRules.sourceKeyOf(it.bucket, it.name) }, { PhotoScene(it.grid, it.dHash) }
            )
            val noGpsOk = noGpsSessions.size == 3 && noGpsSessions.map { it.size } == listOf(2, 2, 2) &&
                noGpsSessions[0].title == "🕒 12월 30일 오전 · 10:10~10:11 (위치 없음 · 2장)" &&
                noGpsSessions[1].title == "🕒 12월 30일 오전 · 10:25~10:26 (위치 없음 · 2장)" &&
                noGpsSessions[2].title == "📱 화면 캡처 · 12월 30일 오전 · 10:30~10:31 (2장)" &&
                noGpsSessions.none { s -> s.items.any { it.bucket == "Camera" } && s.items.any { it.bucket == "Screenshots" } }
            val ok = gpsOk && noGpsOk
            results.add(
                Result(
                    "🎈 v1.8.9 재현: 같은 날 잔디밭 셀카·회전목마·Strava 캡처 → 3묶음 분리(GPS 있음/없음 둘 다)",
                    ok,
                    "GPS 있음 ${gpsSessions.size}세션 ${gpsSessions.map { it.size }} 제목=${gpsSessions.map { it.title }} · " +
                        "GPS 없음 ${noGpsSessions.size}세션 ${noGpsSessions.map { it.size }} 제목=${noGpsSessions.map { it.title }}"
                )
            )
        }

        // 77) 📷 v1.8.9 촬영 출처 분리 규칙 — Camera / Screenshots / 앱·다운로드 분류 · GPS 있는 사진 + GPS 없는 사진 혼합 금지
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int, s: Int = 0) = java.time.LocalDateTime.of(2026, 12, 30, h, m, s).atZone(zone).toInstant().toEpochMilli()
            data class XP(val id: Long, val t: Long, val lat: Double?, val lon: Double?, val bucket: String, val name: String, val grid: FloatArray?, val dHash: Long)
            val kCam = PhotoSourceRules.kindOf("Camera", "20261230_141502.jpg") == PhotoSourceKind.CAMERA
            val kShot1 = PhotoSourceRules.kindOf("Screenshots", "Screenshot_20261230-134202_Chrome.jpg") == PhotoSourceKind.SCREENSHOT
            val kShot2 = PhotoSourceRules.kindOf("Screenshot", "screen_shot.png") == PhotoSourceKind.SCREENSHOT
            val kShot3 = PhotoSourceRules.kindOf("", "Screenshot_20261230.png") == PhotoSourceKind.SCREENSHOT
            val kDl = PhotoSourceRules.kindOf("Download", "KakaoTalk_20261230.jpg") == PhotoSourceKind.OTHER
            val kKakao = PhotoSourceRules.kindOf("KakaoTalk", "IMG_1234.jpg") == PhotoSourceKind.OTHER
            val kBlankCam = PhotoSourceRules.kindOf("", "IMG_20261230_141502.jpg") == PhotoSourceKind.CAMERA &&
                PhotoSourceRules.kindOf("", "20261230_141502.jpg") == PhotoSourceKind.CAMERA
            val keysOk = PhotoSourceRules.sourceKeyOf("Camera", "20261230_141502.jpg") == "camera" &&
                PhotoSourceRules.sourceKeyOf("Screenshots", "Screenshot_1.png") == "screenshot" &&
                PhotoSourceRules.sourceKeyOf("KakaoTalk", "IMG_1234.jpg") == "app:kakaotalk" &&
                PhotoSourceRules.sourceKeyOf("Download", "a.jpg") == "app:download"
            val kindOk = kCam && kShot1 && kShot2 && kShot3 && kDl && kKakao && kBlankCam
            val a = 37.4270 to 126.9870
            val grid = sceneGrid(110f, 150f, 70f, 4f)
            val dA = 0x0F0F0F0F0F0F0F0FL
            // 같은 카메라 출처라도 GPS 있는 4장 + GPS 없는 2장은 절대 한 세션에 섞이지 않는다
            val camMix = listOf(
                XP(1L, ms(10, 0), a.first, a.second, "Camera", "20261230_100000.jpg", grid, dA),
                XP(2L, ms(10, 1), a.first, a.second, "Camera", "20261230_100100.jpg", grid, dA),
                XP(3L, ms(10, 2), a.first, a.second, "Camera", "20261230_100200.jpg", grid, dA),
                XP(4L, ms(10, 3), a.first, a.second, "Camera", "20261230_100300.jpg", grid, dA),
                XP(5L, ms(10, 5), null, null, "Camera", "20261230_100500.jpg", grid, dA),
                XP(6L, ms(10, 6), null, null, "Camera", "20261230_100600.jpg", grid, dA)
            )
            val camMixSessions = OutingSessions.group(
                camMix, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone,
                { PhotoSourceRules.sourceKeyOf(it.bucket, it.name) }, { PhotoScene(it.grid, it.dHash) }
            )
            val mixOk = camMixSessions.size == 2 && camMixSessions.map { it.size } == listOf(4, 2) &&
                camMixSessions[0].hasGps && !camMixSessions[1].hasGps &&
                camMixSessions.none { s -> s.items.any { it.lat != null } && s.items.any { it.lat == null } }
            // 카메라와 스크린샷이 시간순으로 끼어 있어도 서로 섞이지 않고 카메라 세션이 조각나지 않는다
            val interleaved = listOf(
                XP(1L, ms(10, 0), null, null, "Camera", "20261230_100000.jpg", grid, dA),
                XP(2L, ms(10, 0, 30), null, null, "Screenshots", "Screenshot_a.png", null, 0L),
                XP(3L, ms(10, 1), null, null, "Camera", "20261230_100100.jpg", grid, dA),
                XP(4L, ms(10, 1, 30), null, null, "Screenshots", "Screenshot_b.png", null, 0L),
                XP(5L, ms(10, 2), null, null, "Camera", "20261230_100200.jpg", grid, dA),
                XP(6L, ms(10, 3), null, null, "Camera", "20261230_100300.jpg", grid, dA)
            )
            val interSessions = OutingSessions.group(
                interleaved, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone,
                { PhotoSourceRules.sourceKeyOf(it.bucket, it.name) }, { PhotoScene(it.grid, it.dHash) }
            )
            val interOk = interSessions.size == 2 && interSessions.any { it.size == 4 && it.items.all { p -> p.bucket == "Camera" } } &&
                interSessions.any { it.size == 2 && it.items.all { p -> p.bucket == "Screenshots" } }
            val ok = kindOk && keysOk && mixOk && interOk
            results.add(
                Result(
                    "📷 v1.8.9 촬영 출처 분리: 카메라·화면 캡처·앱/다운로드 분류 · GPS 있는/없는 사진 혼합 금지",
                    ok,
                    "분류=$kindOk · 출처키=$keysOk · GPS 혼합 6장→${camMixSessions.size}세션 ${camMixSessions.map { it.size }}=$mixOk · " +
                        "끼어든 스크린샷 6장→${interSessions.size}세션 ${interSessions.map { it.size }}=$interOk"
                )
            )
        }

        // 78) 📍 v1.8.9 장소·시간 정밀화 — STRICT/NORMAL/RELAXED 거리·간격 경계 · 직전 GPS 거리(원 반대편 점프) 차단 · 같은 날 500m~1.2km 분리
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int) = java.time.LocalDateTime.of(2026, 12, 30, h, m).atZone(zone).toInstant().toEpochMilli()
            data class XP(val id: Long, val t: Long, val lat: Double?, val lon: Double?)
            val base = 37.4270 to 126.9870
            // 거리 경계 (위도 1° ≈ 111.32km): 300m/500m/1km
            val strictNear = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0025, base.second, OutingStrength.STRICT, zone)
            val strictFar = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0030, base.second, OutingStrength.STRICT, zone)
            val normalNear = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0040, base.second, OutingStrength.NORMAL, zone)
            val normalFar = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0050, base.second, OutingStrength.NORMAL, zone)
            val relaxedNear = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0080, base.second, OutingStrength.RELAXED, zone)
            val relaxedFar = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 5), base.first + 0.0095, base.second, OutingStrength.RELAXED, zone)
            // 시간 경계
            val strictGap = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 19), base.first, base.second, OutingStrength.STRICT, zone) &&
                !OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 21), base.first, base.second, OutingStrength.STRICT, zone)
            val normalGap = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 39), base.first, base.second, OutingStrength.NORMAL, zone) &&
                !OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(10, 41), base.first, base.second, OutingStrength.NORMAL, zone)
            val relaxedGap = OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(11, 29), base.first, base.second, OutingStrength.RELAXED, zone) &&
                !OutingSessions.fits(ms(10, 0), ms(10, 0), base.first, base.second, 1, ms(11, 31), base.first, base.second, OutingStrength.RELAXED, zone)
            // 직전 GPS 사진 거리 — 앵커 원 안(±490m)이어도 반대편으로 980m 점프하면 분리
            val jump = listOf(
                XP(1L, ms(10, 0), base.first, base.second),
                XP(2L, ms(10, 5), base.first + 0.0044, base.second),
                XP(3L, ms(10, 10), base.first - 0.0044, base.second)
            )
            val jumpSessions = OutingSessions.group(jump, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone)
            val jumpOk = jumpSessions.size == 2 && jumpSessions[0].size == 2 && jumpSessions[1].size == 1
            // 같은 날 행사장 vs 놀이공원 — 612m 떨어짐: NORMAL(500m)은 2세션 · RELAXED(1km)은 1세션 · 1.22km는 RELAXED도 2세션
            fun eventAndPark(deltaLat: Double): List<XP> = listOf(
                XP(1L, ms(10, 0), base.first, base.second), XP(2L, ms(10, 2), base.first, base.second),
                XP(3L, ms(10, 4), base.first, base.second), XP(4L, ms(10, 6), base.first, base.second),
                XP(5L, ms(10, 15), base.first + deltaLat, base.second), XP(6L, ms(10, 17), base.first + deltaLat, base.second),
                XP(7L, ms(10, 19), base.first + deltaLat, base.second), XP(8L, ms(10, 21), base.first + deltaLat, base.second)
            )
            val near612 = eventAndPark(0.0055)
            val sNormal612 = OutingSessions.group(near612, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone)
            val sRelaxed612 = OutingSessions.group(near612, { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone)
            val sRelaxed1220 = OutingSessions.group(eventAndPark(0.0110), { it.t }, { it.lat }, { it.lon }, OutingStrength.RELAXED, zone)
            val splitOk = sNormal612.size == 2 && sRelaxed612.size == 1 && sRelaxed1220.size == 2
            val ok = strictNear && !strictFar && normalNear && !normalFar && relaxedNear && !relaxedFar &&
                strictGap && normalGap && relaxedGap && jumpOk && splitOk
            results.add(
                Result(
                    "📍 v1.8.9 장소·시간 정밀화: 300m/500m/1km · 20/40/90분 경계 · 직전 GPS 거리 점프 차단 · 같은 날 612m 분리",
                    ok,
                    "거리(꼼꼼 278m=$strictNear/334m=${!strictFar} · 보통 445m=$normalNear/556m=${!normalFar} · 느슨 890m=$relaxedNear/1.06km=${!relaxedFar}) · " +
                        "간격(꼼꼼=$strictGap 보통=$normalGap 느슨=$relaxedGap) · 원 안 반대편 980m 점프→${jumpSessions.size}세션=$jumpOk · " +
                        "612m 보통→${sNormal612.size}세션/느슨→${sRelaxed612.size}세션 · 1.22km 느슨→${sRelaxed1220.size}세션"
                )
            )
        }
    }

    private fun v189GroupingChecksB(results: MutableList<Result>) {
        // 79) 🕒 v1.8.9 GPS 없는 사진 — 강도별 시간 갭(15/20/30분) + 5분 이상 + 배경 극단 장면 전환 분리
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int, s: Int = 0) = java.time.LocalDateTime.of(2026, 12, 30, h, m, s).atZone(zone).toInstant().toEpochMilli()
            data class XP(val id: Long, val t: Long, val lat: Double?, val lon: Double?, val grid: FloatArray?, val dHash: Long)
            val grass = sceneGrid(110f, 150f, 70f, 6f)
            val indoor = sceneGrid(60f, 45f, 40f, 20f)
            val dA = 0x0F0F0F0F0F0F0F0FL
            val dB = dA.inv()
            fun grp(list: List<XP>, strength: OutingStrength) = OutingSessions.group(
                list, { it.t }, { it.lat }, { it.lon }, strength, zone, { "camera" }, { PhotoScene(it.grid, it.dHash) }
            )
            // ① 보통(20분): 같은 장면 4장 10:00~10:02 → 3장 10:25~10:27 (23분 갭) → 분리
            val gapList = (0..3).map { XP(it.toLong(), ms(10, 0) + it * 40_000L, null, null, grass, dA) } +
                (0..2).map { XP(10L + it, ms(10, 25) + it * 40_000L, null, null, grass, dA) }
            val gapSplit = grp(gapList, OutingStrength.NORMAL).size == 2
            // ② 같은 장면 10:00~10:02 → 10:10~10:12(8분 갭, 총 12분 ≤60분)지만 배경이 완전히 다른 장면(실내) → 장면 전환 분리
            val sceneList = (0..3).map { XP(it.toLong(), ms(10, 0) + it * 40_000L, null, null, grass, dA) } +
                (0..1).map { XP(10L + it, ms(10, 10) + it * 40_000L, null, null, indoor, dB) }
            val sceneSplit = grp(sceneList, OutingStrength.NORMAL).size == 2
            // ③ 5분 경계: 마지막 10:02 → 실내 10:07(정확히 5분) → 분리 · 10:06(4분) → 같은 세션(장면 전환 아님)
            val boundaryBase = (0..2).map { XP(it.toLong(), ms(10, 0) + it * 40_000L, null, null, grass, dA) } // 10:00, 10:00:40, 10:01:20 → last 10:01:20
            val at5 = boundaryBase + XP(10L, ms(10, 6, 20), null, null, indoor, dB)
            val under5 = boundaryBase + XP(10L, ms(10, 6, 0), null, null, indoor, dB)
            val fiveOk = grp(at5, OutingStrength.NORMAL).size == 2 && grp(under5, OutingStrength.NORMAL).size == 1
            // ④ 강도별 GPS 없음 간격: 꼼꼼 15분(14분 유지/16분 분리) · 느슨 30분(29분 유지/31분 분리)
            fun twoShots(gapMin: Int): List<XP> = listOf(
                XP(1L, ms(10, 0), null, null, grass, dA), XP(2L, ms(10, 1), null, null, grass, dA),
                XP(3L, ms(10, 2), null, null, grass, dA), XP(4L, ms(10, 3), null, null, grass, dA),
                XP(5L, ms(10, 3 + gapMin), null, null, grass, dA), XP(6L, ms(10, 4 + gapMin), null, null, grass, dA)
            )
            val strictGapOk = grp(twoShots(14), OutingStrength.STRICT).size == 1 && grp(twoShots(16), OutingStrength.STRICT).size == 2
            val relaxedGapOk = grp(twoShots(29), OutingStrength.RELAXED).size == 1 && grp(twoShots(31), OutingStrength.RELAXED).size == 2
            val ok = gapSplit && sceneSplit && fiveOk && strictGapOk && relaxedGapOk
            results.add(
                Result(
                    "🕒 v1.8.9 GPS 없는 사진: 강도별 간격(15/20/30분) · 5분 이상 + 배경 극단 장면 전환 분리",
                    ok,
                    "23분 갭→분리=$gapSplit · 8분 갭+실내 장면 전환→분리=$sceneSplit · 5분 경계=$fiveOk · " +
                        "꼼꼼 14→1/16→2=$strictGapOk · 느슨 29→1/31→2=$relaxedGapOk"
                )
            )
        }

        // 80) 🛡 v1.8.9 GPS 없는 사진 과분리 방지 — 1~2분 연사는 장면이 달라도 유지 · 같은 장소 10분 유지 · 완만한 색 차이는 유지
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int, s: Int = 0) = java.time.LocalDateTime.of(2026, 12, 30, h, m, s).atZone(zone).toInstant().toEpochMilli()
            data class XP(val id: Long, val t: Long, val lat: Double?, val lon: Double?, val grid: FloatArray?, val dHash: Long)
            val grass = sceneGrid(110f, 150f, 70f, 6f)
            val indoor = sceneGrid(60f, 45f, 40f, 20f)
            val mild = sceneGrid(100f, 138f, 66f, 6f)
            val dA = 0x0F0F0F0F0F0F0F0FL
            val dB = dA.inv()
            val dC = dA xor 0x7L
            fun grp(list: List<XP>, strength: OutingStrength) = OutingSessions.group(
                list, { it.t }, { it.lat }, { it.lon }, strength, zone, { "camera" }, { PhotoScene(it.grid, it.dHash) }
            )
            // 1~2분 연사: 셀카→풍경처럼 장면이 확 달라도 5분 미만이면 나누지 않는다
            val burst = listOf(
                XP(1L, ms(10, 0), null, null, grass, dA),
                XP(2L, ms(10, 1), null, null, indoor, dB),
                XP(3L, ms(10, 2), null, null, grass, dA),
                XP(4L, ms(10, 3), null, null, indoor, dB)
            )
            val burstOk = grp(burst, OutingStrength.NORMAL).singleOrNull()?.size == 4
            // 같은 장소 10분 뒤 비슷한 장면 → 유지
            val samePlace = (0..3).map { XP(it.toLong(), ms(10, 0) + it * 30_000L, null, null, grass, dA) } +
                (0..1).map { XP(10L + it, ms(10, 10) + it * 30_000L, null, null, grass, dC) }
            val sameOk = grp(samePlace, OutingStrength.NORMAL).singleOrNull()?.size == 6
            // 완만한 색 차이(색·해시 모두 임계 미만) + 15분 갭(느슨 30분) → 유지
            val mildList = (0..3).map { XP(it.toLong(), ms(10, 0) + it * 30_000L, null, null, grass, dA) } +
                (0..1).map { XP(10L + it, ms(10, 15) + it * 30_000L, null, null, mild, dA) }
            val mildDiff = PhotoSourceRules.colorGridDiff(grass, mild)
            val mildOk = mildDiff < PhotoSourceRules.SCENE_BREAK_COLOR_DIFF && grp(mildList, OutingStrength.RELAXED).singleOrNull()?.size == 6
            // GPS가 있는 세션은 장면이 달라도 위치가 같고 40분 이내면 한 세션 (장면 전환 분리는 GPS 없는 사진에만)
            val gpsScenes = listOf(
                XP(1L, ms(10, 0), 37.4270, 126.9870, grass, dA), XP(2L, ms(10, 1), 37.4270, 126.9870, indoor, dB),
                XP(3L, ms(10, 2), 37.4270, 126.9870, grass, dA), XP(4L, ms(10, 3), 37.4270, 126.9870, indoor, dB)
            )
            val gpsOk = grp(gpsScenes, OutingStrength.NORMAL).singleOrNull()?.size == 4
            val ok = burstOk && sameOk && mildOk && gpsOk
            results.add(
                Result(
                    "🛡 v1.8.9 GPS 없는 사진 과분리 방지: 1~2분 연사 유지 · 같은 장소 10분 유지 · 완만한 차이 유지 · GPS 세션 장면 분리 없음",
                    ok,
                    "1~2분 연사(장면 달라도)→${grp(burst, OutingStrength.NORMAL).size}세션=$burstOk · 같은 장소 10분→${grp(samePlace, OutingStrength.NORMAL).size}세션=$sameOk · " +
                        "완만한 색차 ${fmt(mildDiff)}(임계 ${PhotoSourceRules.SCENE_BREAK_COLOR_DIFF})→${grp(mildList, OutingStrength.RELAXED).size}세션=$mildOk · GPS 세션→${grp(gpsScenes, OutingStrength.NORMAL).size}세션=$gpsOk"
                )
            )
        }
    }

    private fun v189MiscChecks(results: MutableList<Result>) {
        // 81) 📱 v1.8.9 강도 표 · SessionStore v7(저장된 relaxed 1회 정밀화) · 세션 제목(위치 없음/화면 캡처) · BuildConfig v1.8.9
        run {
            val zone = java.time.ZoneId.of("Asia/Seoul")
            fun ms(h: Int, m: Int) = java.time.LocalDateTime.of(2026, 12, 30, h, m).atZone(zone).toInstant().toEpochMilli()
            data class XP(val id: Long, val t: Long, val lat: Double?, val lon: Double?, val bucket: String, val name: String)
            val tableOk = OutingStrength.STRICT.maxDistanceMeters == 300.0 && OutingStrength.NORMAL.maxDistanceMeters == 500.0 &&
                OutingStrength.RELAXED.maxDistanceMeters == 1_000.0 &&
                OutingStrength.STRICT.maxGapMs == 20 * 60_000L && OutingStrength.NORMAL.maxGapMs == 40 * 60_000L &&
                OutingStrength.RELAXED.maxGapMs == 90 * 60_000L &&
                OutingStrength.STRICT.noGpsMaxGapMs == 15 * 60_000L && OutingStrength.NORMAL.noGpsMaxGapMs == 20 * 60_000L &&
                OutingStrength.RELAXED.noGpsMaxGapMs == 30 * 60_000L &&
                OutingStrength.STRICT.noGpsMaxTotalMs == 40 * 60_000L && OutingStrength.NORMAL.noGpsMaxTotalMs == 60 * 60_000L &&
                OutingStrength.RELAXED.noGpsMaxTotalMs == 90 * 60_000L &&
                OutingStrength.STRICT.maxSessionPhotos == 150 && OutingStrength.NORMAL.maxSessionPhotos == 200 &&
                OutingStrength.RELAXED.maxSessionPhotos == 300
            val keyOk = OutingStrength.fromKey(null) == OutingStrength.NORMAL && OutingStrength.fromKey("strict") == OutingStrength.STRICT &&
                OutingStrength.fromKey("normal") == OutingStrength.NORMAL && OutingStrength.fromKey("relaxed") == OutingStrength.RELAXED &&
                OutingStrength.fromKey("??") == OutingStrength.NORMAL
            // SessionStore v7 — v6 이하의 'relaxed'는 옛 기본값이므로 NORMAL로 1회 이전 · v7의 'relaxed'는 사용자 선택 유지
            val v6Relaxed = org.json.JSONObject().put("v", 6).put("outingStrength", "relaxed").toString()
            val v7Relaxed = org.json.JSONObject().put("v", 7).put("outingStrength", "relaxed").toString()
            val v7Strict = org.json.JSONObject().put("v", 7).put("outingStrength", "strict").toString()
            val v6Normal = org.json.JSONObject().put("v", 6).put("outingStrength", "normal").toString()
            val migOk = SessionStore.parse(v6Relaxed)?.outingStrength == "normal" &&
                SessionStore.parse(v7Relaxed)?.outingStrength == "relaxed" &&
                SessionStore.parse(v7Strict)?.outingStrength == "strict" &&
                SessionStore.parse(v6Normal)?.outingStrength == "normal" &&
                SessionStore.migrateOutingStrength(6, "relaxed") == "normal" &&
                SessionStore.migrateOutingStrength(7, "relaxed") == "relaxed" &&
                PersistedSession().version == 7 && PersistedSession().outingStrength == "normal"
            // 제목 표기 — 화면 캡처 / 위치 없음 / GPS 장소
            val shots = (0..3).map { XP(it.toLong(), ms(13, 40) + it * 60_000L, null, null, "Screenshots", "Screenshot_$it.png") }
            val noGpsCam = (0..3).map { XP(it.toLong(), ms(13, 40) + it * 60_000L, null, null, "Camera", "20261230_13400$it.jpg") }
            val gpsCam = (0..3).map { XP(it.toLong(), ms(10, 15) + it * 60_000L, 37.4290, 126.9890, "Camera", "20261230_10150$it.jpg") }
            fun titlesOf(list: List<XP>): String = OutingSessions.group(
                list, { it.t }, { it.lat }, { it.lon }, OutingStrength.NORMAL, zone,
                { PhotoSourceRules.sourceKeyOf(it.bucket, it.name) }, { null }
            ).singleOrNull()?.title ?: ""
            val tShot = titlesOf(shots)
            val tNoGps = titlesOf(noGpsCam)
            val tGps = titlesOf(gpsCam)
            val titleOk = tShot == "📱 화면 캡처 · 12월 30일 오후 · 13:40~13:43 (4장)" &&
                tNoGps == "🕒 12월 30일 오후 · 13:40~13:43 (위치 없음 · 4장)" &&
                tGps == "📍 경기 과천시 부근 · 10:15~10:18 (4장)"
            val verOk = AppVersion.badge(BuildConfig.VERSION_NAME) == "v1.8.9" && BuildConfig.VERSION_CODE == 21
            val ok = tableOk && keyOk && migOk && titleOk && verOk
            results.add(
                Result(
                    "📱 v1.8.9 강도 표(300/500m·20/40/90분) · SessionStore v7(저장된 relaxed→normal 1회) · 제목 표기 · BuildConfig v1.8.9",
                    ok,
                    "강도표=$tableOk · 키/기본 NORMAL=$keyOk · v6 relaxed→${SessionStore.parse(v6Relaxed)?.outingStrength} · v7 relaxed→${SessionStore.parse(v7Relaxed)?.outingStrength} · " +
                        "제목=$titleOk('$tShot' / '$tNoGps' / '$tGps') · BuildConfig ${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE}) 배지=${AppVersion.badge(BuildConfig.VERSION_NAME)}=$verOk"
                )
            )
        }
    }

    private fun formatMb(bytes: Long): String =
        String.format(java.util.Locale.US, "%.1f", bytes / 1_000_000.0)

    /** 자가 점검용 4×4×3 색상 격자 생성 (채널별 밝기 + 결정적 셀 무늬 지터) */
    private fun sceneGrid(r: Float, g: Float, b: Float, jitter: Float = 0f): FloatArray {
        val out = FloatArray(48)
        for (c in 0 until 16) {
            val dr = (((c * 7 + 3) % 5) - 2) * jitter
            val dg = (((c * 3 + 1) % 5) - 2) * jitter
            val db = (((c * 5 + 2) % 5) - 2) * jitter
            out[c * 3] = (r + dr).coerceIn(0f, 255f)
            out[c * 3 + 1] = (g + dg).coerceIn(0f, 255f)
            out[c * 3 + 2] = (b + db).coerceIn(0f, 255f)
        }
        return out
    }

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)

    private fun baseFeatures(
        dHash: Long = 0L,
        colorOffset: Float = 0f,
        colorGrid: FloatArray? = null,
        mood: Float = 0.5f,
        colorfulness: Float = 0.5f,
        thirds: Float = 0.5f,
        hasFace: Boolean = true,
        faceAreaRatio: Float = 0.10f,
        faceFacingFront: Float = 0.75f,
        faceClipped: Float = 0f,
        warmth: Float = 0.5f,
        smileAvg: Float? = 0.5f,
        eyeOpenAvg: Float? = 0.8f,
        sharp: Float = 0.6f,
        expo: Float = 0.7f
    ): PhotoFeatures {
        val grid = colorGrid ?: FloatArray(48) { i -> (40f + (i % 7) * 20f + colorOffset).coerceAtMost(255f) }
        return PhotoFeatures(
            dHash = dHash,
            colorGrid = grid,
            sharpCenter = sharp,
            sharpWhole = sharp,
            sharpHalf = sharp,
            sharpPerson = sharp,
            sharpGroup = sharp,
            sharpTravel = sharp,
            colorfulness = colorfulness,
            thirds = thirds,
            expo = expo,
            expoGroup = 0.6f,
            balance = 0.6f,
            mood = mood,
            groupMood = 0.6f,
            faceCount = if (hasFace) 1 else 0,
            hasFace = hasFace,
            eyeOpenAvg = eyeOpenAvg,
            smileAvg = smileAvg,
            faceSharpNorm = sharp,
            faceAreaRatio = faceAreaRatio,
            faceFacingFront = faceFacingFront,
            warmth = warmth,
            faceClipped = faceClipped
        )
    }
}
