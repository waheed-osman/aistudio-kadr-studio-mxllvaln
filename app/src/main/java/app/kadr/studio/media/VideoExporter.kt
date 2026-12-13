package app.kadr.studio.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import app.kadr.studio.model.ProductionPlan
import app.kadr.studio.model.VideoExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ExportedVideoResult(
    val savedDisplayPath: String,
    val contentUri: Uri?,
    val localFilePath: String,
    val format: VideoExportFormat,
    val sizeBytes: Long
)

object VideoExporter {
    suspend fun exportMovie(
        context: Context,
        plan: ProductionPlan,
        options: RenderFrameOptions,
        format: VideoExportFormat,
        useVoiceover: Boolean,
        musicLevel: Float,
        sourceVideoUri: Uri?,
        onProgress: (Int, String) -> Unit
    ): ExportedVideoResult = withContext(Dispatchers.Default) {
        val timeline = CinemaRenderer.computeTimeline(plan)
        val rawW = options.aspectRatio.width
        val rawH = options.aspectRatio.height
        // Ensure even dimensions divisible by 16 for hardware MediaCodec compatibility
        val width = ((rawW / 16) * 16).coerceAtLeast(320)
        val height = ((rawH / 16) * 16).coerceAtLeast(240)

        onProgress(5, "جاري تجهيز طبقات المشاهد والشخصيات...")
        val sceneBitmaps = CinemaRenderer.prepareSceneBitmaps(plan, width, height)
        val cameoBmp = plan.characters.firstOrNull { !it.referenceImageDataUrl.isNullOrBlank() }?.let {
            CinemaRenderer.decodeVisualToBitmap(it.referenceImageDataUrl, 256, 256)
        }

        var retriever: MediaMetadataRetriever? = null
        var sourceDurSec = 0.0
        if (options.useSourceVideoFootage && sourceVideoUri != null) {
            try {
                retriever = MediaMetadataRetriever().apply { setDataSource(context, sourceVideoUri) }
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                sourceDurSec = durMs / 1000.0
            } catch (_: Exception) {
                retriever = null
            }
        }

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = "kadr_${System.currentTimeMillis()}.${format.ext}"
        val outFile = File(outDir, safeName)

        try {
            if (format == VideoExportFormat.GIF) {
                exportAnimatedGif(
                    outFile, plan, timeline, sceneBitmaps, cameoBmp,
                    retriever, sourceDurSec, options, onProgress
                )
            } else {
                val sampleRate = 44100
                onProgress(12, "جاري دمج الأصوات والموسيقى...")
                val pcmAudio = CinemaRenderer.mixMasterAudioPcm16(
                    timeline = timeline,
                    sampleRate = sampleRate,
                    musicLevel = musicLevel,
                    muteVoiceover = !useVoiceover
                )
                exportWithMediaCodec(
                    outFile = outFile,
                    width = width,
                    height = height,
                    fps = 24,
                    format = format,
                    plan = plan,
                    timeline = timeline,
                    sceneBitmaps = sceneBitmaps,
                    cameoBmp = cameoBmp,
                    retriever = retriever,
                    sourceDurSec = sourceDurSec,
                    options = options,
                    pcmAudio = pcmAudio,
                    sampleRate = sampleRate,
                    onProgress = onProgress
                )
            }
        } finally {
            try {
                retriever?.release()
            } catch (_: Exception) {
            }
        }

        onProgress(95, "جاري حفظ الفيلم في مجلد الفيديوهات على الهاتف...")
        val savedUri = saveFileToDeviceMediaStore(context, outFile, format) ?: runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull()
        onProgress(100, "تم إنتاج وحفظ الفيلم بصيغة ${format.ext.uppercase()} بنجاح!")

        ExportedVideoResult(
            savedDisplayPath = if (format == VideoExportFormat.GIF) "Pictures/Kadr/${outFile.name}" else "Movies/Kadr/${outFile.name}",
            contentUri = savedUri,
            localFilePath = outFile.absolutePath,
            format = format,
            sizeBytes = outFile.length()
        )
    }

