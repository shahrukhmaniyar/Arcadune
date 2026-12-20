package com.swordfish.lemuroid.lib.storage

/**
 * Where in-game saves are kept: the phone's own storage or a removable SD card.
 * Save states are not affected.
 */
enum class SavesStorageLocation(
    val preferenceValue: String,
) {
    INTERNAL("internal"),
    SD_CARD("sdcard"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromPreference(value: String?): SavesStorageLocation =
            entries.firstOrNull { it.preferenceValue == value } ?: INTERNAL
    }
}
