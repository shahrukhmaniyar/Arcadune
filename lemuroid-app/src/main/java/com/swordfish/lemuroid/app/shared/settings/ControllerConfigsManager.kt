package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ControllerConfigsManager(private val sharedPreferences: Lazy<SharedPreferences>) {
    suspend fun getControllerConfigs(
        systemId: SystemID,
        systemCoreConfig: SystemCoreConfig,
        game: Game? = null,
    ): Map<Int, ControllerConfig> =
        withContext(Dispatchers.IO) {
            systemCoreConfig.controllerConfigs.entries
                .associate { (port, controllers) ->
                    val currentName =
                        sharedPreferences.get().getString(
                            getPreferenceKey(systemId.dbname, systemCoreConfig.coreID, port, controllers, game),
                            null,
                        )

                    val currentController =
                        controllers.firstOrNull { it.name == currentName }
                            ?: getDefaultConfig(controllers, game)

                    port to currentController
                }
        }

    companion object {
        fun getSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
        ) = "pref_key_controller_type_${systemId}_${coreID.coreName}_$port"

        /**
         * Where a port's choice is kept. A port that offers a light gun keeps it per game: a Zapper picked for
         * Duck Hunt must not stay plugged in for Contra. Other ports keep one choice for the whole console.
         */
        fun getPreferenceKey(
            systemId: String,
            coreID: CoreID,
            port: Int,
            controllers: List<ControllerConfig>,
            game: Game?,
        ): String {
            val consoleKey = getSharedPreferencesId(systemId, coreID, port)
            return if (game != null && controllers.any { it.lightGun }) {
                "${consoleKey}_game_${game.fileName}"
            } else {
                consoleKey
            }
        }

        /** What a port uses until the player picks: the gun for a known gun game, otherwise the first pad. */
        fun getDefaultConfig(
            controllers: List<ControllerConfig>,
            game: Game?,
        ): ControllerConfig {
            val gun = controllers.firstOrNull { it.lightGun }
            if (gun != null && game != null && LightGunGames.isGunGame(game)) return gun
            return controllers.firstOrNull { !it.lightGun } ?: controllers.first()
        }
    }
}
