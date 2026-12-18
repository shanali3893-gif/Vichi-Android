package com.vichi.assistant

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

class PhoneAnalyzerEngine(private val ctx: Context) {

    fun getDeviceTelemetry(): String {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val stat = StatFs(Environment.getDataDirectory().path)
        val dm = ctx.resources.displayMetrics
        val ramFreeMb = mi.availMem / 1048576L
        val ramTotalMb = mi.totalMem / 1048576L
        val stoFreeGb = String.format(Locale.US, "%.1f", stat.availableBytes / 1_073_741_824.0)
        val stoTotalGb = String.format(Locale.US, "%.1f", stat.totalBytes / 1_073_741_824.0)
        return JSONObject().put("ok", true)
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("cores", Runtime.getRuntime().availableProcessors())
            .put("ramFreeMB", ramFreeMb).put("ramTotalMB", ramTotalMb)
            .put("storageFreeGB", stoFreeGb).put("storageTotalGB", stoTotalGb)
            .put("screen", "${dm.widthPixels}x${dm.heightPixels}").toString()
    }

    fun listAllApps(): String {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = HashSet<String>()
        val items = mutableListOf<Pair<String, String>>()
        for (ri in pm.queryIntentActivities(main, 0)) {
            val pkg = ri.activityInfo.packageName
            if (!seen.add(pkg) || pkg == ctx.packageName) continue
            items.add(ri.loadLabel(pm).toString() to pkg)
        }
        items.sortBy { it.first.lowercase() }
        val arr = JSONArray()
        for ((lbl, pkg) in items.take(36)) arr.put(JSONObject().put("label", lbl).put("pkg", pkg))
        return JSONObject().put("ok", true).put("count", items.size).put("apps", arr).toString()
    }

    fun scanDownloads(): String {
        var imgs = 0; var vids = 0; var apks = 0; var docs = 0; var arch = 0; var other = 0; var bytes = 0L; var messy = 0
        val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val files = dlDir?.listFiles()
        if (files != null && files.isNotEmpty()) {
            for (f in files) {
                if (f.isDirectory) continue
                messy++; bytes += f.length()
                val ext = f.extension.lowercase()
                when {
                    ext in listOf("jpg", "jpeg", "png", "webp", "gif") -> imgs++
                    ext in listOf("mp4", "mkv", "mov", "webm") -> vids++
                    ext == "apk" -> apks++
                    ext in listOf("pdf", "doc", "docx", "txt", "xlsx", "pptx") -> docs++
                    ext in listOf("zip", "rar", "7z", "tar", "gz") -> arch++
                    else -> other++
                }
            }
        } else if (Build.VERSION.SDK_INT >= 29) {
            try {
                ctx.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.SIZE), null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        messy++; bytes += c.getLong(1)
                        val ext = (c.getString(0) ?: "").substringAfterLast('.', "").lowercase()
                        when {
                            ext in listOf("jpg", "jpeg", "png", "webp") -> imgs++
                            ext in listOf("mp4", "mkv", "mov") -> vids++
                            ext == "apk" -> apks++
                            ext in listOf("pdf", "doc", "docx", "txt") -> docs++
                            ext in listOf("zip", "rar", "7z") -> arch++
                            else -> other++
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        val mb = String.format(Locale.US, "%.1f", bytes / 1048576.0)
        return JSONObject().put("ok", true).put("total", messy).put("sizeMB", mb)
            .put("images", imgs).put("videos", vids).put("apks", apks).put("docs", docs).put("archives", arch).put("other", other).toString()
    }

    fun organizeDownloads(): String {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            return JSONObject().put("ok", false).put("needAllFiles", true).put("message", "Downloads organise karne ke liye PERMS mein All Files Access allow karein.").toString()
        }
        val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: return JSONObject().put("ok", false).put("message", "Downloads folder nahi mila").toString()
        var moved = 0
        for (f in (dlDir.listFiles() ?: emptyArray())) {
            if (f.isDirectory || f.name.startsWith(".")) continue
            val ext = f.extension.lowercase()
            val sub = when {
                ext in listOf("jpg", "jpeg", "png", "webp", "gif") -> "Images"
                ext in listOf("mp4", "mkv", "mov", "webm") -> "Videos"
                ext == "apk" -> "APKs"
                ext in listOf("pdf", "doc", "docx", "txt", "xlsx", "pptx") -> "Documents"
                ext in listOf("zip", "rar", "7z", "tar", "gz") -> "Archives"
                else -> "Misc"
            }
            val dstDir = File(dlDir, sub).apply { mkdirs() }
            var dst = File(dstDir, f.name)
            if (dst.exists()) dst = File(dstDir, "${System.currentTimeMillis()}_${f.name}")
            if (f.renameTo(dst)) moved++
        }
        return JSONObject().put("ok", true).put("moved", moved).toString()
    }

    fun saveDownloadFile(fileName: String, content: String): String = try {
        val clean = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "vichi_page.html" }
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = android.content.ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, clean)
                put(MediaStore.Downloads.MIME_TYPE, if (clean.endsWith(".html")) "text/html" else "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VICHI")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
            if (uri != null) ctx.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "VICHI").apply { mkdirs() }
            File(dir, clean).writeText(content)
        }
        JSONObject().put("ok", true).put("name", clean).toString()
    } catch (e: Exception) { JSONObject().put("ok", false).put("message", e.message ?: "Save failed").toString() }

    fun getSystemLevels(): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val volPct = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / maxV
        val briRaw = try { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) } catch (_: Exception) { 128 }
        val briPct = ((briRaw * 100) / 255).coerceIn(5, 100)
        return JSONObject().put("volPct", volPct).put("briPct", briPct)
            .put("hasMic", ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            .put("hasWrite", Settings.System.canWrite(ctx))
            .put("hasAllFiles", if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true)
            .put("hasA11y", VichiAccessibilityService.instance != null).toString()
    }
}
