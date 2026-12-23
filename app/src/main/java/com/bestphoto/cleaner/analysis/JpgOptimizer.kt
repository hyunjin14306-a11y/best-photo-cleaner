package com.bestphoto.cleaner.analysis

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.bestphoto.cleaner.data.GalleryPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 🗜 v1.8.2 완전 오프라인 JPG 용량 최적화 엔진 (100% 온디바이스 · 네트워크·권한 추가 없음)
 *
 * 사진 한 장을 순차로 디코딩 → (필요하면 정방향 회전) → 프리셋 해상도로 스케일 → JPEG 품질로 압축 →
 * 원본보다 3% 이상 작을 때만 `Pictures/최적화_JPG/`에 새 JPG로 저장한다.
 * - EXIF: 원본의 방향값을 풀어 정방향으로 디코딩하고 저장본은 ORIENTATION_NORMAL.
 *   촬영일(DATETIME_ORIGINAL)·GPS·기종(MAKE/MODEL)·노출 등 메타데이터를 최대한 그대로 복사한다.
 * - MediaStore DATE_TAKEN도 원본 값으로 넣어 타임라인 순서가 섞이지 않는다.
 * - 한 장씩 순차 처리하고 완료 즉시 bitmap.recycle() — 큰 사진은 inSampleSize·setTargetSize로 OOM 방지.
 * - API 29+ : MediaStore + RELATIVE_PATH(IS_PENDING) / API 26~28 : Pictures 폴더 파일 쓰기 + MediaScanner.
 * - 원본 파일은 이 엔진에서 절대 수정·삭제하지 않는다 (원본 휴지통 이동은 사용자가 고른 경우에만
 *   MediaStore.createTrashRequest OS 확인창을 거쳐 별도로 진행).
 */
object JpgOptimizer {

