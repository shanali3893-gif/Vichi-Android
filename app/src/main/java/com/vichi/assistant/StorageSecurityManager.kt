package com.vichi.assistant

import android.content.ContentUris
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class StorageSecurityManager(private val context: Context) {

    private var pendingDuplicates: List<Uri> = emptyList()

    fun scanDuplicates(): String {
        val bySize = HashMap<Long, MutableList<Pair<Uri, String>>>()
        collectMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, bySize)
        collectMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, bySize)

        val toDelete = mutableListOf<Uri>()
        val preview = JSONArray()
        var wastedBytes = 0L

        for ((size, items) in bySize) {
            if (items.size < 2) continue
            val seenHashes = HashSet<String>()
            for ((uri, name) in items) {
                val hash = md5Of(uri) ?: continue
                if (!seenHashes.add(hash)) {
                    toDelete.add(uri)
                    wastedBytes += size
                    if (preview.length() < 12) {
                        preview.put(JSONObject().put("name", name).put("sizeKB", size / 1024))
                    }
                }
            }
        }
        pendingDuplicates = toDelete
        val wastedMB = String.format(java.util.Locale.US, "%.2f", wastedBytes / (1024.0 * 1024.0))
        return JSONObject()
            .put("ok", true)
            .put("duplicateCount", toDelete.size)
            .put("wastedMB", wastedMB)
            .put("items", preview)
            .toString()
    }

    fun getDuplicateUrisToDelete(): List<Uri> = pendingDuplicates

    private fun collectMedia(contentUri: Uri, map: HashMap<Long, MutableList<Pair<Uri, String>>>) {
        val proj = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE)
        val sort = "${MediaStore.MediaColumns.DATE_ADDED} ASC"
        try {
            context.contentResolver.query(contentUri, proj, null, null, sort)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                while (c.moveToNext()) {
                    val size = c.getLong(sizeCol)
                    if (size <= 4096L) continue
                    val uri = ContentUris.withAppendedId(contentUri, c.getLong(idCol))
                    val name = c.getString(nameCol) ?: "file"
                    map.getOrPut(size) { mutableListOf() }.add(uri to name)
                }
            }
        } catch (_: Exception) {}
    }

    private fun md5Of(uri: Uri): String? {
        return try {
            val md = MessageDigest.getInstance("MD5")
            val buf = ByteArray(16384)
            context.contentResolver.openInputStream(uri)?.use { ins ->
                var read: Int
                var total = 0
                while (ins.read(buf).also { read = it } != -1 && total < 2_000_000) {
                    md.update(buf, 0, read)
                    total += read
                }
            } ?: return null
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) { null }
    }

    @Suppress("DEPRECATION")
    fun scanAppsForMalware(): String {
        val pm = context.packageManager
        val pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        val flagged = JSONArray()
        var scanned = 0

        for (pkg in pkgs) {
            val ai = pkg.applicationInfo ?: continue
            if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
            if (pkg.packageName == context.packageName) continue
            scanned++

            val perms = pkg.requestedPermissions?.toSet() ?: emptySet()
            val installer = try {
                if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg.packageName).installingPackageName
                else pm.getInstallerPackageName(pkg.packageName)
            } catch (_: Exception) { null }

            var score = 0
            val reasons = mutableListOf<String>()
            val sideloaded = installer == null || (installer != "com.android.vending" && !installer.contains("xiaomi") && !installer.contains("samsung"))

            if (sideloaded) { score += 1; reasons.add("Unknown/Sideloaded source") }
            if (perms.contains("android.permission.READ_SMS") && perms.contains("android.permission.INTERNET")) {
                score += 3; reasons.add("SMS + Internet access")
            }
            if (perms.contains("android.permission.BIND_ACCESSIBILITY_SERVICE") && sideloaded) {
                score += 3; reasons.add("Sideloaded Accessibility control")
            }
            if (perms.contains("android.permission.SYSTEM_ALERT_WINDOW") && perms.contains("android.permission.REQUEST_INSTALL_PACKAGES")) {
                score += 2; reasons.add("Overlay + Silent APK install capability")
            }
            if (perms.contains("android.permission.RECORD_AUDIO") && perms.contains("android.permission.CAMERA") && sideloaded) {
                score += 2; reasons.add("Sideloaded Camera + Mic access")
            }

            if (score >= 3) {
                val appLabel = pm.getApplicationLabel(ai).toString()
                flagged.put(JSONObject()
                    .put("name", appLabel)
                    .put("pkg", pkg.packageName)
                    .put("risk", if (score >= 5) "HIGH" else "MEDIUM")
                    .put("reasons", reasons.joinToString(", "))
                )
            }
        }
        return JSONObject()
            .put("ok", true)
            .put("scannedApps", scanned)
            .put("flaggedCount", flagged.length())
            .put("flagged", flagged)
            .toString()
    }
}
