package app.kadr.studio.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import app.kadr.studio.model.ProductionPlan
import app.kadr.studio.model.ProductionScene
import app.kadr.studio.model.VideoAspectRatio
import com.caverock.androidsvg.SVG
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class TimelineSegment(
    val scene: ProductionScene,
    val startTime: Double,
    val endTime: Double
)

data class MovieTimeline(
    val introDuration: Double,
    val outroDuration: Double,
    val totalDuration: Double,
    val segments: List<TimelineSegment>
)

data class RenderFrameOptions(
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.CINEMA_16_9,
    val showSubtitles: Boolean = true,
    val cinematicLetterbox: Boolean = true,
    val useSourceVideoFootage: Boolean = false,
    val trimStartSec: Double = 0.0,
    val showCharacterCameo: Boolean = false
)

object CinemaRenderer {
    fun computeTimeline(plan: ProductionPlan): MovieTimeline {
        val intro = 2.0
        val outro = 2.0
        var cursor = intro
        val segments = plan.scenes.map { sc ->
            val dur = sc.durationSeconds.coerceIn(4, 15).toDouble()
            val seg = TimelineSegment(sc, cursor, cursor + dur)
            cursor += dur
            seg
        }
        return MovieTimeline(intro, outro, cursor + outro, segments)
    }

