package com.kathamotion.studio.nativeapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Portable `.kmproj` ZIP bundle export/import (project.json + referenced voiceover/audio files)
 * plus a zero-dependency pure-Kotlin Animated GIF89a encoder and PNG sequence packager.
 */
object ProjectBundleIO {

    fun exportKmproj(context: Context, proj: JSONObject, outName: String): Result<File> = try {
        val dir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val safe = outName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion_project" }
        val outFile = File(dir, "$safe.kmproj")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            val jsonBytes = proj.toString(2).toByteArray(Charsets.UTF_8)
            zos.putNextEntry(ZipEntry("project.json"))
            zos.write(jsonBytes)
            zos.closeEntry()

            // Bundle local voiceover / mic / generated TTS WAV recordings referenced by shots
            val seenPaths = mutableSetOf<String>()
            val shots = proj.optJSONArray("shots")
            if (shots != null) {
                for (i in 0 until shots.length()) {
                    val sh = shots.optJSONObject(i) ?: continue
                    listOf("vo_path", "audio_path", "tts_wav_path").forEach { key ->
                        val p = sh.optString(key)
                        if (p.isNotBlank() && seenPaths.add(p)) {
                            val f = File(p)
                            if (f.exists() && f.isFile && f.length() < 32L * 1024L * 1024L) {
                                zos.putNextEntry(ZipEntry("media/${f.name}"))
                                f.inputStream().use { it.copyTo(zos) }
                                zos.closeEntry()
                            }
                        }
                    }
                }
            }
            val metaVo = proj.optJSONObject("meta")?.optString("voiceover_path").orEmpty()
            if (metaVo.isNotBlank() && seenPaths.add(metaVo)) {
                val f = File(metaVo)
                if (f.exists() && f.isFile && f.length() < 32L * 1024L * 1024L) {
                    zos.putNextEntry(ZipEntry("media/${f.name}"))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            // Bundle custom caption font if active
            val fontKey = proj.optJSONObject("meta")?.optJSONObject("subtitle")?.optString("font").orEmpty()
            if (fontKey.startsWith("custom:")) {
                val fn = File(fontKey.removePrefix("custom:")).name
                val ff = File(context.filesDir, "custom_fonts/$fn")
                if (ff.exists() && ff.isFile && ff.length() < 20L * 1024L * 1024L) {
                    zos.putNextEntry(ZipEntry("fonts/$fn"))
                    ff.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun importKmproj(context: Context, uri: Uri): Result<JSONObject> {
        return try {
            val mediaDir = File(context.filesDir, "kmproj_media").apply { if (!exists()) mkdirs() }
            val fontsDir = File(context.filesDir, "custom_fonts").apply { if (!exists()) mkdirs() }
            var projectJsonText: String? = null
            val restoredFiles = mutableMapOf<String, String>()
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        // Guard against Zip-Slip path traversal
                        if (!entry.isDirectory && !name.contains("..")) {
                            if (name == "project.json") {
                                projectJsonText = zis.readBytes().toString(Charsets.UTF_8)
                            } else if (name.startsWith("media/")) {
                                val base = File(name).name
                                if (base.isNotBlank()) {
                                    val target = File(mediaDir, "${System.currentTimeMillis()}_$base")
                                    FileOutputStream(target).use { zis.copyTo(it) }
                                    restoredFiles[base] = target.absolutePath
                                }
                            } else if (name.startsWith("fonts/")) {
                                val base = File(name).name
                                if (base.isNotBlank()) {
                                    val target = File(fontsDir, base)
                                    FileOutputStream(target).use { zis.copyTo(it) }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return Result.failure(Exception("Cannot read .kmproj stream"))

            val txt = projectJsonText ?: return Result.failure(Exception("Missing project.json in .kmproj"))
            val obj = JSONObject(txt)
            // Remap bundled media paths to local filesDir paths
            val shots = obj.optJSONArray("shots")
            if (shots != null && restoredFiles.isNotEmpty()) {
                for (i in 0 until shots.length()) {
                    val sh = shots.optJSONObject(i) ?: continue
                    listOf("vo_path", "audio_path", "tts_wav_path").forEach { key ->
                        val old = sh.optString(key)
                        if (old.isNotBlank()) {
                            val base = File(old).name
                            restoredFiles[base]?.let { sh.put(key, it) }
                        }
                    }
                }
            }
            val meta = obj.optJSONObject("meta")
            val oldVo = meta?.optString("voiceover_path").orEmpty()
            if (oldVo.isNotBlank()) {
                restoredFiles[File(oldVo).name]?.let { meta?.put("voiceover_path", it) }
            }
            Result.success(obj)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/**
 * Pure-Kotlin Animated GIF89a Writer (6-6-6 RGB web-safe 216-color palette + LZW encoder).
 * Zero native/external dependencies, works offline on Android 7.0–15+.
 */
class SimpleGifEncoder(
    private val out: OutputStream,
    private val width: Int,
    private val height: Int,
    private val delayCs: Int = 8 // 8 centiseconds = ~12.5 fps
) {
    private val palette = IntArray(256)
    private var headerWritten = false

    init {
        var idx = 0
        for (r in 0 until 6) {
            for (g in 0 until 6) {
                for (b in 0 until 6) {
                    palette[idx++] = Color.rgb(r * 51, g * 51, b * 51)
                }
            }
        }
        while (idx < 256) palette[idx++] = Color.BLACK
    }

    private fun writeShortLE(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    private fun writeHeader() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShortLE(width)
        writeShortLE(height)
        // Global Color Table flag (1) + 7-bit color res + sort(0) + size 7 (256 colors)
        out.write(0xF7)
        out.write(0) // bg color idx
        out.write(0) // pixel aspect ratio
        for (c in palette) {
            out.write(Color.red(c))
            out.write(Color.green(c))
            out.write(Color.blue(c))
        }
        // Netscape looping application extension (loop forever)
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))
        headerWritten = true
    }

    fun addFrame(bmp: Bitmap) {
        if (!headerWritten) writeHeader()
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (Color.red(c) + 25) / 51
            val g = (Color.green(c) + 25) / 51
            val b = (Color.blue(c) + 25) / 51
            indexed[i] = (r.coerceIn(0, 5) * 36 + g.coerceIn(0, 5) * 6 + b.coerceIn(0, 5)).toByte()
        }

        // Graphic Control Extension
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
        writeShortLE(delayCs.coerceAtLeast(2))
        out.write(0) // transparent idx
        out.write(0)

        // Image Descriptor
        out.write(0x2C)
        writeShortLE(0); writeShortLE(0)
        writeShortLE(width); writeShortLE(height)
        out.write(0) // no local color table

        // LZW minimal encoder (fixed-clear chunking avoids large hash table overhead & keeps frames valid everywhere)
        writeLzwData(indexed)
    }

    private fun writeLzwData(pixels: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize // 256
        val eoiCode = clearCode + 1       // 257

        val blockBuf = ByteArray(255)
        var blockLen = 0
        var bitBuf = 0
        var bitCount = 0

        fun flushBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(blockBuf, 0, blockLen)
                blockLen = 0
            }
        }

        fun emitCode(code: Int, bits: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += bits
            while (bitCount >= 8) {
                blockBuf[blockLen++] = (bitBuf and 0xFF).toByte()
                if (blockLen == 255) flushBlock()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        var codeSize = minCodeSize + 1 // 9 bits
        var nextCode = eoiCode + 1
        val maxDict = 4096
        val table = HashMap<Int, Int>(4096)

        emitCode(clearCode, codeSize)
        var prefix = if (pixels.isNotEmpty()) pixels[0].toInt() and 0xFF else 0
        for (i in 1 until pixels.size) {
            val k = pixels[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val found = table[key]
            if (found != null) {
                prefix = found
            } else {
                emitCode(prefix, codeSize)
                if (nextCode < maxDict) {
                    table[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                } else {
                    emitCode(clearCode, codeSize)
                    table.clear()
                    codeSize = minCodeSize + 1
                    nextCode = eoiCode + 1
                }
                prefix = k
            }
        }
        emitCode(prefix, codeSize)
        emitCode(eoiCode, codeSize)
        if (bitCount > 0) {
            blockBuf[blockLen++] = (bitBuf and 0xFF).toByte()
        }
        flushBlock()
        out.write(0) // block terminator
    }

    fun finish() {
        if (!headerWritten) writeHeader()
        out.write(0x3B) // GIF Trailer
        out.flush()
    }
}
