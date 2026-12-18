package com.bestphoto.cleaner.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * 📚 '1년 베스트 앨범' 내보내기 (100% 온디바이스).
 *
 * 해당 연도의 ⭐ 즐겨찾기 + 💛 남긴 베스트 컷을 원본 화질 그대로
 * 폰 갤러리의 `Pictures/베스트앨범_{연도}/` 폴더로 **복사만** 한다.
 * - 원본 사진은 읽기만 하며 건드리지 않는다.
 * - API 29+ : MediaStore + RELATIVE_PATH (IS_PENDING → 복사 → 공개)
 * - API 28- : Pictures 폴더에 파일 복사 후 MediaScanner로 갤러리에 알림
 * - 네트워크 권한 없음 — 어떤 데이터도 기기 밖으로 나가지 않는다.
 */
object YearAlbumExporter {

    data class Outcome(
        val copied: Int,
        val skipped: Int,
        val failed: Int,
        val folderLabel: String,
        val error: String? = null
    )

    /** 촬영 시각(ms) → 연도 (0이거나 잘못된 값이으면 0) */
    fun yearOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        if (ms > 0L) Instant.ofEpochMilli(ms).atZone(zone).year else 0

    /** 연도 필터 적용 (null이면 전체) */
    fun filterByYear(photos: List<GalleryPhoto>, year: Int?): List<GalleryPhoto> =
        if (year == null) photos else photos.filter { yearOf(it.dateTakenMs) == year }

    /** 갤러리에 보이는 폴더 이름 */
    fun folderName(year: Int): String = "베스트앨범_$year"

    /** 📚 N년 500장(또는 300장) 앨범 폴더 이름: 베스트앨범_2024_500 */
    fun pickFolderName(year: Int, limit: Int): String = "베스트앨범_${year}_$limit"

    /** Pictures 기준 상대 경로 (trailing slash 없음) */
    fun relativePath(year: Int): String = "${Environment.DIRECTORY_PICTURES}/${folderName(year)}"

    /** 폴더 이름을 직접 지정한 Pictures 상대 경로 */
    fun relativePathFor(folder: String): String = "${Environment.DIRECTORY_PICTURES}/$folder"

    /** 화면에 보여 줄 폴더 표시: Pictures/베스트앨범_2026/ */
    fun folderLabel(year: Int): String = "Pictures/${folderName(year)}/"

    /** 폴더 이름을 직접 지정한 표시: Pictures/베스트앨범_2024_500/ */
    fun folderLabelFor(folder: String): String = "Pictures/$folder/"

    /** 같은 이름이 이미 있을 때 번호를 붙인 파일명: IMG_1.jpg → IMG_1_2.jpg */
    fun withSuffix(displayName: String, index: Int): String {
        val dot = displayName.lastIndexOf('.')
        return if (dot > 0) displayName.substring(0, dot) + "_" + index + displayName.substring(dot)
        else displayName + "_" + index
    }

    private fun safeName(photo: GalleryPhoto): String {
        val raw = photo.displayName.trim().ifBlank { "photo_${photo.id}.jpg" }
        return raw.replace('/', '_').replace('\\', '_')
    }