    fun decodeVisualToBitmap(source: String?, targetWidth: Int, targetHeight: Int): Bitmap? {
        if (source.isNullOrBlank()) return null
        return try {
            val trimmed = source.trim()
            if (trimmed.startsWith("<svg", ignoreCase = true)) {
                val svg = SVG.getFromString(trimmed)
                svg.setDocumentWidth("100%")
                svg.setDocumentHeight("100%")
                val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                svg.renderToCanvas(c)
                bmp
            } else if (trimmed.startsWith("data:image/svg+xml", ignoreCase = true)) {
                val b64 = trimmed.substringAfter("base64,", "")
                val svgText = if (b64.isNotEmpty()) {
                    String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
                } else {
                    Uri.decode(trimmed.substringAfter(",", ""))
                }
                val svg = SVG.getFromString(svgText)
                svg.setDocumentWidth("100%")
                svg.setDocumentHeight("100%")
                val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                svg.renderToCanvas(c)
                bmp
            } else if (trimmed.startsWith("data:image/", ignoreCase = true)) {
                val b64 = trimmed.substringAfter("base64,", "")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun prepareSceneBitmaps(
        plan: ProductionPlan,
        width: Int,
        height: Int
    ): Map<Int, Bitmap> {
        val map = mutableMapOf<Int, Bitmap>()
        for (sc in plan.scenes) {
            val bmp = decodeVisualToBitmap(sc.previewSvgOrDataUrl, width, height)
            if (bmp != null) {
                map[sc.sceneNumber] = bmp
            }
        }
        return map
    }

    fun drawMovieFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        plan: ProductionPlan,
        timeline: MovieTimeline,
        sceneBitmaps: Map<Int, Bitmap>,
        characterCameo: Bitmap?,
        sourceVideoRetriever: MediaMetadataRetriever?,
        sourceVideoDurationSec: Double,
        timeSec: Double,
        options: RenderFrameOptions
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Base dark navy-slate canvas
        canvas.drawColor(Color.parseColor("#080D16"))

        // Intro Title Card
        if (timeSec < timeline.introDuration) {
            val progress = (timeSec / timeline.introDuration).toFloat().coerceIn(0f, 1f)
            val alpha = ((if (progress < 0.75f) progress / 0.75f else (1f - progress) / 0.25f) * 255)
                .toInt().coerceIn(0, 255)

            val bgPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    Color.parseColor("#0A1324"),
                    Color.parseColor("#162944"),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            drawCenteredText(
                canvas, plan.projectTitle,
                width / 2f, height * 0.43f,
                width * 0.85f,
                (height * 0.072f), Color.parseColor("#F6D58E"), alpha, bold = true
            )
            drawCenteredText(
                canvas, plan.genre + " · " + plan.animationStyle,
                width / 2f, height * 0.57f,
                width * 0.82f,
                (height * 0.034f), Color.parseColor("#CBD5E1"), (alpha * 0.85f).toInt(), bold = false
            )
            drawLetterbox(canvas, width, height, options)
            return
        }

        // Outro Credits Card
        val outroStart = timeline.totalDuration - timeline.outroDuration
        if (timeSec >= outroStart) {
            val p = ((timeSec - outroStart) / timeline.outroDuration).toFloat().coerceIn(0f, 1f)
            val alpha = ((1f - p * 0.4f) * 255).toInt().coerceIn(0, 255)
            canvas.drawColor(Color.parseColor("#060A12"))
            drawCenteredText(
                canvas, "النهاية · ${plan.projectTitle}",
                width / 2f, height * 0.44f,
                width * 0.85f,
                (height * 0.062f), Color.parseColor("#E5A93C"), alpha, bold = true
            )
            drawCenteredText(
                canvas, "إنتاج استوديو كادر بالذكاء الاصطناعي",
                width / 2f, height * 0.56f,
                width * 0.8f,
                (height * 0.032f), Color.parseColor("#94A3B8"), alpha, bold = false
            )
            drawLetterbox(canvas, width, height, options)
            return
        }

        // Active Scene Segment
        val seg = timeline.segments.firstOrNull { timeSec >= it.startTime && timeSec < it.endTime }
            ?: timeline.segments.lastOrNull()
        if (seg == null) return

        val sc = seg.scene
        val localT = ((timeSec - seg.startTime) / (seg.endTime - seg.startTime)).toFloat().coerceIn(0f, 1f)

        // Check optional source video frame
        var frameBmp: Bitmap? = null
        if (options.useSourceVideoFootage && sourceVideoRetriever != null && sourceVideoDurationSec > 0.2) {
            val targetSec = (options.trimStartSec + (timeSec - timeline.introDuration)) % sourceVideoDurationSec
            val us = (targetSec * 1_000_000.0).toLong()
            frameBmp = sourceVideoRetriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
        }
        if (frameBmp == null) {
            frameBmp = sceneBitmaps[sc.sceneNumber]
        }

        // 2.5D Ken Burns Camera Transform
        if (frameBmp != null) {
            val (scale, tx, ty) = computeCameraMotion(sc.motionDirection, localT, width, height)
            canvas.save()
            canvas.translate(width / 2f + tx, height / 2f + ty)
            canvas.scale(scale, scale)
            val srcRatio = frameBmp.width.toFloat() / frameBmp.height.toFloat().coerceAtLeast(1f)
            val dstRatio = width.toFloat() / height.toFloat().coerceAtLeast(1f)
            val drawW: Float
            val drawH: Float
            if (srcRatio > dstRatio) {
                drawH = height.toFloat()
                drawW = drawH * srcRatio
            } else {
                drawW = width.toFloat()
                drawH = drawW / srcRatio
            }
            val dstRect = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
            canvas.drawBitmap(frameBmp, null, dstRect, paint)
            canvas.restore()
        } else {
            // Procedural Fallback Scene Gradient
            val gPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    Color.parseColor("#0D1B2A"),
                    Color.parseColor("#1B3B5A"),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gPaint)
        }

        // Subtle Vignette + Atmosphere Particles
        drawAtmosphereParticles(canvas, width, height, sc.atmosphereEffect, timeSec)

        // Optional Character Reference Cameo Badge
        if (options.showCharacterCameo && characterCameo != null) {
            val size = (height * 0.16f)
            val margin = width * 0.03f
            val rect = RectF(margin, margin + height * 0.08f, margin + size, margin + height * 0.08f + size)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E5A93C")
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawBitmap(characterCameo, null, rect, paint)
            canvas.drawRect(rect, borderPaint)
        }

        // Cinematic Letterbox
        drawLetterbox(canvas, width, height, options)

        // Crossfade dark veil at scene boundaries
        val fadeEdge = 0.08f
        if (localT < fadeEdge || localT > 1f - fadeEdge) {
            val f = if (localT < fadeEdge) (1f - localT / fadeEdge) else ((localT - (1f - fadeEdge)) / fadeEdge)
            val fadePaint = Paint().apply {
                color = Color.argb((f * 165).toInt().coerceIn(0, 200), 5, 8, 15)
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)
        }

        // Arabic Subtitles (StaticLayout handles RTL shaping cleanly)
        if (options.showSubtitles && sc.hasDialogue && sc.arabicScript.isNotBlank()) {
            val barH = height * 0.14f
            val bottomOffset = if (options.cinematicLetterbox && options.aspectRatio == VideoAspectRatio.CINEMA_16_9) {
                height * 0.11f
            } else {
                height * 0.05f
            }
            val pillTop = height - bottomOffset - barH
            val bgRect = RectF(width * 0.08f, pillTop, width * 0.92f, pillTop + barH)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(185, 8, 13, 22)
            }
            canvas.drawRoundRect(bgRect, 18f, 18f, boxPaint)

            val subtitleText = "${sc.speaker}: ${sc.arabicScript}"
            drawCenteredText(
                canvas,
                subtitleText,
                width / 2f,
                pillTop + barH * 0.5f,
                width * 0.78f,
                (height * 0.035f).coerceAtLeast(14f),
                Color.parseColor("#FAF6EE"),
                255,
                bold = true
            )
        }
    }

