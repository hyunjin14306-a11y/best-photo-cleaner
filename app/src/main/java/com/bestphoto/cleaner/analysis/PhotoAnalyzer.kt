package com.bestphoto.cleaner.analysis

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 기기 안에서만 동작하는 사진 분석기.
 * ① 비트맵을 축소해 ② 얼굴·표정은 Google ML Kit(번들 모델, 오프라인)으로,
 * ③ 나머지 특징(64-bit dHash · 라플라시안 선명도 · 노출 클리핑 · 색감 · 삼분할 구도)은
 *    픽셀 루프로 직접 계산한다. 어떤 사진 데이터도 기기 밖으로 나가지 않는다.
 */
class PhotoAnalyzer(context: Context) : AutoCloseable {

    private val appContext: Context = context.applicationContext
    private var detector: FaceDetector? = null

    @Synchronized
    private fun faceDetector(): FaceDetector {
        detector?.let { return it }
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
        val created = FaceDetection.getClient(options)
        detector = created
        return created
    }

    /** [uri] 사진 한 장을 분석한다. 읽을 수 없으면 null. */
    suspend fun analyze(uri: Uri): PhotoFeatures? = withContext(Dispatchers.IO) {
        val bitmap = decodeScaled(uri, FACE_MAX_SIDE) ?: return@withContext null
        val base: PhotoFeatures? = try {
            val faces: List<Face> = try {
                faceDetector().process(InputImage.fromBitmap(bitmap, 0)).await()
            } catch (t: Throwable) {
                emptyList()
            }
            val longest = max(bitmap.width, bitmap.height)
            val scaled: Bitmap
            val scaledOwned: Boolean
            if (longest > ANALYZE_MAX_SIDE) {
                val scale = ANALYZE_MAX_SIDE.toFloat() / longest
                scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    max(1, (bitmap.width * scale).roundToInt()),
                    max(1, (bitmap.height * scale).roundToInt()),
                    true
                )
                scaledOwned = scaled !== bitmap
            } else {
                scaled = bitmap
                scaledOwned = false
            }
            try {
                val scaleX = scaled.width.toFloat() / bitmap.width
                val scaleY = scaled.height.toFloat() / bitmap.height
                computeFeatures(scaled, faces, scaleX, scaleY)
            } finally {
                if (scaledOwned) scaled.recycle()
            }
        } catch (t: Throwable) {
            null
        } finally {
            bitmap.recycle()
        }
        if (base == null) return@withContext null
        // v1.5.0 — EXIF GPS 좌표(기기 안에서만 읽어 특징에 보관. 외부 전송·로그 없음)
        val loc = readLocationBlocking(uri)
        if (loc != null) base.copy(lat = loc.first, lon = loc.second) else base
    }

    /** 사진 EXIF의 GPS 위경도만 읽는다 (v1.5.0 · 위치 보강용 · 기기 안에서만). 권한이 없으면 null. */
    suspend fun readLocation(uri: Uri): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        readLocationBlocking(uri)
    }

    @Suppress("InlinedApi")
    private fun readLocationBlocking(uri: Uri): Pair<Double, Double>? {
        // Android 10+ 에서는 ACCESS_MEDIA_LOCATION 권한이 있을 때만 원본 EXIF 위치를 읽을 수 있다
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return null
        }
        // v1.8.9 — setRequireOriginal(원본 URI)이 기기·파일 종류에 따라 실패할 수 있어,
        // 실패하거나 읽을 수 없으면 일반 URI로도 한 번 더 시도한다 (조용한 null 저장 방지)
        val targets = ArrayList<Uri>(2)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                targets.add(MediaStore.setRequireOriginal(uri))
            } catch (_: Throwable) {
                // 아래에서 일반 URI로 시도한다
            }
        }
        if (targets.none { it == uri }) targets.add(uri)
        for (target in targets) {
            try {
                val exif = appContext.contentResolver.openInputStream(target)?.use { stream ->
                    ExifInterface(stream)
                } ?: continue
                val out = FloatArray(2)
                if (!exif.getLatLong(out)) continue
                val loc = PlaceLabeler.sanitize(out[0].toDouble(), out[1].toDouble())
                if (loc != null) return loc
            } catch (_: Throwable) {
                // 다음 대상(일반 URI)으로 시도
            }
        }
        return null
    }

    /**
     * 256px 이하의 작은 썸네일만 디코딩한다 (경량 · OOM 방지).
     * Android 10+는 ContentResolver.loadThumbnail(EXIF 회전 반영), Android 8~9는
     * BitmapFactory.Options.inSampleSize 2-pass 샘플링을 사용한다.
     * 반환된 비트맵은 호출자가 분석 직후 recycle() 한다.
     */
    private fun decodeScaled(uri: Uri, maxSide: Int): Bitmap? {
        val resolver = appContext.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val thumb = resolver.loadThumbnail(uri, Size(maxSide, maxSide), CancellationSignal()) ?: return null
                return ensureMaxSide(ensureSoftware(thumb), maxSide)
            } catch (t: Throwable) {
                // 일부 구형/특수 이미지는 loadThumbnail이 실패할 수 있어 아래 샘플링으로 대체한다
            }
        }
        return try {
            // 2-pass BitmapFactory 샘플링: 먼저 크기만 읽고 inSampleSize를 정한다
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (max(w / sample, h / sample) > maxSide * 2) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            ensureMaxSide(decoded, maxSide)
        } catch (t: Throwable) {
            null
        }
    }

    /** 픽셀 접근(getPixels)과 ML Kit 처리를 위해 HARDWARE 비트맵이면 소프트웨어 비트맵으로 복사한다. */
    private fun ensureSoftware(src: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) {
            val copy = src.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                src.recycle()
                return copy
            }
        }
        return src
    }

    /** 비트맵의 긴 변이 [maxSide]를 넘으면 비율을 유지해 줄이고, 원본은 즉시 recycle한다. */
    private fun ensureMaxSide(src: Bitmap, maxSide: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxSide) return src
        val s = maxSide.toFloat() / longest
        val resized = Bitmap.createScaledBitmap(
            src,
            max(1, (src.width * s).roundToInt()),
            max(1, (src.height * s).roundToInt()),
            true
        )
        if (resized !== src) src.recycle()
        return resized
    }

    // ── 픽셀 특징 계산 (미니앱의 로컬 Canvas 알고리즘을 Kotlin으로 이식) ──────────────

    private fun computeFeatures(
        bitmap: Bitmap,
        faces: List<Face>,
        scaleX: Float,
        scaleY: Float
    ): PhotoFeatures {
        val aw = bitmap.width
        val ah = bitmap.height
        val n = aw * ah
        val pixels = IntArray(n)
        bitmap.getPixels(pixels, 0, aw, 0, 0, aw, ah)

        val gray = FloatArray(n)
        val GRID = 4
        val gs = FloatArray(GRID * GRID * 3)
        val gc = FloatArray(GRID * GRID)
        val G3 = 3
        val g3s = FloatArray(G3 * G3)
        val g3c = FloatArray(G3 * G3)
        val HC = 9
        val HR = 8
        val hs = FloatArray(HC * HR)
        val hc = FloatArray(HC * HR)

        var sumL = 0.0
        var clipHi = 0
        var clipLo = 0
        var sumRG = 0.0
        var sumRG2 = 0.0
        var sumYB = 0.0
        var sumYB2 = 0.0
        var sumRB = 0.0
        var skinTotal = 0
        var skinLumSum = 0.0
        var skinClip = 0
        var cenTotal = 0
        var cenSkin = 0
        var sMinX = aw
        var sMaxX = -1
        var sMinY = ah
        var sMaxY = -1

        for (y in 0 until ah) {
            val cy = min(HR - 1, y * HR / ah)
            val cgy = min(GRID - 1, y * GRID / ah)
            val qy = min(G3 - 1, y * G3 / ah)
            for (x in 0 until aw) {
                val p = pixels[y * aw + x]
                val r = ((p shr 16) and 0xFF).toFloat()
                val g = ((p shr 8) and 0xFF).toFloat()
                val b = (p and 0xFF).toFloat()
                val yv = 0.299f * r + 0.587f * g + 0.114f * b
                gray[y * aw + x] = yv
                sumL += yv
                if (yv >= 250f) clipHi++
                if (yv <= 5f) clipLo++

                // Hasan–Süsstrunk colorfulness M
                val rg = r - g
                val yb = 0.5f * (r + g) - b
                sumRG += rg
                sumRG2 += (rg * rg).toDouble()
                sumYB += yb
                sumYB2 += (yb * yb).toDouble()
                // 따뜻한 색감(R-B) 누적 — 추억 추천 신호
                sumRB += (r - b)

                // 4×4 평균 RGB
                val cgx = min(GRID - 1, x * GRID / aw)
                val cidx = cgy * GRID + cgx
                gs[cidx * 3] += r
                gs[cidx * 3 + 1] += g
                gs[cidx * 3 + 2] += b
                gc[cidx] += 1f

                // 3×3 평균 밝기
                val qidx = qy * G3 + min(G3 - 1, x * G3 / aw)
                g3s[qidx] += yv
                g3c[qidx] += 1f

                // 64-bit dHash 9×8 그레이 격자
                val hi = cy * HC + min(HC - 1, x * HC / aw)
                hs[hi] += yv
                hc[hi] += 1f

                // 피부톤 (YCbCr) 휴리스틱
                val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
                val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
                if (yv > 45f && cr > 135f && cr < 180f && cb > 85f && cb < 135f && r > g && r > b) {
                    skinTotal++
                    skinLumSum += yv
                    if (yv >= 250f || yv <= 5f) skinClip++
                    if (x >= aw * 0.18f && x <= aw * 0.82f && y >= ah * 0.12f && y <= ah * 0.9f) {
                        cenSkin++
                        if (x < sMinX) sMinX = x
                        if (x > sMaxX) sMaxX = x
                        if (y < sMinY) sMinY = y
                        if (y > sMaxY) sMaxY = y
                    }
                }
                if (x >= aw * 0.2f && x < aw * 0.8f && y >= ah * 0.15f && y < ah * 0.85f) cenTotal++
            }
        }

        val lumMean = (sumL / (n * 255.0)).toFloat()
        val meanRG = sumRG / n
        val meanYB = sumYB / n
        val varRG = max(0.0, sumRG2 / n - meanRG * meanRG)
        val varYB = max(0.0, sumYB2 / n - meanYB * meanYB)
        val colorfulM = (sqrt(varRG + varYB) + 0.3 * sqrt(meanRG * meanRG + meanYB * meanYB)).toFloat()
        // 따뜻한 색감: R-B 평균 차이를 0.5 중심으로 0..1 정규화 (노을·살구빛·아기 피부톤이 높다)
        val meanRB = (sumRB / n).toFloat()
        val warmth = clamp01(0.5f + meanRB / 80f)

        // 4×4 색상 그리드
        val colorGrid = FloatArray(GRID * GRID * 3)
        for (c in 0 until GRID * GRID) {
            val cnt = if (gc[c] > 0f) gc[c] else 1f
            colorGrid[c * 3] = gs[c * 3] / cnt
            colorGrid[c * 3 + 1] = gs[c * 3 + 1] / cnt
            colorGrid[c * 3 + 2] = gs[c * 3 + 2] / cnt
        }

        // 64-bit dHash: 9×8 격자에서 가로로 이웃한 칸보다 밝으면 1비트
        var dHash = 0L
        var bi = 0
        for (ry in 0 until HR) {
            for (cx in 0 until HC - 1) {
                val i1 = ry * HC + cx
                val i2 = i1 + 1
                val a = if (hc[i1] > 0f) hs[i1] / hc[i1] else 0f
                val b2 = if (hc[i2] > 0f) hs[i2] / hc[i2] else 0f
                if (a > b2) dHash = dHash or (1L shl bi)
                bi++
            }
        }

        // 라플라시안 (전체 해상도) + 그라디언트 무게중심
        val lap = FloatArray(n)
        val valid = BooleanArray(n)
        var sw = 0.0
        var sx = 0.0
        var sy = 0.0
        for (ly in 1 until ah - 1) {
            for (lx in 1 until aw - 1) {
                val li = ly * aw + lx
                lap[li] = 4f * gray[li] - gray[li - 1] - gray[li + 1] - gray[li - aw] - gray[li + aw]
                valid[li] = true
                val gw = abs(gray[li + 1] - gray[li - 1]) + abs(gray[li + aw] - gray[li - aw])
                sw += gw
                sx += gw * lx
                sy += gw * ly
            }
        }
        val lapWhole = lapVariance(lap, valid, aw, ah, 0f, 0f, aw.toFloat(), ah.toFloat())
        val lapCenter = lapVariance(
            lap, valid, aw, ah,
            floor(aw * 0.25).toFloat(), floor(ah * 0.2).toFloat(),
            ceil(aw * 0.75).toFloat(), ceil(ah * 0.8).toFloat()
        )

        // 절반 해상도 라플라시안 (멀티스케일)
        val hw = max(8, aw / 2)
        val hh = max(8, ah / 2)
        val hGray = FloatArray(hw * hh)
        for (hy in 0 until hh) {
            val y0 = min(ah - 1, hy * 2)
            val y1 = min(ah - 1, hy * 2 + 1)
            for (hx in 0 until hw) {
                val x0 = min(aw - 1, hx * 2)
                val x1 = min(aw - 1, hx * 2 + 1)
                hGray[hy * hw + hx] = (gray[y0 * aw + x0] + gray[y0 * aw + x1] + gray[y1 * aw + x0] + gray[y1 * aw + x1]) * 0.25f
            }
        }
        val hLap = FloatArray(hw * hh)
        val hValid = BooleanArray(hw * hh)
        for (ly in 1 until hh - 1) {
            for (lx in 1 until hw - 1) {
                val li = ly * hw + lx
                hLap[li] = 4f * hGray[li] - hGray[li - 1] - hGray[li + 1] - hGray[li - hw] - hGray[li + hw]
                hValid[li] = true
            }
        }
        val lapHalfWhole = lapVariance(hLap, hValid, hw, hh, 0f, 0f, hw.toFloat(), hh.toFloat())
        val lapHalfCenter = lapVariance(
            hLap, hValid, hw, hh,
            floor(hw * 0.25).toFloat(), floor(hh * 0.2).toFloat(),
            ceil(hw * 0.75).toFloat(), ceil(hh * 0.8).toFloat()
        )

        // 얼굴 영역: ML Kit 바운딩 박스 우선, 없으면 피부톤 영역 추정
        var faceBox: Rect? = null
        val mlBox = faces.maxByOrNull { max(0, it.boundingBox.width()) * max(0, it.boundingBox.height()) }?.boundingBox
        if (mlBox != null && mlBox.width() > 0 && mlBox.height() > 0) {
            val left = (mlBox.left * scaleX).roundToInt().coerceIn(0, aw - 1)
            val top = (mlBox.top * scaleY).roundToInt().coerceIn(0, ah - 1)
            val right = (mlBox.right * scaleX).roundToInt().coerceIn(left + 1, aw)
            val bottom = (mlBox.bottom * scaleY).roundToInt().coerceIn(top + 1, ah)
            faceBox = Rect(left, top, right, bottom)
        } else {
            val bw = sMaxX - sMinX
            val bh = sMaxY - sMinY
            if (sMaxX > sMinX && bw >= aw * 0.1f && bh >= ah * 0.1f && bw.toLong() * bh <= aw.toLong() * ah * 72 / 100) {
                faceBox = Rect(sMinX, sMinY, sMaxX + 1, sMaxY + 1)
            } else if (cenTotal > 0 && cenSkin.toFloat() / cenTotal > 0.06f) {
                faceBox = Rect(
                    floor(aw * 0.25).toInt(), floor(ah * 0.16).toInt(),
                    ceil(aw * 0.75).toInt(), ceil(ah * 0.74).toInt()
                )
            }
        }
        val faceSharp = if (faceBox != null) {
            lapVariance(lap, valid, aw, ah, faceBox.left.toFloat(), faceBox.top.toFloat(), faceBox.right.toFloat(), faceBox.bottom.toFloat())
        } else {
            lapCenter
        }

        // 피부톤 휴리스틱 표정 신호 (ML Kit 분류 값이 없을 때의 보조 지표)
        var expr = 0f
        if (faceBox != null) {
            val bx0 = faceBox.left.toFloat()
            val bx1 = faceBox.right.toFloat()
            val by0 = faceBox.top.toFloat()
            val by1 = faceBox.bottom.toFloat()
            val bbw = bx1 - bx0
            val bbh = by1 - by0
            val eyeE = edgeEnergy(gray, aw, ah, bx0 + bbw * 0.15f, by0 + bbh * 0.15f, bx1 - bbw * 0.15f, by0 + bbh * 0.52f)
            val mouthE = edgeEnergy(gray, aw, ah, bx0 + bbw * 0.18f, by0 + bbh * 0.55f, bx1 - bbw * 0.18f, by0 + bbh * 0.92f)
            expr = eyeE * 0.4f + mouthE * 0.6f
        }

        // 삼분할 구도: 그라디언트 무게중심이 4개 교차점에 얼마나 가까운가
        var thirds = 0f
        if (sw > 0.0) {
            val cxn = (sx / sw) / aw
            val cyn = (sy / sw) / ah
            val px = floatArrayOf(1f / 3f, 2f / 3f, 1f / 3f, 2f / 3f)
            val py = floatArrayOf(1f / 3f, 1f / 3f, 2f / 3f, 2f / 3f)
            var dMin = 1.0
            for (t in 0 until 4) {
                val dx = cxn - px[t]
                val dy = cyn - py[t]
                val dd = sqrt(dx * dx + dy * dy)
                if (dd < dMin) dMin = dd
            }
            thirds = clamp01(Math.exp(-Math.pow(dMin / 0.14, 2.0)).toFloat())
        }

        // 3×3 밝기 균등도 & 피부톤 노출 균형 (가족·단체)
        val cellMeans = FloatArray(9)
        var cellSum = 0f
        for (q in 0 until 9) {
            val cm = if (g3c[q] > 0f) (g3s[q] / g3c[q]) / 255f else lumMean
            cellMeans[q] = cm
            cellSum += cm
        }
        val cellAvg = cellSum / 9f
        var cellVar = 0f
        for (q in 0 until 9) {
            val dv = cellMeans[q] - cellAvg
            cellVar += dv * dv
        }
        val cellStd = sqrt(cellVar / 9f)
        val gridEven = clamp01(1f - cellStd / 0.26f)
        val skinLumMean = if (skinTotal > 0) (skinLumSum / skinTotal / 255.0).toFloat() else lumMean
        val skinClipFrac = if (skinTotal > 0) skinClip.toFloat() / skinTotal else (clipHi + clipLo).toFloat() / n
        val skinExpo = clamp01(1f - abs(skinLumMean - 0.55f) / 0.45f - 1.5f * skinClipFrac)
        val balance = clamp01(0.6f * skinExpo + 0.4f * gridEven)

        val clipFrac = (clipHi + clipLo).toFloat() / n
        val expo = clamp01(1f - 2.5f * clipFrac - 0.6f * (lumMean - 0.5f) * (lumMean - 0.5f))
        val expoGroup = clamp01(1f - 4.2f * clipFrac - 0.8f * (lumMean - 0.5f) * (lumMean - 0.5f))

        // 라플라시안 정규화 (log10(1+var) 스케일)
        val lo = log10(1f + 10f)
        val hi = log10(1f + 1800f)
        val loH = log10(1f + 50f)
        val hiH = log10(1f + 6000f)
        val cSharp = normLog(lapCenter, lo, hi)
        val wSharp = normLog(lapWhole, lo, hi)
        val mSharp = normLog(0.6f * lapHalfCenter + 0.4f * lapHalfWhole, loH, hiH)
        val sharpPerson = clamp01(0.70f * cSharp + 0.30f * wSharp)
        val sharpGroup = clamp01(0.45f * wSharp + 0.25f * cSharp + 0.30f * mSharp)
        val sharpTravel = clamp01(0.50f * cSharp + 0.50f * wSharp)

        val skinC = clamp01((if (cenTotal > 0) cenSkin.toFloat() / cenTotal else 0f) / 0.30f)
        val exprN = clamp01(expr / 0.055f)
        val fsharpN = normLog(faceSharp, lo, hi)

        // ML Kit 얼굴 신호 집계
        val hasFace = faces.isNotEmpty()
        var eyeSum = 0f
        var eyeCnt = 0
        var smileSum = 0f
        var smileCnt = 0
        var faceArea = 0f
        var maxFaceRatio = 0f
        var facingSum = 0f
        var facingCnt = 0
        var clippedCnt = 0
        val edgeMarginX = aw * 0.015f
        val edgeMarginY = ah * 0.015f
        for (face in faces) {
            val bb = face.boundingBox
            val fw = max(0, bb.width()).toFloat() * scaleX
            val fh = max(0, bb.height()).toFloat() * scaleY
            // v1.4.1 — 얼굴이 사진 가장자리에서 잘렸는지 (경계에 닿은 얼굴은 추천에서 감점)
            val bbLeft = bb.left * scaleX
            val bbTop = bb.top * scaleY
            val bbRight = bb.right * scaleX
            val bbBottom = bb.bottom * scaleY
            if (bbLeft <= edgeMarginX || bbTop <= edgeMarginY || bbRight >= aw - edgeMarginX || bbBottom >= ah - edgeMarginY) {
                clippedCnt++
            }
            val ratio = (fw * fh) / n
            faceArea += ratio
            if (ratio > maxFaceRatio) maxFaceRatio = ratio
            // 정면 응시도: 좌우로 돌아간 각도(headEulerAngleY)와 갸웃거림(Z)이 작을수록 정면
            val yaw = abs(face.headEulerAngleY)
            val roll = abs(face.headEulerAngleZ)
            val yawScore = clamp01(1f - yaw / 35f)
            val rollScore = clamp01(1f - roll / 25f)
            facingSum += yawScore * (0.6f + 0.4f * rollScore)
            facingCnt++
            face.leftEyeOpenProbability?.let { eyeSum += it; eyeCnt++ }
            face.rightEyeOpenProbability?.let { eyeSum += it; eyeCnt++ }
            face.smilingProbability?.let { smileSum += it; smileCnt++ }
        }
        val eyeAvg: Float? = if (eyeCnt > 0) eyeSum / eyeCnt else null
        val smileAvg: Float? = if (smileCnt > 0) smileSum / smileCnt else null
        faceArea = clamp01(faceArea)
        val faceAreaRatio = clamp01(maxFaceRatio)
        val faceFacingFront = if (facingCnt > 0) clamp01(facingSum / facingCnt) else 0f
        val faceClipped = if (faces.isEmpty()) 0f else clamp01(clippedCnt.toFloat() / faces.size)

        // 표정 점수: 눈 감으면 큰 감점, 활짝 웃으면 가산점
        val mood: Float
        val groupMood: Float
        if (hasFace) {
            if (eyeAvg != null || smileAvg != null) {
                mood = PhotoScoring.expressionMood(eyeAvg, smileAvg, fsharpN)
                groupMood = PhotoScoring.groupExpressionMood(balance, eyeAvg, smileAvg)
            } else {
                val faceScore = clamp01(0.5f + 0.25f * clamp01(faceArea / 0.16f) + 0.25f * exprN)
                mood = faceScore
                groupMood = clamp01(0.55f * balance + 0.45f * faceScore)
            }
        } else {
            mood = clamp01(0.15f + 0.45f * skinC + 0.22f * exprN + 0.18f * fsharpN)
            groupMood = balance
        }

        return PhotoFeatures(
            dHash = dHash,
            colorGrid = colorGrid,
            sharpCenter = cSharp,
            sharpWhole = wSharp,
            sharpHalf = mSharp,
            sharpPerson = sharpPerson,
            sharpGroup = sharpGroup,
            sharpTravel = sharpTravel,
            colorfulness = clamp01(colorfulM / 95f),
            thirds = thirds,
            expo = expo,
            expoGroup = expoGroup,
            balance = balance,
            mood = mood,
            groupMood = groupMood,
            faceCount = faces.size,
            hasFace = hasFace,
            eyeOpenAvg = eyeAvg,
            smileAvg = smileAvg,
            faceSharpNorm = fsharpN,
            faceAreaRatio = faceAreaRatio,
            faceFacingFront = faceFacingFront,
            warmth = warmth,
            faceClipped = faceClipped
        )
    }

    private fun lapVariance(
        lap: FloatArray,
        valid: BooleanArray,
        aw: Int,
        ah: Int,
        x0Raw: Float,
        y0Raw: Float,
        x1Raw: Float,
        y1Raw: Float
    ): Float {
        val x0 = max(1, floor(x0Raw.toDouble()).toInt())
        val y0 = max(1, floor(y0Raw.toDouble()).toInt())
        val x1 = min(aw - 1, ceil(x1Raw.toDouble()).toInt())
        val y1 = min(ah - 1, ceil(y1Raw.toDouble()).toInt())
        if (x1 <= x0 || y1 <= y0) return 0f
        var sum = 0.0
        var sumSq = 0.0
        var cnt = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val i = y * aw + x
                if (i < 0 || i >= valid.size || !valid[i]) continue
                val v = lap[i].toDouble()
                sum += v
                sumSq += v * v
                cnt++
            }
        }
        if (cnt < 4) return 0f
        val mean = sum / cnt
        return max(0.0, sumSq / cnt - mean * mean).toFloat()
    }

    private fun edgeEnergy(
        gray: FloatArray,
        aw: Int,
        ah: Int,
        x0Raw: Float,
        y0Raw: Float,
        x1Raw: Float,
        y1Raw: Float
    ): Float {
        val x0 = max(1, x0Raw.roundToInt())
        val y0 = max(1, y0Raw.roundToInt())
        val x1 = min(aw - 1, x1Raw.roundToInt())
        val y1 = min(ah - 1, y1Raw.roundToInt())
        if (x1 - x0 < 2 || y1 - y0 < 2) return 0f
        var sum = 0f
        var cnt = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val i = y * aw + x
                val gx = gray[i + 1] - gray[i - 1]
                val gy = gray[i + aw] - gray[i - aw]
                sum += (abs(gx) + abs(gy)) * 0.5f
                cnt++
            }
        }
        return if (cnt > 0) (sum / cnt) / 255f else 0f
    }

    private fun normLog(v: Float, a: Float, b: Float): Float {
        if (b <= a) return 0f
        return clamp01((log10(1f + max(0f, v)) - a) / (b - a))
    }

    private fun clamp01(v: Float): Float = when {
        v.isNaN() -> 0f
        v < 0f -> 0f
        v > 1f -> 1f
        else -> v
    }

    @Synchronized
    override fun close() {
        detector?.close()
        detector = null
    }

    companion object {
        /** 얼굴 감지·분석에 쓰는 썸네일 최대 변 길이(px). 256px 이하만 디코딩한다 */
        const val FACE_MAX_SIDE = 256

        /** 픽셀 특징 계산용 분석 해상도 최대 변(px) — 미니앱과 같은 160px 스케일 */
        const val ANALYZE_MAX_SIDE = 160
    }
}
