package com.vichi.assistant

import org.json.JSONObject

object VichiAgentHelper {
    fun waitApp(a11y: VichiAccessibilityService, pkgPart: String, maxMs: Long = 5000L): Boolean {
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            val d = a11y.dumpScreenTree()
            if (d.contains("com.android.systemui", true)) {
                Thread.sleep(650)
                continue
            }
            if (d.contains(pkgPart, true) && d.length > 180) {
                Thread.sleep(450)
                return true
            }
            Thread.sleep(380)
        }
        return false
    }

    fun emitStep(agent: String, act: String, msg: String) {
        VichiBubbleService.activeBubble?.setBubbleState(agent.take(3).uppercase(), true)
        MainActivity.activeInstance?.evalJs(
            "window.__onAgentTelemetry && window.__onAgentTelemetry(1, 1, ${JSONObject.quote(agent)}, ${JSONObject.quote(act)}, ${JSONObject.quote(msg)});"
        )
    }
}
