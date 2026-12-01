package com.swordfish.lemuroid.app.shared.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.displayErrorDialog
import com.swordfish.lemuroid.lib.android.RetrogradeActivity
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.RomFolders
import timber.log.Timber
import javax.inject.Inject

class StorageFrameworkPickerLauncher : RetrogradeActivity() {
    @Inject
    lateinit var directoriesManager: DirectoriesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            val intent =
                Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    this.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    this.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    this.addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                    this.putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                }
            try {
                startActivityForResult(intent, REQUEST_CODE_PICK_FOLDER)
            } catch (e: Exception) {
                showStorageAccessFrameworkNotSupportedDialog()
            }
        }
    }

    private fun showStorageAccessFrameworkNotSupportedDialog() {
        val message = getString(R.string.dialog_saf_not_found, directoriesManager.getInternalRomsDirectory())
        val actionLabel = getString(R.string.ok)
        displayErrorDialog(message, actionLabel) { finish() }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        resultData: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, resultData)

        if (requestCode == REQUEST_CODE_PICK_FOLDER && resultCode == Activity.RESULT_OK) {
            val sharedPreferences = SharedPreferencesHelper.getLegacySharedPreferences(this)
            val preferenceKey = getString(com.swordfish.lemuroid.lib.R.string.pref_key_extenral_folder)

            val currentValue: String? = sharedPreferences.getString(preferenceKey, null)
            val newValue = resultData?.data

            if (newValue != null) {
                val addingExtra = intent.getBooleanExtra(EXTRA_ADD_FOLDER, false)
                if (addingExtra && currentValue != null) {
                    // Another games folder next to the main one (re-picking one already there only renews
                    // Android's permission for it).
                    RomFolders.addExtra(this, newValue.toString())
                } else if (newValue.toString() != currentValue) {
                    sharedPreferences.edit().apply {
                        this.putString(preferenceKey, newValue.toString())
                        this.apply()
                    }
                    // The new main folder is no longer an extra one.
                    RomFolders.removeExtra(this, newValue.toString())
                }

                // Always ask Android to keep the permission, even for the folder that was already
                // chosen: if Android dropped it, picking the same folder again is how players fix it.
                runCatching { updatePersistableUris(newValue) }
                    .onFailure { Timber.e(it, "Could not keep access to $newValue") }
            }

            startLibraryIndexWork()
        }
        finish()
    }

    /** Keeps Android's permission for every games folder in use, and lets go of the others. */
    private fun updatePersistableUris(uri: Uri) {
        val inUse = RomFolders.allFolders(this).toSet() + uri.toString()
        contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .filter { it.uri.toString() !in inUse }
            .forEach {
                contentResolver.releasePersistableUriPermission(
                    it.uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun startLibraryIndexWork() {
        LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
    }

    companion object {
        private const val REQUEST_CODE_PICK_FOLDER = 1
        private const val EXTRA_ADD_FOLDER = "add_folder"

        fun pickFolder(context: Context) {
            val intent = Intent(context, StorageFrameworkPickerLauncher::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** Picks one more games folder, kept next to the main one. */
        fun addFolder(context: Context) {
            val intent = Intent(context, StorageFrameworkPickerLauncher::class.java).putExtra(EXTRA_ADD_FOLDER, true)
            // Settings hands over the application context, which can only start a screen in a new task.
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** Stops using an extra games folder; its games leave the library on the rescan. */
        fun removeFolder(
            context: Context,
            uri: String,
        ) {
            RomFolders.removeExtra(context, uri)
            if (uri !in RomFolders.allFolders(context)) {
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(
                        Uri.parse(uri),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        }
    }
}
