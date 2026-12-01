package com.swordfish.lemuroid.app.shared.game.viewmodel

/** The "Screen size" choices (Settings and the game menu), as the shape the picture is drawn with. */
object ScreenSize {
    /** The DS and 3DS show two screens in their own arrangement: Screen size leaves them alone. */
    private val TWO_SCREEN_SYSTEMS = setOf("nds", "3ds")

    fun appliesTo(systemId: String): Boolean = systemId !in TWO_SCREEN_SYSTEMS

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

    /** [ratioOf] for a game of [systemId]: always the game's own shape on the DS and 3DS. */
    fun ratioOf(
        value: String,
        systemId: String,
    ): Float = if (appliesTo(systemId)) ratioOf(value) else -1f
}
