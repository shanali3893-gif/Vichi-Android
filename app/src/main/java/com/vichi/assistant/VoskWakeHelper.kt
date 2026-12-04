package com.vichi.assistant

import android.content.Context
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object VoskWakeHelper {
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    fun modelDir(ctx: Context): File = File(ctx.filesDir, "vosk-model")

    fun isReady(ctx: Context): Boolean = File(modelDir(ctx), "am/final.mdl").exists()

    fun ensureModel(ctx: Context, onStatus: (String) -> Unit): String? {
        val dir = modelDir(ctx)
        if (File(dir, "am/final.mdl").exists()) return dir.absolutePath
        val zipFile = File(ctx.cacheDir, "vosk_wake.zip")
        try {
            onStatus("Wake model download ho raha hai (~40MB, sirf 1 baar)...")
            val conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true; connectTimeout = 20000; readTimeout = 180000
            }
            if (conn.responseCode !in 200..299) return null
            val total = conn.contentLengthLong.coerceAtLeast(1L); val buf = ByteArray(16384); var got = 0L; var lastP = -1
            conn.inputStream.use { inp -> FileOutputStream(zipFile).use { out ->
                while (true) {
                    val n = inp.read(buf); if (n == -1) break
                    out.write(buf, 0, n); got += n
                    val pct = ((got * 100) / total).toInt().coerceIn(0, 100)
                    if (pct >= lastP + 20) { lastP = pct; onStatus("Wake model download: $pct%") }
                }
            } }

            onStatus("Wake model extract ho raha hai...")
            val tmpDir = File(ctx.filesDir, "vosk-model-tmp").apply { deleteRecursively(); mkdirs() }
            val canonRoot = tmpDir.canonicalPath + File.separator
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val rel = entry.name.substringAfter("/", "")
                    if (rel.isNotEmpty()) {
                        val outFile = File(tmpDir, rel)
                        if (outFile.canonicalPath.startsWith(canonRoot)) {
                            if (entry.isDirectory) outFile.mkdirs()
                            else { outFile.parentFile?.mkdirs(); FileOutputStream(outFile).use { zis.copyTo(it) } }
                        }
                    }
                    zis.closeEntry(); entry = zis.nextEntry
                }
            }
            zipFile.delete()
            dir.deleteRecursively()
            if (!tmpDir.renameTo(dir) || !isReady(ctx)) return null
            return dir.absolutePath
        } catch (_: Exception) {
            zipFile.delete()
            return null
        }
    }
}
