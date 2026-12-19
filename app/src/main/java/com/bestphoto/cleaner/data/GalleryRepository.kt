package com.bestphoto.cleaner.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore

/**
 * MediaStore에서 기기 갤러리 전체 사진을 읽어온다.
 * 갤러리 선택창(1회 100장 제한)을 거치지 않고 READ_MEDIA_IMAGES 권한으로 전체를 조회한다.
 */
class GalleryRepository(private val context: Context) {

    fun loadAllImages(): List<GalleryPhoto> {
        val resolver = context.contentResolver
        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val sortOrder =
            "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_MODIFIED} DESC"

        val result = ArrayList<GalleryPhoto>()
        try {
            resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idxId = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val idxName = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val idxTaken = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val idxModified = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val idxWidth = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val idxHeight = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val idxSize = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val idxMime = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val idxBucketId = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val idxBucketName = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    if (idxId < 0) continue
                    val id = cursor.getLong(idxId)
                    if (id <= 0L) continue
                    val taken = if (idxTaken >= 0 && !cursor.isNull(idxTaken)) cursor.getLong(idxTaken) else 0L
                    val modified = if (idxModified >= 0 && !cursor.isNull(idxModified)) cursor.getLong(idxModified) * 1000L else 0L
                    val dateMs = if (taken > 0L) taken else modified
                    // 캐시 키: 파일의 DATE_MODIFIED(초 → 밀리초). 촬영 시각과 별개로 항상 보관한다
                    val modifiedMs = modified
                    val bucketId = if (idxBucketId >= 0 && !cursor.isNull(idxBucketId)) cursor.getString(idxBucketId) ?: "" else ""
                    val bucketName = if (idxBucketName >= 0 && !cursor.isNull(idxBucketName)) cursor.getString(idxBucketName) ?: "" else ""
                    val name = if (idxName >= 0 && !cursor.isNull(idxName)) cursor.getString(idxName) ?: "" else "사진"
                    result.add(
                        GalleryPhoto(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            displayName = name.ifBlank { "사진_$id.jpg" },
                            dateTakenMs = dateMs,
                            dateModifiedMs = modifiedMs,
                            bucketId = bucketId.ifBlank { "unknown" },
                            bucketName = bucketName.ifBlank { "기타" },
                            width = if (idxWidth >= 0 && !cursor.isNull(idxWidth)) cursor.getInt(idxWidth) else 0,
                            height = if (idxHeight >= 0 && !cursor.isNull(idxHeight)) cursor.getInt(idxHeight) else 0,
                            sizeBytes = if (idxSize >= 0 && !cursor.isNull(idxSize)) cursor.getLong(idxSize) else 0L,
                            mimeType = if (idxMime >= 0 && !cursor.isNull(idxMime)) cursor.getString(idxMime) ?: "" else ""
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            // 권한이 없거나 회수된 경우 — 빈 목록으로 돌려주고 화면에서 안내한다
            return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }
        return result
    }

    /**
     * ♻️ OS 휴지통에 들어 있는 사진 목록 (v1.5.0 · Android 11/API 30+ 전용)
     *
     * - QUERY_ARG_MATCH_TRASHED = MATCH_ONLY 로 휴지통 항목만 조회하고,
     *   기기 호환을 위해 MATCH_INCLUDE 후 IS_TRASHED == 1 로 거르는 폴백도 둔다.
     * - OS 정책상 이 앱이 삭제한(휴지통으로 보낸) 사진만 보일 수 있으며, 다른 앱(삼성 갤러리 등)에서
     *   삭제한 사진은 목록에 보이지 않을 수 있다(화면 하단 안내 참조).
     * - 위치·네트워크 등 어떤 데이터도 밖으로 보내지 않는다.
     */
    @Suppress("InlinedApi")
    fun loadTrashedImages(): List<TrashedPhoto> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val resolver = context.contentResolver
        val collection: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.IS_TRASHED,
            MediaStore.Images.Media.DATE_EXPIRES
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"

        fun queryTrashed(matchOnly: Boolean): List<TrashedPhoto>? {
            val args = Bundle().apply {
                putInt(
                    MediaStore.QUERY_ARG_MATCH_TRASHED,
                    if (matchOnly) MediaStore.MATCH_ONLY else MediaStore.MATCH_INCLUDE
                )
            }
            val out = ArrayList<TrashedPhoto>()
            resolver.query(collection, projection, args, null)?.use { cursor ->
                val idxId = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val idxName = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val idxTaken = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val idxModified = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val idxSize = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val idxTrashed = cursor.getColumnIndex(MediaStore.Images.Media.IS_TRASHED)
                val idxExpires = cursor.getColumnIndex(MediaStore.Images.Media.DATE_EXPIRES)
                while (cursor.moveToNext()) {
                    if (idxId < 0) continue
                    val id = cursor.getLong(idxId)
                    if (id <= 0L) continue
                    val trashedFlag = if (idxTrashed >= 0 && !cursor.isNull(idxTrashed)) cursor.getInt(idxTrashed) else -1
                    if (!TrashRestoreRules.rowMatchesTrash(trashedFlag, matchOnlySupported = matchOnly)) continue
                    val taken = if (idxTaken >= 0 && !cursor.isNull(idxTaken)) cursor.getLong(idxTaken) else 0L
                    val modifiedSec = if (idxModified >= 0 && !cursor.isNull(idxModified)) cursor.getLong(idxModified) else 0L
                    val modifiedMs = modifiedSec * 1000L
                    val dateMs = if (taken > 0L) taken else modifiedMs
                    val expiresRaw = if (idxExpires >= 0 && !cursor.isNull(idxExpires)) cursor.getLong(idxExpires) else 0L
                    // DATE_EXPIRES 는 기기에 따라 초/밀리초 단위가 달라 12자리 미만이면 초로 간주한다
                    val expiresMs = when {
                        expiresRaw <= 0L -> 0L
                        expiresRaw < 10_000_000_000L -> expiresRaw * 1000L
                        else -> expiresRaw
                    }
                    val name = if (idxName >= 0 && !cursor.isNull(idxName)) cursor.getString(idxName) ?: "" else ""
                    out.add(
                        TrashedPhoto(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            displayName = name.ifBlank { "사진_$id.jpg" },
                            dateTakenMs = dateMs,
                            sizeBytes = if (idxSize >= 0 && !cursor.isNull(idxSize)) cursor.getLong(idxSize) else 0L,
                            expiresAtMs = expiresMs
                        )
                    )
                }
            }
            return out
        }

        return try {
            val only = try {
                queryTrashed(matchOnly = true)
            } catch (_: Throwable) {
                null
            }
            val list = if (only != null) only else queryTrashed(matchOnly = false) ?: return emptyList()
            list.sortedWith(compareByDescending<TrashedPhoto> { it.dateTakenMs }.thenByDescending { it.id })
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