    private fun exportWithMediaCodec(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        format: VideoExportFormat,
        plan: ProductionPlan,
        timeline: MovieTimeline,
        sceneBitmaps: Map<Int, Bitmap>,
        cameoBmp: Bitmap?,
        retriever: MediaMetadataRetriever?,
        sourceDurSec: Double,
        options: RenderFrameOptions,
        pcmAudio: ShortArray,
        sampleRate: Int,
        onProgress: (Int, String) -> Unit
    ) {
        val isWebm = format == VideoExportFormat.WEBM
        val videoMime = if (isWebm) MediaFormat.MIMETYPE_VIDEO_VP8 else MediaFormat.MIMETYPE_VIDEO_AVC
        val muxerFormat = if (isWebm) {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
        } else {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        }

        val encoderInfo = findEncoder(videoMime)
            ?: throw IllegalStateException("جهازك لا يدعم الترميز لصيغة ${format.ext.uppercase()}؛ جرّب صيغة MP4.")

        val colorFormat = selectColorFormat(encoderInfo, videoMime)
        val isSemiPlanar = (colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)

        val videoFormat = MediaFormat.createVideoFormat(videoMime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, if (width >= 1000) 2_800_000 else 1_800_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val videoEncoder = MediaCodec.createByCodecName(encoderInfo.name)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        videoEncoder.start()

        val includeAudio = !isWebm
        var audioEncoder: MediaCodec? = null
        if (includeAudio) {
            val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        }

        val muxer = MediaMuxer(outFile.absolutePath, muxerFormat)
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var muxerStarted = false

        val totalFrames = (timeline.totalDuration * fps).toInt().coerceAtLeast(fps)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val argbPixels = IntArray(width * height)
        val yuvBuffer = ByteArray(width * height * 3 / 2)

        val videoInfo = MediaCodec.BufferInfo()
        val audioInfo = MediaCodec.BufferInfo()
        var videoInputDone = false
        var videoOutputDone = false
        var audioInputDone = !includeAudio
        var audioOutputDone = !includeAudio
        var frameIndex = 0
        var audioSampleOffset = 0

        try {
            while (!videoOutputDone || !audioOutputDone) {
                // Feed video frames
                if (!videoInputDone) {
                    val inIdx = videoEncoder.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        if (frameIndex >= totalFrames) {
                            videoEncoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            videoInputDone = true
                        } else {
                            val t = frameIndex.toDouble() / fps
                            CinemaRenderer.drawMovieFrame(
                                canvas, width, height, plan, timeline,
                                sceneBitmaps, cameoBmp, retriever, sourceDurSec, t, options
                            )
                            bmp.getPixels(argbPixels, 0, width, 0, 0, width, height)
                            val ptsUs = (frameIndex * 1_000_000L) / fps
                            val inputImage = try {
                                videoEncoder.getInputImage(inIdx)
                            } catch (_: Exception) {
                                null
                            }
                            if (inputImage != null) {
                                try {
                                    writeArgbToImageYuv420(argbPixels, inputImage, width, height)
                                } finally {
                                    inputImage.close()
                                }
                                videoEncoder.queueInputBuffer(inIdx, 0, yuvBuffer.size, ptsUs, 0)
                            } else {
                                argbToYuv420(argbPixels, yuvBuffer, width, height, isSemiPlanar)
                                val buf = videoEncoder.getInputBuffer(inIdx)!!
                                buf.clear()
                                val bytesToWrite = minOf(yuvBuffer.size, buf.remaining())
                                buf.put(yuvBuffer, 0, bytesToWrite)
                                videoEncoder.queueInputBuffer(inIdx, 0, bytesToWrite, ptsUs, 0)
                            }

                            frameIndex++
                            if (frameIndex % 8 == 0 || frameIndex == totalFrames) {
                                val pct = 18 + ((frameIndex.toFloat() / totalFrames) * 72).toInt()
                                onProgress(pct, "جاري تصيير الفيديو ($frameIndex / $totalFrames إطار)...")
                            }
                        }
                    }
                }

                // Feed audio samples
                if (!audioInputDone && audioEncoder != null) {
                    val aInIdx = audioEncoder.dequeueInputBuffer(5_000)
                    if (aInIdx >= 0) {
                        if (audioSampleOffset >= pcmAudio.size) {
                            audioEncoder.queueInputBuffer(aInIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            audioInputDone = true
                        } else {
                            val buf = audioEncoder.getInputBuffer(aInIdx)!!
                            buf.clear()
                            val chunkSamples = minOf(2048, buf.remaining() / 2, pcmAudio.size - audioSampleOffset).coerceAtLeast(1)
                            val byteCount = chunkSamples * 2
                            val bb = ByteBuffer.allocate(byteCount).order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until chunkSamples) {
                                bb.putShort(pcmAudio[audioSampleOffset + i])
                            }
                            buf.put(bb.array(), 0, byteCount)
                            val ptsUs = (audioSampleOffset.toLong() * 1_000_000L) / sampleRate
                            audioEncoder.queueInputBuffer(aInIdx, 0, byteCount, ptsUs, 0)
                            audioSampleOffset += chunkSamples
                        }
                    }
                }

                // Drain video encoder (wait once video track is ready until muxer starts so frame 0 isn't dropped)
                if (!videoOutputDone && (videoTrackIndex < 0 || muxerStarted)) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(videoInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            if (!muxerStarted && (!includeAudio || audioTrackIndex >= 0)) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = videoEncoder.getOutputBuffer(outIdx)!!
                            if ((videoInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && videoInfo.size > 0 && muxerStarted) {
                                outBuf.position(videoInfo.offset)
                                outBuf.limit(videoInfo.offset + videoInfo.size)
                                muxer.writeSampleData(videoTrackIndex, outBuf, videoInfo)
                            }
                            val eos = (videoInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if (eos) videoOutputDone = true
                        }
                    }
                }

                // Drain audio encoder
                if (!audioOutputDone && audioEncoder != null && (audioTrackIndex < 0 || muxerStarted)) {
                    val outIdx = audioEncoder.dequeueOutputBuffer(audioInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                            if (!muxerStarted && videoTrackIndex >= 0) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = audioEncoder.getOutputBuffer(outIdx)!!
                            if ((audioInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && audioInfo.size > 0 && muxerStarted) {
                                outBuf.position(audioInfo.offset)
                                outBuf.limit(audioInfo.offset + audioInfo.size)
                                muxer.writeSampleData(audioTrackIndex, outBuf, audioInfo)
                            }
                            val eos = (audioInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            audioEncoder.releaseOutputBuffer(outIdx, false)
                            if (eos) audioOutputDone = true
                        }
                    }
                }
            }
        } finally {
            try { videoEncoder.stop(); videoEncoder.release() } catch (_: Exception) {}
            try { audioEncoder?.stop(); audioEncoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer.stop(); muxer.release() } catch (_: Exception) {}
        }
    }

    private fun exportAnimatedGif(
        outFile: File,
        plan: ProductionPlan,
        timeline: MovieTimeline,
        sceneBitmaps: Map<Int, Bitmap>,
        cameoBmp: Bitmap?,
        retriever: MediaMetadataRetriever?,
        sourceDurSec: Double,
        options: RenderFrameOptions,
        onProgress: (Int, String) -> Unit
    ) {
        val gifW = 480
        val gifH = (480f * options.aspectRatio.height / options.aspectRatio.width).toInt().coerceAtLeast(240)
        val fps = 8
        val totalFrames = (timeline.totalDuration * fps).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(gifW, gifH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        FileOutputStream(outFile).use { fos ->
            val encoder = SimpleGifEncoder(gifW, gifH, 1000 / fps)
            encoder.start(fos)
            for (f in 0 until totalFrames) {
                val t = f.toDouble() / fps
                CinemaRenderer.drawMovieFrame(
                    canvas, gifW, gifH, plan, timeline,
                    sceneBitmaps, cameoBmp, retriever, sourceDurSec, t, options
                )
                encoder.addFrame(bmp, fos)
                val pct = 20 + ((f.toFloat() / totalFrames) * 72).toInt()
                onProgress(pct, "جاري إنشاء GIF متحرك (${f + 1}/$totalFrames)...")
            }
            encoder.finish(fos)
        }
    }

    private fun findEncoder(mimeType: String): MediaCodecInfo? {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        return list.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
    }

    private fun selectColorFormat(info: MediaCodecInfo, mimeType: String): Int {
        val caps = info.getCapabilitiesForType(mimeType)
        val preferred = listOf(
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
        )
        for (p in preferred) {
            if (caps.colorFormats.contains(p)) return p
        }
        return MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
    }

    private fun writeArgbToImageYuv420(argb: IntArray, image: Image, width: Int, height: Int) {
        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val yPixelStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixelStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixelStride = planes[2].pixelStride

        var index = 0
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[index++]
                val r = (c shr 16) and 0xff
                val g = (c shr 8) and 0xff
                val b = c and 0xff

                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                val yPos = j * yRowStride + i * yPixelStride
                if (yPos < yBuf.capacity()) yBuf.put(yPos, y.toByte())

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val cj = j shr 1
                    val ci = i shr 1
                    val uPos = cj * uRowStride + ci * uPixelStride
                    val vPos = cj * vRowStride + ci * vPixelStride
                    if (uPos < uBuf.capacity()) uBuf.put(uPos, u.toByte())
                    if (vPos < vBuf.capacity()) vBuf.put(vPos, v.toByte())
                }
            }
        }
    }

    private fun argbToYuv420(argb: IntArray, yuv: ByteArray, width: Int, height: Int, semiPlanar: Boolean) {
        val frameSize = width * height
        var yIndex = 0
        var uvIndex = frameSize
        val uStart = frameSize
        val vStart = frameSize + frameSize / 4

        var index = 0
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[index]
                val r = (c shr 16) and 0xff
                val g = (c shr 8) and 0xff
                val b = c and 0xff

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128

                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if ((j and 1) == 0 && (i and 1) == 0) {
                    if (semiPlanar) {
                        yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                        yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                    } else {
                        val subIdx = (j / 2) * (width / 2) + (i / 2)
                        yuv[uStart + subIdx] = u.coerceIn(0, 255).toByte()
                        yuv[vStart + subIdx] = v.coerceIn(0, 255).toByte()
                    }
                }
                index++
            }
        }
    }

    private fun saveFileToDeviceMediaStore(
        context: Context,
        sourceFile: File,
        format: VideoExportFormat
    ): Uri? {
        return try {
            val isGif = format == VideoExportFormat.GIF
            val mime = when (format) {
                VideoExportFormat.MP4 -> "video/mp4"
                VideoExportFormat.MOV -> "video/quicktime"
                VideoExportFormat.WEBM -> "video/webm"
                VideoExportFormat.GIF -> "image/gif"
            }
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isGif) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isGif) "${Environment.DIRECTORY_PICTURES}/Kadr" else "${Environment.DIRECTORY_MOVIES}/Kadr"
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val baseDir = Environment.getExternalStoragePublicDirectory(
                    if (isGif) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES
                )
                val kadrDir = File(baseDir, "Kadr").apply { mkdirs() }
                val dest = File(kadrDir, sourceFile.name)
                sourceFile.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Compact pure-Kotlin animated GIF89a encoder with 6-6-6 RGB web palette (216 colors)
 * for zero-dependency animated GIF export on Android.
 */
