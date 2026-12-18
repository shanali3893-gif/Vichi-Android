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
- Tabs at bottom: Chats, Updates, Communities, Calls.
- Search bar at top: text/desc "Ask Meta AI or Search" or "Search". Tap it -> typeText contact name -> tap matching contact row (NEVER tap the Search EditText itself).
- Inside chat: EditText at bottom ("Message") -> typeText message -> ALWAYS return action="confirm_send" targeting "Send"."""
            s.contains("com.instagram") -> """
Instagram Playbook:
- Bottom bar tabs (left to right): Home, Search and explore, Create, Reels, Profile.
- If user wants Reels: tap "Reels" tab first, then scroll "down" (swipes to next reel).
- Inside DMs: top-right "Direct" / "Messages" icon -> Search -> contact -> Message -> confirm_send."""
            s.contains("youtube") -> """
YouTube Playbook:
- Top bar: Search ("Search"). Bottom bar: Home, Shorts, Subscriptions, You.
- To watch Shorts: tap "Shorts" tab -> scroll "down" for next Short."""
            s.contains("musically") || s.contains("tiktok") -> """
TikTok Playbook:
- Opens directly on For You feed; scroll "down" advances to next video. Search icon top-right."""
            s.contains("chrome") -> """
Chrome Playbook:
- Top URL/Search bar ("Search or type web address"): tap -> typeText query -> tap suggestion."""
            else -> """
General Android Playbook:
- If target item/chat isn't visible, tap Search icon/box first and type name, then tap result row below header.
- Scroll "down" moves forward/next; "up" goes back up."""
        }
    }
}
