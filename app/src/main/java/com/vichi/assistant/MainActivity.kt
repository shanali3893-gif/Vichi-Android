package com.vichi.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.speech.*
import android.util.Base64
import android.webkit.*
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    companion object {
        @Volatile var activeInstance: MainActivity? = null
    }

    lateinit var webView: WebView
    private lateinit var bridge: VichiBridge
    private var speechRecognizer: SpeechRecognizer? = null
    private var deleteCallback: ((Boolean, String) -> Unit)? = null
    var pendingWakeCmd: String? = null

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val visionLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        if (bmp == null) {
            evalJs("window.__onCameraVisionResult && window.__onCameraVisionResult('');")
            return@registerForActivityResult
        }
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        evalJs("window.__onCameraVisionResult && window.__onCameraVisionResult(${JSONObject.quote(b64)});")
    }

    private val mediaPickLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val mime = contentResolver.getType(uri) ?: ""
            evalJs("window.__onMediaPicked && window.__onMediaPicked(${JSONObject.quote(uri.toString())}, ${JSONObject.quote(mime)});")
        }
    }
    fun launchMediaPicker(type: String) {
        runOnUiThread {
            val m = if (type.lowercase().contains("video")) arrayOf("video/*") else if (type.lowercase().contains("all")) arrayOf("image/*", "video/*") else arrayOf("image/*")
            mediaPickLauncher.launch(m)
        }
    }

    private val deleteLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            val ok = res.resultCode == Activity.RESULT_OK
            deleteCallback?.invoke(ok, if (ok) "Deleted successfully." else "Delete cancelled.")
            deleteCallback = null
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeInstance = this
        webView = WebView(this)
        setContentView(webView)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            databaseEnabled = true
        }

        bridge = VichiBridge(this)
        webView.addJavascriptInterface(bridge, "VichiNative")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (request.origin?.host == "appassets.androidplatform.net") request.grant(request.resources)
                    else request.deny()
                }
            }
        }

        requestCorePermissions()
        if (intent?.getBooleanExtra("wake_triggered", false) == true) {
            pendingWakeCmd = intent.getStringExtra("wake_cmd") ?: ""
        }
        webView.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("wake_triggered", false)) {
            handleWakeTrigger(intent.getStringExtra("wake_cmd") ?: "")
        }
    }

    fun handleWakeTrigger(trailing: String) {
        evalJs("window.__onWakeTriggered && window.__onWakeTriggered(${JSONObject.quote(trailing)});")
    }

    fun launchVisionCamera() {
        try { bridge.stopHandTrack() } catch (_: Exception) {}
        runOnUiThread {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestCorePermissions()
                return@runOnUiThread
            }
            visionLauncher.launch(null)
        }
    }

    private fun requestCorePermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.CALL_PHONE)
        if (Build.VERSION.SDK_INT >= 33) {
            perms.add(Manifest.permission.READ_MEDIA_IMAGES)
            perms.add(Manifest.permission.READ_MEDIA_VIDEO)
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val needed = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    override fun onResume() {
        super.onResume()
        evalJs("window.__onAppResume && window.__onAppResume()")
    }

    fun evalJs(js: String) { runOnUiThread { webView.evaluateJavascript(js, null) } }

    private var nvGen = 0

    fun startNativeVoice(lang: String) {
        runOnUiThread {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestCorePermissions()
                evalJs("window.__onNativeVoiceError && window.__onNativeVoiceError('Microphone permission allow karein');")
                return@runOnUiThread
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                evalJs("window.__onNativeVoiceError && window.__onNativeVoiceError('Google Speech service available nahi hai');")
                return@runOnUiThread
            }
            VichiWakeService.pauseForMic()
            nvGen++
            val gen = nvGen
            val d = if (VichiWakeService.isRunning) 950L else 0L
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (gen == nvGen) beginNativeVoice(lang) }, d)
        }
    }

    private fun beginNativeVoice(lang: String, retried: Boolean = false) {
        try { speechRecognizer?.destroy() } catch (_: Exception) {}
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        var partialText = ""
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { evalJs("window.__onNativeVoiceState && window.__onNativeVoiceState('listening');") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { evalJs("window.__onNativeVoiceState && window.__onNativeVoiceState('processing');") }
            override fun onPartialResults(p: Bundle?) {
                val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                if (t.isNotEmpty()) partialText = t
            }
            override fun onError(e: Int) {
                if (e == 7 && partialText.isNotEmpty()) {
                    VichiWakeService.resumeAfterMic()
                    evalJs("window.__onNativeVoiceResult && window.__onNativeVoiceResult(" + JSONObject.quote(partialText) + ");")
                    return
                }
                if ((e == 5 || e == 8) && !retried) {
                    try { speechRecognizer?.destroy() } catch (_: Exception) {}
                    Handler(Looper.getMainLooper()).postDelayed({ beginNativeVoice(lang, true) }, 450L)
                    return
                }
                VichiWakeService.resumeAfterMic()
                val m = when (e) {
                    7 -> "awaaz samajh nahi aayi, dobara boliye"
                    6 -> "kuch suna nahi, dobara boliye"
                    8 -> "mic busy hai, 2 second baad try karein"
                    9 -> "microphone permission allow karein"
                    3 -> "mic access nahi mil raha"
                    1, 2, 4 -> "internet check karein"
                    else -> "code " + e
                }
                evalJs("window.__onNativeVoiceError && window.__onNativeVoiceError(" + JSONObject.quote("Speech error: " + e + " (" + m + ")") + ");")
            }
            override fun onResults(results: Bundle?) {
                VichiWakeService.resumeAfterMic()
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = AppFinder.pickBestSpeechCandidate(this@MainActivity, list, partialText)
                evalJs("window.__onNativeVoiceResult && window.__onNativeVoiceResult(" + JSONObject.quote(text) + ");")
            }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            val sl = VichiWakeService.resolveLang(this@MainActivity, lang, false)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sl)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, sl)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, this@MainActivity.packageName)
        }
        speechRecognizer?.startListening(i)
    }

    fun stopNativeVoice() { runOnUiThread { nvGen++; speechRecognizer?.stopListening(); VichiWakeService.resumeAfterMic() } }

    fun requestDeleteUris(uris: List<Uri>, onResult: (Boolean, String) -> Unit) {
        if (uris.isEmpty()) { onResult(true, "Nothing to delete."); return }
        runOnUiThread {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                deleteCallback = onResult
                val pi = MediaStore.createDeleteRequest(contentResolver, uris)
                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } else {
                var c = 0
                for (u in uris) try { c += contentResolver.delete(u, null, null) } catch (_: Exception) {}
                onResult(c > 0, "Deleted $c duplicate files.")
            }
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        VichiWakeService.resumeAfterMic()
            speechRecognizer?.destroy()
        bridge.shutdown()
        super.onDestroy()
    }
}
