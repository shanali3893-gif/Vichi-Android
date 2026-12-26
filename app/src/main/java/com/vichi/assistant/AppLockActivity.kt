package com.vichi.assistant

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

class AppLockActivity : AppCompatActivity() {

    private var targetPkg = ""
    private var entered = ""
    private lateinit var dotsTv: TextView
    private lateinit var msgTv: TextView
    private lateinit var appTv: TextView
    private var d = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        d = resources.displayMetrics.density
        targetPkg = intent.getStringExtra("pkg") ?: ""
        buildUi()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { goHome() }
        })
        if (AppLockStore.isBioEnabled(this)) tryBiometric()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        targetPkg = intent.getStringExtra("pkg") ?: targetPkg
        entered = ""; refreshDots(); updateAppLabel()
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun boxBg(hex: String) = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(Color.parseColor("#041422")); setStroke(dp(1), Color.parseColor(hex)) }

    private fun updateAppLabel() {
        val lbl = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(targetPkg, 0)).toString() } catch (_: Exception) { "Protected App" }
        appTv.text = "$lbl // LOCKED"
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#02060B")); setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val title = TextView(this).apply { text = "V.I.C.H.I // APP LOCK"; textSize = 16f; setTextColor(Color.parseColor("#00E5FF")); gravity = Gravity.CENTER }
        appTv = TextView(this).apply { textSize = 13f; setTextColor(Color.parseColor("#D8F6FF")); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(14)) }
        updateAppLabel()
        dotsTv = TextView(this).apply { text = "○  ○  ○  ○"; textSize = 26f; setTextColor(Color.parseColor("#00E5FF")); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)) }
        msgTv = TextView(this).apply { text = "PIN ya Fingerprint se kholein"; textSize = 12f; setTextColor(Color.parseColor("#699CB0")); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(18)) }

        root.addView(title); root.addView(appTv); root.addView(dotsTv); root.addView(msgTv)
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("BIO", "0", "DEL"))
        for (r in rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(5), 0, dp(5)) }
            for (k in r) {
                val col = if (k == "BIO") "#34D399" else if (k == "DEL") "#FFB300" else "#00E5FF"
                val btn = TextView(this).apply {
                    text = k; textSize = if (k.length > 1) 13f else 20f; gravity = Gravity.CENTER
                    setTextColor(Color.parseColor(col)); background = boxBg(col)
                    layoutParams = LinearLayout.LayoutParams(dp(74), dp(60)).apply { setMargins(dp(7), 0, dp(7), 0) }
                    setOnClickListener { onKey(k) }
                }
                row.addView(btn)
            }
            root.addView(row)
        }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun onKey(k: String) {
        when (k) {
            "BIO" -> tryBiometric()
            "DEL" -> if (entered.isNotEmpty()) { entered = entered.dropLast(1); refreshDots() }
            else -> if (entered.length < 4) {
                entered += k; refreshDots()
                if (entered.length == 4) {
                    if (AppLockStore.verifyPin(this, entered)) unlockAndClose()
                    else { entered = ""; refreshDots(); msgTv.text = "Galat PIN! Dobara koshish karein"; msgTv.setTextColor(Color.parseColor("#FF3B30")) }
                }
            }
        }
    }

    private fun refreshDots() {
        dotsTv.text = (0 until 4).joinToString("  ") { if (it < entered.length) "●" else "○" }
    }

    private fun tryBiometric() {
        val bm = BiometricManager.from(this)
        if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) != BiometricManager.BIOMETRIC_SUCCESS) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlockAndClose() }
        })
        val info = BiometricPrompt.PromptInfo.Builder().setTitle("V.I.C.H.I // App Lock").setSubtitle(appTv.text.toString()).setNegativeButtonText("Use PIN").build()
        prompt.authenticate(info)
    }

    private fun unlockAndClose() {
        AppLockStore.markUnlocked(targetPkg)
        if (android.os.Build.VERSION.SDK_INT >= 21) finishAndRemoveTask() else finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
