package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.content.Context
import android.view.InputDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.common.kotlin.reverseLookup
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber

@OptIn(ExperimentalCoroutinesApi::class)
class InputDevicesSettingsViewModel(
    appContext: Context,
    private val inputDeviceManager: InputDeviceManager,
    // The console whose mapping this page shows and changes; null for the mapping all consoles share.
    private val systemId: String?,
) : ViewModel() {
    class Factory(
        val appContext: Context,
        val inputDeviceManager: InputDeviceManager,
        val systemId: String? = null,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InputDevicesSettingsViewModel(appContext, inputDeviceManager, systemId) as T
        }
    }

    data class DeviceView(
        val name: String,
        val key: String,
        val enabledByDefault: Boolean,
    )

    data class BindingsView(
        val keys: Map<RetroKey, InputKey> = emptyMap(),
        val shortcuts: List<GameShortcut> = emptyList(),
        val hasOwnMapping: Boolean = false,
    )

    data class State(
        val devices: List<DeviceView> = emptyList(),
        val bindings: Map<InputDevice, BindingsView> = emptyMap(),
        // The console whose mapping is shown and changed; null for the mapping all consoles share.
        val systemId: String? = null,
        // The consoles that have their own mapping on an enabled device.
        val ownMappingSystems: Set<String> = emptySet(),
    )

    val uiState =
        initializeState(appContext)
            .stateIn(viewModelScope, started = SharingStarted.Lazily, State(systemId = systemId))

    fun resetAllBindings() {
        viewModelScope.launch {
            inputDeviceManager.resetAllBindings()
        }
    }

    fun resetSystemBindings(
        device: InputDevice,
        systemId: String,
    ) {
        viewModelScope.launch {
            runCatching { inputDeviceManager.resetSystemBindings(device, systemId) }
                .onFailure { Timber.e(it, "Could not reset the console's mapping") }
        }
    }

    fun unbindAllButtons(
        device: InputDevice,
        systemId: String?,
    ) {
        viewModelScope.launch {
            runCatching { inputDeviceManager.unbindAllButtons(device, systemId) }
                .onFailure { Timber.e(it, "Could not unbind the buttons") }
        }
    }

    private fun initializeState(context: Context): Flow<State> {
        val devicesViews = getEnabledDevicesViews(context)
        val bindingsViews = getDevicesBindingViews(systemId)
        val ownMapping = inputDeviceManager.getSystemsWithOwnMappingObservable()
        return combine(devicesViews, bindingsViews, ownMapping) { devices, (_, bindings), own ->
            State(devices, bindings, systemId, own)
        }
    }

    private fun getEnabledDevicesViews(context: Context): Flow<List<DeviceView>> {
        return inputDeviceManager.getDistinctGamePadsObservable()
            .map { devices -> devices.map { buildDeviceView(context, it) } }
    }

    private fun buildDeviceView(
        context: Context,
        device: InputDevice,
    ): DeviceView {
        return DeviceView(
            device.name,
            InputDeviceManager.computeEnabledGamePadPreference(device),
            device.getLemuroidInputDevice().isEnabledByDefault(context),
        )
    }

    private fun getDevicesBindingViews(systemId: String?): Flow<Pair<String?, Map<InputDevice, BindingsView>>> {
        val devicesFlow = inputDeviceManager.getEnabledInputsObservable()
        val bindingsFlow = inputDeviceManager.getDeviceBindingsObservable(systemId)
        val shortcutsFlow = inputDeviceManager.getGameShortcutsObservable()

        return combine(devicesFlow, bindingsFlow, shortcutsFlow) { devices, allBindings, allShortcuts ->
            val views =
                devices.associateWith { device ->
                    // Every shortcut the device supports is listed, also the ones nobody has set yet (quick save,
                    // quick load, fast-forward start unset), so there is always a row to tap and bind.
                    val bound = allShortcuts[device].orEmpty()
                    val shortcuts =
                        device.getLemuroidInputDevice().getSupportedShortcuts().map { type ->
                            bound.firstOrNull { it.type == type } ?: GameShortcut(type = type, keys = emptySet())
                        }
                    val deviceBindings = allBindings[device]
                    val keys = deviceBindings?.keys.orEmpty().reverseLookup()

                    BindingsView(keys, shortcuts, deviceBindings?.hasOwnMapping == true)
                }
            systemId to views
        }
    }
}
