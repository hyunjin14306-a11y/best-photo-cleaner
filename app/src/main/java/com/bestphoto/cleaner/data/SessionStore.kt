package com.bestphoto.cleaner.data

import android.content.Context
import com.bestphoto.cleaner.analysis.TasteProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * 앱을 나갔다 와도 이어서 쓸 수 있게 저장하는 마지막 화면 상태.
 * - 탭 · 촬영 모드 · 민감도 · 앨범 · 날짜 범위
 * - 사용자가 직접 바꾼 남길 사진(keptIds) · 타임라인에서 정리 대상으로 체크한 사진
 * - 분석 진행/완료 여부 (앱을 나가도 분석을 이어서 재개하기 위함)
 */
data class PersistedSession(
    /** 저장 형식 버전 (v1 = v1.4.1 이전, v2 = v1.5.0, v3 = v1.6.0, v4 = v1.7.0 — 장르·취향 학습 추가, v5 = v1.8.0 — 수동 정리 큐·동영상 정렬 추가, v6 = v1.8.4 — 검토 완료 보호·JPG 원본 휴지통 설정 추가, v7 = v1.8.9 — 나들이 세션 강도 기본값 정밀화) */
    val version: Int = 7,
    val tab: String = "MEMORY",
    val mode: String = "person",
    val sensitivity: String = "normal",
    val albumId: String? = null,
    val periodDays: Int = 0,
    val keptIds: List<Long> = emptyList(),
    val keptCustomized: Boolean = false,
    val timelineSelectedIds: List<Long> = emptyList(),
    val analysisInProgress: Boolean = false,
    val analysisDone: Boolean = false,
    /** ⭐ 즐겨찾기한 사진 id — 삭제 대상에서 자동 보호된다 */
    val favoriteIds: List<Long> = emptyList(),
    /** 🔓 '비슷한 사진 아님(그룹 풀기)'으로 낱장 처리한 사진 id */
    val ungroupedIds: List<Long> = emptyList(),
    /** 추억 추천 묶음 기준: place_time / date / folder */
    val groupBasis: String = "place_time",
    /** 사진 보기 크기: feed / two / three */
    val viewSize: String = "two",
    /** 연도 필터: 0 = 전체, 예: 2026 */
    val yearFilter: Int = 0,
    /** 🚫 정리 제외 폴더(bucketName) — 이 폴더의 사진은 추천·삭제 대상에서 완전히 빠진다 */
    val excludedBuckets: List<String> = emptyList(),
    /** 🕒 타임라인 묶기 단위: day / month / year (v1.4.0) */
    val timelineUnit: String = "day",
    /** v1.6.0 스마트 묶기 모드: outing / precise (기본 outing = 🎈 나들이·장소 세션) */
    val groupingMode: String = "outing",
    /** v1.6.0 나들이 세션 강도: strict / normal / relaxed (v1.8.9 기본값 normal) */
    val outingStrength: String = "normal",
    /** v1.6.0 세션당 추천 컷 수: auto / one / three / five */
    val pickPref: String = "auto",
    /** 🎨 v1.7.0 장르별 가중치 프리셋: auto / baby / travel / event */
    val photoGenre: String = "auto",
    /** 🧠 v1.7.0 내 취향 학습 프로필 (없으면 빈 프로필) */
    val tasteProfile: TasteProfile = TasteProfile(),
    /** 📦 v1.8.0 빠진 사진 → '정리 대상에 포함' 수동 정리 큐 사진 id */
    val manualQueueIds: List<Long> = emptyList(),
    /** 🎬 v1.8.0 동영상 정렬 기준: size / newest / oldest / longest */
    val videoSort: String = "size",
    /** 🎬 v1.8.0 동영상 최소 용량 칩: all / mb50 / mb200 */
    val videoMinSize: String = "all",
    /** 🛡️ v1.8.4 이미 정리·남김 검토를 마친 사진 id — 캐시 재확인 때 다시 정리 대상으로 잡지 않는다 */
    val reviewedKeepIds: List<Long> = emptyList(),
    /** 🛡️ v1.8.5 유저가 명시적으로 '정리 대상'으로 둔 사진 id — 추천 컷이어도 자동 보호 복구하지 않는다 (v6 형식에 추가된 선택 필드 · 없으면 빈 목록) */
    val explicitDropIds: List<Long> = emptyList(),
    /** 🗜 v1.8.4 JPG 최적화 원본을 30일 휴지통으로 보내기 설정 (null = 아직 고른 적 없음 → 기기 API 로 기본값 결정) */
    val jpgTrashOriginals: Boolean? = null
)

