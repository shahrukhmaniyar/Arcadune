package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.TurboKeys
import com.swordfish.lemuroid.app.shared.input.inputclass.getInputClass
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.kotlin.NTuple2
import com.swordfish.lemuroid.common.kotlin.NTuple4
import com.swordfish.lemuroid.common.kotlin.filterNotNullValues
import com.swordfish.lemuroid.common.kotlin.toIndexedMap
import com.swordfish.lemuroid.common.kotlin.zipOnKeys
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.libretrodroid.Controller
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.libretrodroid.Variable
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.TouchControllerID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.abs

class GameViewModelInput(
    private val appContext: Context,
    private val system: GameSystem,
    private val game: Game,
    private val systemCoreConfig: SystemCoreConfig,
    private val inputDeviceManager: InputDeviceManager,
    private val controllerConfigsManager: ControllerConfigsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    // Turbo buttons being held, by (port, RetroPad key), and the normal buttons held, the same way.
    private val turboJobs = mutableMapOf<Pair<Int, Int>, Job>()
    private val heldKeys = mutableSetOf<Pair<Int, Int>>()

    private data class SingleAxisEvent(val axis: Int, val action: Int, val keyCode: Int, val port: Int)

    private data class KeySnapshot(
        val device: InputDevice,
        val action: Int,
        val keyCode: Int,
        val repeatCount: Int,
    )

    private data class MotionSnapshot(
        val device: InputDevice,
        val source: Int,
        val hatX: Float,
        val hatY: Float,
        val x: Float,
        val y: Float,
        val z: Float,
        val rz: Float,
        val extraAxes: Map<Int, Float>,
    )

    private val controllerConfigsState = MutableStateFlow<Map<Int, ControllerConfig>>(mapOf())
    private val keyEventsFlow: MutableSharedFlow<KeySnapshot> = MutableSharedFlow(extraBufferCapacity = 64)
    private val motionEventsFlow: MutableSharedFlow<MotionSnapshot> = MutableSharedFlow(extraBufferCapacity = 64)

    fun getAllTiltConfigurations(): List<TiltConfiguration> {
        return controllerConfigsState.value[0]
            ?.tiltConfigurations
            ?: emptyList()
    }

    fun getControllerConfigState(): Flow<Map<Int, ControllerConfig>> {
        return controllerConfigsState
    }

    fun refreshControllerConfigs() {
        scope.launch {
            try {
                val controllers = controllerConfigsManager.getControllerConfigs(system.id, systemCoreConfig, game)
                controllerConfigsState.value = controllers
            } catch (e: Exception) {
                Timber.e(e)
            }
        }
    }

    private fun sendStickMotions(
        event: MotionSnapshot,
        port: Int,
    ) {
        if (port < 0) return
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
            val config = controllerConfigsState.value[port]
            if (config?.mergeDPADAndLeftStickEvents == true) {
                sendMergedMotionEvents(event, port)
            } else {
                sendSeparateMotionEvents(event, port, config?.leftStickAlsoPressesDpad == true)
            }
        }
    }

    private fun sendMergedMotionEvents(
        event: MotionSnapshot,
        port: Int,
    ) {
        val xVal = if (abs(event.hatX) >= abs(event.x)) event.hatX else event.x
        val yVal = if (abs(event.hatY) >= abs(event.y)) event.hatY else event.y

        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, xVal, yVal, port)
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, xVal, yVal, port)
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_RIGHT, event.z, event.rz, port)
    }

    private fun sendSeparateMotionEvents(
        event: MotionSnapshot,
        port: Int,
        leftStickAlsoPressesDpad: Boolean,
    ) {
        // The hat wins while it is pressed; otherwise the stick presses the D-pad at its edge (see StickDpad).
        val (dpadX, dpadY) =
            if (leftStickAlsoPressesDpad && event.hatX == 0f && event.hatY == 0f) {
                StickDpad.of(event.x, event.y)
            } else {
                event.hatX to event.hatY
            }
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, dpadX, dpadY, port)
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, event.x, event.y, port)
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_RIGHT, event.z, event.rz, port)
    }

    fun sendKeyEvent(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val device = event.device ?: return false
        if (InputKey(keyCode) in device.getInputClass().getInputKeys()) {
            val snapshot = KeySnapshot(device, event.action, keyCode, event.repeatCount)
            if (!keyEventsFlow.tryEmit(snapshot)) {
                scope.launch { keyEventsFlow.emit(snapshot) }
            }
            return true
        }
        return false
    }

    fun sendMotionEvent(event: MotionEvent): Boolean {
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        val isGamepad = (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isJoystick && !isGamepad) return false
        val device = event.device ?: return false
        val extraAxes = device.getInputClass().getAxesMap().keys.associateWith { event.getAxisValue(it) }
        val snapshot =
            MotionSnapshot(
                device = device,
                source = event.source,
                hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X),
                hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y),
                x = event.getAxisValue(MotionEvent.AXIS_X),
                y = event.getAxisValue(MotionEvent.AXIS_Y),
                z = event.getAxisValue(MotionEvent.AXIS_Z),
                rz = event.getAxisValue(MotionEvent.AXIS_RZ),
                extraAxes = extraAxes,
            )
        if (!motionEventsFlow.tryEmit(snapshot)) {
            scope.launch { motionEventsFlow.emit(snapshot) }
        }
        return true
    }

    fun getEnabledInputDevices(): Flow<List<InputDevice>> {
        return inputDeviceManager.getEnabledInputsObservable()
    }

    private fun updateControllers(controllers: Map<Int, ControllerConfig>) {
        retroGameView.retroGameView
            ?.getControllers()?.toIndexedMap()
            ?.zipOnKeys(controllers, this::findControllerId)
            ?.filterNotNullValues()
            ?.forEach { (port, controllerId) ->
                Timber.i("Controls setting $port to $controllerId")
                retroGameView.retroGameView?.setControllerType(port, controllerId)
            }

        val controllerVars = mutableListOf<Variable>()
        if (systemCoreConfig.coreID == CoreID.PICODRIVE) {
            controllers.forEach { (port, config) ->
                if (port == 0 || port == 1) {
                    val padType =
                        when (config.touchControllerID) {
                            TouchControllerID.GENESIS_6 -> "6 button pad"
                            TouchControllerID.GENESIS_3 -> "3 button pad"
                            else -> null
                        }
                    if (padType != null) {
                        controllerVars += Variable("picodrive_input${port + 1}", padType)
                    }
                }
            }
        }
        // SwanStation's analog mode is not tied to the DualShock choice: forcing it on made games made before the
        // DualShock ignore every button (#7). The game switches it, or the "Analog sticks" setting forces it.
        if (controllerVars.isNotEmpty()) {
            retroGameView.retroGameView?.updateVariables(*controllerVars.toTypedArray())
        }
    }

    private fun findControllerId(
        supported: Array<Controller>,
        controllerConfig: ControllerConfig,
    ): Int? {
        return supported
            .firstOrNull { controller ->
                sequenceOf(
                    controller.id == controllerConfig.libretroId,
                    controller.description == controllerConfig.libretroDescriptor,
                ).any { it }
            }?.id
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeControllerConfigsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadShortcutsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadKeysFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeVirtualGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeControllersConfigFlow()
        }
    }

    private suspend fun initializeControllerConfigsFlow() {
        retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
        controllerConfigsState.safeCollect {
            updateControllers(it)
        }
    }

    private suspend fun initializeGamePadShortcutsFlow() {
        inputDeviceManager.getGameShortcutsObservable()
            .distinctUntilChanged()
            .safeCollect { allShortcuts ->
                allShortcuts.values
                    .firstNotNullOfOrNull { shortcuts ->
                        shortcuts.firstOrNull { it.type == GameShortcutType.MENU }
                    }
                    ?.let {
                        val message =
                            appContext.resources.getString(
                                R.string.game_toast_settings_button_using_gamepad,
                                it.name,
                            )
                        sideEffects.showToast(message)
                    }
            }
    }

    private suspend fun initializeGamePadKeysFlow() {
        val pressedKeys = mutableSetOf<Int>()

        val filteredKeyEvents =
            keyEventsFlow
                .filter { it.repeatCount == 0 }
                .map { Triple(it.device, it.action, it.keyCode) }
                .distinctUntilChanged()

        val combinedObservable =
            combine(
                inputDeviceManager.getGameShortcutsObservable(),
                inputDeviceManager.getGamePadsPortMapperObservable(),
                inputDeviceManager.getInputBindingsObservable(system.id.dbname),
                filteredKeyEvents,
                ::NTuple4,
            )

        combinedObservable
            .onStart { pressedKeys.clear() }
            .onCompletion {
                pressedKeys.clear()
                stopAllTurbo()
            }
            .safeCollect { (shortcuts, ports, bindings, event) ->
                val (device, action, keyCode) = event
                val port = ports(device)
                val bindKeyCode = bindings(device)[InputKey(keyCode)]?.keyCode ?: keyCode

                if (port == 0) {
                    if (bindKeyCode == KeyEvent.KEYCODE_BUTTON_MODE && action == KeyEvent.ACTION_DOWN) {
                        sideEffects.showMenu(tilt, this)
                        return@safeCollect
                    }

                    if (action == KeyEvent.ACTION_DOWN) {
                        pressedKeys.add(keyCode)
                    } else if (action == KeyEvent.ACTION_UP) {
                        pressedKeys.remove(keyCode)
                    }

                    shortcuts[device]?.forEach { shortcut ->
                        if (shortcut.keys.isNotEmpty() && pressedKeys.containsAll(shortcut.keys)) {
                            when (shortcut.type) {
                                GameShortcutType.MENU -> sideEffects.showMenu(tilt, this)
                                GameShortcutType.QUICK_LOAD -> sideEffects.loadQuickSave()
                                GameShortcutType.QUICK_SAVE -> sideEffects.saveQuickSave()
                                GameShortcutType.TOGGLE_FAST_FORWARD -> sideEffects.toggleFastForward()
                            }
                            return@safeCollect
                        }
                    }
                }

                port?.let {
                    if (TurboKeys.isTurbo(bindKeyCode)) {
                        handleTurboKey(action, TurboKeys.baseOf(bindKeyCode), it)
                    } else {
                        if (action == KeyEvent.ACTION_DOWN) {
                            heldKeys.add(it to bindKeyCode)
                        } else if (action == KeyEvent.ACTION_UP) {
                            heldKeys.remove(it to bindKeyCode)
                        }
                        retroGameView.retroGameView?.sendKeyEvent(action, bindKeyCode, it)
                    }
                }
            }
    }

    /**
     * A turbo button presses its button over and over while it is held. A normal button bound to the same RetroPad
     * button and held at the same time keeps it down.
     */
    private fun handleTurboKey(
        action: Int,
        keyCode: Int,
        port: Int,
    ) {
        val key = port to keyCode
        when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (turboJobs.containsKey(key)) return
                turboJobs[key] =
                    scope.launch {
                        var pressed = false
                        while (isActive) {
                            pressed = !pressed
                            if (pressed) {
                                retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_DOWN, keyCode, port)
                            } else if (key !in heldKeys) {
                                retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_UP, keyCode, port)
                            }
                            delay(TurboKeys.PRESS_MILLIS)
                        }
                    }
            }
            KeyEvent.ACTION_UP -> {
                turboJobs.remove(key)?.cancel()
                if (key !in heldKeys) {
                    retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_UP, keyCode, port)
                }
            }
        }
    }

    /** Lets go of every turbo button, for example when the game menu opens and the key release goes to it. */
    private fun stopAllTurbo() {
        turboJobs.forEach { (key, job) ->
            job.cancel()
            if (key !in heldKeys) {
                retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_UP, key.second, key.first)
            }
        }
        turboJobs.clear()
    }

    override fun onPause(owner: LifecycleOwner) {
        stopAllTurbo()
        super.onPause(owner)
    }

    private suspend fun initializeVirtualGamePadMotionsFlow() {
        val events =
            combine(
                inputDeviceManager.getGamePadsPortMapperObservable(),
                motionEventsFlow,
                ::NTuple2,
            )

        events
            .mapNotNull { (ports, event) ->
                ports(event.device)?.let { it to event }
            }
            .map { (port, event) ->
                val axes = event.device.getInputClass().getAxesMap().entries

                axes.map { (axis, button) ->
                    val action =
                        if ((event.extraAxes[axis] ?: 0f) > 0.5f) {
                            KeyEvent.ACTION_DOWN
                        } else {
                            KeyEvent.ACTION_UP
                        }
                    SingleAxisEvent(axis, action, button, port)
                }.toSet()
            }
            .scan(emptySet<SingleAxisEvent>()) { prev, next ->
                next.minus(prev).forEach {
                    retroGameView.retroGameView?.sendKeyEvent(it.action, it.keyCode, it.port)
                }
                next
            }
            .safeCollect { }
    }

    private suspend fun initializeGamePadMotionsFlow() {
        val events =
            combine(
                inputDeviceManager.getGamePadsPortMapperObservable(),
                motionEventsFlow,
                ::NTuple2,
            )

        events
            .safeCollect { (ports, event) ->
                ports(event.device)?.let {
                    sendStickMotions(event, it)
                }
            }
    }

    private suspend fun initializeControllersConfigFlow() {
        try {
            retroGameView.waitRetroGameViewInitialized()
            val controllers = controllerConfigsManager.getControllerConfigs(system.id, systemCoreConfig, game)
            controllerConfigsState.value = controllers
        } catch (e: Exception) {
            Timber.e(e)
        }
    }
}
