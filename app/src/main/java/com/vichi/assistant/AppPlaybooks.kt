package com.vichi.assistant

object AppPlaybooks {
    fun guideFor(screenJson: String): String {
        val s = screenJson.lowercase()
        return when {
            s.contains("cloudstream") -> """
CloudStream Playbook:
- Bottom 5 tabs (left->right): Home (0.10,0.96), Search (0.30,0.96), Library (0.50,0.96), Downloads (0.70,0.96), Settings (0.90,0.96).
- Search screen: Category pills (Movies, TV Series, Anime, Asian Dramas, Cartoons), Search box ("Search..."), Filter sliders top-right.
- Results grouped by servers (AnimeDubHindi, ToonHub4u, MovieBox, MultiMovies). Prefer Hindi/Dub servers first; if a server fails ("No links"/"Error"), go back and try next server.
- Detail screen: Play / Resume button, Download (requires confirm_send), Bookmark button (Watching / Plan to Watch / Favorites).
- Player: Sources (switch audio/Hindi/quality 360p-480p on slow net), Subtitles, Next Episode."""
            s.contains("com.whatsapp") -> """
WhatsApp Playbook:
- Tabs at bottom: Chats, Updates (Statuses live here!), Communities, Calls.
- To view someone's Status: tap "Updates" tab -> tap contact name under Status/Recent updates.
- Search bar at top: text/desc "Ask Meta AI or Search" or "Search". Tap it -> typeText contact name -> tap matching contact row (NEVER tap the Search EditText itself).
- Inside chat: EditText at bottom ("Message") -> typeText message -> ALWAYS return action="confirm_send" targeting "Send"."""
            s.contains("com.instagram") -> """
Instagram Playbook:
- Bottom bar tabs (left to right): Home, Search and explore, Create, Reels, Profile.
- If user wants Reels: tap "Reels" tab first, then scroll "down" (swipes to next reel).
- Inside DMs: top-right "Direct" / "Messages" icon -> Search -> contact -> Message -> confirm_send."""
            s.contains("com.google.android.gm") -> "Gmail: Top Search in mail, drawer has Spam/Trash. Confirm before deleting."
            s.contains("apps.docs") -> "Drive/Docs: Search Docs/Drive at top, bottom tabs Home/Starred/Shared/Files, + FAB creates Docs/Slides/Sheets/Folder."
            s.contains("vending") -> "Play Store: Bottom tabs Games/Apps/Search/You. Search apps & games at top. Confirm before Install."
            s.contains("chatgpt") -> "ChatGPT: Ask ChatGPT box at bottom, + attaches Camera/Photos/Files/Think harder."
            s.contains("jazzworld") || s.contains("simosa") -> "Simosa (com.jazz.jazzworld): NEVER press Home/Launcher or search tamasha! On Home/Daily Rewards tap Claim it Now!, Day 1/2/3 card, 25 MB, Claim, or Collect. If already claimed, report honest status."
            s.contains("zong") -> "My Zong: Home shows MBs & Step Counter, Bundles/Streak for daily Free MB claim."
            s.contains("camera") -> "Camera: Modes Panorama/Portrait/Pro/Photo/Video/Slow motion/More(Night pro,QR,Time lapse). Gear top-right."
            s.contains("youtube") -> """
YouTube 2026 Playbook:
- Bottom 4 tabs: Home (0.12,0.96), Shorts (0.37,0.96), Create+ (0.62,0.96), You (0.87,0.96).
- Top bar: Notifications bell (0.83,0.07), Search (0.94,0.07) -> "Search YouTube" EditText + IME_ENTER.
- Player top overlay: Minimize, Autoplay, Cast, CC/Captions (0.82,0.065), Settings Gear (0.94,0.065 -> Audio Track / Quality / Captions), Fullscreen (0.94,0.26).
- Below video: Subscribe, Like, Dislike, Share, Download (needs confirm).
- You tab: Accounts switcher (0.18,0.07), Downloads, Settings."""
            s.contains("musically") || s.contains("tiktok") -> """
TikTok Playbook:
- Opens directly on For You feed; scroll "down" advances to next video. Search icon top-right."""
            s.contains("chrome") -> """
Chrome Playbook:
- Top URL/Search bar ("Search or type web address"): tap -> typeText query -> tap suggestion."""
            else -> SocialSkillCache.PLATFORMS.firstOrNull { p -> p.pkgs.any { s.contains(it) } }?.let { "${it.name} Playbook: ${it.playbook}" } ?: """
General Android Playbook:
- If target item/chat isn't visible, tap Search icon/box first and type name, then tap result row below header.
- Scroll "down" moves forward/next; "up" goes back up."""
        }
    }
}
