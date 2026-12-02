package io.github.hhhhaaarry.reelblocker

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Única pantalla de la app: Instagram web a pantalla completa en un WebView propio (C1)
 * con las reglas de shared/ inyectadas al inicio del documento (C2, C3).
 */
class MainActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private val fileChooser = FileChooser(this)

    // Atrás recorre el historial del WebView; en la primera pantalla se desactiva y
    // Android hace lo normal (salir de la app).
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (webView.canGoBack()) webView.goBack()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Solo en la variante debug: permite inspeccionar el DOM desde chrome://inspect
        // en el Mac para verificar selectores (§0.6). Nunca en la release.
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        if (savedInstanceState == null) fileChooser.clearCapturedFiles()

        webView = WebView(this)
        val container = FrameLayout(this)
        container.addView(webView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        applySystemInsets(container)
        setContentView(container)

        if (!RulesInjector.install(this, webView)) {
            showUnsupported(container)
            return
        }
        configureWebView()
        onBackPressedDispatcher.addCallback(this, backCallback)

        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl("${RulesInjector.INSTAGRAM_ORIGIN}/")
        }
    }

    private fun configureWebView() {
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            // The page has no business reading files from the app's private storage.
            allowFileAccess = false
            // N4: the user agent is left untouched (no impersonation of the official app).
        }
        // C6: las cookies (la sesión) se guardan en disco y sobreviven a cerrar la app.
        // Las de terceros siguen desactivadas (valor por defecto) mientras Instagram no
        // las necesite (§9).
        CookieManager.getInstance().setAcceptCookie(true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                // Subframes are page resources; only top-level navigations are filtered.
                if (!request.isForMainFrame) return false
                val url = request.url
                if (isInstagram(url)) return false
                // C1: cualquier otra web se abre en el navegador del sistema. Los esquemas
                // que no son web (intent://, instagram://…) se ignoran: nunca se abre la
                // app oficial (N6).
                if (url.scheme == "https" || url.scheme == "http") openInBrowser(url)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                backCallback.isEnabled = view.canGoBack()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                // Also fires for SPA navigations (history.pushState), which is how
                // Instagram moves between screens.
                backCallback.isEnabled = view.canGoBack()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean = fileChooser.show(filePathCallback, fileChooserParams)
        }
    }

    private fun isInstagram(url: Uri): Boolean =
        url.scheme == "https" && (url.host == "www.instagram.com" || url.host == "instagram.com")

    private fun openInBrowser(url: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Desde Android 15 la app se dibuja bajo las barras del sistema. Se aparta el
     * WebView de la barra de estado, la de navegación, el recorte de la cámara y el
     * teclado, para que Instagram no quede tapado.
     */
    private fun applySystemInsets(container: FrameLayout) {
        ViewCompat.setOnApplyWindowInsetsListener(container) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun showUnsupported(container: FrameLayout) {
        container.removeAllViews()
        container.addView(
            TextView(this).apply {
                setText(R.string.webview_unsupported)
                gravity = Gravity.CENTER
                textSize = 18f
                setPadding(48, 48, 48, 48)
            },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        backCallback.isEnabled = webView.canGoBack()
    }

    override fun onPause() {
        webView.onPause()
        // C6: escribe ya las cookies en disco por si Android cierra la app en segundo plano.
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
