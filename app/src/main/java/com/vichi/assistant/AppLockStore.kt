package com.vichi.assistant

import android.content.Context
import android.content.Intent
import java.security.MessageDigest

object AppLockStore {
    @Volatile var unlockedPkg: String? = null
    @Volatile private var unlockGraceUntilMs = 0L
    @Volatile private var lastLaunchMs = 0L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_applock", Context.MODE_PRIVATE)
    private fun hashPin(pin: String): String = MessageDigest.getInstance("SHA-256")
        .digest(("vichi_salt_" + pin.trim()).toByteArray()).joinToString("") { "%02x".format(it) }

    fun hasPin(ctx: Context): Boolean = !prefs(ctx).getString("pin_hash", "").isNullOrBlank()
    fun setPin(ctx: Context, pin: String): Boolean {
        val p = pin.trim()
        if (!Regex("^\\d{4,6}$").matches(p)) return false
        prefs(ctx).edit().putString("pin_hash", hashPin(p)).apply()
        return true
    }
    fun verifyPin(ctx: Context, pin: String): Boolean {
        val saved = prefs(ctx).getString("pin_hash", "") ?: ""
        return saved.isNotBlank() && saved == hashPin(pin)
    }

    fun isBioEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("bio_on", true)
    fun setBioEnabled(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("bio_on", on).apply() }

    fun getLockedSet(ctx: Context): Set<String> = prefs(ctx).getStringSet("locked", emptySet())?.toSet() ?: emptySet()
    fun isLocked(ctx: Context, pkg: String): Boolean = pkg in getLockedSet(ctx)

    fun setLocked(ctx: Context, pkg: String, lock: Boolean) {
        val next = getLockedSet(ctx).toMutableSet()
        if (lock) next.add(pkg) else next.remove(pkg)
        prefs(ctx).edit().putStringSet("locked", next).apply()
        if (!lock && unlockedPkg == pkg) unlockedPkg = null
    }

    fun markUnlocked(pkg: String) { unlockedPkg = pkg; unlockGraceUntilMs = System.currentTimeMillis() + 1800L }
    fun clearSession() { unlockedPkg = null }

    private fun ignored(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("systemui") || p.contains("inputmethod") || p.contains("gboard") ||
            p.contains("keyboard") || p == "android" || p.contains("biometric") || p.contains("fingerprint") || p.contains("autofill") || p.contains("securitycenter") || p.contains("permissioncontroller") || p.contains("packageinstaller")
    }

    fun onWindowChanged(ctx: Context, pkg: String) {
        if (pkg.isBlank() || pkg == ctx.packageName || ignored(pkg)) return
        val now = System.currentTimeMillis()
        if (unlockedPkg != null && pkg != unlockedPkg) {
            if (now < unlockGraceUntilMs) return
            unlockedPkg = null
        }
        if (!hasPin(ctx) || !isLocked(ctx, pkg) || unlockedPkg == pkg) return
        if (now - lastLaunchMs < 550L) return
        lastLaunchMs = now
        val i = Intent(ctx, AppLockActivity::class.java)
            .putExtra("pkg", pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try { ctx.startActivity(i) } catch (_: Exception) {}
    }
}