    private fun computeCameraMotion(
        direction: String,
        t: Float,
        w: Int,
        h: Int
    ): Triple<Float, Float, Float> {
        val smooth = t * t * (3f - 2f * t)
        return when (direction.lowercase()) {
            "pull-out" -> Triple(1.16f - 0.12f * smooth, 0f, 0f)
            "left" -> Triple(1.12f, w * 0.05f * (0.5f - smooth), 0f)
            "right" -> Triple(1.12f, w * 0.05f * (smooth - 0.5f), 0f)
            "tilt-up" -> Triple(1.12f, 0f, h * 0.05f * (smooth - 0.5f))
            "tilt-down" -> Triple(1.12f, 0f, h * 0.05f * (0.5f - smooth))
            "orbit" -> Triple(1.14f, (sin(smooth * PI) * w * 0.03).toFloat(), (cos(smooth * PI) * h * 0.02).toFloat())
            else -> Triple(1.04f + 0.13f * smooth, 0f, 0f) // push-in
        }
    }

    private fun drawAtmosphereParticles(
        canvas: Canvas,
        w: Int,
        h: Int,
        effect: String,
        timeSec: Double
    ) {
        if (effect == "none") return
        val pPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val count = if (effect == "rain") 32 else 18
        for (i in 0 until count) {
            val seed = (i * 97.31)
            when (effect) {
                "rain" -> {
                    pPaint.color = Color.argb(95, 190, 225, 255)
                    pPaint.strokeWidth = 2f
                    val x = (((seed * 17 + timeSec * 120) % w) + w) % w
                    val y = (((seed * 29 + timeSec * 460) % h) + h) % h
                    canvas.drawLine(x.toFloat(), y.toFloat(), (x - 8).toFloat(), (y + 22).toFloat(), pPaint)
                }
                "embers" -> {
                    pPaint.color = Color.argb(135, 245, 165, 65)
                    val x = (((seed * 23 + sin(timeSec + i) * 28) % w) + w) % w
                    val y = (((h - ((seed * 13 + timeSec * 55) % h))) + h) % h
                    canvas.drawCircle(x.toFloat(), y.toFloat(), 3.2f, pPaint)
                }
                "stars" -> {
                    val twinkle = (90 + 90 * sin(timeSec * 3.0 + i)).toInt().coerceIn(30, 200)
                    pPaint.color = Color.argb(twinkle, 255, 248, 220)
                    val x = (seed * 31) % w
                    val y = (seed * 19) % (h * 0.55)
                    canvas.drawCircle(x.toFloat(), y.toFloat(), 2.3f, pPaint)
                }
                else -> {
                    pPaint.color = Color.argb(45, 246, 213, 142)
                    val x = (((seed * 37 + timeSec * 18) % w) + w) % w
                    val y = (((seed * 41 + cos(timeSec * 0.8 + i) * 16) % h) + h) % h
                    canvas.drawCircle(x.toFloat(), y.toFloat(), 4.5f, pPaint)
                }
            }
        }
    }

    private fun drawLetterbox(canvas: Canvas, w: Int, h: Int, options: RenderFrameOptions) {
        if (!options.cinematicLetterbox || options.aspectRatio != VideoAspectRatio.CINEMA_16_9) return
        val bar = h * 0.085f
        val barPaint = Paint().apply { color = Color.BLACK }
        canvas.drawRect(0f, 0f, w.toFloat(), bar, barPaint)
        canvas.drawRect(0f, h - bar, w.toFloat(), h.toFloat(), barPaint)
    }

