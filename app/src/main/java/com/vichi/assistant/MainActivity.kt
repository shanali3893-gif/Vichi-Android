package com.vichi.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.webkit.*
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    lateinit var webView: WebView
    private lateinit var bridge: VichiBridge
    private var speechRecognizer: SpeechRecognizer? = null
    private var deleteCallback: ((Boolean, String) -> Unit)? = null

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val deleteLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            val ok = res.resultCode == Activity.RESULT_OK
            deleteCallback?.invoke(ok, if (ok) "Deleted successfully." else "Delete cancelled by user.")
            deleteCallback = null
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { request.grant(request.resources) }
            }
        }

        requestCorePermissions()
        webView.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
    }

    private fun requestCorePermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= 33) {
            perms.add(Manifest.permission.READ_MEDIA_IMAGES)
            perms.add(Manifest.permission.READ_MEDIA_VIDEO)
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val needed = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        }
    }

    fun evalJs(js: String) {
        runOnUiThread { webView.evaluateJavascript(js, null) }
    }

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
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    evalJs("window.__onNativeVoiceState && window.__onNativeVoiceState('listening');")
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    evalJs("window.__onNativeVoiceState && window.__onNativeVoiceState('processing');")
                }
                override fun onError(error: Int) {
                    evalJs("window.__onNativeVoiceError && window.__onNativeVoiceError('Speech error code: $error');")
                }
                override fun onResults(results: Bundle?) {
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = list?.firstOrNull() ?: ""
                    val safe = JSONObject.quote(text)
                    evalJs("window.__onNativeVoiceResult && window.__onNativeVoiceResult($safe);")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang.isBlank()) "en-IN" else lang)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        }
    }

    fun stopNativeVoice() {
        runOnUiThread {
            speechRecognizer?.stopListening()
            evalJs("window.__onNativeVoiceState && window.__onNativeVoiceState('idle');")
        }
    }

    fun requestDeleteUris(uris: List<Uri>, onResult: (Boolean, String) -> Unit) {
        if (uris.isEmpty()) {
            onResult(true, "Nothing to delete.")
            return
        }
        runOnUiThread {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                deleteCallback = onResult
                val pi = MediaStore.createDeleteRequest(contentResolver, uris)
                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } else {
                var count = 0
                for (u in uris) {
                    try { count += contentResolver.delete(u, null, null) } catch (_: Exception) {}
                }
                onResult(count > 0, "Deleted $count duplicate files.")
            }
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        bridge.shutdown()
        super.onDestroy()
    }
}
