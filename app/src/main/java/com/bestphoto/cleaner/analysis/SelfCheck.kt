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
                faceSharpNorm = 0.59f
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
                g.eyeOpenAvg == f.eyeOpenAvg && g.smileAvg == null && g.faceSharpNorm == f.faceSharpNorm && gridOk
            results.add(
                Result(
                    "분석 캐시(특징) 직렬화 왕복",
                    ok,
                    "dHash(음수 64비트)·48색 격자·표정(null 포함) 왕복 일치=$ok · 사진 1장 ${line.length}바이트"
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
                analysisDone = false
            )
            val back = SessionStore.parse(SessionStore.encode(s))
            val ok = back == s
            results.add(
                Result(
                    "이어하기 세션 직렬화 왕복",
                    ok,
                    "탭·모드·민감도·앨범·남길 사진·타임라인 선택·진행 플래그 일치=$ok"
                )
            )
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

        return results
    }

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)

    private fun baseFeatures(
        dHash: Long = 0L,
        colorOffset: Float = 0f,
        mood: Float = 0.5f,
        colorfulness: Float = 0.5f,
        thirds: Float = 0.5f
    ): PhotoFeatures {
        val grid = FloatArray(48) { i -> (40f + (i % 7) * 20f + colorOffset).coerceAtMost(255f) }
        return PhotoFeatures(
            dHash = dHash,
            colorGrid = grid,
            sharpCenter = 0.6f,
            sharpWhole = 0.6f,
            sharpHalf = 0.6f,
            sharpPerson = 0.6f,
            sharpGroup = 0.6f,
            sharpTravel = 0.6f,
            colorfulness = colorfulness,
            thirds = thirds,
            expo = 0.7f,
            expoGroup = 0.6f,
            balance = 0.6f,
            mood = mood,
            groupMood = 0.6f,
            faceCount = 1,
            hasFace = true,
            eyeOpenAvg = 0.8f,
            smileAvg = 0.5f,
            faceSharpNorm = 0.6f
        )
    }
}
