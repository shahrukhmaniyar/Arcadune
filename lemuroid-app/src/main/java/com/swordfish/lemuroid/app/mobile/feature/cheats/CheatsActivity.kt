package com.swordfish.lemuroid.app.mobile.feature.cheats

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.GameMenuCheatsScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.GameMenuCheatsViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneColors
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneIconPill
import com.swordfish.lemuroid.lib.library.db.entity.Game

/**
 * The game menu's Cheats page, opened from the library (long-press a game > Cheats) before the game starts.
 * It edits the same saved list the game reads when it starts, so the cheats switched on here are on from the start.
 */
class CheatsActivity : AppCompatActivity() {
    private var addingCheat by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        val game = intent.getSerializableExtra(EXTRA_GAME) as? Game
        if (game == null) {
            finish()
            return
        }
        addingCheat = savedInstanceState?.getBoolean(STATE_ADDING) ?: false

        val viewModel =
            ViewModelProvider(this, GameMenuCheatsViewModel.Factory(applicationContext, game))[
                GameMenuCheatsViewModel::class.java,
            ]

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = goBack()
            },
        )

        setContent {
            AppTheme {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(ArcaduneColors.Background)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                                ),
                            ),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(ArcaduneColors.Purple.copy(alpha = 0.08f), ArcaduneColors.Background),
                                    ),
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ArcaduneIconPill(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = android.R.string.cancel),
                            onClick = { goBack() },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text =
                                    stringResource(
                                        if (addingCheat) R.string.cheats_add_title else R.string.game_menu_cheats,
                                    ),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ArcaduneColors.OnSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = game.displayName(),
                                style = MaterialTheme.typography.bodySmall,
                                color = ArcaduneColors.OnSurfaceDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        GameMenuCheatsScreen(
                            viewModel = viewModel,
                            addingCheat = addingCheat,
                            onOpenAddCheat = { addingCheat = true },
                            onCloseAddCheat = { addingCheat = false },
                            hint = R.string.cheats_library_hint,
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_ADDING, addingCheat)
    }

    private fun goBack() {
        if (addingCheat) {
            addingCheat = false
        } else {
            setResult(RESULT_OK)
            finish()
        }
    }

    companion object {
        private const val EXTRA_GAME = "game"
        private const val STATE_ADDING = "adding_cheat"

        fun intentFor(
            context: Context,
            game: Game,
        ): Intent = Intent(context, CheatsActivity::class.java).putExtra(EXTRA_GAME, game)
    }
}
