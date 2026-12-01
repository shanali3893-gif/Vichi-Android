package com.vichi.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

class VichiAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: VichiAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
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
        val matches = root.findAccessibilityNodeInfosByText(target)
        if (!matches.isNullOrEmpty()) {
            for (m in matches) {
                var cur: AccessibilityNodeInfo? = m
                while (cur != null) {
                    if (cur.isClickable) {
                        return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    cur = cur.parent
                }
            }
        }
        val byDesc = findNodeByDescOrHint(root, target.lowercase())
        if (byDesc != null) {
            val rect = Rect()
            byDesc.getBoundsInScreen(rect)
            return clickAt(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        return false
    }

    private fun findNodeByDescOrHint(node: AccessibilityNodeInfo?, q: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val d = node.contentDescription?.toString()?.lowercase() ?: ""
        val h = if (Build.VERSION.SDK_INT >= 26) node.hintText?.toString()?.lowercase() ?: "" else ""
        if (0

