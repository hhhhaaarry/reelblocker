package io.github.hhhhaaarry.reelblocker

import android.content.Context
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Inyecta las reglas de shared/ en cada documento de Instagram (C2, C3).
 * El envoltorio no contiene reglas: solo lee rules.css y rules.js de los assets
 * (copiados de shared/ al compilar), los inserta antes de que se ejecute la página y
 * llama a window.ReelBlocker.configure() con la configuración (shared/config.schema.json).
 */
object RulesInjector {

    const val INSTAGRAM_ORIGIN = "https://www.instagram.com"
    private const val RULES_CSS_ASSET = "shared/rules.css"
    private const val RULES_JS_ASSET = "shared/rules.js"

    // Nombre del objeto que rules.js busca para enviar eventos (window.ReelBlockerBridge).
    private const val BRIDGE_NAME = "ReelBlockerBridge"

    /**
     * Registra el script de inicio de documento y el puente de eventos. Devuelve false si
     * el WebView no permite inyectar al inicio: en ese caso no se debe abrir Instagram,
     * porque las reglas llegarían tarde y el contenido bloqueado se vería un instante
     * (C3, C5).
     *
     * [onEvent] recibe los eventos de rules.js como JSON ({type, rule, reason|message}).
     * Nunca llevan URLs ni contenido de la página (N2).
     */
    fun install(context: Context, webView: WebView, config: JSONObject, onEvent: (String) -> Unit): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
        val css = readAsset(context, RULES_CSS_ASSET)
        val js = readAsset(context, RULES_JS_ASSET)

        // Events are optional: without the listener the rules still work, only the
        // diagnostic log (R13) is lost.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(webView, BRIDGE_NAME, setOf(INSTAGRAM_ORIGIN)) { _, message, _, isMainFrame, _ ->
                val data = message.data
                if (isMainFrame && data != null) onEvent(data)
            }
        }
        // Only www.instagram.com gets the script (C1); other origins are never touched.
        WebViewCompat.addDocumentStartJavaScript(webView, buildScript(css, js, config), setOf(INSTAGRAM_ORIGIN))
        return true
    }

    private fun readAsset(context: Context, name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }

    /**
     * Un solo script con las tres piezas en orden (CSS, rules.js, configure) para que
     * nunca se ejecute una sin las otras.
     */
    private fun buildScript(css: String, js: String, config: JSONObject): String {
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

        """.trimIndent() + js + "\n;window.ReelBlocker && window.ReelBlocker.configure($config);\n"
    }
}
