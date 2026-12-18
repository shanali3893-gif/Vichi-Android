package com.vichi.assistant

import android.content.Context
import org.json.JSONObject

object SocialSkillCache {
    data class PlatformInfo(val name: String, val pkgs: List<String>, val playbook: String)

    val PLATFORMS = listOf(
        PlatformInfo("Instagram", listOf("com.instagram.android"),
            "Tabs: Home, Search and explore, Create, Reels, Profile. Activity(heart)=Notifications, Direct/Messages=DM, Username top-left on Profile=Switch account. Post/Comment/Send needs confirm."),
        PlatformInfo("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
            "Tabs: Home(For You/Following), Friends, Create, Inbox(notifications/DMs), Profile. Top-right Search. Like(heart), Bookmark, Comment, Share on right."),
        PlatformInfo("Facebook", listOf("com.facebook.katana", "com.facebook.lite"),
            "Top tabs: Home, Reels/Video, Friends, Marketplace, Notifications(bell), Menu. Top-right Search Facebook & Messenger."),
        PlatformInfo("X", listOf("com.twitter.android"),
            "Bottom tabs: Home, Search/Explore, Grok, Communities, Notifications, Messages. Blue + FAB = Post. Confirm before Post/Repost/Reply."),
        PlatformInfo("Telegram", listOf("org.telegram.messenger", "org.telegram.messenger.web"),
            "Top-right Search icon finds users/channels/groups. Tap chat -> Message EditText -> confirm before Send."),
        PlatformInfo("Reddit", listOf("com.reddit.frontpage"),
            "Bottom tabs: Home, Communities, Create, Chat, Inbox. Top-right Search."),
        PlatformInfo("Threads", listOf("com.instagram.barcelona"),
            "Bottom tabs: Home, Search, Create, Activity, Profile."),
        PlatformInfo("LinkedIn", listOf("com.linkedin.android"),
            "Bottom tabs: Home, My Network, Post, Notifications, Jobs. Top Search bar."),
        PlatformInfo("Snapchat", listOf("com.snapchat.android"),
            "Bottom tabs: Map, Chat, Camera, Stories, Spotlight."),
        PlatformInfo("Pinterest", listOf("com.pinterest"),
            "Bottom tabs: Home, Search, Create, Notifications, Saved.")
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_social_skills", Context.MODE_PRIVATE)

    fun detectPlatform(goal: String, ctx: Context): PlatformInfo? {
        val l = goal.lowercase()
        PLATFORMS.firstOrNull { l.contains(it.name.lowercase()) || (it.name == "Instagram" && l.contains("insta")) || (it.name == "Facebook" && Regex("\\bfb\\b").containsMatchIn(l)) || (it.name == "X" && Regex("\\b(x par|twitter)\\b").containsMatchIn(l)) }?.let { return it }
        val curPkg = try { JSONObject(VichiAccessibilityService.instance?.dumpScreenTree() ?: "{}").optString("package") } catch (_: Exception) { "" }
        return PLATFORMS.firstOrNull { curPkg in it.pkgs }
    }

    fun resolvePackage(p: PlatformInfo, ctx: Context): String? {
        val pm = ctx.packageManager
        for (pkg in p.pkgs) if (pm.getLaunchIntentForPackage(pkg) != null) return pkg
        return AppFinder.search(ctx, p.name, 1).firstOrNull()?.pkg
    }

    fun learnSelector(ctx: Context, pkg: String, action: String, target: String) {
        if (pkg.isBlank() || target.isBlank()) return
        prefs(ctx).edit().putString("${pkg}_$action", target).apply()
    }

    fun getSelector(ctx: Context, pkg: String, action: String): String? =
        prefs(ctx).getString("${pkg}_$action", null)?.takeIf { it.isNotBlank() }

    fun recordUsage(ctx: Context, plat: String, action: String) {
        val p = prefs(ctx); val k = "cnt_${plat}_$action"
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply()
    }
}
