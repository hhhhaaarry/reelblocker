package io.github.hhhhaaarry.reelblocker

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import io.github.hhhhaaarry.reelblocker.settings.BlockSettings
import io.github.hhhhaaarry.reelblocker.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Pantalla principal: Instagram web a pantalla completa en un WebView propio (C1)
 * con las reglas de shared/ inyectadas al inicio del documento (C2, C3). La primera vez
 * cede el paso al recorrido inicial (OnboardingActivity, R15).
 *
 * Vistas: root (FrameLayout sin márgenes) ⊃ content (apartado de las barras del
 * sistema) ⊃ SwipeRefreshLayout ⊃ WebView. Los vídeos a pantalla completa se ponen
 * encima de todo, en root.
 */
class MainActivity : ComponentActivity() {

    private lateinit var root: FrameLayout
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var rulesInjector: RulesInjector
    private val fileChooser = FileChooser(this)

    // Vídeo a pantalla completa (R9): la vista que da el WebView y cómo avisarle al salir.
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    // Atrás recorre el historial del WebView; en la primera pantalla se desactiva y
    // Android hace lo normal (salir de la app).
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (webView.canGoBack()) webView.goBack()
        }
    }

    // Con un vídeo a pantalla completa, atrás solo sale de la pantalla completa.
    private val fullscreenBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            hideFullscreen()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repository = SettingsRepository(this)
        // Blocking read on purpose: Instagram must not open until the user's rules are
        // known (C5), and the DataStore file is a few bytes in private storage.
        val (onboardingDone, settings) = runBlocking {
            repository.onboardingDone.first() to repository.settings.first()
        }
        if (!onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        // Solo en la variante debug: permite inspeccionar el DOM desde chrome://inspect
        // en el Mac para verificar selectores (§0.6). Nunca en la release.
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        if (savedInstanceState == null) fileChooser.clearCapturedFiles()

        webView = WebView(this)
        swipeRefresh = SwipeRefreshLayout(this).apply {
            addView(webView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            isEnabled = false
            setOnRefreshListener { webView.reload() }
            // A pull only refreshes when the page is already at the top (SIN VERIFICAR
            // en el móvil: Instagram debe desplazar el documento y no un div interior).
            setOnChildScrollUpCallback { _, _ -> webView.canScrollVertically(-1) }
        }
        val content = FrameLayout(this).apply {
            addView(swipeRefresh, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        root = FrameLayout(this).apply {
            addView(content, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        applySystemInsets(content)
        setContentView(root)

        rulesInjector = RulesInjector(this, webView, ::onRulesEvent)
        if (!rulesInjector.install(rulesConfig(settings))) {
            showUnsupported()
            return
        }
        // A launcher that refuses the shortcut must not keep Instagram from opening.
        runCatching { SettingsActivity.registerShortcut(this) }
            .onFailure { Log.w(LOG_TAG, "No se pudo registrar el atajo de ajustes", it) }
        applySettingsChanges(repository)
        configureWebView()
        onBackPressedDispatcher.addCallback(this, backCallback)
        // Added last, so it takes precedence over backCallback while enabled.
        onBackPressedDispatcher.addCallback(this, fullscreenBackCallback)

        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl("${RulesInjector.INSTAGRAM_ORIGIN}/")
        }
    }

    /** Configuración para rules.js; el modo diagnóstico (R13) solo en la variante debug. */
    private fun rulesConfig(settings: BlockSettings) = settings.toRulesConfig(diagnostic = BuildConfig.DEBUG)

    /**
     * Aplica los cambios de los ajustes sin reiniciar (R10). Mientras la pantalla de
     * ajustes está delante esta Activity está parada; al volver recibe el último valor
     * y reconfigura la página abierta.
     */
    private fun applySettingsChanges(repository: SettingsRepository) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.settings.collect { rulesInjector.update(rulesConfig(it)) }
            }
        }
    }

    /** Eventos de rules.js. Por ahora solo se registran en debug (adb logcat -s ReelBlocker). */
    private fun onRulesEvent(json: String) {
        if (BuildConfig.DEBUG) Log.i(LOG_TAG, json)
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
                updateRefreshAvailability(url)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                swipeRefresh.isRefreshing = false
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                // Also fires for SPA navigations (history.pushState), which is how
                // Instagram moves between screens.
                backCallback.isEnabled = view.canGoBack()
                updateRefreshAvailability(url)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean = fileChooser.show(filePathCallback, fileChooserParams)

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                showFullscreen(view, callback)
            }

            override fun onHideCustomView() {
                hideFullscreen()
            }
        }
    }

    /** Pull-to-refresh solo en la home (R9): en otras pantallas el gesto es de Instagram. */
    private fun updateRefreshAvailability(url: String?) {
        val uri = url?.let(Uri::parse)
        swipeRefresh.isEnabled = uri != null && isInstagram(uri) && (uri.path.isNullOrEmpty() || uri.path == "/")
    }

    private fun showFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (fullscreenView != null) {
            callback.onCustomViewHidden()
            return
        }
        fullscreenView = view
        fullscreenCallback = callback
        view.setBackgroundColor(android.graphics.Color.BLACK)
        root.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        WindowCompat.getInsetsController(window, root).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        fullscreenBackCallback.isEnabled = true
    }

    private fun hideFullscreen() {
        val view = fullscreenView ?: return
        root.removeView(view)
        fullscreenView = null
        WindowCompat.getInsetsController(window, root).show(WindowInsetsCompat.Type.systemBars())
        fullscreenBackCallback.isEnabled = false
        // Tell the page it left fullscreen (only once, and only if it did not already know).
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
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
     * contenido de la barra de estado, la de navegación, el recorte de la cámara y el
     * teclado, para que Instagram no quede tapado.
     */
    private fun applySystemInsets(content: FrameLayout) {
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun showUnsupported() {
        root.removeAllViews()
        root.addView(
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
        // Not initialized when onCreate redirected to the onboarding.
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }

    private companion object {
        const val LOG_TAG = "ReelBlocker"
    }
}
