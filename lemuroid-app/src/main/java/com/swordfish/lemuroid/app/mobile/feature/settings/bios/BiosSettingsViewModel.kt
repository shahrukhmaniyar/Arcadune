package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.BiosManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

class BiosSettingsViewModel(private val biosManager: BiosManager) : ViewModel() {
    class Factory
        @Inject
        constructor(private val biosManager: BiosManager) : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BiosSettingsViewModel(biosManager) as T
            }
        }

    /** What happened to the last BIOS file picked by hand, shown once on the page. */
    sealed interface PickResult {
        data class Added(val bios: Bios) : PickResult

        data class NotRecognised(val fileName: String) : PickResult
    }

    private val _uiState =
        MutableStateFlow(biosManager.cachedBiosInfo ?: biosManager.getBiosInfo())
    val uiState: StateFlow<BiosManager.BiosInfo> = _uiState.asStateFlow()

    private val _pickResult = MutableStateFlow<PickResult?>(null)
    val pickResult: StateFlow<PickResult?> = _pickResult.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    init {
        viewModelScope.launch {
            delay(260)
            _uiState.value = biosManager.getBiosInfoAsync()
        }
    }

    /** Copies BIOS files picked by hand, each recognised by its contents or its name. */
    fun importPicked(
        context: Context,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty()) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _importing.value = true
            val results =
                withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        val name = displayName(appContext, uri) ?: uri.lastPathSegment.orEmpty()
                        val bios =
                            runCatching {
                                biosManager.importPickedBios(name) { appContext.contentResolver.openInputStream(uri) }
                            }.onFailure { Timber.e(it, "Importing picked bios failed") }.getOrNull()
                        if (bios != null) PickResult.Added(bios) else PickResult.NotRecognised(name)
                    }
                }
            _uiState.value = biosManager.getBiosInfoAsync()
            _pickResult.value = results.firstOrNull { it is PickResult.NotRecognised } ?: results.lastOrNull()
            _importing.value = false
        }
    }

    fun clearPickResult() {
        _pickResult.value = null
    }

    private fun displayName(
        context: Context,
        uri: Uri,
    ): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
}
