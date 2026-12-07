package com.swordfish.lemuroid.lib.controller

import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.TouchControllerID
import java.io.Serializable

data class ControllerConfig(
    val name: String,
    val displayName: Int,
    val touchControllerID: TouchControllerID,
    val allowTouchRotation: Boolean = false,
    val allowTouchOverlay: Boolean = true,
    val mergeDPADAndLeftStickEvents: Boolean = false,
    // PlayStation DualShock: the left stick also presses the D-pad (at its edge), for games made before the
    // DualShock that only read the D-pad. Unlike mergeDPADAndLeftStickEvents, the D-pad does not move the stick.
    val leftStickAlsoPressesDpad: Boolean = false,
    val libretroDescriptor: String? = null,
    val libretroId: Int? = null,
    // A light gun: the game screen takes touches, to aim and shoot (see the light gun in LibretroDroid's input).
    val lightGun: Boolean = false,
    val tiltConfigurations: List<TiltConfiguration> = emptyList(),
) : Serializable {
    fun getTouchControllerConfig(): TouchControllerID.Config {
        return TouchControllerID.getConfig(touchControllerID)
    }

    companion object {
        /**
         * Whether the game menu offers a choice for [port]: it has more than one controller, and a gamepad is
         * connected for it or one of them is a light gun (played on the touch screen, so no gamepad is needed).
         */
        fun isPortShown(
            port: Int,
            connectedGamePads: Int,
            configs: List<ControllerConfig>?,
        ): Boolean = configs != null && configs.size >= 2 && (port < connectedGamePads || configs.any { it.lightGun })
    }
}
