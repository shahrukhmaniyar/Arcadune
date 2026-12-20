package com.swordfish.lemuroid.lib.storage

import android.content.Context
import android.os.Environment
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import java.io.File

class DirectoriesManager(private val appContext: Context) {
    private val preferences by lazy { SharedPreferencesHelper.getSharedPreferences(appContext) }

    @Deprecated("Use the external states directory")
    fun getInternalStatesDirectory(): File =
        File(appContext.filesDir, "states").apply {
            mkdirs()
        }

    fun getCoresDirectory(): File =
        File(appContext.filesDir, "cores").apply {
            mkdirs()
        }

    fun getSystemDirectory(): File =
        File(appContext.filesDir, "system").apply {
            mkdirs()
        }

    fun getStatesDirectory(): File =
        File(appContext.getExternalFilesDir(null), "states").apply {
            mkdirs()
        }

    fun getStatesPreviewDirectory(): File =
        File(appContext.getExternalFilesDir(null), "state-previews").apply {
            mkdirs()
        }

    /** Where in-game saves are kept: internal storage unless the user picked the SD card. */
    fun getSavesStorageLocation(): SavesStorageLocation =
        SavesStorageLocation.fromPreference(preferences.getString(PREF_KEY_SAVES_STORAGE_LOCATION, null))

    fun setSavesStorageLocation(location: SavesStorageLocation) {
        // commit() so the game process reads the new location as soon as a game starts.
        preferences
            .edit()
            .putString(PREF_KEY_SAVES_STORAGE_LOCATION, location.preferenceValue)
            .commit()
    }

    /**
     * The app folder on a mounted removable SD card, or null when there is none.
     * App-specific folders need no storage permission on any Android version.
     */
    fun getSdCardRoot(): File? =
        appContext.getExternalFilesDirs(null)
            .filterNotNull()
            .drop(1)
            .firstOrNull {
                Environment.isExternalStorageRemovable(it) &&
                    Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED
            }

    fun isSavesStorageLocationAvailable(location: SavesStorageLocation): Boolean =
        when (location) {
            SavesStorageLocation.INTERNAL -> true
            SavesStorageLocation.SD_CARD -> getSdCardRoot() != null
            SavesStorageLocation.CUSTOM -> getCustomSavesDirectory() != null
        }

    /** A folder picked by the user (e.g. /storage/emulated/0/arcadune), or null if it is gone. */
    fun getCustomSavesDirectory(): File? =
        preferences.getString(PREF_KEY_CUSTOM_SAVES_DIRECTORY, null)
            ?.let { File(it) }
            ?.takeIf { it.isDirectory }

    fun setCustomSavesDirectory(path: String?) {
        preferences
            .edit()
            .putString(PREF_KEY_CUSTOM_SAVES_DIRECTORY, path)
            .commit()
    }

    fun getSavesDirectoryFor(location: SavesStorageLocation): File {
        if (location == SavesStorageLocation.CUSTOM) {
            return getCustomSavesDirectory() ?: getSavesDirectoryFor(SavesStorageLocation.INTERNAL)
        }
        val root =
            when (location) {
                SavesStorageLocation.INTERNAL -> appContext.getExternalFilesDir(null)
                SavesStorageLocation.SD_CARD -> getSdCardRoot() ?: appContext.getExternalFilesDir(null)
                SavesStorageLocation.CUSTOM -> appContext.getExternalFilesDir(null)
            } ?: appContext.filesDir
        return File(root, "saves").apply {
            mkdirs()
        }
    }

    fun getSavesDirectory(): File = getSavesDirectoryFor(getSavesStorageLocation())

    /** The save each battery save replaced, kept so a bad write can be undone (see SavesManager). */
    fun getPreviousSavesDirectory(): File =
        File(appContext.getExternalFilesDir(null), "saves-previous").apply {
            mkdirs()
        }

    fun getInternalRomsDirectory(): File =
        File(appContext.getExternalFilesDir(null), "roms").apply {
            mkdirs()
        }

    companion object {
        const val PREF_KEY_SAVES_STORAGE_LOCATION = "saves_storage_location"
        const val PREF_KEY_CUSTOM_SAVES_DIRECTORY = "saves_storage_custom_directory"
    }
}
