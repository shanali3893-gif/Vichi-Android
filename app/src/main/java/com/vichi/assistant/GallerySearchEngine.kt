package com.vichi.assistant

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class GallerySearchEngine(private val ctx: Context) {

    fun searchThumbs(type: String, query: String, offset: Int, limit: Int): String {
        val t = type.lowercase()
        val onlyVid = t.contains("video"); val onlyImg = t.contains("image") || t.contains("photo")
        val filesUri = MediaStore.Files.getContentUri("external")
        val sel = when {
            onlyVid -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}"
            onlyImg -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}"
            else -> "(${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        }
        val cols = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME, MediaStore.Files.FileColumns.SIZE, MediaStore.Files.FileColumns.MEDIA_TYPE, MediaStore.Video.VideoColumns.DURATION)
        val q = query.trim().lowercase()
        val arr = JSONArray(); var totalMatched = 0; val maxItems = limit.coerceIn(1, 50)
        try {
            ctx.contentResolver.query(filesUri, cols, sel, null, "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { c ->
                val bIdx = c.getColumnIndex("bucket_display_name")
                while (c.moveToNext()) {
                    val id = c.getLong(0); val name = c.getString(1) ?: "media"; val sizeKb = c.getLong(2) / 1024L
                    val isVid = c.getInt(3) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val durSec = if (isVid) (c.getLong(4) / 1000L) else 0L
                    val album = if (bIdx >= 0) (c.getString(bIdx) ?: "") else ""
                    if (q.isNotEmpty() && !name.lowercase().contains(q) && !album.lowercase().contains(q)) continue
                    val idx = totalMatched++
                    if (idx < offset || arr.length() >= maxItems) continue
                    val base = if (isVid) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val uri = ContentUris.withAppendedId(base, id)
                    arr.put(JSONObject().put("uri", uri.toString()).put("name", name).put("album", album)
                        .put("sizeKB", sizeKb).put("isVideo", isVid).put("durSec", durSec).put("b64", thumbBase64(uri, isVid)))
                }
            }
        } catch (e: Exception) { return JSONObject().put("ok", false).put("message", e.message ?: "Gallery error").toString() }
        return JSONObject().put("ok", true).put("totalCount", totalMatched).put("hasMore", offset + arr.length() < totalMatched).put("items", arr).toString()
    }

    private fun thumbBase64(uri: Uri, isVid: Boolean): String = try {
        var bmp: Bitmap? = null
        if (isVid) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(ctx, uri)
                val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 2000L
                bmp = if (Build.VERSION.SDK_INT >= 27) mmr.getScaledFrameAtTime((dur / 2) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 256, 256) else mmr.getFrameAtTime((dur / 2) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {} finally { try { mmr.release() } catch (_: Exception) {} }
        }
        if (bmp == null && Build.VERSION.SDK_INT >= 29) {
            bmp = ctx.contentResolver.loadThumbnail(uri, Size(192, 192), null)
        } else if (!isVid) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } else {
            @Suppress("DEPRECATION") MediaStore.Video.Thumbnails.getThumbnail(ctx.contentResolver, ContentUris.parseId(uri), MediaStore.Video.Thumbnails.MINI_KIND, null)
        }
        if (bmp == null) "" else {
            val out = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 58, out); bmp.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    } catch (_: Exception) { "" }

    fun openMediaUri(uriStr: String): String = try {
        val uri = Uri.parse(uriStr); val mime = ctx.contentResolver.getType(uri) ?: "image/*"
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        JSONObject().put("ok", true).toString()
    } catch (e: Exception) { JSONObject().put("ok", false).put("message", e.message ?: "Open failed").toString() }
}