private class SimpleGifEncoder(
    private val width: Int,
    private val height: Int,
    private val delayMs: Int
) {
    private val palette = ByteArray(256 * 3)

    init {
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    palette[idx++] = (r * 51).toByte()
                    palette[idx++] = (g * 51).toByte()
                    palette[idx++] = (b * 51).toByte()
                }
            }
        }
    }

    fun start(out: FileOutputStream) {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(out, width)
        writeShort(out, height)
        out.write(0xF7) // Global color table flag + 8-bit color + size 256
        out.write(0)
        out.write(0)
        out.write(palette)
        // Netscape 2.0 loop extension
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    fun addFrame(bmp: Bitmap, out: FileOutputStream) {
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (((c shr 16) and 0xFF) + 25) / 51
            val g = (((c shr 8) and 0xFF) + 25) / 51
            val b = ((c and 0xFF) + 25) / 51
            indexed[i] = (r.coerceIn(0, 5) * 36 + g.coerceIn(0, 5) * 6 + b.coerceIn(0, 5)).toByte()
        }

        // Graphic Control Extension
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0))
        writeShort(out, (delayMs / 10).coerceAtLeast(4))
        out.write(byteArrayOf(0, 0))

        // Image Descriptor
        out.write(0x2C)
        writeShort(out, 0)
        writeShort(out, 0)
        writeShort(out, width)
        writeShort(out, height)
        out.write(0)

        // LZW uncompressed blocks with clear codes
        out.write(8)
        writeUncompressedLzw(out, indexed)
    }

    fun finish(out: FileOutputStream) {
        out.write(0x3B)
    }

    private fun writeShort(out: FileOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    private fun writeUncompressedLzw(out: FileOutputStream, data: ByteArray) {
        val bs = ByteArrayOutputStream()
        var bitBuf = 0
        var bitCount = 0
        fun emit(code: Int, bits: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += bits
            while (bitCount >= 8) {
                bs.write(bitBuf and 0xFF)
                bitBuf = bitBuf shr 8
                bitCount -= 8
            }
        }
        emit(256, 9) // Clear code
        var countSinceClear = 0
        for (b in data) {
            emit(b.toInt() and 0xFF, 9)
            countSinceClear++
            if (countSinceClear >= 240) {
                emit(256, 9)
                countSinceClear = 0
            }
        }
        emit(257, 9) // EOI
        if (bitCount > 0) bs.write(bitBuf and 0xFF)

        val encoded = bs.toByteArray()
        var pos = 0
        while (pos < encoded.size) {
            val chunk = minOf(255, encoded.size - pos)
            out.write(chunk)
            out.write(encoded, pos, chunk)
            pos += chunk
        }
        out.write(0)
    }
}
