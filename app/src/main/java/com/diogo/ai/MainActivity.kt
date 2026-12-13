package com.diogo.ai

import android.app.Dialog
import android.os.Message
import android.widget.FrameLayout
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.webkit.WebViewAssetLoader
import android.util.Base64
import java.net.URLDecoder

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var filePicker: ActivityResultLauncher<Intent>
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var authPopup: Dialog? = null
    private var authPopupWebView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = pendingFileCallback
            pendingFileCallback = null
            if (callback == null) return@registerForActivityResult
            val data = result.data
            val uris = if (result.resultCode == RESULT_OK && data != null) {
                val clip = data.clipData
                when {
                    clip != null -> Array(clip.itemCount) { index -> clip.getItemAt(index).uri }
                    data.data != null -> arrayOf(data.data!!)
                    else -> null
                }
            } else null
            callback.onReceiveValue(uris)
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(14, 15, 17))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            addJavascriptInterface(AndroidDownloads(), "AndroidDownloads")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                    assetLoader.shouldInterceptRequest(request.url) ?: super.shouldInterceptRequest(view, request)

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return if (uri.host == "appassets.androidplatform.net" || uri.scheme == "https") {
                        false
                    } else {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        true
                    }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    installDownloadBridge(view)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                    return openAuthPopup(resultMsg)
                }

                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams
                ): Boolean {
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = filePathCallback
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                            "text/plain", "text/markdown", "text/csv", "application/json",
                            "application/pdf", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.ms-excel", "image/*"
                        ))
                    }
                    return try {
                        filePicker.launch(intent)
                        true
                    } catch (e: Exception) {
                        pendingFileCallback = null
                        filePathCallback.onReceiveValue(null)
                        false
                    }
                }
            }
            setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    val request = android.app.DownloadManager.Request(Uri.parse(url))
                    request.setMimeType(mimeType)
                    request.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
                    request.addRequestHeader("User-Agent", userAgent)
                    request.setTitle("Veloce AI — arquivo")
                    request.setDescription("Baixando arquivo")
                    request.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    request.setDestinationInExternalFilesDir(this@MainActivity, Environment.DIRECTORY_DOWNLOADS, "veloce-" + System.currentTimeMillis())
                    val manager = getSystemService(DOWNLOAD_SERVICE) as android.app.DownloadManager
                    manager.enqueue(request)
                    Toast.makeText(this@MainActivity, "Download iniciado.", Toast.LENGTH_SHORT).show()
                }
            })
        }

        setContentView(webView)
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }

    private fun openAuthPopup(resultMsg: Message): Boolean {
        authPopup?.dismiss()
        val popup = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.host == "appassets.androidplatform.net") {
                        webView.loadUrl(request.url.toString())
                        authPopup?.dismiss()
                        return true
                    }
                    return false
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView) { authPopup?.dismiss() }
            }
        }
        val dialog = Dialog(this)
        dialog.setContentView(popup)
        dialog.setOnDismissListener {
            if (authPopupWebView === popup) {
                authPopupWebView = null
                popup.destroy()
            }
        }
        authPopupWebView = popup
        authPopup = dialog
        dialog.show()
        dialog.window?.setLayout(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        val transport = resultMsg.obj as WebView.WebViewTransport
        transport.webView = popup
        resultMsg.sendToTarget()
        return true
    }

    private fun installDownloadBridge(view: WebView) {
        val script = """
            (function() {
              if (window.__veloceDownloadBridgeInstalled) return;
              window.__veloceDownloadBridgeInstalled = true;
              function saveBlob(blob, filename) {
                var reader = new FileReader();
                reader.onloadend = function() {
                  var data = String(reader.result || '').split(',')[1] || '';
                  if (window.AndroidDownloads && data) {
                    window.AndroidDownloads.saveBase64File(filename || 'veloce-download', blob.type || 'application/octet-stream', data);
                  }
                };
                reader.readAsDataURL(blob);
              }
              var originalClick = HTMLAnchorElement.prototype.click;
              HTMLAnchorElement.prototype.click = function() {
                var href = this.href || '';
                if (href.indexOf('blob:') === 0) {
                  var name = this.download || 'veloce-download';
                  fetch(href).then(function(r) { return r.blob(); }).then(function(blob) { saveBlob(blob, name); });
                  return;
                }
                return originalClick.call(this);
              };
              document.addEventListener('click', function(event) {
                var anchor = event.target && event.target.closest ? event.target.closest('a[download]') : null;
                if (!anchor || !(anchor.href || '').startsWith('blob:')) return;
                event.preventDefault();
                event.stopImmediatePropagation();
                fetch(anchor.href).then(function(r) { return r.blob(); }).then(function(blob) { saveBlob(blob, anchor.download || 'veloce-download'); });
              }, true);
            })();
        """.trimIndent()
        view.evaluateJavascript(script, null)
    }

    inner class AndroidDownloads {
        @JavascriptInterface
        fun saveBase64File(fileName: String, mimeType: String, encoded: String) {
            try {
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "veloce-download" }
                val resolver = contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Veloce AI")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                }
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                } else null
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                        resolver.update(uri, ready, null, null)
                    }
                } else {
                    val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                    dir.mkdirs()
                    java.io.File(dir, safeName).outputStream().use { it.write(bytes) }
                }
                runOnUiThread { Toast.makeText(this@MainActivity, "Arquivo salvo em Downloads/Veloce AI.", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this@MainActivity, "Falha ao salvar arquivo: " + (e.localizedMessage ?: "erro"), Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            pendingFileCallback?.onReceiveValue(null)
            webView.destroy()
        }
        super.onDestroy()
    }
}