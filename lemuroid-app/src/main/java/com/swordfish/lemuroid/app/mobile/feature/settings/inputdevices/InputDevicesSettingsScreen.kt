package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.ControlCamera
import androidx.compose.material.icons.filled.Crop169
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Filter1
import androidx.compose.material.icons.filled.Filter2
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SmartButton
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadBindingActivity
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadShortcutBindingActivity
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneColors
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneIconBadge
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneRowDivider
import com.swordfish.lemuroid.app.shared.input.InputBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.app.shared.input.TurboKeys
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.lib.library.GameSystem

/** The route id of the mapping every console shares. */
const val ALL_CONSOLES_ROUTE_ID = "all"

/** The page with one console's buttons; null [systemId] for the mapping every console shares. */
fun inputDevicesConsoleRoute(systemId: String?) = "settings/inputdevices/console/${systemId ?: ALL_CONSOLES_ROUTE_ID}"

/** The gamepads, then every console: tapping one opens its buttons. */
@Composable
fun InputDevicesSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: InputDevicesSettingsViewModel,
    onConsoleSelected: (String?) -> Unit,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State())
            .value

    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        if (state.devices.isNotEmpty()) {
            EnabledDeviceCategory(state)
        }
        if (state.bindings.isNotEmpty()) {
            ConsolesCategory(state.ownMappingSystems, onConsoleSelected)
        } else {
            NoGamepadCategory(state.devices.isNotEmpty())
        }
        GeneralOptionsCategory(viewModel)
    }
}

/** One console's buttons on every enabled gamepad ([systemId] null: the mapping every console shares). */
@Composable
fun InputDevicesConsoleScreen(
    modifier: Modifier = Modifier,
    systemId: String?,
    viewModel: InputDevicesSettingsViewModel,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State(systemId = systemId))
            .value

    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        if (state.bindings.isEmpty()) {
            NoGamepadCategory(state.devices.isNotEmpty())
        }
        state.bindings.forEach { (device, bindings) ->
            DeviceBindingCategory(device, bindings, systemId, viewModel)
        }
    }
}

/** The consoles a mapping can be made for, by name, in alphabetical order. */
@Composable
private fun rememberConsoles(): List<Pair<String, String>> {
    val context = LocalContext.current
    return remember {
        GameSystem.all()
            .map { it.id.dbname to context.getString(it.titleResId) }
            .sortedBy { it.second.lowercase() }
    }
}

@Composable
private fun ConsolesCategory(
    ownMappingSystems: Set<String>,
    onConsoleSelected: (String?) -> Unit,
) {
    val consoles = rememberConsoles()

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_mapping)) }) {
        Text(
            text = stringResource(R.string.settings_gamepad_console_description),
            style = MaterialTheme.typography.bodySmall,
            color = ArcaduneColors.OnSurfaceDim,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        ArcaduneRowDivider(startIndent = 68.dp)
        LemuroidSettingsMenuLink(
            icon = { ArcaduneIconBadge(icon = Icons.Filled.SportsEsports) },
            title = { Text(text = stringResource(R.string.settings_gamepad_console_all)) },
            subtitle = { Text(text = stringResource(R.string.settings_gamepad_console_all_summary)) },
            onClick = { onConsoleSelected(null) },
        )
        consoles.forEach { (id, name) ->
            ArcaduneRowDivider(startIndent = 68.dp)
            val own = id in ownMappingSystems
            LemuroidSettingsMenuLink(
                icon = { ArcaduneIconBadge(icon = if (own) Icons.Filled.Tune else Icons.Filled.VideogameAsset) },
                title = { Text(text = name) },
                subtitle = {
                    val summary =
                        if (own) R.string.settings_gamepad_console_own else R.string.settings_gamepad_console_shared
                    Text(text = stringResource(summary))
                },
                onClick = { onConsoleSelected(id) },
            )
        }
    }
}

@Composable
private fun NoGamepadCategory(someConnected: Boolean) {
    val message =
        if (someConnected) R.string.settings_gamepad_none_enabled else R.string.settings_gamepad_none_connected
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_mapping)) }) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            color = ArcaduneColors.OnSurfaceDim,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

