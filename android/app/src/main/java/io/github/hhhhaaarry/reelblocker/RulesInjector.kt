package io.github.hhhhaaarry.reelblocker

import android.content.Context
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Inyecta las reglas de shared/ en cada documento de Instagram (C2, C3).
 * El envoltorio no contiene reglas: solo lee rules.css de los assets (copiado de
 * shared/ al compilar) y lo inserta antes de que se ejecute la página.
 */
object RulesInjector {

    const val INSTAGRAM_ORIGIN = "https://www.instagram.com"
    private const val RULES_CSS_ASSET = "shared/rules.css"

    /**
     * Registra el script de inicio de documento. Devuelve false si el WebView no
     * permite inyectar al inicio: en ese caso no se debe abrir Instagram, porque las
     * reglas llegarían tarde y el contenido bloqueado se vería un instante (C3, C5).
     */
    fun install(context: Context, webView: WebView): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
        val css = context.assets.open(RULES_CSS_ASSET).bufferedReader().use { it.readText() }
        // Only www.instagram.com gets the script (C1); other origins are never touched.
        WebViewCompat.addDocumentStartJavaScript(webView, buildScript(css), setOf(INSTAGRAM_ORIGIN))
        return true
    }

    private fun buildScript(css: String): String {
        // JSONObject.quote produces a valid JS string literal (escapes quotes, newlines, </script>).
        val cssLiteral = JSONObject.quote(css)
        return """
            (function () {
              'use strict';
              var STYLE_ID = 'reelblocker-rules';
              var css = $cssLiteral;

              // Se cuelga del <html> y no del <head>: al inicio del documento puede que el
              // <head> aún no exista, y así basta con vigilar los hijos directos de <html>.
              function ensureStyle() {
                var root = document.documentElement;
                if (!root) return false;
                if (!document.getElementById(STYLE_ID)) {
                  var style = document.createElement('style');
                  style.id = STYLE_ID;
                  style.textContent = css;
                  root.appendChild(style);
                }
                return true;
              }

              function guard() {
                // Si la página retira el <style>, se vuelve a poner (C5).
                new MutationObserver(ensureStyle)
                  .observe(document.documentElement, { childList: true });
              }

              if (ensureStyle()) {
                guard();
              } else {
                var waitForRoot = new MutationObserver(function () {
                  if (ensureStyle()) {
                    waitForRoot.disconnect();
                    guard();
                  }
                });
                waitForRoot.observe(document, { childList: true });
              }
            })();
        """.trimIndent()
    }
}
