package com.snimerinfo.snimbro

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.transition.TransitionManager
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.snimerinfo.snimbro.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isBrowsingState = false

    private val backPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (binding.webView.canGoBack()) {
                binding.webView.goBack()
            } else if (isBrowsingState) {
                resetToHomeState()
            } else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        }
    }

    private val adDomains = hashSetOf(
        "doubleclick.net", "googleadservices.com", "googlesyndication.com",
        "moatads.com", "adservice.google.com", "quantserve.com",
        "scorecardresearch.com", "zedo.com", "adform.net"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge()
        setupWebView()
        setupControls()
        setupBranding()
        onBackPressedDispatcher.addCallback(this, backPressedCallback)
        
        // Load default homepage
        binding.webView.loadUrl("https://www.bing.com")
    }

    private fun setupEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainLayout) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            
            // Apply top padding for the progress bar to avoid being under the status bar
            binding.progressBar.updatePadding(top = systemBars.top)
            
            // When in browsing state, we need to ensure the search card is above the nav bar
            if (isBrowsingState) {
                applyBrowsingInsets(systemBars.bottom)
            }
            
            insets
        }
    }

    private fun applyBrowsingInsets(bottomInset: Int) {
        val constraintSet = ConstraintSet()
        constraintSet.clone(binding.mainLayout)
        constraintSet.setMargin(binding.searchCard.id, ConstraintSet.BOTTOM, bottomInset + 16)
        constraintSet.applyTo(binding.mainLayout)
    }

    private fun setupBranding() {
        // Apply Premium Gradient to Brand Text
        binding.brandText.post {
            val paint = binding.brandText.paint
            val width = paint.measureText(binding.brandText.text.toString())
            val textShader: Shader = LinearGradient(
                0f, 0f, width, binding.brandText.textSize,
                intArrayOf(
                    ContextCompat.getColor(this, R.color.premium_blue_start),
                    ContextCompat.getColor(this, R.color.premium_blue_end)
                ), null, Shader.TileMode.CLAMP
            )
            binding.brandText.paint.shader = textShader
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        with(binding.webView) {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                javaScriptCanOpenWindowsAutomatically = false
                mediaPlaybackRequiresUserGesture = true
            }

            webViewClient = SnimbroWebViewClient()
            webChromeClient = SnimbroChromeClient()

            setDownloadListener { _, _, _, _, _ ->
                Toast.makeText(this@MainActivity, getString(R.string.msg_download_disabled), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupControls() {
        binding.searchBar.setOnEditorActionListener { v, actionId, event ->
            if ((actionId == EditorInfo.IME_ACTION_SEARCH) ||
                ((event != null) && (event.keyCode == KeyEvent.KEYCODE_ENTER))
            ) {
                val query = v.text.toString()
                loadUrl(query)
                true
            } else {
                false
            }
        }

        binding.btnDestroy.setOnClickListener {
            performOneTapDestroy()
        }
    }

    private fun loadUrl(query: String) {
        if (query.isBlank()) return
        
        val url = when {
            query.startsWith("http://") || query.startsWith("https://") -> query
            query.contains(".") && !query.contains(" ") -> "https://$query"
            else -> "https://www.bing.com/search?q=$query"
        }
        binding.webView.loadUrl(url)
        transitionToBrowsingState()
    }

    private fun transitionToBrowsingState() {
        if (isBrowsingState) return
        
        TransitionManager.beginDelayedTransition(binding.mainLayout)
        
        val constraintSet = ConstraintSet()
        constraintSet.clone(binding.mainLayout)
        
        // Clear center constraints
        constraintSet.clear(binding.searchCard.id, ConstraintSet.TOP)
        constraintSet.clear(binding.searchCard.id, ConstraintSet.BOTTOM)
        
        // Get current insets to position above nav bar
        val insets = ViewCompat.getRootWindowInsets(binding.mainLayout)
        val navBarHeight = insets?.getInsets(WindowInsetsCompat.Type.systemBars())?.bottom ?: 0
        
        // Anchor to bottom with inset awareness
        constraintSet.connect(binding.searchCard.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM, navBarHeight + 16)
        
        // Hide branding
        constraintSet.setVisibility(binding.brandingContainer.id, View.GONE)
        constraintSet.setVisibility(binding.subBrandText.id, View.GONE)
        
        constraintSet.applyTo(binding.mainLayout)
        
        binding.webView.visibility = View.VISIBLE
        isBrowsingState = true
    }

    private fun resetToHomeState() {
        TransitionManager.beginDelayedTransition(binding.mainLayout)
        
        val constraintSet = ConstraintSet()
        constraintSet.clone(binding.mainLayout)
        
        // Restore center constraints
        constraintSet.connect(binding.searchCard.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
        constraintSet.connect(binding.searchCard.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
        
        // Show branding
        constraintSet.setVisibility(binding.brandingContainer.id, View.VISIBLE)
        constraintSet.setVisibility(binding.subBrandText.id, View.VISIBLE)
        
        constraintSet.applyTo(binding.mainLayout)
        
        binding.webView.visibility = View.GONE
        binding.webView.loadUrl("https://www.bing.com")
        binding.searchBar.text.clear()
        isBrowsingState = false
    }

    private fun performOneTapDestroy() {
        with(binding.webView) {
            clearCache(true)
            clearHistory()
        }
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        
        resetToHomeState()
        Toast.makeText(this, getString(R.string.msg_destroyed), Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        performOneTapDestroy()
        binding.webView.destroy()
        super.onDestroy()
    }

    private inner class SnimbroWebViewClient : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
            val url = request?.url?.toString() ?: return null
            val host = url.toUri().host ?: ""
            if (adDomains.any { host.contains(it) }) {
                return WebResourceResponse("text/plain", "UTF-8", null)
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            binding.progressBar.visibility = View.VISIBLE
            if (url != null && !url.contains("bing.com") && url != "about:blank") {
                binding.searchBar.setText(url)
            }
            super.onPageStarted(view, url, favicon)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            binding.progressBar.visibility = View.GONE
            super.onPageFinished(view, url)
        }
    }

    private inner class SnimbroChromeClient : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            binding.progressBar.progress = newProgress
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            filePathCallback?.onReceiveValue(null)
            Toast.makeText(this@MainActivity, getString(R.string.msg_upload_disabled), Toast.LENGTH_SHORT).show()
            return true
        }
    }
}