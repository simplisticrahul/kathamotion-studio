package com.kathamotion.studio

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var webView: WebView
    private lateinit var fullscreenContainer: FrameLayout
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingAudioPermissionRequest: PermissionRequest? = null
    private var lastBackPressMs = 0L

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private data class PendingUpload(
        val fileName: String,
        val mimeType: String,
        val tempFile: File,
        val stream: FileOutputStream
    )

    private val pendingFiles = ConcurrentHashMap<String, PendingUpload>()

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        filePathCallback = null
        val uris = if (result.resultCode == RESULT_OK && result.data != null) {
            val data = result.data!!
            when {
                data.clipData != null -> {
                    Array(data.clipData!!.itemCount) { i -> data.clipData!!.getItemAt(i).uri }
                }
                data.data != null -> arrayOf(data.data!!)
                else -> WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
            }
        } else {
            null
        }
        callback.onReceiveValue(uris)
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingAudioPermissionRequest ?: return@registerForActivityResult
        pendingAudioPermissionRequest = null
        if (granted) {
            req.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
        } else {
            req.deny()
            toast("Microphone permission denied — enable it in Settings to record voiceovers.")
        }
    }

    private val legacyStorageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            toast("Storage permission needed to save files to Downloads on Android 9 and below.")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        window.statusBarColor = Color.parseColor("#111622")
        window.navigationBarColor = Color.parseColor("#111622")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        tts = TextToSpeech(this, this)

        webView = findViewById(R.id.webview)
        fullscreenContainer = findViewById(R.id.fullscreen_container)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            allowContentAccess = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = "$userAgentString KathaMotionAndroid/1.0"
        }

        webView.setBackgroundColor(Color.parseColor("#090c12"))
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.addJavascriptInterface(KathaBridge(), "KathaAndroid")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url.toString()
                return if (
                    url.startsWith("https://appassets.androidplatform.net/") ||
                    url.startsWith("blob:") ||
                    url.startsWith("data:")
                ) {
                    false
                } else {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    } catch (_: Exception) {
                        toast("Cannot open external link")
                    }
                    true
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                injectNativeBridgeShim(view)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    val intent = params.createIntent().apply {
                        val accept = params.acceptTypes.filter { it.isNotBlank() }
                        if (accept.size == 1) {
                            type = accept[0]
                        } else if (accept.size > 1) {
                            type = "*/*"
                            putExtra(Intent.EXTRA_MIME_TYPES, accept.toTypedArray())
                        }
                    }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    filePathCallback = null
                    toast("Unable to open file picker")
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val wantsAudio = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                if (!wantsAudio) {
                    request.deny()
                    return
                }
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED
                ) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else {
                    pendingAudioPermissionRequest = request
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                fullscreenContainer.addView(
                    view,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                fullscreenContainer.visibility = View.VISIBLE
                webView.visibility = View.GONE
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }

            override fun onHideCustomView() {
                hideFullscreenView()
            }
        }

        webView.setDownloadListener(DownloadListener { url, _, _, mimeType, _ ->
            if (url.startsWith("data:") || url.startsWith("blob:")) {
                val guessedName = "kathamotion_${System.currentTimeMillis()}.${extFromMime(mimeType)}"
                val safeUrl = url.replace("\\", "\\\\").replace("'", "\\'")
                val safeName = guessedName.replace("'", "")
                val safeMime = (mimeType ?: "application/octet-stream").replace("'", "")
                webView.evaluateJavascript(
                    "window.__kmNativeSaveUrl && window.__kmNativeSaveUrl('$safeUrl', '$safeName', '$safeMime');",
                    null
                )
            } else {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                    toast("Download link not supported")
                }
            }
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    hideFullscreenView()
                    return
                }
                // Try closing any open modal/menu inside the web studio first
                webView.evaluateJavascript(
                    """
                    (function() {
                      var ids = ["storyboard-modal","cast-sheet-modal","preset-vault-modal","script-gen-modal","shortcuts-modal","vault-modal","script-modal","prompt-modal","projects-modal","thumb-modal","more-menu-pop"];
                      for (var i = 0; i < ids.length; i++) {
                        var el = document.getElementById(ids[i]);
                        if (el && !el.classList.contains("hidden")) {
                          el.classList.add("hidden");
                          return "closed";
                        }
                      }
                      return "none";
                    })();
                    """.trimIndent()
                ) { res ->
                    if (res != "\"closed\"") {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs < 2000) {
                            finish()
                        } else {
                            lastBackPressMs = now
                            toast("Press Back again to exit KathaMotion Studio")
                        }
                    }
                }
            }
        })

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            ttsReady = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        pendingFiles.values.forEach {
            try { it.stream.close() } catch (_: Exception) {}
            try { it.tempFile.delete() } catch (_: Exception) {}
        }
        pendingFiles.clear()
        tts?.stop()
        tts?.shutdown()
        webView.destroy()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        return super.dispatchKeyEvent(event)
    }

    private fun hideFullscreenView() {
        val view = customView ?: return
        fullscreenContainer.removeView(view)
        fullscreenContainer.visibility = View.GONE
        webView.visibility = View.VISIBLE
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        WindowCompat.getInsetsController(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }

    private fun injectNativeBridgeShim(view: WebView) {
        val js = """
            (function() {
              if (window.__kmAndroidBridgeInstalled) return;
              window.__kmAndroidBridgeInstalled = true;
              if (!window.KathaAndroid) return;

              function arrayBufferToBase64(bytes) {
                var binary = '';
                var chunk = 0x8000;
                for (var i = 0; i < bytes.length; i += chunk) {
                  binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
                }
                return btoa(binary);
              }

              window.__kmNativeSaveUrl = async function(url, filename, mimeHint) {
                try {
                  var resp = await fetch(url);
                  var blob = await resp.blob();
                  var mime = mimeHint || blob.type || 'application/octet-stream';
                  var buf = await blob.arrayBuffer();
                  var bytes = new Uint8Array(buf);
                  var id = window.KathaAndroid.beginFile(filename || 'kathamotion_export', mime);
                  if (!id) throw new Error('Unable to start native file write');
                  var chunkSize = 196608; // 192KB raw -> ~256KB base64 (safe for Binder IPC)
                  for (var offset = 0; offset < bytes.length; offset += chunkSize) {
                    var slice = bytes.subarray(offset, Math.min(offset + chunkSize, bytes.length));
                    var ok = window.KathaAndroid.appendChunk(id, arrayBufferToBase64(slice));
                    if (!ok) throw new Error('Failed writing file chunk');
                  }
                  var savedPath = window.KathaAndroid.commitFile(id);
                  if (savedPath) {
                    window.KathaAndroid.showToast('Saved to Downloads/KathaMotion: ' + (filename || 'export'));
                  }
                } catch (e) {
                  window.KathaAndroid.showToast('Save failed: ' + (e && e.message ? e.message : e));
                }
              };

              // Intercept <a download href="blob:/data:"> clicks seamlessly
              var origClick = HTMLAnchorElement.prototype.click;
              HTMLAnchorElement.prototype.click = function() {
                var dl = this.getAttribute('download') || this.download;
                var href = this.getAttribute('href') || this.href || '';
                if (dl && (href.indexOf('blob:') === 0 || href.indexOf('data:') === 0)) {
                  window.__kmNativeSaveUrl(href, dl, '');
                  return;
                }
                return origClick.apply(this, arguments);
              };

              document.addEventListener('click', function(ev) {
                var a = ev.target && ev.target.closest ? ev.target.closest('a[download]') : null;
                if (!a) return;
                var dl = a.getAttribute('download');
                var href = a.getAttribute('href') || a.href || '';
                if (dl && (href.indexOf('blob:') === 0 || href.indexOf('data:') === 0)) {
                  ev.preventDefault();
                  window.__kmNativeSaveUrl(href, dl, '');
                }
              }, true);

              // Reliable native clipboard bridge
              if (navigator.clipboard && navigator.clipboard.writeText) {
                var origWrite = navigator.clipboard.writeText.bind(navigator.clipboard);
                navigator.clipboard.writeText = function(text) {
                  try {
                    window.KathaAndroid.copyText(String(text == null ? '' : text));
                    return Promise.resolve();
                  } catch (_e) {
                    return origWrite(text);
                  }
                };
              }
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    private fun extFromMime(mime: String?): String {
        val m = mime?.lowercase(Locale.US) ?: return "bin"
        return when {
            m.contains("mp4") -> "mp4"
            m.contains("webm") -> "webm"
            m.contains("json") -> "json"
            m.contains("png") -> "png"
            m.contains("jpeg") || m.contains("jpg") -> "jpg"
            m.contains("srt") || m.contains("subrip") -> "srt"
            m.contains("plain") -> "txt"
            else -> "bin"
        }
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifEmpty { "kathamotion_${System.currentTimeMillis()}" }
    }

    private fun writeTempFileToDownloads(upload: PendingUpload): String? {
        val safeName = sanitizeFilename(upload.fileName)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, upload.mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/KathaMotion"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                val out: OutputStream = contentResolver.openOutputStream(uri) ?: return null
                out.use { dst ->
                    upload.tempFile.inputStream().use { src -> src.copyTo(dst) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                "Downloads/KathaMotion/$safeName"
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "KathaMotion"
                )
                if (!dir.exists()) dir.mkdirs()
                val dst = File(dir, safeName)
                upload.tempFile.inputStream().use { src ->
                    FileOutputStream(dst).use { out -> src.copyTo(out) }
                }
                dst.absolutePath
            }
        } catch (e: Exception) {
            runOnUiThread { toast("Download error: ${e.message}") }
            null
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    inner class KathaBridge {
        @JavascriptInterface
        fun beginFile(fileName: String, mimeType: String): String {
            return try {
                val id = UUID.randomUUID().toString()
                val tmp = File(cacheDir, "export_$id.tmp")
                val safeMime = mimeType.ifBlank { "application/octet-stream" }
                pendingFiles[id] = PendingUpload(fileName, safeMime, tmp, FileOutputStream(tmp))
                id
            } catch (_: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun appendChunk(id: String, base64Chunk: String): Boolean {
            val upload = pendingFiles[id] ?: return false
            return try {
                val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
                upload.stream.write(bytes)
                true
            } catch (_: Exception) {
                pendingFiles.remove(id)
                try { upload.stream.close() } catch (_: Exception) {}
                try { upload.tempFile.delete() } catch (_: Exception) {}
                false
            }
        }

        @JavascriptInterface
        fun commitFile(id: String): String {
            val upload = pendingFiles.remove(id) ?: return ""
            return try {
                upload.stream.flush()
                upload.stream.close()
                writeTempFileToDownloads(upload) ?: ""
            } finally {
                try { upload.tempFile.delete() } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun copyText(text: String) {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("KathaMotion", text))
            }
        }

        @JavascriptInterface
        fun showToast(msg: String) {
            runOnUiThread { toast(msg) }
        }

        @JavascriptInterface
        fun speak(text: String, pitch: Float, rate: Float) {
            if (!ttsReady) return
            runOnUiThread {
                tts?.setPitch(pitch.coerceIn(0.5f, 2.0f))
                tts?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "km_${System.currentTimeMillis()}")
            }
        }

        @JavascriptInterface
        fun stopSpeak() {
            runOnUiThread { tts?.stop() }
        }
    }
}
