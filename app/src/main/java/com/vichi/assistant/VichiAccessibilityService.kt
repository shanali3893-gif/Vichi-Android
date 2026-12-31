package com.vichi.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

class VichiAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: VichiAccessibilityService? = null
    }

    private var scrOffReg = false
    private val scrOff = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { AppLockStore.clearSession() } }
    override fun onServiceConnected() {
        super.onServiceConnected(); instance = this
        try {
            androidx.core.content.ContextCompat.registerReceiver(this, scrOff, IntentFilter(Intent.ACTION_SCREEN_OFF), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
            scrOffReg = true
        } catch (_: Exception) {}
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                val pkg = event.packageName?.toString() ?: return
                AppLockStore.onWindowChanged(this, pkg)
            }
        } catch (_: Exception) {}
    }

    fun dismissHeadsUp(): Boolean {
        return try {
            val dm = resources.displayMetrics
            val cx = dm.widthPixels / 2f
            val startY = dm.heightPixels * 0.18f
            val endY = 8f
            val p = Path().apply { moveTo(cx, startY); lineTo(cx, endY) }
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 120)).build(), null, null)
        } catch (_: Exception) { false }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (scrOffReg) { try { unregisterReceiver(scrOff) } catch (_: Exception) {}; scrOffReg = false }
        instance = null
        super.onDestroy()
    }

    @Volatile private var lastShotMs = 0L

    fun captureScreenBase64(): String {
        if (Build.VERSION.SDK_INT < 30) return ""
        val dt = System.currentTimeMillis() - lastShotMs
        if (dt in 0..1199L) Thread.sleep(1200L - dt)
        lastShotMs = System.currentTimeMillis()
        val latch = java.util.concurrent.CountDownLatch(1)
        var outB64 = ""
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(ss: ScreenshotResult) {
                    try {
                        val buf = ss.hardwareBuffer
                        try {
                            val hw = android.graphics.Bitmap.wrapHardwareBuffer(buf, ss.colorSpace)
                            val sw = hw?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            if (sw != null) {
                                val sc = if (sw.height > 960) 960f / sw.height else 1f
                                val bmp = if (sc < 0.99f) android.graphics.Bitmap.createScaledBitmap(sw, (sw.width * sc).toInt().coerceAtLeast(1), 960, true).also { sw.recycle() } else sw
                                val baos = java.io.ByteArrayOutputStream()
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 66, baos)
                                bmp.recycle()
                                outB64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
                            }
                        } finally { try { buf.close() } catch (_: Exception) {} }
                    } catch (_: Exception) {}
                    latch.countDown()
                }
                override fun onFailure(errorCode: Int) { latch.countDown() }
            })
            latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {}
        return outB64
    }

    fun dumpScreenTree(): String {
        val root = rootInActiveWindow ?: return JSONObject().put("ok", false).put("error", "No active window").toString()
        val arr = JSONArray()
        collectNodes(root, arr, 75)
        return JSONObject()
            .put("ok", true)
            .put("package", root.packageName?.toString() ?: "")
            .put("nodes", arr)
            .toString()
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, arr: JSONArray, limit: Int) {
        if (node == null || arr.length() >= limit) return
        val text = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val hint = if (Build.VERSION.SDK_INT >= 26) node.hintText?.toString()?.trim() ?: "" else ""
        if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                arr.put(JSONObject().apply {
                    if (text.isNotEmpty()) put("text", text.take(80))
                    if (desc.isNotEmpty()) put("desc", desc.take(80))
                    if (hint.isNotEmpty()) put("hint", hint.take(50))
                    put("clickable", node.isClickable)
                    put("editable", node.isEditable)
                    if (node.isCheckable) put("checked", node.isChecked)
                    if (Build.VERSION.SDK_INT >= 30 && !node.stateDescription.isNullOrBlank()) put("state", node.stateDescription.toString().take(24))
                    val cn = node.className?.toString()?.substringAfterLast('.') ?: ""
                    if (cn.isNotEmpty()) put("cls", cn)
                    put("cx", rect.centerX())
                    put("cy", rect.centerY())
                })
            }
        }
        for (i in 0 until node.childCount) {
            if (arr.length() >= limit) break
            collectNodes(node.getChild(i), arr, limit)
        }
    }

    fun clickByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val q = target.trim().lowercase()
        val matches = root.findAccessibilityNodeInfosByText(target)
        if (!matches.isNullOrEmpty()) {
            val ordered = matches.sortedBy { m ->
                val txt = m.text?.toString()?.trim()?.lowercase() ?: ""
                val cls = m.className?.toString() ?: ""
                when {
                    m.isEditable -> 4
                    txt == q && !cls.endsWith("ImageView") -> 0
                    !cls.endsWith("ImageView") -> 1
                    else -> 2
                }
            }
            for (m in ordered) {
                var cur: AccessibilityNodeInfo? = m
                while (cur != null) {
                    if (cur.isClickable) {
                        if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                        val r = Rect(); cur.getBoundsInScreen(r)
                        if (r.width() > 0 && r.height() > 0) return clickAt(r.centerX().toFloat(), r.centerY().toFloat())
                    }
                    cur = cur.parent
                }
                val r = Rect(); m.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) return clickAt(r.centerX().toFloat(), r.centerY().toFloat())
            }
        }
        val byDesc = findNodeByDescOrHint(root, q)
        if (byDesc != null) {
            val rect = Rect(); byDesc.getBoundsInScreen(rect)
            return clickAt(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        return false
    }

    private fun findNodeByDescOrHint(node: AccessibilityNodeInfo?, q: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val d = node.contentDescription?.toString()?.lowercase() ?: ""
        val h = if (Build.VERSION.SDK_INT >= 26) node.hintText?.toString()?.lowercase() ?: "" else ""
        if (d == q) return node
        if (!node.isEditable && (d.contains(q) || h.contains(q))) return node
        for (i in 0 until node.childCount) {
            val found = findNodeByDescOrHint(node.getChild(i), q)
            if (found != null) return found
        }
        return null
    }

    fun clickAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    @JvmOverloads
    fun typeText(text: String, targetHint: String?, submit: Boolean = false): Boolean {
        val root = rootInActiveWindow ?: return false
        var target: AccessibilityNodeInfo? = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (target == null || !target.isEditable) {
            target = findEditable(root, targetHint?.lowercase()?.takeIf { it.isNotBlank() }) ?: findEditable(root, null)
        }
        if (target == null) return false
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok && submit && Build.VERSION.SDK_INT >= 30) {
            try { Thread.sleep(240); target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) } catch (_: Exception) {}
        }
        return ok
    }

    private fun findEditable(node: AccessibilityNodeInfo?, hintQ: String?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) {
            if (hintQ == null) return node
            val h = if (Build.VERSION.SDK_INT >= 26) node.hintText?.toString()?.lowercase() ?: "" else ""
            val t = node.text?.toString()?.lowercase() ?: ""
            if (h.contains(hintQ) || t.contains(hintQ)) return node
        }
        for (i in 0 until node.childCount) {
            val f = findEditable(node.getChild(i), hintQ)
            if (f != null) return f
        }
        return null
    }

    fun scroll(dir: String): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val cy = dm.heightPixels / 2f
        val path = Path().apply {
            when (dir.lowercase()) {
                "up" -> { moveTo(cx, cy * 0.6f); lineTo(cx, cy * 1.4f) }
                "left" -> { moveTo(cx * 1.6f, cy); lineTo(cx * 0.4f, cy) }
                "right" -> { moveTo(cx * 0.4f, cy); lineTo(cx * 1.6f, cy) }
                else -> { moveTo(cx, cy * 1.4f); lineTo(cx, cy * 0.6f) }
            }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun runGlobal(actionName: String): Boolean {
        return when (actionName.lowercase()) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "notifications" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            "lock" -> if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) else false
            else -> false
        }
    }
}
