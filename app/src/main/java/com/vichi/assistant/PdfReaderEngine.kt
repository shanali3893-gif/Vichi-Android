package com.vichi.assistant

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.MediaStore
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class PdfReaderEngine(private val ctx: Context) {

    fun findPdfs(query: String, limit: Int): String {
        val q = query.trim().lowercase()
        val arr = JSONArray()
        val uri = MediaStore.Files.getContentUri("external")
        val cols = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE
        )
        val sel = "${MediaStore.Files.FileColumns.MIME_TYPE}='application/pdf'"
        try {
            ctx.contentResolver.query(uri, cols, sel, null, "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { c ->
                while (c.moveToNext() && arr.length() < limit.coerceIn(1, 25)) {
                    val name = c.getString(1) ?: "document.pdf"
                    if (q.isNotEmpty() && !name.lowercase().contains(q)) continue
                    val itemUri = ContentUris.withAppendedId(uri, c.getLong(0))
                    arr.put(JSONObject().put("uri", itemUri.toString()).put("name", name).put("sizeKB", c.getLong(2) / 1024L))
                }
            }
        } catch (e: Exception) {
            return JSONObject().put("ok", false).put("message", e.message ?: "PDF scan error").toString()
        }
        return JSONObject().put("ok", true).put("items", arr).toString()
    }

    fun renderPdfPageBase64(uriStr: String, pageIdx: Int): String {
        var pfd: android.os.ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            pfd = ctx.contentResolver.openFileDescriptor(Uri.parse(uriStr), "r")
                ?: return JSONObject().put("ok", false).put("message", "PDF open nahi hui").toString()
            renderer = PdfRenderer(pfd)
            val total = renderer.pageCount
            if (total <= 0) return JSONObject().put("ok", false).put("message", "PDF khali hai").toString()
            val idx = pageIdx.coerceIn(0, total - 1)
            page = renderer.openPage(idx)
            val maxW = 960
            val sc = if (page.width > maxW) maxW.toFloat() / page.width else 1f
            val w = (page.width * sc).toInt().coerceAtLeast(1)
            val h = (page.height * sc).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            bmp.recycle()
            JSONObject().put("ok", true).put("page", idx).put("pageCount", total)
                .put("b64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("message", e.message ?: "PDF render error").toString()
        } finally {
            try { page?.close() } catch (_: Exception) {}
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }
}
