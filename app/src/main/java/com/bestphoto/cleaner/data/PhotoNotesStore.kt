package com.bestphoto.cleaner.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

/** 사진 한 장의 짧은 성장 메모 + ⭐ 중요 순간 표시 */
data class PhotoNote(
    val memo: String = "",
    val important: Boolean = false
) {
    val isEmpty: Boolean get() = memo.isBlank() && !important

    companion object {
        val EMPTY = PhotoNote()
    }
}

/**
 * 사진별 성장 메모·중요 순간을 앱 내부 저장소(filesDir/photo_notes.json)에만 영구 저장한다.
 * 네트워크 권한이 없어 어떤 메모도 기기 밖으로 나가지 않는다.
 */
class PhotoNotesStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val lock = Any()

    fun load(): Map<Long, PhotoNote> = synchronized(lock) {
        runCatching {
            if (file.exists()) decode(file.readText(StandardCharsets.UTF_8)) else emptyMap()
        }.getOrDefault(emptyMap())
    }

    fun save(notes: Map<Long, PhotoNote>) {
        synchronized(lock) {
            runCatching {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(encode(notes), StandardCharsets.UTF_8)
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
        const val FILE_NAME = "photo_notes.json"
        private const val FORMAT_VERSION = 1
        const val MAX_MEMO_LENGTH = 200

        /** 자가 점검용 순수 직렬화 (빈 메모·비중요 항목은 저장하지 않는다) */
        fun encode(notes: Map<Long, PhotoNote>): String {
            val root = JSONObject()
            root.put("v", FORMAT_VERSION)
            val items = JSONObject()
            for ((id, n) in notes) {
                if (n.isEmpty) continue
                items.put(
                    id.toString(),
                    JSONObject().apply {
                        put("memo", n.memo.trim().take(MAX_MEMO_LENGTH))
                        put("important", n.important)
                    }
                )
            }
            root.put("items", items)
            return root.toString()
        }

        fun decode(text: String): Map<Long, PhotoNote> {
            val out = HashMap<Long, PhotoNote>()
            try {
                val root = JSONObject(text)
                if (root.optInt("v", 0) != FORMAT_VERSION) return emptyMap()
                val items = root.optJSONObject("items") ?: return emptyMap()
                val keys = items.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val id = k.toLongOrNull() ?: continue
                    val o = items.optJSONObject(k) ?: continue
                    val note = PhotoNote(
                        memo = o.optString("memo", "").trim().take(MAX_MEMO_LENGTH),
                        important = o.optBoolean("important", false)
                    )
                    if (!note.isEmpty) out[id] = note
                }
            } catch (_: Throwable) {
                return emptyMap()
            }
            return out
        }

        /** 타임라인 메모 검색: 메모에 질의 문자열이 포함된 사진 id (대소문자 무시) */
        fun searchIds(notes: Map<Long, PhotoNote>, query: String): Set<Long> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return emptySet()
            return notes.filterValues { it.memo.lowercase().contains(q) }.keys
        }
    }
}
