package com.bestphoto.cleaner.data

import android.content.Context
import com.bestphoto.cleaner.analysis.PhotoFeatures
import com.bestphoto.cleaner.analysis.PhotoGrouping
import com.bestphoto.cleaner.analysis.PlaceLabeler
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/**
 * 분석 결과 캐시 한 항목.
 * 사진 id + 수정 시각(dateModifiedMs)이 같을 때만 유효한 특징으로 인정한다.
 */
data class CachedFeature(
    val id: Long,
    val modifiedMs: Long,
    val features: PhotoFeatures
)

/**
 * 사진 특징(PhotoFeatures) 증분 캐시 — 앱 내부 저장소(context.filesDir) 전용.
 *
 * - 형식: 한 줄에 사진 한 장인 JSON Lines(photo_feature_cache.jsonl)
 * - 분석 중 20장마다 append, 완료/중단 시 남은 묶음 append → 앱을 나갔다 와도 이어서 복원
 * - 외부 저장소·네트워크는 전혀 사용하지 않으며 allowBackup="false"라 기기 밖으로 나가지 않는다.
 */
class FeatureCacheStore(context: Context) {
    private val appContext: Context = context.applicationContext
    private val file = File(appContext.filesDir, FILE_NAME)
    private val lock = Any()

    /** 저장된 캐시 전체를 읽는다. 깨진 줄은 건너뛰고, 같은 id는 마지막 줄을 쓴다. */
    fun load(): Map<Long, CachedFeature> {
        val out = HashMap<Long, CachedFeature>()
        synchronized(lock) {
            if (!file.exists()) return out
            try {
                file.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) continue
                        val entry = decode(line) ?: continue
                        out[entry.id] = entry
                    }
                }
            } catch (_: Throwable) {
                // 읽기 실패 시 빈 캐시로 시작한다 (다음 분석에서 다시 채워진다)
            }
        }
        return out
    }

    /** 분석 중 새로 얻은 특징을 파일 끝에 덧붙인다. */
    fun append(entries: Collection<CachedFeature>) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            try {
                val text = entries.joinToString(separator = "\n", postfix = "\n") { encode(it) }
                FileOutputStream(file, true).use { fos ->
                    BufferedWriter(OutputStreamWriter(fos, StandardCharsets.UTF_8)).use { w -> w.write(text) }
                }
            } catch (_: Throwable) {
                // 저장 실패해도 분석 자체는 계속 진행한다
            }
        }
    }

    /** 오래된 항목을 정리하며 파일 전체를 임시 파일 → 교체로 다시 쓴다. */
    fun rewrite(entries: Collection<CachedFeature>) {
        synchronized(lock) {
            try {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                BufferedWriter(OutputStreamWriter(FileOutputStream(tmp, false), StandardCharsets.UTF_8)).use { w ->
                    for (e in entries) {
                        w.write(encode(e))
                        w.newLine()
                    }
                }
                if (!tmp.renameTo(file)) {
                    file.delete()
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                }
            } catch (_: Throwable) {
                runCatching { File(file.parentFile, "$FILE_NAME.tmp").delete() }
                Unit
            }
            Unit
        }
    }

    companion object {
        const val FILE_NAME = "photo_feature_cache.jsonl"
        const val FORMAT_VERSION = 1
        private const val GRID_SIZE = 48
        private const val HEX = "0123456789abcdef"

        private fun finite(v: Float): Double = (if (v.isFinite()) v else 0f).toDouble()

        /** 4×4 평균 RGB 48개 값을 채널당 0..255 두 자리 16진수로 압축한다 (96글자). */
        private fun encodeGrid(grid: FloatArray): String {
            val sb = StringBuilder(GRID_SIZE * 2)
            for (i in 0 until GRID_SIZE) {
                val raw = if (i < grid.size) grid[i] else 0f
                val q = (if (raw.isFinite()) raw else 0f).coerceIn(0f, 255f).roundToInt()
                sb.append(HEX[q ushr 4]).append(HEX[q and 0x0F])
            }
            return sb.toString()
        }

        private fun decodeGrid(text: String): FloatArray? {
            if (text.length < GRID_SIZE * 2) return null
            val out = FloatArray(GRID_SIZE)
            for (i in 0 until GRID_SIZE) {
                val hi = HEX.indexOf(text[i * 2])
                val lo = HEX.indexOf(text[i * 2 + 1])
                if (hi < 0 || lo < 0) return null
                out[i] = ((hi shl 4) or lo).toFloat()
            }
            return out
        }

        fun encode(entry: CachedFeature): String {
            val f = entry.features
            val o = JSONObject()
            o.put("v", FORMAT_VERSION)
            o.put("id", entry.id)
            o.put("mod", entry.modifiedMs)
            o.put("dHash", java.lang.Long.toHexString(f.dHash).padStart(16, '0'))
            o.put("grid", encodeGrid(f.colorGrid))
            o.put("sC", finite(f.sharpCenter))
            o.put("sW", finite(f.sharpWhole))
            o.put("sH", finite(f.sharpHalf))
            o.put("sP", finite(f.sharpPerson))
            o.put("sG", finite(f.sharpGroup))
            o.put("sT", finite(f.sharpTravel))
            o.put("cf", finite(f.colorfulness))
            o.put("th", finite(f.thirds))
            o.put("ex", finite(f.expo))
            o.put("exG", finite(f.expoGroup))
            o.put("bal", finite(f.balance))
            o.put("mo", finite(f.mood))
            o.put("gmo", finite(f.groupMood))
            o.put("fc", f.faceCount)
            o.put("hf", if (f.hasFace) 1 else 0)
            if (f.eyeOpenAvg != null) o.put("eye", finite(f.eyeOpenAvg))
            if (f.smileAvg != null) o.put("sm", finite(f.smileAvg))
            o.put("fsn", finite(f.faceSharpNorm))
            // v1.2.0 추억 추천 신호 (없는 옛 캐시는 decode 에서 보수적 기본값으로 복원)
            o.put("fa", finite(f.faceAreaRatio))
            o.put("fr", finite(f.faceFacingFront))
            o.put("wm", finite(f.warmth))
            // v1.4.1 — 얼굴 가장자리 잘림 (옛 캐시에는 없음 → decode에서 0)
            o.put("fclip", finite(f.faceClipped))
            // v1.5.0 — EXIF GPS 좌표 (기기 내부 캐시에만 저장·외부 전송 없음. 좌표가 없으면 생략)
            val loc = PlaceLabeler.sanitize(f.lat, f.lon)
            if (loc != null) {
                o.put("lat", loc.first)
                o.put("lon", loc.second)
            }
            return o.toString()
        }

        fun decode(line: String): CachedFeature? {
            return try {
                val o = JSONObject(line)
                if (o.optInt("v", 0) != FORMAT_VERSION) return null
                val id = o.getLong("id")
                val mod = o.getLong("mod")
                val dHash = java.lang.Long.parseUnsignedLong(o.getString("dHash"), 16)
                // v1.4.1 — colorGrid가 없거나 손상(전부 0 등)된 옛 캐시는 무효 처리해 재분석 대상으로 돌린다
                val grid = decodeGrid(o.optString("grid", "")) ?: return null
                if (!PhotoGrouping.isValidColorGrid(grid)) return null
                val hasFace = o.optInt("hf", 0) == 1
                // v1.2.0 이전 캐시에는 추억 추천 신호가 없다 → 재분석 없이 쓸 수 있는 보수적 기본값
                val faceAreaRatio = if (o.has("fa")) o.optDouble("fa", 0.0).toFloat() else if (hasFace) 0.08f else 0f
                val faceFacingFront = if (o.has("fr")) o.optDouble("fr", 0.0).toFloat() else if (hasFace) 0.70f else 0f
                val warmth = if (o.has("wm")) o.optDouble("wm", 0.5).toFloat() else 0.5f
                val faceClipped = if (o.has("fclip")) o.optDouble("fclip", 0.0).toFloat() else 0f
                // v1.5.0 — GPS 좌표: v1.4.1 이전 캐시에는 없음(null) · NaN/범위 밖/(0,0)도 null로 안전 처리
                val rawLat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat", Double.NaN) else Double.NaN
                val rawLon = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon", Double.NaN) else Double.NaN
                val loc = PlaceLabeler.sanitize(rawLat, rawLon)
                val features = PhotoFeatures(
                    dHash = dHash,
                    colorGrid = grid,
                    sharpCenter = o.getDouble("sC").toFloat(),
                    sharpWhole = o.getDouble("sW").toFloat(),
                    sharpHalf = o.getDouble("sH").toFloat(),
                    sharpPerson = o.getDouble("sP").toFloat(),
                    sharpGroup = o.getDouble("sG").toFloat(),
                    sharpTravel = o.getDouble("sT").toFloat(),
                    colorfulness = o.getDouble("cf").toFloat(),
                    thirds = o.getDouble("th").toFloat(),
                    expo = o.getDouble("ex").toFloat(),
                    expoGroup = o.getDouble("exG").toFloat(),
                    balance = o.getDouble("bal").toFloat(),
                    mood = o.getDouble("mo").toFloat(),
                    groupMood = o.getDouble("gmo").toFloat(),
                    faceCount = o.getInt("fc"),
                    hasFace = hasFace,
                    eyeOpenAvg = if (o.has("eye") && !o.isNull("eye")) o.getDouble("eye").toFloat() else null,
                    smileAvg = if (o.has("sm") && !o.isNull("sm")) o.getDouble("sm").toFloat() else null,
                    faceSharpNorm = o.getDouble("fsn").toFloat(),
                    faceAreaRatio = faceAreaRatio,
                    faceFacingFront = faceFacingFront,
                    warmth = warmth,
                    faceClipped = faceClipped,
                    lat = loc?.first,
                    lon = loc?.second
                )
                CachedFeature(id, mod, features)
            } catch (_: Throwable) {
                null
            }
        }
    }
}
