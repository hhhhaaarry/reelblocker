package io.github.hhhhaaarry.reelblocker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import io.github.hhhhaaarry.reelblocker.settings.BlockSettings
import io.github.hhhhaaarry.reelblocker.settings.SettingsRepository
import io.github.hhhhaaarry.reelblocker.settings.StoriesLevel
import io.github.hhhhaaarry.reelblocker.ui.BlockSettingsEditor
import io.github.hhhhaaarry.reelblocker.ui.ReelBlockerTheme
import kotlinx.coroutines.launch

/**
 * Primer arranque (R15): explica qué hace la app, deja elegir perfil sin fricción, enseña
 * cómo volver a los ajustes (mantener pulsado el icono) y da los consejos para iniciar
 * sesión. Hasta que se pulsa «Empezar» no se abre Instagram.
 */
class OnboardingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repository = SettingsRepository(this)

        setContent {
            ReelBlockerTheme {
                // Starts from Strict (C5). The choice is only saved on «Empezar».
                var settings by rememberSaveable(stateSaver = BlockSettingsSaver) { mutableStateOf(BlockSettings.STRICT) }
                var step by rememberSaveable { mutableIntStateOf(0) }
                val last = STEPS - 1

                BackHandler(enabled = step > 0) { step-- }

                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp)) {
                        Text(
                            stringResource(R.string.onboarding_step, step + 1, STEPS),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "onboarding-step",
                            modifier = Modifier.weight(1f),
                        ) { current ->
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                when (current) {
                                    0 -> WelcomeStep()
                                    1 -> ProfileStep(settings) { settings = it }
                                    2 -> ChangeLaterStep()
                                    else -> LoginStep()
                                }
                            }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (step > 0) {
                                TextButton(onClick = { step-- }) { Text(stringResource(R.string.onboarding_previous)) }
                            }
                            Spacer(Modifier.weight(1f))
                            Dots(current = step, total = STEPS)
                            Spacer(Modifier.weight(1f))
                            Button(onClick = { if (step < last) step++ else finishOnboarding(repository, settings) }) {
                                Text(stringResource(if (step < last) R.string.onboarding_next else R.string.onboarding_start))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun finishOnboarding(repository: SettingsRepository, settings: BlockSettings) {
        lifecycleScope.launch {
            repository.completeOnboarding(settings)
            startActivity(Intent(this@OnboardingActivity, MainActivity::class.java))
            finish()
        }
    }

    private companion object {
        const val STEPS = 4
    }
}

/** Guarda la elección en curso si Android recrea la pantalla (giro, falta de memoria). */
private val BlockSettingsSaver = Saver<BlockSettings, List<Any>>(
    save = { listOf(it.enabled, it.stories.name, it.reelsTab, it.reelsChain, it.suggestions, it.exploreGrid) },
    restore = {
        BlockSettings(
            enabled = it[0] as Boolean,
            stories = StoriesLevel.valueOf(it[1] as String),
            reelsTab = it[2] as Boolean,
            reelsChain = it[3] as Boolean,
            suggestions = it[4] as Boolean,
            exploreGrid = it[5] as Boolean,
        )
    },
)

@Composable
private fun WelcomeStep() {
    AppIcon(Modifier.size(96.dp))
    Title(R.string.onboarding_welcome_title)
    Body(R.string.onboarding_welcome_body)
    Body(R.string.onboarding_welcome_privacy)
}

@Composable
private fun ProfileStep(settings: BlockSettings, onChange: (BlockSettings) -> Unit) {
    Title(R.string.onboarding_profile_title)
    Body(R.string.onboarding_profile_body)
    BlockSettingsEditor(
        settings = settings,
        onChange = onChange,
        showMasterSwitch = false,
        alwaysShowRules = false,
    )
}

@Composable
private fun ChangeLaterStep() {
    Title(R.string.onboarding_change_title)
    Body(R.string.onboarding_change_body)
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        LongPressIllustration()
    }
    Body(R.string.onboarding_change_tip)
}

@Composable
private fun LoginStep() {
    Title(R.string.onboarding_login_title)
    Body(R.string.onboarding_login_body)
    Body(R.string.onboarding_login_session)
}

/**
 * Dibujo del gesto: el icono de la app con el menú que sale al mantenerlo pulsado y la
 * opción «Ajustes» resaltada. Es orientativo: cada launcher pinta el menú a su manera.
 */
@Composable
private fun LongPressIllustration(modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_settings), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        AppIcon(Modifier.size(64.dp))
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelMedium)
    }
}

/** El icono de la app (el adaptativo no se puede pintar en Compose: se recompone a mano). */
@Composable
private fun AppIcon(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(percent = 28))
            .background(Color.Black),
    ) {
        // The foreground is 108 dp with the logo in the central 66 dp, as the launcher draws it.
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Dots(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { index ->
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
            )
        }
    }
}

@Composable
private fun Title(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Body(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
}
