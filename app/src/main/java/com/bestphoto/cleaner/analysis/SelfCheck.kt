package com.bestphoto.cleaner.analysis

import android.net.Uri
import com.bestphoto.cleaner.data.CachedFeature
import com.bestphoto.cleaner.data.FeatureCacheStore
import com.bestphoto.cleaner.data.GalleryPhoto
import com.bestphoto.cleaner.data.PersistedSession
import com.bestphoto.cleaner.data.Sensitivity
import com.bestphoto.cleaner.data.SessionStore
import com.bestphoto.cleaner.data.ShootMode
import com.bestphoto.cleaner.data.Timeline
import com.bestphoto.cleaner.data.YearAlbumExporter

/**
 * 🧪 앱 안에서 바로 돌려 보는 자가 점검.
 * 네트워크·사진 없이도 dHash 해밍 거리, 연사 창, Union-Find 그룹핑,
 * 민감도 경계, 눈 뜸/웃음 채점, 모드별 점수 공식이 정상인지 확인한다.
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

        // 2) 연사 창 30초 안/밖: 해밍 15비트(전역 ≤10 초과, 연사 ≤22 이내)
        run {
            val a = baseFeatures(dHash = 0x0F0F0F0F0F0F0000L)
            val b = baseFeatures(dHash = 0x0F0F0F0F0F0F0000L xor 0x7FFFL, colorOffset = 100f)
            val d = PhotoGrouping.hamming(a.dHash, b.dHash)
            val near = PhotoGrouping.isMatch(a, 1_000_000L, b, 1_005_000L, Sensitivity.NORMAL) // 5초 뒤
            val far = PhotoGrouping.isMatch(a, 1_000_000L, b, 1_200_000L, Sensitivity.NORMAL) // 200초 뒤
            val ok = d == 15 && near && !far
            results.add(Result("연사 창(30초)", ok, "해밍=${d} · 5초뒤 묶음=$near · 200초뒤 분리=${!far}"))
        }

        // 3) 민감도 경계: 해밍 11비트(색상 다름, 시간 멂) → 엄격 X · 보통 X · 느슨 O
        run {
            val a = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL)
            val b = baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL xor 0x7FFL, colorOffset = 100f)
            val d = PhotoGrouping.hamming(a.dHash, b.dHash)
            val strict = PhotoGrouping.isMatch(a, 0L, b, 0L, Sensitivity.STRICT)
            val normal = PhotoGrouping.isMatch(a, 0L, b, 0L, Sensitivity.NORMAL)
            val loose = PhotoGrouping.isMatch(a, 0L, b, 0L, Sensitivity.LOOSE)
            val ok = d == 11 && !strict && !normal && loose
            results.add(Result("민감도 경계(엄격/보통/느슨)", ok, "해밍=${d} → 엄격=$strict · 보통=$normal · 느슨=$loose"))
        }

        // 4) Union-Find 그룹핑: 비슷한 2장 + 다른 2장 → 클러스터 2개(2장, 2장)
        run {
            val a1 = ClusteredPhoto("A1", 10_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL))
            val a2 = ClusteredPhoto("A2", 12_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0EL)) // 1비트 차이
            val b1 = ClusteredPhoto("B1", 20_000_000L, baseFeatures(dHash = 0x2AAA55552AAA5555L, colorOffset = 100f))
            val b2 = ClusteredPhoto("B2", 20_002_000L, baseFeatures(dHash = 0x2AAA55552AAA5554L, colorOffset = 100f))
            val clusters = PhotoGrouping.cluster(listOf(a1, a2, b1, b2), Sensitivity.NORMAL)
            val sizes = clusters.map { it.size }
            val ok = clusters.size == 2 && sizes.all { it == 2 }
            results.add(Result("Union-Find 유사 그룹핑", ok, "클러스터 ${clusters.size}개 · 크기 $sizes"))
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
                warmth = 0.71f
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
                g.faceAreaRatio == f.faceAreaRatio && g.faceFacingFront == f.faceFacingFront && g.warmth == f.warmth
            results.add(
                Result(
                    "분석 캐시(특징) 직렬화 왕복",
                    ok,
                    "dHash(음수 64비트)·48색 격자·표정(null 포함)·얼굴 면적/정면/따뜻함 왕복 일치=$ok · 사진 1장 ${line.length}바이트"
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
                excludedBuckets = listOf("EPIK", "Screenshots")
            )
            val back = SessionStore.parse(SessionStore.encode(s))
            val ok = back == s
            results.add(
                Result(
                    "이어하기 세션 직렬화 왕복",
                    ok,
                    "탭·모드·민감도·앨범·남길 사진·타임라인 선택·진행 플래그·즐겨찾기·그룹풀기·묶음기준·보기크기·연도필터·🚫제외폴더 일치=$ok"
                )
            )
        }

        // 9-1) 구버전(v1.1.0) 세션에 새 필드가 없어도 기본값으로 안전하게 읽힌다
        run {
            val old = """{"v":1,"tab":"BEST","mode":"person","sensitivity":"normal","albumId":null,"periodDays":0,"keptIds":[1],"keptCustomized":true,"timelineSelectedIds":[2],"analysisInProgress":false,"analysisDone":true}"""
            val back = SessionStore.parse(old)
            val ok = back != null && back.tab == "BEST" && back.keptIds == listOf(1L) &&
                back.favoriteIds.isEmpty() && back.ungroupedIds.isEmpty() &&
                back.groupBasis == "date" && back.viewSize == "two" && back.yearFilter == 0 &&
                back.excludedBuckets.isEmpty()
            results.add(Result("v1.1.0 세션 하위 호환", ok, "옛 세션 → 즐겨찾기/그룹풀기/제외폴더 빈 값 · 날짜별 · 2열 · 연도 전체 기본값"))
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
            val ok = built.entries.size == 7 &&
                h0?.count == 2 && h0.title == "2026년 12월 18일 (금)" && h0.photoIds == listOf(1L, 2L) &&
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
            val a1 = ClusteredPhoto("A1", 10_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0FL))
            val a2 = ClusteredPhoto("A2", 12_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0EL))
            val a3 = ClusteredPhoto("A3", 14_000L, baseFeatures(dHash = 0x0F0F0F0F0F0F0F0DL))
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

        return results
    }

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)

    private fun baseFeatures(
        dHash: Long = 0L,
        colorOffset: Float = 0f,
        mood: Float = 0.5f,
        colorfulness: Float = 0.5f,
        thirds: Float = 0.5f,
        hasFace: Boolean = true,
        faceAreaRatio: Float = 0.10f,
        faceFacingFront: Float = 0.75f,
        warmth: Float = 0.5f,
        smileAvg: Float? = 0.5f,
        eyeOpenAvg: Float? = 0.8f,
        sharp: Float = 0.6f
    ): PhotoFeatures {
        val grid = FloatArray(48) { i -> (40f + (i % 7) * 20f + colorOffset).coerceAtMost(255f) }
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
            expo = 0.7f,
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
            warmth = warmth
        )
    }
}