/** 세션 상태를 앱 내부 저장소(context.filesDir/photo_session.json)에만 저장한다. */
class SessionStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val lock = Any()

    fun load(): PersistedSession? {
        synchronized(lock) {
            if (!file.exists()) return null
            return runCatching { parse(file.readText(StandardCharsets.UTF_8)) }.getOrNull()
        }
    }

    fun save(session: PersistedSession) {
        synchronized(lock) {
            runCatching {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(encode(session), StandardCharsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.delete()
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                }
            }
        }
    }

    companion object {
        const val FILE_NAME = "photo_session.json"
        private const val FORMAT_VERSION = 7
        private const val OLDEST_SUPPORTED = 1

        private fun longArray(ids: Collection<Long>): JSONArray {
            val arr = JSONArray()
            for (id in ids) arr.put(id)
            return arr
        }

        private fun parseLongs(arr: JSONArray?): List<Long> {
            if (arr == null) return emptyList()
            val out = ArrayList<Long>(arr.length())
            for (i in 0 until arr.length()) out.add(arr.optLong(i))
            return out
        }

        fun encode(s: PersistedSession): String {
            val o = JSONObject()
            o.put("v", s.version)
            o.put("tab", s.tab)
            o.put("mode", s.mode)
            o.put("sensitivity", s.sensitivity)
            if (s.albumId != null) o.put("albumId", s.albumId) else o.put("albumId", JSONObject.NULL)
            o.put("periodDays", s.periodDays)
            o.put("keptIds", longArray(s.keptIds))
            o.put("keptCustomized", s.keptCustomized)
            o.put("timelineSelectedIds", longArray(s.timelineSelectedIds))
            o.put("analysisInProgress", s.analysisInProgress)
            o.put("analysisDone", s.analysisDone)
            o.put("favoriteIds", longArray(s.favoriteIds))
            o.put("ungroupedIds", longArray(s.ungroupedIds))
            o.put("groupBasis", s.groupBasis)
            o.put("viewSize", s.viewSize)
            o.put("yearFilter", s.yearFilter)
            o.put("excludedBuckets", JSONArray(s.excludedBuckets))
            o.put("timelineUnit", s.timelineUnit)
            o.put("groupingMode", s.groupingMode)
            o.put("outingStrength", s.outingStrength)
            o.put("pickPref", s.pickPref)
            o.put("photoGenre", s.photoGenre)
            o.put("taste", encodeTaste(s.tasteProfile))
            o.put("manualQueueIds", longArray(s.manualQueueIds))
            o.put("videoSort", s.videoSort)
            o.put("videoMinSize", s.videoMinSize)
            o.put("reviewedKeepIds", longArray(s.reviewedKeepIds))
            o.put("explicitDropIds", longArray(s.explicitDropIds))
            if (s.jpgTrashOriginals != null) o.put("jpgTrashOriginals", s.jpgTrashOriginals) else o.put("jpgTrashOriginals", JSONObject.NULL)
            return o.toString()
        }

        private fun encodeTaste(p: TasteProfile): JSONObject {
            fun arr(values: List<Float>) = JSONArray().apply { for (v in values) put(v.toDouble()) }
            return JSONObject().apply {
                put("n", p.learnedCount)
                put("k", p.keepCount)
                put("d", p.deleteCount)
                put("ks", arr(p.keepSum))
                put("ds", arr(p.deleteSum))
                put("w", arr(p.weights))
            }
        }

        /** v6 이하 저장본의 'relaxed'는 옛 기본값(1.5km·2시간)이므로 v1.8.9 NORMAL로 1회 이전한다 */
        fun migrateOutingStrength(version: Int, raw: String): String =
            if (version < 7 && raw == "relaxed") "normal" else raw

        private fun parseTaste(o: JSONObject?): TasteProfile {
            if (o == null) return TasteProfile()
            fun floats(name: String): List<Float> {
                val a = o.optJSONArray(name) ?: return emptyList()
                return (0 until a.length()).map { a.optDouble(it, 0.0).toFloat() }
            }
            return TasteProfile(
                learnedCount = o.optInt("n", 0),
                keepCount = o.optInt("k", 0),
                deleteCount = o.optInt("d", 0),
                keepSum = floats("ks"),
                deleteSum = floats("ds"),
                weights = floats("w")
            )
        }

        fun parse(text: String): PersistedSession? = try {
            val o = JSONObject(text)
            val v = o.optInt("v", 0)
            if (v < OLDEST_SUPPORTED || v > FORMAT_VERSION) {
                null
            } else {
                PersistedSession(
                    version = v,
                    tab = o.optString("tab", "MEMORY"),
                    mode = o.optString("mode", "person"),
                    sensitivity = o.optString("sensitivity", "normal"),
                    albumId = if (o.has("albumId") && !o.isNull("albumId")) o.optString("albumId").takeIf { it.isNotEmpty() } else null,
                    periodDays = o.optInt("periodDays", 0),
                    keptIds = parseLongs(o.optJSONArray("keptIds")),
                    keptCustomized = o.optBoolean("keptCustomized", false),
                    timelineSelectedIds = parseLongs(o.optJSONArray("timelineSelectedIds")),
                    analysisInProgress = o.optBoolean("analysisInProgress", false),
                    analysisDone = o.optBoolean("analysisDone", false),
                    favoriteIds = parseLongs(o.optJSONArray("favoriteIds")),
                    ungroupedIds = parseLongs(o.optJSONArray("ungroupedIds")),
                    groupBasis = o.optString("groupBasis", "place_time"),
                    viewSize = o.optString("viewSize", "two"),
                    yearFilter = o.optInt("yearFilter", 0),
                    excludedBuckets = runCatching {
                        val arr = o.optJSONArray("excludedBuckets") ?: JSONArray()
                        (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotEmpty() } }
                    }.getOrDefault(emptyList()),
                    timelineUnit = o.optString("timelineUnit", "day").takeIf { it.isNotEmpty() } ?: "day",
                    groupingMode = o.optString("groupingMode", "outing").takeIf { it.isNotEmpty() } ?: "outing",
                    // 🎈 v1.8.9 SessionStore v7 — v6 이하에서 'relaxed'(당시 기본값 1.5km·2시간)는
                    // 새 기본값 NORMAL(500m·40분)로 한 번만 정밀화한다. v7부터는 사용자가 고른 값을 그대로 유지.
                    outingStrength = migrateOutingStrength(
                        v,
                        o.optString("outingStrength", "normal").takeIf { it.isNotEmpty() } ?: "normal"
                    ),
                    pickPref = o.optString("pickPref", "auto").takeIf { it.isNotEmpty() } ?: "auto",
                    photoGenre = o.optString("photoGenre", "auto").takeIf { it.isNotEmpty() } ?: "auto",
                    tasteProfile = parseTaste(o.optJSONObject("taste")),
                    manualQueueIds = parseLongs(o.optJSONArray("manualQueueIds")),
                    videoSort = o.optString("videoSort", "size").takeIf { it.isNotEmpty() } ?: "size",
                    videoMinSize = o.optString("videoMinSize", "all").takeIf { it.isNotEmpty() } ?: "all",
                    reviewedKeepIds = parseLongs(o.optJSONArray("reviewedKeepIds")),
                    // v1.8.5 — v6 이전 파일(v1.8.4 저장본 포함)에는 없으므로 빈 목록 → 오염된 세션의 추천 컷이 자동 복구된다
                    explicitDropIds = parseLongs(o.optJSONArray("explicitDropIds")),
                    jpgTrashOriginals = if (v >= 6 && o.has("jpgTrashOriginals") && !o.isNull("jpgTrashOriginals")) {
                        o.optBoolean("jpgTrashOriginals", false)
                    } else null
                )
            }
        } catch (_: Throwable) {
            null
        }
    }
}
