package com.swordfish.lemuroid.app.shared.input

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.library.GameSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

/** Outlives the binding screen, so a binding is still saved after the screen has closed. */
internal val bindingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class InputBindingUpdater(private val inputDeviceManager: InputDeviceManager, intent: Intent) {
    val extras = parseExtras(intent)

    fun getTitle(context: Context): String {
        extras.buttonName?.let { return context.getString(R.string.gamepad_binding_update_title_named, it) }
        val keyName = InputKey(extras.retroKey).displayName()
        return context.getString(R.string.gamepad_binding_update_title, keyName)
    }

    fun getMessage(context: Context): String {
        val message = context.getString(R.string.gamepad_binding_update_description, extras.device.name)
        val system = extras.systemId?.let { id -> GameSystem.all().firstOrNull { it.id.dbname == id } }
        return if (system != null) {
            val systemName = context.getString(system.titleResId)
            message + "\n" + context.getString(R.string.gamepad_binding_update_system, systemName)
        } else {
            message
        }
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        Timber.d("Received input binding event: $event ${event.device}")
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onKeyDown(event)
            KeyEvent.ACTION_UP -> onKeyUp(event)
            else -> false
        }
    }

    private fun onKeyDown(event: KeyEvent): Boolean {
        return isTargetedDevice(event.device)
    }

    private fun onKeyUp(event: KeyEvent): Boolean {
        if (!isTargetedDevice(event.device)) return false

        // Saved in the background (the screen closes right away); the settings list updates when it lands.
        val device = event.device
        val keyCode = event.keyCode
        bindingScope.launch {
            runCatching {
                inputDeviceManager.updateBinding(device, RetroKey(extras.retroKey), InputKey(keyCode), extras.systemId)
            }
                .onFailure { Timber.e(it, "Could not save the button binding") }
        }

        return true
    }

    private fun isTargetedDevice(device: InputDevice?): Boolean {
        return device != null && extras.device.name == device.name
    }

    private fun parseExtras(intent: Intent): IntentExtras {
        val device =
            intent.extras?.getParcelable<InputDevice>(REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")

        val retroKey =
            intent.extras?.getInt(REQUEST_RETRO_KEY)
                ?: throw IllegalArgumentException("REQUEST_RETRO_KEY has not been passed")

        // Only set when a console's own mapping is being changed; otherwise the general mapping is.
        val systemId = intent.extras?.getString(REQUEST_SYSTEM_ID)
        val buttonName = intent.extras?.getString(REQUEST_BUTTON_NAME)

        return IntentExtras(device, retroKey, systemId, buttonName)
    }

    data class IntentExtras(
        val device: InputDevice,
        val retroKey: Int,
        val systemId: String?,
        val buttonName: String?,
    )

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_RETRO_KEY = "REQUEST_RETRO_KEY"
        const val REQUEST_SYSTEM_ID = "REQUEST_SYSTEM_ID"
        const val REQUEST_BUTTON_NAME = "REQUEST_BUTTON_NAME"
    }
}
