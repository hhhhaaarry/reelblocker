package io.github.hhhhaaarry.reelblocker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.hhhhaaarry.reelblocker.settings.SettingsRepository
import io.github.hhhhaaarry.reelblocker.ui.BlockSettingsEditor
import io.github.hhhhaaarry.reelblocker.ui.ReelBlockerTheme
import kotlinx.coroutines.launch

/**
 * Pantalla de ajustes (R10). Se abre manteniendo pulsado el icono de la app → «Ajustes»
 * (atajo dinámico, ver [registerShortcut]). Cada cambio se guarda al momento y
 * MainActivity lo aplica al volver, sin reiniciar.
 *
 * Vive en su propia tarea (taskAffinity en el manifiesto): el launcher abre los atajos
 * limpiando la tarea de destino, y así nunca cierra el WebView de Instagram.
 */
class SettingsActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repository = SettingsRepository(this)

        setContent {
            ReelBlockerTheme {
                val settings by repository.settings.collectAsStateWithLifecycle(initialValue = null)
                BackHandler { close() }
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.settings_title)) },
                            navigationIcon = {
                                IconButton(onClick = ::close) {
                                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.settings_back))
                                }
                            },
                        )
                    },
                ) { padding ->
                    // Nothing is drawn until the stored settings are read, so a control
                    // never flashes a default value.
                    val current = settings ?: return@Scaffold
                    BlockSettingsEditor(
                        settings = current,
                        onChange = { next -> lifecycleScope.launch { repository.save(next) } },
                        showMasterSwitch = true,
                        alwaysShowRules = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(padding)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    /** Vuelve a Instagram: la tarea de MainActivity sale al frente tal como estaba. */
    private fun close() {
        // Same intent as the launcher icon: it brings the existing task to the front
        // instead of creating a second MainActivity (and reloading Instagram).
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }
        finish()
    }

    companion object {
        private const val SHORTCUT_ID = "settings"

        /**
         * Atajo «Ajustes» al mantener pulsado el icono. Es dinámico y no estático
         * (res/xml/shortcuts.xml) porque los estáticos exigen escribir el applicationId,
         * que cambia en la variante debug. Se puede llamar en cada arranque: si ya
         * existe, solo se actualiza.
         */
        fun registerShortcut(context: Context) {
            val intent = Intent(context, SettingsActivity::class.java).setAction(Intent.ACTION_VIEW)
            val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                .setShortLabel(context.getString(R.string.settings_title))
                .setLongLabel(context.getString(R.string.settings_shortcut_long))
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_shortcut_settings))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
    }
}
