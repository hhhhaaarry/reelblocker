package io.github.hhhhaaarry.reelblocker

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/**
 * App vacía de la fase de preparación: solo muestra su versión para comprobar
 * que Obtainium instala la release correcta. El WebView llega en la fase 0.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = TextView(this).apply {
            text = getString(R.string.placeholder_message, BuildConfig.VERSION_NAME)
            gravity = Gravity.CENTER
            textSize = 20f
        }
        setContentView(message)
    }
}
