package com.vichi.assistant

object AppPlaybooks {
    fun guideFor(screenJson: String): String {
        val s = screenJson.lowercase()
        return when {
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
