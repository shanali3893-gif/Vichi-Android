package com.vichi.assistant

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class GallerySearchEngine(private val ctx: Context) {

    fun searchThumbs(type: String, query: String, offset: Int, limit: Int): String {
        val isVid = type.lowercase().contains("video")
        val baseUri = if (isVid) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val q = query.trim().lowercase()
        val arr = JSONArray()
        var matched = 0
        var scanned = 0
        val cols = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE)
        try {
            ctx.contentResolver.query(baseUri, cols, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                val bIdx = c.getColumnIndex("bucket_display_name")
                while (c.moveToNext() && arr.length() < limit.coerceIn(1, 24)) {
                    val id = c.getLong(0)
                    val name = c.getString(1) ?: "media"
                    val sizeKb = c.getLong(2) / 1024L
                    val album = if (bIdx >= 0) (c.getString(bIdx) ?: "") else ""
                    if (q.isNotEmpty() && !name.lowercase().contains(q) && !album.lowercase().contains(q)) continue
                    scanned++
                    if (matched++ < offset) continue
                    val uri = ContentUris.withAppendedId(baseUri, id)
                    val b64 = thumbBase64(uri, isVid)
                    arr.put(JSONObject().put("uri", uri.toString()).put("name", name).put("album", album).put("sizeKB", sizeKb).put("b64", b64))
                }
            }
        } catch (e: Exception) {
            return JSONObject().put("ok", false).put("message", e.message ?: "Gallery error").toString()
        }
        return JSONObject().put("ok", true).put("scanned", scanned).put("items", arr).toString()
    }

    private fun thumbBase64(uri: Uri, isVid: Boolean): String {
        return try {
            val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= 29) {
                ctx.contentResolver.loadThumbnail(uri, Size(256, 256), null)
            } else if (!isVid) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } else null
            if (bmp == null) return ""
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 72, out)
            bmp.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) { "" }
    }

    fun openMediaUri(uriStr: String): String {
        return try {
            val uri = Uri.parse(uriStr)
            val mime = ctx.contentResolver.getType(uri) ?: "image/*"
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("message", e.message ?: "Open failed").toString()
        }
    }
}
