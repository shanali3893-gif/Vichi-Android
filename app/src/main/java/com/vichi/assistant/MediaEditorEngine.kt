package com.vichi.assistant

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

class MediaEditorEngine(private val context: Context) {

    fun getLatestMedia(type: String): String {
        val isVideo = type.lowercase().contains("video")
        val baseUri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val proj = if (isVideo) {
            arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION, MediaStore.Video.Media.SIZE)
        } else {
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.SIZE)
        }
        try {
            context.contentResolver.query(baseUri, proj, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                if (c.moveToFirst()) {
                    val uri = ContentUris.withAppendedId(baseUri, c.getLong(0))
                    val name = c.getString(1) ?: "media"
                    val obj = JSONObject().put("ok", true).put("uri", uri.toString()).put("name", name)
                    if (isVideo) {
                        obj.put("durationMs", c.getLong(2)).put("sizeKB", c.getLong(3) / 1024)
                    } else {
                        obj.put("sizeKB", c.getLong(2) / 1024)
                    }
                    return obj.toString()
                }
            }
        } catch (e: Exception) {
            return JSONObject().put("ok", false).put("message", e.message).toString()
        }
        return JSONObject().put("ok", false).put("message", "Koi media file nahi mili").toString()
    }

    @OptIn(UnstableApi::class)
    fun editVideo(uriStr: String, startMs: Long, endMs: Long, mute: Boolean, compress: Boolean, speed: Float, onDone: (String) -> Unit) {
        Handler(Looper.getMainLooper()).post {
            try {
                val uri = Uri.parse(uriStr)
                val outName = "VICHI_${System.currentTimeMillis()}.mp4"
                val tmpFile = File(context.cacheDir, outName)

                val itemBuilder = MediaItem.Builder().setUri(uri)
                if (endMs > startMs && endMs > 0) {
                    itemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs.coerceAtLeast(0))
                            .setEndPositionMs(endMs)
                            .build()
                    )
                }

                val editedBuilder = EditedMediaItem.Builder(itemBuilder.build()).setRemoveAudio(mute)
                val audioProcs = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
                val videoFx = mutableListOf<androidx.media3.common.Effect>()
                val spd = speed.coerceIn(0.25f, 4.0f)
                if (kotlin.math.abs(spd - 1.0f) > 0.05f) {
                    val sp = object : androidx.media3.common.audio.SpeedProvider {
                        override fun getSpeed(timeUs: Long): Float = spd
                        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = androidx.media3.common.C.TIME_UNSET
                    }
                    if (!mute) audioProcs.add(androidx.media3.common.audio.SpeedChangingAudioProcessor(sp))
                    videoFx.add(androidx.media3.effect.SpeedChangeEffect(sp))
                }
                if (compress) videoFx.add(Presentation.createForHeight(720))
                if (audioProcs.isNotEmpty() || videoFx.isNotEmpty()) {
                    editedBuilder.setEffects(Effects(audioProcs, videoFx))
                }

                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            val savedUri = saveFileToMediaStore(tmpFile, outName, "video/mp4", MediaStore.Video.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_MOVIES)
                            tmpFile.delete()
                            onDone(JSONObject().put("ok", savedUri != null).put("uri", savedUri ?: "").put("name", outName).toString())
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            tmpFile.delete()
                            onDone(JSONObject().put("ok", false).put("message", exportException.message ?: "Video edit failed").toString())
                        }
                    })
                    .build()

                transformer.start(editedBuilder.build(), tmpFile.absolutePath)
            } catch (e: Exception) {
                onDone(JSONObject().put("ok", false).put("message", e.message ?: "Video error").toString())
            }
        }
    }

    fun editPhotoFilter(uriStr: String, filter: String): String {
        return try {
            val bmp = loadScaledBitmap(Uri.parse(uriStr), 1600) ?: return JSONObject().put("ok", false).put("message", "Photo load nahi hui").toString()
            val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint()
            val cm = ColorMatrix()
            when (filter.lowercase()) {
                "bw", "grayscale" -> cm.setSaturation(0f)
                "warm" -> cm.setScale(1.12f, 1.03f, 0.90f, 1f)
                "cyber" -> cm.setScale(0.85f, 1.10f, 1.25f, 1f)
                "bright" -> cm.set(floatArrayOf(1.15f,0f,0f,0f,18f, 0f,1.15f,0f,0f,18f, 0f,0f,1.15f,0f,18f, 0f,0f,0f,1f,0f))
                else -> cm.setSaturation(1.35f)
            }
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(bmp, 0f, 0f, paint)
            val name = "VICHI_${filter}_${System.currentTimeMillis()}.jpg"
            val saved = saveBitmapToGallery(out, name)
            bmp.recycle(); out.recycle()
            JSONObject().put("ok", saved != null).put("uri", saved ?: "").put("name", name).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("message", e.message).toString()
        }
    }

    fun readPhotoBase64(uriStr: String): String {
        return try {
            val bmp = loadScaledBitmap(Uri.parse(uriStr), 1024) ?: return JSONObject().put("ok", false).toString()
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            bmp.recycle()
            JSONObject().put("ok", true).put("base64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("message", e.message).toString()
        }
    }

    fun saveBase64Photo(b64: String, prefix: String): String {
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return JSONObject().put("ok", false).toString()
            val name = "${prefix}_${System.currentTimeMillis()}.jpg"
            val saved = saveBitmapToGallery(bmp, name)
            bmp.recycle()
            JSONObject().put("ok", saved != null).put("uri", saved ?: "").put("name", name).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("message", e.message).toString()
        }
    }

    private fun loadScaledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
        val realOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, realOpts) }
    }

    private fun saveBitmapToGallery(bmp: Bitmap, name: String): String? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/VICHI")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return uri.toString()
    }

    private fun saveFileToMediaStore(file: File, name: String, mime: String, collection: Uri, dir: String): String? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/VICHI")
        }
        val uri = context.contentResolver.insert(collection, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        return uri.toString()
    }
}
