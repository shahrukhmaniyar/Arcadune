package com.swordfish.lemuroid.app.shared.update

import android.content.Context
import android.content.res.Configuration
import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneColors
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneGlassCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcadunePillButton
import com.swordfish.lemuroid.app.shared.update.AppUpdater.State
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle

/**
 * The update notice of the library: shown only while there is an update to get. The X hides it for that
 * version (it comes back when a newer one is out, and Settings > Updates still has it); while a download or
 * an install is going it stays. Sideways it is slimmer, so it doesn't take the whole screen.
 */
@Composable
fun UpdateNotice(modifier: Modifier = Modifier) {
    if (!AppUpdater.isSupported) return
    val context = LocalContext.current
    val state by AppUpdater.state.collectAsState()
    var dismissedVersion by remember { mutableStateOf(UpdateNoticePrefs.dismissedVersion(context)) }
    val version =
        when (val current = state) {
            is State.Available -> current.release.version
            is State.Downloading -> current.release.version
            is State.ReadyToInstall -> current.release.version
            is State.Installing -> current.release.version
            is State.Failed -> current.release?.version
            else -> null
        } ?: return
    val busy = state is State.Downloading || state is State.ReadyToInstall || state is State.Installing
    if (!busy && version == dismissedVersion) return

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val dismiss = {
        UpdateNoticePrefs.dismiss(context, version)
        dismissedVersion = version
    }
    val available = state as? State.Available
    // Sideways, a plain "update available" notice is one row: the title, Download and the X.
    if (landscape && available != null) {
        ArcaduneGlassCard(modifier = modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.update_available, available.release.version),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ArcaduneColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ArcadunePillButton(
                    label =
                        stringResource(
                            R.string.update_download,
                            Formatter.formatShortFileSize(context, available.release.apkSize),
                        ),
                    highlighted = true,
                    onClick = { AppUpdater.download(context, available.release) },
                )
                IconButton(onClick = dismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.update_dismiss),
                        tint = ArcaduneColors.OnSurfaceDim,
                    )
                }
            }
        }
        return
    }
    ArcaduneGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
    ) {
        Box {
            UpdateContent(
                state = state,
                showNotes = false,
                compact = landscape,
                modifier =
                    Modifier.padding(
                        start = 18.dp,
                        top = if (landscape) 10.dp else 18.dp,
                        end = if (busy) 18.dp else 52.dp,
                        bottom = if (landscape) 10.dp else 18.dp,
                    ),
            )
            if (!busy) {
                IconButton(
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                    onClick = dismiss,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.update_dismiss),
                        tint = ArcaduneColors.OnSurfaceDim,
                    )
                }
            }
        }
    }
}

/** Remembers the one version whose notice the player closed. */
internal object UpdateNoticePrefs {
    private const val FILE = "arcadune_update_notice"
    private const val KEY = "dismissed_version"

    fun dismissedVersion(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)

    fun dismiss(
        context: Context,
        version: String,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, version).apply()
    }
}

/** The Updates part of Settings: the version installed, and checking, downloading, installing. */
@Composable
fun UpdateSettingsContent(modifier: Modifier = Modifier) {
    if (!AppUpdater.isSupported) return
    val state by AppUpdater.state.collectAsState()
    UpdateContent(state = state, showNotes = true, modifier = modifier.padding(horizontal = 18.dp, vertical = 12.dp))
}

@Composable
private fun UpdateContent(
    state: State,
    showNotes: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) AppUpdater.onResume(context)
    }
    Column(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp),
    ) {
        val title =
            when (state) {
                is State.Available -> stringResource(R.string.update_available, state.release.version)
                is State.Downloading -> stringResource(R.string.update_available, state.release.version)
                is State.ReadyToInstall -> stringResource(R.string.update_available, state.release.version)
                is State.Installing -> stringResource(R.string.update_available, state.release.version)
                is State.Failed -> state.release?.let { stringResource(R.string.update_available, it.version) }
                else -> null
            } ?: stringResource(R.string.update_current_version, AppUpdater.currentVersion)
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = ArcaduneColors.OnSurface,
        )

        val message =
            when (state) {
                State.Checking -> stringResource(R.string.update_checking)
                State.UpToDate -> stringResource(R.string.update_up_to_date)
                is State.Downloading -> stringResource(R.string.update_downloading, (state.progress * 100).toInt())
                is State.ReadyToInstall -> stringResource(R.string.update_ready)
                is State.Installing -> stringResource(R.string.update_installing)
                is State.Failed ->
                    when (state.reason) {
                        AppUpdater.Reason.NO_CONNECTION -> stringResource(R.string.update_failed_connection)
                        AppUpdater.Reason.DOWNLOAD_BROKEN -> stringResource(R.string.update_failed_broken)
                        AppUpdater.Reason.INSTALL_FAILED -> stringResource(R.string.update_failed_install)
                    }
                else -> null
            }
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ArcaduneColors.OnSurfaceDim,
            )
        }

        if (showNotes && state is State.Available) {
            val notes = releaseNotes(state.release.notes)
            if (notes.isNotEmpty()) {
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = ArcaduneColors.OnSurfaceDim,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (state is State.Downloading) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
                color = ArcaduneColors.Purple,
                trackColor = ArcaduneColors.SurfaceHigh,
            )
        }
        if (state is State.ReadyToInstall) {
            Text(
                text = stringResource(R.string.update_install_hint),
                style = MaterialTheme.typography.bodySmall,
                color = ArcaduneColors.OnSurfaceDim,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (state) {
                State.Idle, State.UpToDate ->
                    ArcadunePillButton(
                        label = stringResource(R.string.update_check),
                        onClick = { AppUpdater.check(context) },
                    )
                State.Checking, is State.Installing -> Unit
                is State.Available -> {
                    val size = Formatter.formatShortFileSize(context, state.release.apkSize)
                    ArcadunePillButton(
                        label = stringResource(R.string.update_download, size),
                        highlighted = true,
                        onClick = { AppUpdater.download(context, state.release) },
                    )
                }
                is State.Downloading ->
                    ArcadunePillButton(
                        label = stringResource(R.string.update_cancel),
                        onClick = { AppUpdater.cancelDownload() },
                    )
                is State.ReadyToInstall ->
                    ArcadunePillButton(
                        label = stringResource(R.string.update_install),
                        highlighted = true,
                        onClick = { AppUpdater.install(context, state) },
                    )
                is State.Failed ->
                    ArcadunePillButton(
                        label = stringResource(R.string.update_try_again),
                        onClick = {
                            val release = state.release
                            if (release != null) AppUpdater.download(context, release) else AppUpdater.check(context)
                        },
                    )
            }
        }
    }
}

/** GitHub release notes are Markdown: keeps the text, without headings marks and links. */
private fun releaseNotes(markdown: String): String =
    markdown
        .lines()
        .map { it.trim().removePrefix("#").removePrefix("#").removePrefix("#").trim() }
        .filter { it.isNotEmpty() && !it.startsWith("[") && !it.startsWith("!") }
        .joinToString("\n") { it.replace("**", "").replace(Regex("^[-*] "), "• ") }
