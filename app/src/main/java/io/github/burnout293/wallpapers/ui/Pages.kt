package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.DoubleTap
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.update.Updates
import kotlin.math.roundToInt

@Composable
fun Page(title: String, onBack: () -> Unit, background: Modifier, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .then(background)
            // Swallow touches between the controls, which would otherwise reach the studio.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(R.drawable.ic_back, stringResource(R.string.back), onClick = onBack)
            Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = Type.title)
        }
        content()
    }
}

@Composable
fun SettingsPage(
    library: Library,
    addedTiles: Set<Int>,
    updates: Updates,
    showUpdates: Boolean,
    onUpdatesShown: () -> Unit,
    onChange: ((Settings) -> Settings) -> Unit,
    onRotation: (String) -> Unit,
    onLists: () -> Unit,
    onTile: (Int) -> Unit,
    onAddTile: (Int) -> Unit,
    onBack: () -> Unit,
) =
    Page(stringResource(R.string.settings), onBack, Modifier.background(LocalLook.current.sheet)) {
        val settings = library.settings
        val updatesPlace = remember { BringIntoViewRequester() }
        LaunchedEffect(showUpdates) {
            if (showUpdates) {
                // The page has to be laid out first.
                withFrameNanos { }
                updatesPlace.bringIntoView()
                onUpdatesShown()
            }
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = MARGIN, end = MARGIN, bottom = bottom + 24.dp)
                .widthIn(max = 640.dp),
        ) {
            Section(stringResource(R.string.look)) {
                Choices(
                    listOf(
                        LookStyle.GLASS to stringResource(R.string.style_glass),
                        LookStyle.INK to stringResource(R.string.style_ink),
                        LookStyle.WALLPAPER to stringResource(R.string.style_wallpaper),
                    ),
                    settings.look,
                ) { look -> onChange { it.copy(look = look) } }
            }

            Section(stringResource(R.string.battery_title), stringResource(R.string.battery_explanation)) {
                Choices(
                    listOf(
                        LowBatteryAction.FREEZE to stringResource(R.string.battery_freeze),
                        LowBatteryAction.SLOW to stringResource(R.string.battery_slow),
                        LowBatteryAction.IGNORE to stringResource(R.string.battery_ignore),
                    ),
                    settings.lowBatteryAction,
                ) { action -> onChange { it.copy(lowBatteryAction = action) } }
                when (settings.lowBatteryAction) {
                    LowBatteryAction.FREEZE -> R.string.battery_freeze_hint
                    LowBatteryAction.SLOW -> R.string.battery_slow_hint
                    LowBatteryAction.IGNORE -> null
                }?.let { Explanation(stringResource(it), Modifier.padding(top = 8.dp)) }
                if (settings.lowBatteryAction != LowBatteryAction.IGNORE) {
                    LabeledSlider(
                        stringResource(R.string.battery_threshold),
                        stringResource(R.string.percent, settings.lowBatteryPercent),
                        settings.lowBatteryPercent.toFloat(), 5f..50f,
                        { value -> onChange { it.copy(lowBatteryPercent = (value / 5).roundToInt() * 5) } },
                        Modifier.padding(top = 10.dp),
                        steps = 8,
                    )
                }
            }

            Section(stringResource(R.string.fps_title), stringResource(R.string.fps_explanation)) {
                Choices(listOf(15, 30, 60).map { it to stringResource(R.string.fps_value, it) }, settings.maxFps) { fps -> onChange { it.withFps(fps) } }
            }

            Section(stringResource(R.string.rotation_title), stringResource(R.string.rotation_explanation)) {
                val resources = LocalResources.current
                Choices(listIds(library).map { it to listName(resources, library, it) }, library.rotation, onRotation)
                if (!library.canMoveOn) Explanation(stringResource(R.string.rotation_too_short), Modifier.padding(top = 8.dp))
                Gap(10.dp)
                PillButton(stringResource(R.string.rotation_manage), glyph = R.drawable.ic_list, onClick = onLists)
            }

            Section(stringResource(R.string.double_tap_title), stringResource(R.string.double_tap_hint)) {
                Choices(
                    listOf(
                        DoubleTap.NEXT to stringResource(R.string.double_tap_next),
                        DoubleTap.PAUSE to stringResource(R.string.double_tap_pause),
                        DoubleTap.NOTHING to stringResource(R.string.double_tap_nothing),
                    ),
                    settings.doubleTap,
                ) { action -> onChange { it.copy(doubleTap = action) } }
            }

            Section(stringResource(R.string.tiles_title), stringResource(R.string.tiles_explanation)) {
                repeat(Settings.TILE_SLOTS) { slot ->
                    if (slot > 0) HorizontalDivider(color = LocalLook.current.rule)
                    TileLine(settings.tile(slot), slot in addedTiles, onAdd = { onAddTile(slot) }) { onTile(slot) }
                }
                if (!TileSlots.canAsk) Explanation(stringResource(R.string.tiles_by_hand), Modifier.padding(top = 8.dp))
            }

            Section(stringResource(R.string.lock_title), stringResource(R.string.lock_explanation)) {}

            Column(Modifier.bringIntoViewRequester(updatesPlace)) {
                Section(stringResource(R.string.updates_title), stringResource(R.string.updates_explanation)) { UpdatesSettings(updates) }
            }

            Section(stringResource(R.string.about_title)) {
                val used = library.wallpapers.sumOf { it.sizeBytes }
                Text(stringResource(R.string.about_storage, formatSize(LocalContext.current, used)), style = Type.small)
                Gap(8.dp)
                Explanation(stringResource(R.string.about_private))
                Gap(8.dp)
                Explanation(stringResource(R.string.about_licences))
            }
        }
    }

@Composable
private fun Section(title: String, explanation: String? = null, content: @Composable () -> Unit) {
    HorizontalDivider(Modifier.padding(bottom = 16.dp), color = LocalLook.current.rule)
    Text(title, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Type.section)
    if (explanation != null) Explanation(explanation, Modifier.padding(bottom = 10.dp))
    content()
    Gap(18.dp)
}

@Composable
fun Explanation(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Type.small, color = LocalLook.current.dim)
