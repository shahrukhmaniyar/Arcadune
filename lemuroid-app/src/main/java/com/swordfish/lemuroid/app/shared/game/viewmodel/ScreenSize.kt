package com.swordfish.lemuroid.app.shared.game.viewmodel

/** The "Screen size" choices (Settings and the game menu), as the shape the picture is drawn with. */
object ScreenSize {
    /** The 3DS shows its two screens in its own arrangement: Screen size leaves it alone. */
    private val UNSUPPORTED_SYSTEMS = setOf("3ds")

    /**
     * The DS has a Screen size of its own, set from the game menu, instead of following the one in Settings: a size
     * picked for one-screen consoles (Stretch to fill, say) would otherwise suddenly reshape both DS screens too.
     */
    private val OWN_SETTING_SYSTEMS = setOf("nds")

    fun appliesTo(systemId: String): Boolean = systemId !in UNSUPPORTED_SYSTEMS

    fun hasOwnConsoleSetting(systemId: String): Boolean = systemId in OWN_SETTING_SYSTEMS

    /** Where a console with [hasOwnConsoleSetting] keeps its Screen size. */
    fun consolePreferenceKey(systemId: String): String = "pref_key_screen_size_console_$systemId"

    /** Below 0: the game's own shape. 0: stretched over the whole screen area. Above 0: width / height. */
    fun ratioOf(value: String): Float =
        when (value) {
            "stretch" -> 0f
            "4_3" -> 4f / 3f
            "16_9" -> 16f / 9f
            "3_2" -> 3f / 2f
            "1_1" -> 1f
            else -> -1f
        }

    /** [ratioOf] for a game of [systemId]: always the game's own shape on the 3DS. */
    fun ratioOf(
        value: String,
        systemId: String,
    ): Float = if (appliesTo(systemId)) ratioOf(value) else -1f
}
