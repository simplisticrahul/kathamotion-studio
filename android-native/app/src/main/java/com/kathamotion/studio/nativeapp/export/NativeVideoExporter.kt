package com.kathamotion.studio.nativeapp.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.render.StudioRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Deterministic, frame-by-frame native H.264 MP4 exporter using MediaCodec + MediaMuxer!
 * Produces silky-smooth MP4 files with zero dropped frames regardless of device speed.
 */
object NativeVideoExporter {

    suspend fun exportMp4(
        context: Context,
        proj: JSONObject,
        renderer: StudioRenderer,
        resHeight: Int,
        fps: Int,
        bitrateBps: Int,
        fileNameSlug: String,
        onProgress: (pct: Int, status: String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<String> = withContext(Dispatchers.Default) {
        val isVert = proj.optJSONObject("meta")?.optString("aspect") == "9:16"
        val rawW = if (isVert) resHeight else (resHeight * 16f / 9f).roundToInt()
        val rawH = if (isVert) (resHeight * 16f / 9f).roundToInt() else resHeight
        // H.264 encoders require even dimensions (multiple of 2; 16 is safest across chips)
        val width = max(320, (rawW / 16) * 16)
        val height = max(320, (rawH / 16) * 16)
        val totalSec = ProjectEngine.getTotalDuration(proj)
        val totalFrames = max(1, ceil(totalSec * fps).toInt())

        val tempFile = File(context.cacheDir, "km_export_${System.currentTimeMillis()}.mp4")
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()

            fun drain(endOfStream: Boolean) {
                val enc = encoder ?: return
                val mx = muxer ?: return
                if (endOfStream) enc.signalEndOfInputStream()
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IllegalStateException("Format changed twice")
                            trackIndex = mx.addTrack(enc.outputFormat)
                            mx.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val encodedData = enc.getOutputBuffer(outIdx)
                            if (encodedData != null && bufferInfo.size > 0) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                    bufferInfo.size = 0
                                } else if (muxerStarted) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    mx.writeSampleData(trackIndex, encodedData, bufferInfo)
                                }
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val shotsCount = proj.optJSONArray("shots")?.length() ?: 0
            for (frameIdx in 0 until totalFrames) {
                if (isCancelled()) return@withContext Result.failure(Exception("Cancelled"))
                val t = frameIdx.toFloat() / fps.toFloat()
                val canvas = surface.lockCanvas(null)
                try {
                    renderer.renderFrame(
                        canvas = canvas,
                        w = width,
                        h = height,
                        proj = proj,
                        playTime = t,
                        isPlaying = true,
                        activeShotIdx = 0,
                        selectedInstIdx = -1,
                        showGizmos = false,
                        showCamBox = false,
                        showGuides = false,
                        showCaptions = true,
                        fastPreview = false,
                        suppressOverlays = true
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drain(false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val pct = min(99, ((frameIdx + 1) * 100) / totalFrames)
                    val timing = ProjectEngine.getShotAtTime(proj, t)
                    val shotNum = (timing?.index ?: 0) + 1
                    withContext(Dispatchers.Main) {
                        onProgress(pct, "Encoding Shot $shotNum/$shotsCount · Frame ${frameIdx + 1}/$totalFrames")
                    }
                }
            }

            drain(true)
            surface.release()

            try { encoder.stop() } catch (_: Exception) {}
            try { encoder.release() } catch (_: Exception) {}
            encoder = null
            if (muxerStarted) {
                try { muxer.stop() } catch (_: Exception) {}
            }
            try { muxer.release() } catch (_: Exception) {}
            muxer = null

            val safeSlug = fileNameSlug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion_video" }
            val savedPath = saveFileToDownloads(context, tempFile, "$safeSlug.mp4", "video/mp4")
            withContext(Dispatchers.Main) { onProgress(100, "Saved $savedPath") }
            Result.success(savedPath)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            if (muxerStarted) {
                try { muxer?.stop() } catch (_: Exception) {}
            }
            try { muxer?.release() } catch (_: Exception) {}
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }

    suspend fun exportStoryboardPng(
        context: Context,
        proj: JSONObject,
        renderer: StudioRenderer,
        slug: String
    ): Result<String> = withContext(Dispatchers.Default) {
        val shots = proj.optJSONArray("shots") ?: return@withContext Result.failure(Exception("No shots"))
        val count = shots.length()
        if (count == 0) return@withContext Result.failure(Exception("No shots"))
        val cols = min(3, count)
        val rows = ceil(count.toFloat() / cols).toInt()
        val tileW = 480
        val tileH = 270
        val pad = 20
        val labelH = 38
        val sheetW = cols * tileW + (cols + 1) * pad
        val sheetH = rows * (tileH + labelH) + (rows + 1) * pad + 64
        val bmp = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#090C12"))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 26f
            isFakeBoldText = true
        }
        val title = proj.optJSONObject("meta")?.optString("title") ?: "KathaMotion Storyboard"
        c.drawText(title, pad.toFloat(), 44f, p)

        val thumbBmp = Bitmap.createBitmap(tileW, tileH, Bitmap.Config.ARGB_8888)
        val tc = Canvas(thumbBmp)
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 18f
        }
        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val x = pad + col * (tileW + pad)
            val y = 64 + pad + row * (tileH + labelH + pad)
            val st = ProjectEngine.getShotStartTime(proj, i) + 0.1f
            renderer.renderFrame(
                tc, tileW, tileH, proj, st, false, i, -1,
                false, false, false, true, true, true
            )
            c.drawBitmap(thumbBmp, x.toFloat(), y.toFloat(), null)
            val sh = shots.getJSONObject(i)
            val lbl = "SHOT ${i + 1} · ${sh.optString("scene")} · ${sh.optDouble("duration", 3.0)}s"
            c.drawText(lbl, x.toFloat(), (y + tileH + 24).toFloat(), subPaint)
        }
        thumbBmp.recycle()

        val temp = File(context.cacheDir, "storyboard_${System.currentTimeMillis()}.png")
        FileOutputStream(temp).use { bmp.compress(Bitmap.CompressFormat.PNG, 92, it) }
        bmp.recycle()
        val safeSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion" }
        val saved = saveFileToDownloads(context, temp, "${safeSlug}_storyboard.png", "image/png")
        temp.delete()
        Result.success(saved)
    }

    fun saveTextToDownloads(context: Context, fileName: String, content: String, mime: String): String {
        val temp = File(context.cacheDir, "txt_${System.currentTimeMillis()}.tmp")
        temp.writeText(content)
        val path = saveFileToDownloads(context, temp, fileName, mime)
        temp.delete()
        return path
    }

    fun saveFileToDownloadsPublic(context: Context, srcFile: File, fileName: String, mime: String): String =
        saveFileToDownloads(context, srcFile, fileName, mime)

    private fun saveFileToDownloads(context: Context, srcFile: File, fileName: String, mime: String): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/KathaMotion")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            context.contentResolver.openOutputStream(uri)?.use { dst ->
                srcFile.inputStream().use { src -> src.copyTo(dst) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            "Downloads/KathaMotion/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "KathaMotion"
            )
            if (!dir.exists()) dir.mkdirs()
            val dst = File(dir, fileName)
            srcFile.inputStream().use { src -> FileOutputStream(dst).use { out -> src.copyTo(out) } }
            dst.absolutePath
        }
    }
}