    private fun drawCenteredText(
        canvas: Canvas,
        text: String,
        centerX: Float,
        centerY: Float,
        maxWidth: Float,
        textSizePx: Float,
        color: Int,
        alpha: Int,
        bold: Boolean
    ) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
            textSize = textSizePx
            isFakeBoldText = bold
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, tp, maxWidth.toInt().coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(centerX - layout.width / 2f, centerY - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    fun mixMasterAudioPcm16(
        timeline: MovieTimeline,
        sampleRate: Int = 44100,
        musicLevel: Float = 0.22f,
        muteVoiceover: Boolean = false
    ): ShortArray {
        val totalSamples = (timeline.totalDuration * sampleRate).toInt().coerceAtLeast(sampleRate)
        val mix = FloatArray(totalSamples)

        // Subtle warm ambient background chord when musicLevel > 0
        if (musicLevel > 0.005f) {
            val baseFreq = 146.83 // D3 warm cinematic pad
            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                val env = when {
                    t < 1.2 -> t / 1.2
                    t > timeline.totalDuration - 1.5 -> ((timeline.totalDuration - t) / 1.5).coerceAtLeast(0.0)
                    else -> 1.0
                }
                val pad = (
                    0.50 * sin(2.0 * PI * baseFreq * t) +
                        0.32 * sin(2.0 * PI * (baseFreq * 1.5) * t) +
                        0.18 * sin(2.0 * PI * (baseFreq * 2.0) * t)
                    ) * (0.85 + 0.15 * sin(2.0 * PI * 0.25 * t))
                mix[i] = (pad * musicLevel * 0.22 * env).toFloat()
            }
        }

        // Overlay spoken TTS WAVs aligned to each scene startTime
        if (!muteVoiceover) {
            for (seg in timeline.segments) {
                val path = seg.scene.generatedWavPath ?: continue
                val file = File(path)
                if (!file.exists()) continue
                val wavPcm = readWavResampledMono(file, sampleRate) ?: continue
                val startSample = (seg.startTime * sampleRate).toInt()
                for (j in wavPcm.indices) {
                    val idx = startSample + j
                    if (idx in 0 until totalSamples) {
                        mix[idx] = (mix[idx] * 0.45f) + wavPcm[j]
                    }
                }
            }
        }

        val out = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            val clamped = (mix[i] * 32767f).coerceIn(-32767f, 32767f)
            out[i] = clamped.toInt().toShort()
        }
        return out
    }

    fun pcm16ToWavBytes(samples: ShortArray, sampleRate: Int = 44100): ByteArray {
        val dataBytes = samples.size * 2
        val buf = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1.toShort())
        buf.putShort(1.toShort())
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2.toShort())
        buf.putShort(16.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataBytes)
        samples.forEach { buf.putShort(it) }
        return buf.array()
    }

    private fun readWavResampledMono(file: File, targetRate: Int): FloatArray? {
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 44) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val srcRate = bb.getInt(24).coerceAtLeast(8000)
            val channels = bb.getShort(22).toInt().coerceAtLeast(1)
            var dataOffset = 44
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val size = bb.getInt(pos + 4).coerceAtLeast(0)
                if (id == "data") {
                    dataOffset = pos + 8
                    break
                }
                pos += 8 + size + (size and 1)
            }
            val sampleCount = (bytes.size - dataOffset) / (2 * channels)
            if (sampleCount <= 0) return null

            val srcMono = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val sampleShort = bb.getShort(dataOffset + i * 2 * channels)
                srcMono[i] = sampleShort / 32768f
            }
            if (srcRate == targetRate) return srcMono

            val ratio = srcRate.toDouble() / targetRate.toDouble()
            val outLen = (sampleCount / ratio).toInt().coerceAtLeast(1)
            val out = FloatArray(outLen)
            for (i in 0 until outLen) {
                val srcPos = i * ratio
                val idx0 = srcPos.toInt().coerceIn(0, sampleCount - 1)
                val idx1 = (idx0 + 1).coerceIn(0, sampleCount - 1)
                val frac = (srcPos - idx0).toFloat()
                out[i] = srcMono[idx0] * (1f - frac) + srcMono[idx1] * frac
            }
            out
        } catch (_: Exception) {
            null
        }
    }
}