    /** 최적화 폴더에 이미 있는 파일 이름(중복 파일명 방지용) */
    suspend fun existingNames(context: Context): Set<String> = withContext(Dispatchers.IO) {
        val out = HashSet<String>()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val rel = "${Environment.DIRECTORY_PICTURES}/${JpgOptimizeRules.folderName()}/"
                resolver.query(
                    collection,
                    arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                    "${MediaStore.Images.Media.RELATIVE_PATH} = ?",
                    arrayOf(rel),
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { out.add(it) }
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    JpgOptimizeRules.folderName()
                )
                dir.listFiles()?.forEach { f -> if (f.isFile) out.add(f.name) }
            }
        }
        out
    }

    /** EXIF 복사 대상 태그 (방향값은 복사 후 항상 NORMAL 로 덮어쓴다) */
    private val EXIF_COPY_TAGS = listOf(
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_EXIF_VERSION,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_SHUTTER_SPEED_VALUE,
        ExifInterface.TAG_APERTURE_VALUE,
        ExifInterface.TAG_BRIGHTNESS_VALUE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_MAX_APERTURE_VALUE,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_LIGHT_SOURCE,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_EXPOSURE_PROGRAM,
        ExifInterface.TAG_EXPOSURE_MODE,
        ExifInterface.TAG_SCENE_CAPTURE_TYPE,
        ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
        ExifInterface.TAG_CONTRAST,
        ExifInterface.TAG_SATURATION,
        ExifInterface.TAG_SHARPNESS,
        ExifInterface.TAG_COLOR_SPACE,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
        // 📍 GPS — ACCESS_MEDIA_LOCATION 권한이 있으면 위치 좌표까지, 없으면 읽히는 것만 복사된다
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_TRACK,
        ExifInterface.TAG_GPS_TRACK_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_STATUS,
        ExifInterface.TAG_GPS_MEASURE_MODE,
        ExifInterface.TAG_GPS_DOP,
        ExifInterface.TAG_GPS_SATELLITES,
        ExifInterface.TAG_GPS_MAP_DATUM,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_DEST_BEARING,
        ExifInterface.TAG_GPS_DEST_BEARING_REF,
        ExifInterface.TAG_GPS_DEST_DISTANCE,
        ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
        ExifInterface.TAG_GPS_H_POSITIONING_ERROR
    )

    /**
     * 사진 한 장을 최적화한다. 절대 밖으로 예외를 던지지 않고 실패도 결과로 돌려준다
     * (CancellationException 만 다시 던진다).
     */
    suspend fun optimizeOne(
        context: Context,
        photo: GalleryPhoto,
        preset: JpgPreset,
        existingNames: Collection<String>
    ): JpgItemResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        var bitmap: Bitmap? = null
        var temp: File? = null
        try {
            val originalBytes = if (photo.sizeBytes > 0L) photo.sizeBytes else querySize(app, photo.uri)
            if (originalBytes <= 0L) {
                return@withContext JpgItemResult(
                    photo.id, photo.displayName, JpgItemStatus.FAILED, 0L,
                    reason = "원본 크기를 읽을 수 없어요"
                )
            }

            val source = readSourceExif(app, photo.uri)
            bitmap = decodeUpright(app, photo.uri, preset, source.orientation)
            val outW = bitmap.width
            val outH = bitmap.height

            val bytes: ByteArray = ByteArrayOutputStream().use { bos ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, preset.quality.coerceIn(50, 100), bos)
                if (!ok) error("JPEG 압축에 실패했어요")
                bos.toByteArray()
            }

            // 🛡️ 더 작아질 때만 저장 — 원본의 97% 미만(3% 이상 절감)이 아니면 건너뛴다
            if (!JpgOptimizeRules.shouldSave(originalBytes, bytes.size.toLong())) {
                return@withContext JpgItemResult(
                    photo.id, photo.displayName, JpgItemStatus.SKIPPED, originalBytes,
                    newBytes = bytes.size.toLong(),
                    reason = "이미 최적화됨 — 3% 이상 줄지 않아 원본을 그대로 둬요"
                )
            }

            val name = JpgOptimizeRules.outputFileName(photo.displayName, existingNames)

            // 임시 파일에 압축 결과 + EXIF 를 먼저 완성한 뒤 대상 폴더로 복사한다
            val tmp = File.createTempFile("jpgopt_", ".jpg", app.cacheDir)
            temp = tmp
            tmp.outputStream().use { it.write(bytes) }
            writeExif(tmp, source, photo.dateTakenMs, outW, outH)

            writeNewImage(app, name, tmp, photo, outW, outH)

            JpgItemResult(
                id = photo.id,
                name = photo.displayName,
                status = JpgItemStatus.CONVERTED,
                originalBytes = originalBytes,
                newBytes = bytes.size.toLong(),
                newName = name,
                reason = "절감 ${JpgOptimizeRules.savingsPercent(originalBytes, bytes.size.toLong())}%"
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            JpgItemResult(
                photo.id, photo.displayName, JpgItemStatus.FAILED,
                originalBytes = photo.sizeBytes,
                reason = t.message?.takeIf { it.isNotBlank() } ?: "변환 중 오류가 났어요"
            )
        } finally {
            runCatching { bitmap?.recycle() }
            runCatching { temp?.delete() }
        }
    }

    // ── 디코딩 · 정방향 회전 ──────────────────────────────────────────────

    private data class SourceExif(val orientation: Int, val attrs: Map<String, String>)

    private fun readSourceExif(context: Context, uri: Uri): SourceExif {
        var orientation = ExifInterface.ORIENTATION_NORMAL
        val attrs = HashMap<String, String>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val ex = ExifInterface(input)
                orientation = runCatching {
                    ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                for (tag in EXIF_COPY_TAGS) {
                    val value = runCatching { ex.getAttribute(tag) }.getOrNull()
                    if (!value.isNullOrBlank()) attrs[tag] = value
                }
            }
        }
        return SourceExif(orientation, attrs)
    }

    /**
     * 정방향(EXIF 회전·반전 적용) + 프리셋 해상도로 스케일된 비트맵을 만든다.
     * - API 28+ : ImageDecoder 가 EXIF 방향을 자동 적용하고 setTargetSize 로 디코딩 중 스케일(대용량 OOM 방지).
     * - API 26~27 : BitmapFactory(inSampleSize) → Matrix 회전·반전 → createScaledBitmap.
     */
    private fun decodeUpright(context: Context, uri: Uri, preset: JpgPreset, orientation: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (tw, th) = JpgOptimizeRules.safeTargetSize(info.size.width, info.size.height, preset.maxLongEdge)
                if (tw > 0 && th > 0 && (tw != info.size.width || th != info.size.height)) {
                    decoder.setTargetSize(tw, th)
                }
            }
        }
        // API 26~27 폴백
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("원본을 읽을 수 없어요")
        val sample = JpgOptimizeRules.decodeSampleSize(bounds.outWidth, bounds.outHeight, preset.maxLongEdge)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("이미지를 디코딩하지 못했어요")
        val upright = applyExifOrientation(raw, orientation)
        val (tw, th) = JpgOptimizeRules.safeTargetSize(upright.width, upright.height, preset.maxLongEdge)
        if (tw != upright.width || th != upright.height) {
            val scaled = Bitmap.createScaledBitmap(upright, tw, th, true)
            if (scaled !== upright) upright.recycle()
            return scaled
        }
        return upright
    }

    private fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val degrees = JpgOptimizeRules.exifRotationDegrees(orientation)
        val flipH = JpgOptimizeRules.exifFlipHorizontal(orientation)
        val flipV = JpgOptimizeRules.exifFlipVertical(orientation)
        if (degrees == 0 && !flipH && !flipV) return src
        val matrix = Matrix()
        if (degrees != 0) matrix.postRotate(degrees.toFloat())
        if (flipH) matrix.postScale(-1f, 1f)
        if (flipV) matrix.postScale(1f, -1f)
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (out !== src) src.recycle()
        return out
    }

    // ── EXIF 기록 ────────────────────────────────────────────────────────

    private fun writeExif(temp: File, source: SourceExif, dateTakenMs: Long, width: Int, height: Int) {
        runCatching {
            val dst = ExifInterface(temp.absolutePath)
            for ((tag, value) in source.attrs) {
                runCatching { dst.setAttribute(tag, value) }
            }
            // 항상 정방향으로 디코딩해 저장했으므로 회전값은 NORMAL 로 고정 (90도 돌아감 버그 방지)
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            // 촬영일이 EXIF에 없으면 MediaStore 촬영 시각으로 채운다 (타임라인 순서 보존)
            if (dateTakenMs > 0L && source.attrs[ExifInterface.TAG_DATETIME_ORIGINAL].isNullOrBlank()) {
                val stamp = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(dateTakenMs))
                dst.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, stamp)
                if (source.attrs[ExifInterface.TAG_DATETIME].isNullOrBlank()) {
                    dst.setAttribute(ExifInterface.TAG_DATETIME, stamp)
                }
            }
            if (width > 0) dst.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
            if (height > 0) dst.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
            dst.saveAttributes()
        }
    }

    // ── 새 JPG 저장 (원본은 절대 건드리지 않는다) ─────────────────────────

    private fun writeNewImage(
        context: Context,
        name: String,
        temp: File,
        photo: GalleryPhoto,
        width: Int,
        height: Int
    ) {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val rel = "${Environment.DIRECTORY_PICTURES}/${JpgOptimizeRules.folderName()}/"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, rel)
                put(MediaStore.Images.Media.IS_PENDING, 1)
                if (photo.dateTakenMs > 0L) {
                    // 🕒 MediaStore 촬영 시각을 원본 그대로 — 타임라인 순서가 섞이지 않는다
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATE_TAKEN, photo.dateTakenMs)
                    put(MediaStore.Images.Media.DATE_ADDED, (photo.dateTakenMs / 1000L).toInt())
                }
                if (width > 0) put(MediaStore.Images.Media.WIDTH, width)
                if (height > 0) put(MediaStore.Images.Media.HEIGHT, height)
            }
            val uri = resolver.insert(collection, values) ?: error("새 JPG를 만들 수 없어요")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    temp.inputStream().use { input -> input.copyTo(out, DEFAULT_BUFFER_SIZE) }
                } ?: error("대상 파일을 열 수 없어요")
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            // Android 9 이하: Pictures 폴더에 직접 쓰고 MediaScanner 로 갤러리에 알린다
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) error("저장공간 쓰기 권한이 필요해요")
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val dir = File(pictures, JpgOptimizeRules.folderName())
            if (!dir.exists() && !dir.mkdirs()) error("최적화 폴더를 만들 수 없어요")
            val dest = File(dir, name)
            try {
                temp.inputStream().use { input -> dest.outputStream().use { out -> input.copyTo(out, DEFAULT_BUFFER_SIZE) } }
            } catch (t: Throwable) {
                runCatching { dest.delete() }
                throw t
            }
            runCatching {
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf("image/jpeg"), null)
            }
        }
    }

    private fun querySize(context: Context, uri: Uri): Long {
        val fromQuery: Long = runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
        if (fromQuery > 0L) return fromQuery
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)
    }
}
