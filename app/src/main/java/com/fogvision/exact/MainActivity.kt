package com.fogvision.exact

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var cleanStartOverlay: LinearLayout
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pageReady = false
    private var startRequested = false

    // Served locally via WebViewAssetLoader so camera getUserMedia() gets a secure HTTPS context offline
    private val localAppUrl = "https://appassets.androidplatform.net/assets/index.html"

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingWebPermissionRequest
        pendingWebPermissionRequest = null
        if (req != null) {
            if (granted) req.grant(req.resources) else req.deny()
        }
        if (startRequested) {
            dismissOverlayAndLaunchCamera()
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        val results = if (result.resultCode == RESULT_OK && result.data?.data != null) {
            arrayOf(result.data!!.data!!)
        } else {
            null
        }
        callback.onReceiveValue(results)
        filePathCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070C14"))
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = true
                blockNetworkLoads = true // Strictly offline (also silences analytics/GTM)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val uri = request?.url ?: return null
                return assetLoader.shouldInterceptRequest(uri)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                injectBrandingRemover()
                if (startRequested) {
                    dismissOverlayAndLaunchCamera()
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val host = uri.host?.lowercase() ?: return false
                return if (host == "appassets.androidplatform.net") {
                    false
                } else {
                    // Block external promo/social links inside the clean offline app
                    true
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                val req = request ?: return
                runOnUiThread {
                    val wantsVideo = req.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    if (!wantsVideo) {
                        req.deny()
                        return@runOnUiThread
                    }
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        req.grant(req.resources)
                    } else {
                        pendingWebPermissionRequest = req
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                return try {
                    val intent = fileChooserParams?.createIntent()
                        ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "image/*"
                            addCategory(Intent.CATEGORY_OPENABLE)
                        }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    this@MainActivity.filePathCallback = null
                    false
                }
            }
        }

        cleanStartOverlay = buildCleanStartOverlay()

        root.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            cleanStartOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        setContentView(root)
        webView.loadUrl(localAppUrl)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    private fun buildCleanStartOverlay(): LinearLayout {
        val bgGradient = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.parseColor("#122338"),
                Color.parseColor("#070C14"),
                Color.parseColor("#05080F")
            )
        )

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bgGradient
            setPadding(dp(28), dp(28), dp(28), dp(28))

            val iconBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.parseColor("#1F2F46"))
                setStroke(dp(2), Color.parseColor("#F5B041"))
            }

            val logo = ImageView(context).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                background = iconBg
                setPadding(dp(10), dp(10), dp(10), dp(10))
                elevation = dp(10).toFloat()
            }
            addView(
                logo,
                LinearLayout.LayoutParams(dp(96), dp(96)).apply {
                    bottomMargin = dp(22)
                }
            )

            val title = TextView(context).apply {
                text = "Fog Vision"
                textSize = 32f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            addView(
                title,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            )

            val subtitle = TextView(context).apply {
                text = "Clear fog & low-light camera"
                textSize = 15f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
            }
            addView(
                subtitle,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(42) }
            )

            val btnBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                colors = intArrayOf(
                    Color.parseColor("#F5B041"),
                    Color.parseColor("#E59824")
                )
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
            }

            val startBtn = Button(context).apply {
                text = "Start Fog Vision"
                isAllCaps = false
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#070C14"))
                background = btnBg
                elevation = dp(8).toFloat()
                setPadding(dp(34), dp(16), dp(34), dp(16))
                setOnClickListener {
                    startRequested = true
                    val hasCamera = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCamera) {
                        dismissOverlayAndLaunchCamera()
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            }
            addView(
                startBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = dp(20)
                    rightMargin = dp(20)
                }
            )
        }
    }

    private fun injectBrandingRemover() {
        val js = """
            (function() {
              try {
                if (!document.getElementById('fv-clean-css')) {
                  var st = document.createElement('style');
                  st.id = 'fv-clean-css';
                  st.textContent = [
                    'a[href*="instagram"], a[href*="github"], a[href*="twitter"], a[href*="x.com"], a[href*="linkedin"], a[href*="mailto:"] { display: none !important; }',
                    '[class*="author" i], [id*="author" i], [class*="insta" i], [id*="insta" i], [class*="credit" i], [class*="social" i], [class*="branding" i] { display: none !important; }'
                  ].join('\n');
                  document.head.appendChild(st);
                }
                document.querySelectorAll('a[href*="instagram"], a[href*="github"], a[href*="twitter"], a[href*="x.com"]').forEach(function(el) {
                  var p = el.parentElement;
                  el.style.display = 'none';
                  if (p && p.innerText && p.innerText.trim().length < 180 && !p.querySelector('canvas, video')) {
                    p.style.display = 'none';
                  }
                });
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun dismissOverlayAndLaunchCamera() {
        injectBrandingRemover()
        if (pageReady) {
            val autoClickJs = """
                (function() {
                  try {
                    var btns = Array.prototype.slice.call(document.querySelectorAll('button, [role="button"]'));
                    var target = btns.find(function(b) {
                      var t = (b.innerText || b.textContent || '').toLowerCase().trim();
                      return (t.indexOf('start') !== -1 || t.indexOf('camera') !== -1 || t.indexOf('open') !== -1 || t.indexOf('begin') !== -1)
                        && t.indexOf('photo') === -1
                        && t.indexOf('test') === -1
                        && t.indexOf('info') === -1;
                    });
                    if (target) target.click();
                  } catch (e) {}
                })();
            """.trimIndent()
            webView.evaluateJavascript(autoClickJs, null)
        }
        if (cleanStartOverlay.visibility == View.VISIBLE) {
            cleanStartOverlay.animate()
                .alpha(0f)
                .setDuration(260)
                .withEndAction { cleanStartOverlay.visibility = View.GONE }
                .start()
        }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
