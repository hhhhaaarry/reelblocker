package io.github.hhhhaaarry.reelblocker.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.hhhhaaarry.reelblocker.R
import io.github.hhhhaaarry.reelblocker.settings.BlockSettings
import io.github.hhhhaaarry.reelblocker.settings.Profile
import io.github.hhhhaaarry.reelblocker.settings.StoriesLevel

/**
 * Editor de los ajustes de bloqueo, compartido por la pantalla de ajustes (R10) y el
 * primer arranque (R15). No guarda nada: avisa de cada cambio con [onChange].
 *
 * @param showMasterSwitch el interruptor general solo tiene sentido en los ajustes.
 * @param alwaysShowRules en los ajustes se ven siempre los controles de cada regla; en
 *   el primer arranque solo al elegir «Personalizado», para no abrumar.
 */
@Composable
fun BlockSettingsEditor(
    settings: BlockSettings,
    onChange: (BlockSettings) -> Unit,
    showMasterSwitch: Boolean,
    alwaysShowRules: Boolean,
    modifier: Modifier = Modifier,
) {
    // The profile is derived from the settings, so choosing «Personalizado» while they
    // still match a preset would read back as that preset. This flag remembers the choice.
    var customChosen by rememberSaveable { mutableStateOf(settings.profile == Profile.CUSTOM) }
    val shownProfile = if (customChosen) Profile.CUSTOM else settings.profile
    val showRules = alwaysShowRules || shownProfile == Profile.CUSTOM
    val rulesEnabled = settings.enabled

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (showMasterSwitch) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (settings.enabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                SwitchRow(
                    title = R.string.settings_master,
                    description = if (settings.enabled) R.string.settings_master_on else R.string.settings_master_off,
                    checked = settings.enabled,
                    onCheckedChange = { onChange(settings.copy(enabled = it)) },
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }

        Section(R.string.settings_profile) {
            Column(Modifier.selectableGroup()) {
                ProfileOption.entries.forEach { option ->
                    RadioRow(
                        title = option.title,
                        description = option.description,
                        selected = shownProfile == option.profile,
                        enabled = rulesEnabled,
                        onClick = {
                            customChosen = option.profile == Profile.CUSTOM
                            onChange(BlockSettings.forProfile(option.profile, settings))
                        },
                    )
                }
            }
        }

        if (showRules) {
            Section(R.string.settings_stories) {
                Column(Modifier.selectableGroup()) {
                    StoriesOption.entries.forEach { option ->
                        RadioRow(
                            title = option.title,
                            description = option.description,
                            selected = settings.stories == option.level,
                            enabled = rulesEnabled,
                            onClick = {
                                customChosen = true
                                onChange(settings.copy(stories = option.level))
                            },
                        )
                    }
                }
                Note(R.string.settings_stories_own)
            }

            Section(R.string.settings_more) {
                RuleSwitch.entries.forEach { rule ->
                    SwitchRow(
                        title = rule.title,
                        description = rule.description,
                        checked = rule.get(settings),
                        enabled = rulesEnabled,
                        onCheckedChange = {
                            customChosen = true
                            onChange(rule.set(settings, it))
                        },
                    )
                }
            }
        }

        Note(R.string.settings_always_allowed)
    }
}

private enum class ProfileOption(val profile: Profile, @StringRes val title: Int, @StringRes val description: Int) {
    STRICT(Profile.STRICT, R.string.profile_strict, R.string.profile_strict_desc),
    BALANCED(Profile.BALANCED, R.string.profile_balanced, R.string.profile_balanced_desc),
    CUSTOM(Profile.CUSTOM, R.string.profile_custom, R.string.profile_custom_desc),
}

private enum class StoriesOption(val level: StoriesLevel, @StringRes val title: Int, @StringRes val description: Int) {
    HIDDEN(StoriesLevel.HIDDEN, R.string.stories_hidden, R.string.stories_hidden_desc),
    NO_JUMP(StoriesLevel.NO_JUMP, R.string.stories_no_jump, R.string.stories_no_jump_desc),
    FREE(StoriesLevel.FREE, R.string.stories_free, R.string.stories_free_desc),
}

private enum class RuleSwitch(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val get: (BlockSettings) -> Boolean,
    val set: (BlockSettings, Boolean) -> BlockSettings,
) {
    REELS_TAB(R.string.rule_reels_tab, R.string.rule_reels_tab_desc, { it.reelsTab }, { s, v -> s.copy(reelsTab = v) }),
    REELS_CHAIN(R.string.rule_reels_chain, R.string.rule_reels_chain_desc, { it.reelsChain }, { s, v -> s.copy(reelsChain = v) }),
    SUGGESTIONS(R.string.rule_suggestions, R.string.rule_suggestions_desc, { it.suggestions }, { s, v -> s.copy(suggestions = v) }),
    EXPLORE_GRID(R.string.rule_explore_grid, R.string.rule_explore_grid_desc, { it.exploreGrid }, { s, v -> s.copy(exploreGrid = v) }),
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        content()
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun RadioRow(
    @StringRes title: Int,
    @StringRes description: Int,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // The whole row is the touch target, announced as a radio button.
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        Labels(title, description, enabled)
    }
}

@Composable
private fun SwitchRow(
    @StringRes title: Int,
    @StringRes description: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Labels(title, description, enabled) }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun Labels(@StringRes title: Int, @StringRes description: Int, enabled: Boolean) {
    val alpha = if (enabled) 1f else 0.5f
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
        )
        Text(
            stringResource(description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
        )
    }
}

@Composable
private fun Note(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}