    suspend fun export(
        context: Context,
        year: Int,
        photos: List<GalleryPhoto>,
        onProgress: (done: Int, copied: Int, skipped: Int, failed: Int) -> Unit,
        folder: String = folderName(year)
    ): Outcome = withContext(Dispatchers.IO) {
        val label = folderLabelFor(folder)
        if (photos.isEmpty()) return@withContext Outcome(0, 0, 0, label, "담을 사진이 없어요.")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportQ(context.applicationContext, year, folder, photos, label, onProgress)
            } else {
                exportLegacy(context.applicationContext, directoryFolder = folder, photos = photos, label = label, onProgress = onProgress)
            }
        } catch (t: Throwable) {
            Outcome(0, 0, photos.size, label, t.message ?: "복사 중 오류가 났어요.")
        }
    }

    // ── Android 10+ (API 29+) : MediaStore + RELATIVE_PATH ─────────────────

    private fun exportQ(
        context: Context,
        year: Int,
        folder: String,
        photos: List<GalleryPhoto>,
        label: String,
        onProgress: (Int, Int, Int, Int) -> Unit
    ): Outcome {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val rel = relativePathFor(folder) + "/"

        // 이미 폴더에 같은 이름·크기로 담긴 사진은 건너뛴다 (반복 내보내기 중복 방지)
        val existing = HashMap<String, Long>()
        runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.SIZE),
                "${MediaStore.Images.Media.RELATIVE_PATH} = ?",
                arrayOf(rel),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0) ?: continue
                    existing[n] = c.getLong(1)
                }
            }
        }
        val used = HashSet<String>(existing.keys)
        var copied = 0
        var skipped = 0
        var failed = 0
        var done = 0
        for (photo in photos) {
            val base = safeName(photo)
            val already = existing[base]
            if (already != null && photo.sizeBytes > 0L && already == photo.sizeBytes) {
                skipped++
            } else {
                var name = base
                var idx = 1
                while (name in used) {
                    name = withSuffix(base, idx)
                    idx++
                }
                val uri = runCatching { writeQ(context, collection, rel, name, photo) }.getOrNull()
                if (uri != null) {
                    copied++
                    used.add(name)
                } else {
                    failed++
                }
            }
            done++
            onProgress(done, copied, skipped, failed)
        }
        return Outcome(copied, skipped, failed, label)
    }

    private fun writeQ(
        context: Context,
        collection: Uri,
        rel: String,
        name: String,
        photo: GalleryPhoto
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, photo.mimeType.ifBlank { "image/jpeg" })
            put(MediaStore.Images.Media.RELATIVE_PATH, rel)
            put(MediaStore.Images.Media.IS_PENDING, 1)
            if (photo.dateTakenMs > 0L) {
                put(MediaStore.Images.Media.DATE_TAKEN, photo.dateTakenMs)
                put(MediaStore.Images.Media.DATE_ADDED, (photo.dateTakenMs / 1000L).toInt())
            }
            if (photo.width > 0) put(MediaStore.Images.Media.WIDTH, photo.width)
            if (photo.height > 0) put(MediaStore.Images.Media.HEIGHT, photo.height)
        }
        val outUri = resolver.insert(collection, values) ?: return null
        try {
            val input = resolver.openInputStream(photo.uri) ?: throw IllegalStateException("원본을 읽을 수 없어요")
            input.use { src ->
                val out = resolver.openOutputStream(outUri) ?: throw IllegalStateException("대상 파일을 열 수 없어요")
                out.use { dst -> src.copyTo(dst, DEFAULT_BUFFER_SIZE) }
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(outUri, done, null, null)
            return outUri
        } catch (t: Throwable) {
            runCatching { resolver.delete(outUri, null, null) }
            return null
        }
    }

    // ── Android 9 이하 (API 26~28) : Pictures 폴더 파일 복사 + MediaScanner ──

    private fun exportLegacy(
        context: Context,
        directoryFolder: String,
        photos: List<GalleryPhoto>,
        label: String,
        onProgress: (Int, Int, Int, Int) -> Unit
    ): Outcome {
        // Android 9 이하에서는 Pictures 폴더에 쓰려면 저장공간 쓰기 권한이 필요하다
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return Outcome(0, 0, photos.size, label, "저장공간 쓰기 권한이 필요해요. 설정에서 사진·저장공간 권한을 허용해 주세요.")
        }
        @Suppress("DEPRECATION")
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val dir = File(pictures, directoryFolder)
        if (!dir.exists() && !dir.mkdirs()) {
            return Outcome(0, 0, photos.size, label, "앨범 폴더를 만들 수 없어요. 저장공간 권한을 확인해 주세요.")
        }
        val existing = HashMap<String, Long>()
        dir.listFiles()?.forEach { f -> if (f.isFile) existing[f.name] = f.length() }
        val used = HashSet<String>(existing.keys)
        var copied = 0
        var skipped = 0
        var failed = 0
        var done = 0
        for (photo in photos) {
            val base = safeName(photo)
            val already = existing[base]
            if (already != null && photo.sizeBytes > 0L && already == photo.sizeBytes) {
                skipped++
            } else {
                var name = base
                var idx = 1
                while (name in used) {
                    name = withSuffix(base, idx)
                    idx++
                }
                val dest = File(dir, name)
                val ok = runCatching {
                    val input = context.contentResolver.openInputStream(photo.uri)
                        ?: throw IllegalStateException("원본을 읽을 수 없어요")
                    input.use { src ->
                        dest.outputStream().use { dst -> src.copyTo(dst, DEFAULT_BUFFER_SIZE) }
                    }
                    true
                }.getOrDefault(false)
                if (ok) {
                    copied++
                    used.add(name)
                    runCatching {
                        MediaScannerConnection.scanFile(
                            context, arrayOf(dest.absolutePath),
                            arrayOf(photo.mimeType.ifBlank { "image/jpeg" }), null
                        )
                    }
                } else {
                    runCatching { dest.delete() }
                    failed++
                }
            }
            done++
            onProgress(done, copied, skipped, failed)
        }
        return Outcome(copied, skipped, failed, label)
    }
}