@Composable
private fun DeviceBindingCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
    systemId: String?,
    viewModel: InputDevicesSettingsViewModel,
) {
    val context = LocalContext.current
    val customizableKeys = remember(device) { device.getLemuroidInputDevice().getCustomizableKeys() }
    // On a console's page only the buttons that console has, by the names printed on it.
    val keys =
        remember(customizableKeys, systemId) {
            if (systemId == null) {
                customizableKeys.map { it to null }
            } else {
                ConsoleButtons.keysFor(systemId, customizableKeys)
            }
        }
    val consoleName = rememberConsoles().firstOrNull { it.first == systemId }?.second
    val title =
        if (consoleName != null) {
            "$consoleName · ${device.name}"
        } else {
            "${stringResource(R.string.settings_gamepad_console_all)} · ${device.name}"
        }

    LemuroidCardSettingsGroup(title = { Text(text = title) }) {
        keys.forEachIndexed { index, (retroKey, consoleLabel) ->
            if (index > 0) {
                ArcaduneRowDivider(startIndent = 68.dp)
            }
            val inputKey = bindings.keys[retroKey] ?: InputKey(KeyEvent.KEYCODE_UNKNOWN)
            val buttonName = consoleLabel ?: retroKey.displayName(context)

            LemuroidSettingsMenuLink(
                icon = { ArcaduneIconBadge(icon = retroKeyIcon(retroKey.keyCode)) },
                title = { Text(text = buttonName) },
                subtitle = { Text(text = inputKey.displayName()) },
                onClick = {
                    val intent =
                        Intent(context, GamePadBindingActivity::class.java).apply {
                            putExtra(InputBindingUpdater.REQUEST_DEVICE, device)
                            putExtra(InputBindingUpdater.REQUEST_RETRO_KEY, retroKey.keyCode)
                            consoleLabel?.let { putExtra(InputBindingUpdater.REQUEST_BUTTON_NAME, it) }
                            if (systemId != null) {
                                putExtra(InputBindingUpdater.REQUEST_SYSTEM_ID, systemId)
                            }
                        }
                    context.startActivity(intent)
                },
            )
        }

        if (keys.isNotEmpty()) {
            ArcaduneRowDivider(startIndent = 68.dp)
        }
        LemuroidSettingsMenuLink(
            icon = { ArcaduneIconBadge(icon = Icons.Filled.LayersClear) },
            title = { Text(text = stringResource(R.string.settings_gamepad_title_unbind_all)) },
            subtitle = { Text(text = stringResource(R.string.settings_gamepad_summary_unbind_all)) },
            onClick = { viewModel.unbindAllButtons(device, systemId) },
        )

        if (systemId != null) {
            // A console's own mapping: going back to the shared one replaces the shortcuts rows, which are the same
            // for every console.
            ArcaduneRowDivider(startIndent = 68.dp)
            LemuroidSettingsMenuLink(
                enabled = bindings.hasOwnMapping,
                icon = { ArcaduneIconBadge(icon = Icons.Filled.Restore) },
                title = { Text(text = stringResource(R.string.settings_gamepad_title_reset_console)) },
                subtitle = {
                    Text(
                        text =
                            if (bindings.hasOwnMapping) {
                                stringResource(
                                    R.string.settings_gamepad_summary_reset_console_own,
                                    consoleName.orEmpty(),
                                )
                            } else {
                                stringResource(
                                    R.string.settings_gamepad_summary_reset_console_shared,
                                    consoleName.orEmpty(),
                                )
                            },
                    )
                },
                onClick = { viewModel.resetSystemBindings(device, systemId) },
            )
        } else {
            bindings.shortcuts.forEach { shortcut ->
                ArcaduneRowDivider(startIndent = 68.dp)
                DeviceShortcutBinding(context, device, shortcut)
            }
        }
    }
}

