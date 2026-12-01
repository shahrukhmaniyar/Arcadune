package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * The folders with the player's games: the main one (chosen first, kept where it always was) and any
 * extra ones added after it, for example one on internal storage and one on an SD card.
 */
object RomFolders {
    const val EXTRA_FOLDERS_KEY = "extra_rom_folders"

    fun mainFolder(context: Context): String? =
        prefs(context).getString(context.getString(R.string.pref_key_extenral_folder), null)?.takeIf { it.isNotBlank() }

    fun extraFolders(context: Context): List<String> = decode(prefs(context).getString(EXTRA_FOLDERS_KEY, null))

    /** Every folder to scan, main first, without repeats. */
    fun allFolders(context: Context): List<String> =
        (listOfNotNull(mainFolder(context)) + extraFolders(context)).distinct()

    /** Adds [uri] as an extra folder. False when it is already one of the folders. */
    fun addExtra(
        context: Context,
        uri: String,
    ): Boolean {
        if (uri in allFolders(context)) return false
        prefs(context).edit().putString(EXTRA_FOLDERS_KEY, encode(extraFolders(context) + uri)).apply()
        return true
    }

    fun removeExtra(
        context: Context,
        uri: String,
    ) {
        prefs(context).edit().putString(EXTRA_FOLDERS_KEY, encode(extraFolders(context) - uri)).apply()
    }

    fun decode(value: String?): List<String> =
        value.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun encode(folders: List<String>): String = folders.distinct().joinToString("\n")

    private fun prefs(context: Context) = SharedPreferencesHelper.getLegacySharedPreferences(context)
}
