package com.kathamotion.studio.nativeapp.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.kathamotion.studio.nativeapp.audio.NativeAudioSynth
import com.kathamotion.studio.nativeapp.audio.OfflineAudioMixer
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.render.StudioRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Deterministic, frame-by-frame native H.264 + AAC-LC MP4 exporter using MediaCodec + MediaMuxer.
 * Synthesizes TTS dialogue, mixes BGM/ambience/SFX/mic/voiceover with auto-ducking, drives real
 * lip-sync envelopes during frame rendering, and clamps monotonic presentationTimeUs on remux.
 */
object NativeVideoExporter {

    data class ExportMp4Result(
        val savedPath: String,
        val shareFile: File,
        val audioIncluded: Boolean,
        val note: String
    )

    suspend fun exportMp4(
        context: Context,
        proj: JSONObject,
        renderer: StudioRenderer,
        audioSynth: NativeAudioSynth?,
        resHeight: Int,
        fps: Int,
        bitrateBps: Int,
        fileNameSlug: String,
        includeAudio: Boolean = true,
        burnCaptions: Boolean = true,
        onProgress: (pct: Int, status: String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<ExportMp4Result> = withContext(Dispatchers.Default) {
        val isVert = proj.optJSONObject("meta")?.optString("aspect") == "9:16"
        val rawW = if (isVert) resHeight else (resHeight * 16f / 9f).roundToInt()
        val rawH = if (isVert) (resHeight * 16f / 9f).roundToInt() else resHeight
        val width = max(320, (rawW / 16) * 16)
        val height = max(320, (rawH / 16) * 16)
        val totalSec = ProjectEngine.getTotalDuration(proj)
        val totalFrames = max(1, ceil(totalSec * fps).toInt())

        val stamp = System.currentTimeMillis()
        val tempVideo = File(context.cacheDir, "km_vid_$stamp.mp4")
        val tempAudio = File(context.cacheDir, "km_aud_$stamp.m4a")
        val exportsDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val safeSlug = fileNameSlug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion_video" }
        val finalTemp = File(exportsDir, "$safeSlug.mp4")

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var audioReady = false
        var audioNote = "Video only"
        var lipSyncMap: Map<String, FloatArray> = emptyMap()
        var wordTimingsMap: Map<String, org.json.JSONArray> = emptyMap()

        var wakeLock: android.os.PowerManager.WakeLock? = null
        try {
            wakeLock = try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                pm?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "KathaMotion:ExportLock")?.apply {
                    setReferenceCounted(false)
                    acquire(20L * 60L * 1000L)
                }
            } catch (_: Throwable) { null }
            // STEP 1: Offline audio + TTS mix (also extracts frame-exact lip-sync envelopes!)
            if (includeAudio && audioSynth != null) {
                withContext(Dispatchers.Main) { onProgress(2, "Mixing BGM, SFX & TTS dialogue...") }
                val mixed = try {
                    OfflineAudioMixer.renderFullProjectMix(
                        context = context,
                        proj = proj,
                        audio = audioSynth,
                        totalSec = totalSec,
                        includeTts = audioSynth.ttsEnabled,
                        onStatus = { msg ->
                            if (msg.isNotBlank()) {
                                android.os.Handler(android.os.Looper.getMainLooper()).post { onProgress(4, msg) }
                            }
                        },
                        isCancelled = isCancelled
                    )
                } catch (_: Exception) { null }
                if (isCancelled()) return@withContext Result.failure(Exception("Cancelled"))
                if (mixed != null) {
                    lipSyncMap = mixed.lipSyncByShotId
                    wordTimingsMap = mixed.wordTimingsByShotId
                    audioNote = mixed.notes
                    withContext(Dispatchers.Main) { onProgress(12, "Encoding AAC-LC audio track...") }
                    audioReady = OfflineAudioMixer.encodePcmToAacMp4(
                        pcm = mixed.pcm16Mono,
                        outFile = tempAudio,
                        sampleRate = OfflineAudioMixer.SAMPLE_RATE,
                        bitrate = 96_000
                    )
                    if (!audioReady) audioNote = "Video only (AAC encode fallback)"
                }
            }

            // STEP 2: Frame-exact H.264 video encode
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

            muxer = MediaMuxer(tempVideo.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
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
            val basePct = if (includeAudio) 15 else 0
            val vidSpan = if (includeAudio) 75 else 95

            for (frameIdx in 0 until totalFrames) {
                if (isCancelled()) return@withContext Result.failure(Exception("Cancelled"))
                val t = frameIdx.toFloat() / fps.toFloat()
                val timing = ProjectEngine.getShotAtTime(proj, t)
                val lipLevel = timing?.let { tm ->
                    val env = lipSyncMap[tm.shot.optString("id", "shot_${tm.index}")]
                    if (env != null && env.isNotEmpty()) {
                        val ei = (tm.localT * 30f).toInt().coerceIn(0, env.size - 1)
                        env[ei]
                    } else null
                }
                val shotWordTimings = timing?.let { tm ->
                    wordTimingsMap[tm.shot.optString("id", "shot_${tm.index}")]
                }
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
                        showCaptions = burnCaptions,
                        fastPreview = false,
                        suppressOverlays = true,
                        lipSyncLevel = lipLevel,
                        wordTimingsOverride = shotWordTimings
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drain(false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val pct = min(92, basePct + ((frameIdx + 1) * vidSpan) / totalFrames)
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
            if (muxerStarted) try { muxer.stop() } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
            muxer = null
            muxerStarted = false

            // STEP 3: Remux with explicit monotonic video PTS + AAC audio track
            withContext(Dispatchers.Main) { onProgress(95, if (audioReady) "Muxing H.264 + AAC audio..." else "Finalizing MP4 timestamps...") }
            val remuxOk = remuxVideoAndOptionalAudio(
                videoFile = tempVideo,
                audioFile = if (audioReady && tempAudio.exists()) tempAudio else null,
                outFile = finalTemp,
                fps = fps
            )
            if (!remuxOk) {
                tempVideo.copyTo(finalTemp, overwrite = true)
            }

            val savedPath = saveFileToDownloads(context, finalTemp, "$safeSlug.mp4", "video/mp4")
            val finalNote = if (audioReady && remuxOk) "H.264 + AAC · $audioNote" else "H.264 · $audioNote"
            withContext(Dispatchers.Main) { onProgress(100, "Saved $savedPath ($finalNote)") }
            Result.success(ExportMp4Result(savedPath, finalTemp, audioReady && remuxOk, finalNote))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Throwable) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            if (muxerStarted) try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { tempVideo.delete() } catch (_: Exception) {}
            try { tempAudio.delete() } catch (_: Exception) {}
        }
    }

    private fun remuxVideoAndOptionalAudio(videoFile: File, audioFile: File?, outFile: File, fps: Int): Boolean {
        val vExt = MediaExtractor()
        val aExt = if (audioFile != null) MediaExtractor() else null
        var muxer: MediaMuxer? = null
        var started = false
        return try {
            vExt.setDataSource(videoFile.absolutePath)
            var vTrack = -1
            for (i in 0 until vExt.trackCount) {
                if (vExt.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vTrack = i; break
                }
            }
            if (vTrack < 0) return false
            vExt.selectTrack(vTrack)

            var aTrack = -1
            if (aExt != null && audioFile != null) {
                aExt.setDataSource(audioFile.absolutePath)
                for (i in 0 until aExt.trackCount) {
                    if (aExt.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        aTrack = i; break
                    }
                }
                if (aTrack >= 0) aExt.selectTrack(aTrack)
            }

            if (outFile.exists()) outFile.delete()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val mxV = muxer.addTrack(vExt.getTrackFormat(vTrack))
            val mxA = if (aExt != null && aTrack >= 0) muxer.addTrack(aExt.getTrackFormat(aTrack)) else -1
            muxer.start()
            started = true

            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            val frameUs = 1_000_000L / max(1, fps)
            var vIdx = 0L
            while (true) {
                buf.clear()
                val sz = vExt.readSampleData(buf, 0)
                if (sz < 0) break
                info.offset = 0
                info.size = sz
                // Explicit monotonic presentationTimeUs guarantees exact duration & zero drift!
                info.presentationTimeUs = vIdx * frameUs
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(mxV, buf, info)
                vExt.advance()
                vIdx++
            }

            if (aExt != null && mxA >= 0) {
                var lastPts = -1L
                while (true) {
                    buf.clear()
                    val sz = aExt.readSampleData(buf, 0)
                    if (sz < 0) break
                    info.offset = 0
                    info.size = sz
                    val rawPts = aExt.sampleTime
                    info.presentationTimeUs = if (rawPts <= lastPts) lastPts + 1L else rawPts
                    lastPts = info.presentationTimeUs
                    info.flags = if ((aExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(mxA, buf, info)
                    aExt.advance()
                }
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { vExt.release() } catch (_: Exception) {}
            try { aExt?.release() } catch (_: Exception) {}
            if (started) try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    fun shareFile(context: Context, file: File, mime: String): Boolean {
        if (!file.exists()) return false
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share KathaMotion Video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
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
        val tileW = when {
            count <= 18 -> 480
            count <= 36 -> 320
            else -> 240
        }
        val tileH = tileW * 9 / 16
        val pad = if (tileW >= 400) 20 else 12
        val labelH = if (tileW >= 400) 38 else 28
        val sheetW = cols * tileW + (cols + 1) * pad
        val sheetH = rows * (tileH + labelH) + (rows + 1) * pad + 64
        var bmp: Bitmap? = null
        var thumbBmp: Bitmap? = null
        val sbRenderer = StudioRenderer().apply { customFontsDir = renderer.customFontsDir }
        try {
            bmp = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.parseColor("#090C12"))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F59E0B")
                textSize = 26f
                isFakeBoldText = true
            }
            val title = proj.optJSONObject("meta")?.optString("title") ?: "KathaMotion Storyboard"
            c.drawText(title, pad.toFloat(), 44f, p)

            thumbBmp = Bitmap.createBitmap(tileW, tileH, Bitmap.Config.ARGB_8888)
            val tc = Canvas(thumbBmp)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = if (tileW >= 400) 18f else 14f
            }
            for (i in 0 until count) {
                val col = i % cols
                val row = i / cols
                val x = pad + col * (tileW + pad)
                val y = 64 + pad + row * (tileH + labelH + pad)
                val sh = shots.getJSONObject(i)
                val dur = sh.optDouble("duration", 3.0).toFloat()
                val st = ProjectEngine.getShotStartTime(proj, i) + (dur * 0.35f).coerceAtMost(0.6f)
                sbRenderer.renderFrame(
                    tc, tileW, tileH, proj, st, false, i, -1,
                    false, false, false, true, true, true
                )
                c.drawBitmap(thumbBmp, x.toFloat(), y.toFloat(), null)
                val lbl = "SHOT ${i + 1} · ${sh.optString("scene")} · ${sh.optDouble("duration", 3.0)}s"
                c.drawText(lbl, x.toFloat(), (y + tileH + (labelH - 12)).toFloat(), subPaint)
            }

            val temp = File(context.cacheDir, "storyboard_${System.currentTimeMillis()}.png")
            FileOutputStream(temp).use { bmp.compress(Bitmap.CompressFormat.PNG, 92, it) }
            val safeSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion" }
            val saved = saveFileToDownloads(context, temp, "${safeSlug}_storyboard.png", "image/png")
            temp.delete()
            Result.success(saved)
        } catch (t: OutOfMemoryError) {
            Result.failure(Exception("Storyboard too large for device RAM (${count} shots). Try splitting shots.", t))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { thumbBmp?.recycle() } catch (_: Throwable) {}
            try { bmp?.recycle() } catch (_: Throwable) {}
        }
    }

    fun saveTextToDownloads(context: Context, fileName: String, content: String, mime: String): String {
        val temp = File(context.cacheDir, "txt_${System.currentTimeMillis()}.tmp")
        temp.writeText(content)
        val path = saveFileToDownloads(context, temp, fileName, mime)
        temp.delete()
        return path
    }

    /** Exports an Animated GIF89a loop (works cleanly offline with zero external libraries). */
    suspend fun exportGif(
        context: Context,
        proj: JSONObject,
        renderer: StudioRenderer,
        slug: String,
        fps: Int = 10,
        shotIdxOnly: Int = -1,
        greenScreen: Boolean = false,
        onProgress: (Int, String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<ExportMp4Result> = withContext(Dispatchers.Default) {
        val workProj = JSONObject(proj.toString()).apply {
            if (greenScreen) {
                val m = optJSONObject("meta") ?: JSONObject().also { put("meta", it) }
                m.put("greenScreen", true)
            }
        }
        val isVert = workProj.optJSONObject("meta")?.optString("aspect") == "9:16"
        val w = if (isVert) 360 else 480
        val h = if (isVert) 640 else 270
        val startT: Float
        val dur: Float
        if (shotIdxOnly >= 0) {
            startT = ProjectEngine.getShotStartTime(workProj, shotIdxOnly)
            dur = max(0.5f, workProj.optJSONArray("shots")?.optJSONObject(shotIdxOnly)?.optDouble("duration", 3.0)?.toFloat() ?: 3.0f)
        } else {
            startT = 0f
            dur = min(15f, ProjectEngine.getTotalDuration(workProj))
        }
        val totalFrames = max(1, ceil(dur * fps).toInt())
        val exportsDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val safeSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion" }
        val suffix = if (shotIdxOnly >= 0) "_s${shotIdxOnly + 1}" else ""
        val outTemp = File(exportsDir, "$safeSlug$suffix.gif")
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        FileOutputStream(outTemp).use { fos ->
            val enc = com.kathamotion.studio.nativeapp.data.SimpleGifEncoder(fos, w, h, delayCs = max(3, 100 / max(1, fps)))
            for (fi in 0 until totalFrames) {
                if (isCancelled()) { bmp.recycle(); return@withContext Result.failure(Exception("Cancelled")) }
                val t = startT + fi.toFloat() / fps.toFloat()
                renderer.renderFrame(
                    c, w, h, workProj, t, isPlaying = true,
                    activeShotIdx = if (shotIdxOnly >= 0) shotIdxOnly else 0,
                    selectedInstIdx = -1, showGizmos = false, showCamBox = false,
                    showGuides = false, showCaptions = !greenScreen, fastPreview = true, suppressOverlays = true
                )
                enc.addFrame(bmp)
                if (fi % 4 == 0 || fi == totalFrames - 1) {
                    val pct = ((fi + 1) * 100) / totalFrames
                    withContext(Dispatchers.Main) { onProgress(pct, "Encoding GIF frame ${fi + 1}/$totalFrames...") }
                }
            }
            enc.finish()
        }
        bmp.recycle()
        val saved = saveFileToDownloads(context, outTemp, "$safeSlug$suffix.gif", "image/gif")
        Result.success(ExportMp4Result(saved, outTemp, false, "Animated GIF ($w×$h · ${fps}fps${if (greenScreen) " · Green Screen" else ""})"))
    }

    /** Exports shot frames as a ZIP archive of PNGs (ideal for compositing in CapCut / Alight Motion / Premiere). */
    suspend fun exportPngSequenceZip(
        context: Context,
        proj: JSONObject,
        renderer: StudioRenderer,
        slug: String,
        shotIdxOnly: Int,
        fps: Int = 12,
        greenScreen: Boolean = false,
        onProgress: (Int, String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<ExportMp4Result> = withContext(Dispatchers.Default) {
        val workProj = JSONObject(proj.toString()).apply {
            if (greenScreen) {
                val m = optJSONObject("meta") ?: JSONObject().also { put("meta", it) }
                m.put("greenScreen", true)
            }
        }
        val isVert = workProj.optJSONObject("meta")?.optString("aspect") == "9:16"
        val w = if (isVert) 540 else 960
        val h = if (isVert) 960 else 540
        val sIdx = max(0, shotIdxOnly)
        val startT = ProjectEngine.getShotStartTime(workProj, sIdx)
        val dur = max(0.5f, workProj.optJSONArray("shots")?.optJSONObject(sIdx)?.optDouble("duration", 3.0)?.toFloat() ?: 3.0f)
        val totalFrames = max(1, ceil(dur * fps).toInt())
        val exportsDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val safeSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion" }
        val zipFile = File(exportsDir, "${safeSlug}_s${sIdx + 1}_pngseq.zip")
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        java.util.zip.ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            for (fi in 0 until totalFrames) {
                if (isCancelled()) { bmp.recycle(); return@withContext Result.failure(Exception("Cancelled")) }
                val t = startT + fi.toFloat() / fps.toFloat()
                renderer.renderFrame(
                    c, w, h, workProj, t, isPlaying = true, activeShotIdx = sIdx,
                    selectedInstIdx = -1, showGizmos = false, showCamBox = false,
                    showGuides = false, showCaptions = !greenScreen, fastPreview = false, suppressOverlays = true
                )
                zos.putNextEntry(java.util.zip.ZipEntry(String.format("frame_%04d.png", fi + 1)))
                bmp.compress(Bitmap.CompressFormat.PNG, 90, zos)
                zos.closeEntry()
                if (fi % 3 == 0 || fi == totalFrames - 1) {
                    val pct = ((fi + 1) * 100) / totalFrames
                    withContext(Dispatchers.Main) { onProgress(pct, "Packing PNG ${fi + 1}/$totalFrames...") }
                }
            }
        }
        bmp.recycle()
        val saved = saveFileToDownloads(context, zipFile, "${safeSlug}_s${sIdx + 1}_pngseq.zip", "application/zip")
        Result.success(ExportMp4Result(saved, zipFile, false, "$totalFrames PNGs · $w×$h${if (greenScreen) " · Green Screen" else ""}"))
    }

    /** Per-shot draft re-render into a standalone MP4 (no need to re-render the full episode!). */
    suspend fun exportSingleShotMp4(
        context: Context,
        proj: JSONObject,
        renderer: StudioRenderer,
        audioSynth: NativeAudioSynth?,
        shotIdx: Int,
        resHeight: Int,
        fps: Int,
        bitrateBps: Int,
        slug: String,
        greenScreen: Boolean = false,
        burnCaptions: Boolean = true,
        onProgress: (Int, String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<ExportMp4Result> {
        val shots = proj.optJSONArray("shots") ?: return Result.failure(Exception("No shots"))
        if (shotIdx !in 0 until shots.length()) return Result.failure(Exception("Invalid shot"))
        val singleProj = JSONObject(proj.toString()).apply {
            put("shots", org.json.JSONArray().put(JSONObject(shots.getJSONObject(shotIdx).toString())))
            if (greenScreen) {
                val m = optJSONObject("meta") ?: JSONObject().also { put("meta", it) }
                m.put("greenScreen", true)
            }
        }
        return exportMp4(
            context, singleProj, renderer, audioSynth, resHeight, fps, bitrateBps,
            fileNameSlug = "${slug}_shot${shotIdx + 1}",
            includeAudio = !greenScreen,
            burnCaptions = burnCaptions && !greenScreen,
            onProgress = onProgress,
            isCancelled = isCancelled
        )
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