@Composable
private fun DeviceShortcutBinding(
    context: Context,
    device: InputDevice,
    shortcut: GameShortcut,
) {
    LemuroidSettingsMenuLink(
        icon = { ArcaduneIconBadge(icon = shortcutTypeIcon(shortcut.type)) },
        title = { Text(text = shortcut.type.displayName()) },
        subtitle = {
            Text(
                text = if (shortcut.keys.isEmpty()) stringResource(R.string.shortcut_not_set) else shortcut.name,
            )
        },
        onClick = {
            val intent =
                Intent(context, GamePadShortcutBindingActivity::class.java).apply {
                    putExtra(ShortcutBindingUpdater.REQUEST_DEVICE, device)
                    putExtra(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE, shortcut.type.name)
                }
            context.startActivity(intent)
        },
    )
}

private fun retroKeyIcon(keyCode: Int): ImageVector =
    when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A -> Icons.Filled.RadioButtonChecked
        KeyEvent.KEYCODE_BUTTON_B -> Icons.Filled.Circle
        KeyEvent.KEYCODE_BUTTON_X -> Icons.Filled.CheckBoxOutlineBlank
        KeyEvent.KEYCODE_BUTTON_Y -> Icons.Filled.ChangeHistory
        KeyEvent.KEYCODE_BUTTON_START -> Icons.Filled.PlayArrow
        KeyEvent.KEYCODE_BUTTON_SELECT -> Icons.Filled.MoreHoriz
        KeyEvent.KEYCODE_BUTTON_MODE -> Icons.Filled.Menu
        KeyEvent.KEYCODE_BUTTON_L1 -> Icons.Filled.Crop169
        KeyEvent.KEYCODE_BUTTON_R1 -> Icons.Filled.SmartButton
        KeyEvent.KEYCODE_BUTTON_L2 -> Icons.Filled.Filter1
        KeyEvent.KEYCODE_BUTTON_R2 -> Icons.Filled.Filter2
        KeyEvent.KEYCODE_BUTTON_THUMBL -> Icons.Filled.Adjust
        KeyEvent.KEYCODE_BUTTON_THUMBR -> Icons.Filled.ControlCamera
        KeyEvent.KEYCODE_DPAD_UP -> Icons.Filled.KeyboardArrowUp
        KeyEvent.KEYCODE_DPAD_DOWN -> Icons.Filled.KeyboardArrowDown
        KeyEvent.KEYCODE_DPAD_LEFT -> Icons.AutoMirrored.Filled.KeyboardArrowLeft
        KeyEvent.KEYCODE_DPAD_RIGHT -> Icons.AutoMirrored.Filled.KeyboardArrowRight
        else -> if (TurboKeys.isTurbo(keyCode)) Icons.Filled.FlashOn else Icons.Filled.Gamepad
    }

private fun shortcutTypeIcon(type: GameShortcutType): ImageVector =
    when (type) {
        GameShortcutType.MENU -> Icons.Filled.Menu
        GameShortcutType.QUICK_SAVE -> Icons.Filled.Save
        GameShortcutType.QUICK_LOAD -> Icons.Filled.Restore
        GameShortcutType.TOGGLE_FAST_FORWARD -> Icons.Filled.FastForward
    }

@Composable
private fun EnabledDeviceCategory(state: InputDevicesSettingsViewModel.State) {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_enabled)) }) {
        state.devices.forEachIndexed { index, device ->
            if (index > 0) {
                ArcaduneRowDivider(startIndent = 68.dp)
            }
            LemuroidSettingsSwitch(
                icon = { ArcaduneIconBadge(icon = Icons.Filled.SportsEsports) },
                state = booleanPreferenceState(key = device.key, default = device.enabledByDefault),
                title = { Text(text = device.name) },
            )
        }
    }
}

@Composable
private fun GeneralOptionsCategory(viewModel: InputDevicesSettingsViewModel) {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_general)) }) {
        LemuroidSettingsMenuLink(
            icon = { ArcaduneIconBadge(icon = Icons.Filled.Refresh) },
            title = { Text(text = stringResource(R.string.settings_gamepad_title_reset_bindings)) },
            subtitle = { Text(text = stringResource(R.string.settings_gamepad_summary_reset_bindings)) },
            onClick = { viewModel.resetAllBindings() },
        )
    }
}
