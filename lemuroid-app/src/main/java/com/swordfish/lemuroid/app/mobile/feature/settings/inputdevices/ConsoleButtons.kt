package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.view.KeyEvent
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.TurboKeys
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.touchinput.skin.ArcaduneSkins
import com.swordfish.touchinput.skin.SkinControl
import com.swordfish.touchinput.skin.SkinVariant

/**
 * The buttons a console has, by the names printed on it, read from its touch skin: the skin sends the same RetroPad
 * keys a gamepad does, so its names say what each RetroPad button is on that console.
 */
object ConsoleButtons {
    private val cache = mutableMapOf<String, Map<Int, String>?>()

    /** RetroPad key code to the console's name for it; null when the console has no skin to read it from. */
    @Synchronized
    fun of(systemId: String): Map<Int, String>? =
        cache.getOrPut(systemId) {
            val system = GameSystem.all().firstOrNull { it.id.dbname == systemId } ?: return@getOrPut null
            val controller =
                system.systemCoreConfigs.firstOrNull()
                    ?.controllerConfigs?.get(0)
                    ?.firstOrNull()
                    ?.touchControllerID
                    ?: return@getOrPut null
            val skin = runCatching { ArcaduneSkins.forController(controller, SkinVariant.MINIMAL) }.getOrNull()
            val controls = skin?.portrait?.controls ?: return@getOrPut null

            val names = linkedMapOf<Int, String>()
            // The buttons on the skin first, then the ones a player can add from the editor's tray.
            controls.sortedBy { it.defaultHidden }.forEach { control ->
                when (control) {
                    is SkinControl.Button ->
                        if (control.keyCode !in names && control.label.isNotBlank()) {
                            names[control.keyCode] = control.label
                        }
                    is SkinControl.Stick ->
                        control.pressKey?.let { key ->
                            if (key !in names) names[key] = if (key == KeyEvent.KEYCODE_BUTTON_THUMBL) "L3" else "R3"
                        }
                    else -> Unit
                }
            }
            names.takeIf { it.isNotEmpty() }
        }

    /**
     * The keys of [customizable] that do something on [systemId], with the console's name for each (null keeps the
     * RetroPad name). Options always stays, it opens the game menu. A console without a skin keeps every key.
     */
    fun keysFor(
        systemId: String,
        customizable: List<RetroKey>,
    ): List<Pair<RetroKey, String?>> {
        val names = of(systemId) ?: return customizable.map { it to null }
        return customizable.mapNotNull { key ->
            val turbo = TurboKeys.isTurbo(key.keyCode)
            val base = if (turbo) TurboKeys.baseOf(key.keyCode) else key.keyCode
            when {
                base == KeyEvent.KEYCODE_BUTTON_MODE -> key to null
                base in names -> key to (if (turbo) "${names.getValue(base)} Turbo" else names.getValue(base))
                else -> null
            }
        }
    }
}
