package io.github.burnout293.wallpapers.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.burnout293.wallpapers.BuildConfig
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.DoubleTap
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.link.Hub
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.update.UpdateMode
import io.github.burnout293.wallpapers.update.Updates
import kotlin.math.roundToInt

private const val HOME = "https://github.com/burnout293/Sindry-Wallpapers"

private val LookStyle.label: Int
    get() = when (this) {
        LookStyle.GLASS -> R.string.style_glass
        LookStyle.INK -> R.string.style_ink
        LookStyle.WALLPAPER -> R.string.style_wallpaper
    }

val UpdateMode.text: Int
    get() = when (this) {
        UpdateMode.AUTO -> R.string.updates_auto
        UpdateMode.TELL -> R.string.updates_tell
        UpdateMode.OFF -> R.string.updates_off
    }

@Composable
private fun importedSize(library: Library) =
    stringResource(R.string.about_storage, formatSize(LocalContext.current, library.wallpapers.sumOf { it.sizeBytes }))

/** What a page is set to, under its name in the list. */
@Composable
fun stateOf(topic: Topic, library: Library, addedTiles: Set<Int>, updates: Updates, shared: Boolean): String {
    val settings = library.settings
    return when (topic) {
        Topic.BATTERY -> {
            val fps = stringResource(R.string.fps_value, settings.maxFps)
            val action = when (settings.lowBatteryAction) {
                LowBatteryAction.FREEZE -> R.string.battery_freeze
                LowBatteryAction.SLOW -> R.string.battery_slow
                LowBatteryAction.IGNORE -> null
            }
            if (action == null) fps
            else stringResource(R.string.topic_battery_state, fps, stringResource(action).replaceFirstChar(Char::lowercase), settings.lowBatteryPercent)
        }
        Topic.ROTATION -> stringResource(
            R.string.topic_rotation_state, listName(LocalResources.current, library, library.rotation),
            stringResource(
                when (settings.doubleTap) {
                    DoubleTap.NEXT -> R.string.double_tap_next_state
                    DoubleTap.PAUSE -> R.string.double_tap_pause_state
                    DoubleTap.NOTHING -> R.string.double_tap_nothing_state
                },
            ),
        )
        Topic.LOCK -> stringResource(R.string.topic_lock_state)
        Topic.LOOK -> stringResource(if (shared) R.string.look_core_state else settings.look.label)
        Topic.TILES -> if (addedTiles.isEmpty()) stringResource(R.string.topic_tiles_none) else pluralStringResource(R.plurals.topic_tiles_state, addedTiles.size, addedTiles.size)
        Topic.UPDATES -> {
            val now by updates.state.collectAsStateWithLifecycle()
            val found = now.found
            if (now.relayed) stringResource(R.string.updates_core_state)
            else if (found != null) stringResource(R.string.topic_updates_found, stringResource(now.mode.text), found.version)
            else stringResource(R.string.topic_updates_state, stringResource(now.mode.text), BuildConfig.VERSION_NAME)
        }
        Topic.BACKUP -> stringResource(R.string.backup_state)
        Topic.ABOUT -> importedSize(library)
    }
}

@Composable
fun BatteryTopic(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    TopicPart(R.string.battery_title, stringResource(R.string.battery_explanation), first = true) {
        RadioLines(
            listOf(
                Triple(LowBatteryAction.FREEZE, R.string.battery_freeze, R.string.battery_freeze_hint),
                Triple(LowBatteryAction.SLOW, R.string.battery_slow, R.string.battery_slow_hint),
                Triple(LowBatteryAction.IGNORE, R.string.battery_ignore, R.string.battery_ignore_hint),
            ).map { (action, name, hint) -> Choice(action, stringResource(name), stringResource(hint)) },
            settings.lowBatteryAction,
        ) { action -> onChange { it.copy(lowBatteryAction = action) } }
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
    TopicPart(R.string.fps_title) {
        RadioLines(
            listOf(15 to R.string.fps_15, 30 to R.string.fps_30, 60 to R.string.fps_60)
                .map { (fps, hint) -> Choice(fps, stringResource(R.string.fps_value, fps), stringResource(hint)) },
            settings.maxFps,
        ) { fps -> onChange { it.withFps(fps) } }
    }
}

@Composable
fun RotationTopic(library: Library, onRotation: (String) -> Unit, onLists: () -> Unit, onChange: ((Settings) -> Settings) -> Unit) {
    TopicPart(R.string.rotation_title, stringResource(R.string.rotation_explanation), first = true) {
        val resources = LocalResources.current
        Choices(listIds(library).map { it to listName(resources, library, it) }, library.rotation, onRotation)
        if (!library.canMoveOn) Explanation(stringResource(R.string.rotation_too_short), Modifier.padding(top = 8.dp))
        Gap(10.dp)
        PillButton(stringResource(R.string.rotation_manage), glyph = R.drawable.ic_list, onClick = onLists)
    }
    TopicPart(R.string.double_tap_title, stringResource(R.string.double_tap_hint)) {
        Choices(
            listOf(
                DoubleTap.NEXT to stringResource(R.string.double_tap_next),
                DoubleTap.PAUSE to stringResource(R.string.double_tap_pause),
                DoubleTap.NOTHING to stringResource(R.string.double_tap_nothing),
            ),
            library.settings.doubleTap,
        ) { action -> onChange { it.copy(doubleTap = action) } }
    }
}

@Composable
fun LockTopic(mainColor: Int?, onSet: () -> Unit) {
    TopicPart(null, stringResource(R.string.lock_explanation)) {
        ScreensPreview(mainColor)
        PillButton(stringResource(R.string.lock_set), glyph = R.drawable.ic_image, onClick = onSet)
    }
    TopicPart(R.string.lock_help) {
        Fact(stringResource(R.string.lock_help_both))
        Fact(stringResource(R.string.lock_help_brands), yes = false)
    }
}

@Composable
fun LookTopic(chosen: LookStyle, mainColor: Int?, onChoose: (LookStyle) -> Unit) = TopicPart(null) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LookStyle.entries.forEach { style ->
            val on = style == chosen
            Column(
                Modifier.weight(1f).selectable(on, role = Role.RadioButton) { onChoose(style) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(Modifier.border(2.dp, if (on) look.accent else Color.Transparent, RoundedCornerShape(16.dp)).padding(4.dp)) { LookPreview(style, mainColor) }
                Text(stringResource(style.label), style = if (on) Type.smallStrong else Type.small, textAlign = TextAlign.Center)
            }
        }
    }
    val hint = when (chosen) {
        LookStyle.GLASS -> R.string.style_glass_hint
        LookStyle.INK -> R.string.style_ink_hint
        LookStyle.WALLPAPER -> R.string.style_wallpaper_hint
    }
    Explanation(stringResource(hint), Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
}

/** Sindry Core gives its look to all the apps. The one [chosen] here waits. */
@Composable
fun SharedLookTopic(chosen: LookStyle) = TopicPart(null, stringResource(R.string.look_core)) {
    Explanation(stringResource(R.string.look_core_kept, stringResource(chosen.label)), Modifier.padding(bottom = 14.dp))
    OpenCore()
}

@Composable
fun OpenCore() {
    val context = LocalContext.current
    PillButton(stringResource(R.string.core_open), main = true) { context.packageManager.getLaunchIntentForPackage(Hub.CORE)?.let(context::open) }
}

@Composable
fun TilesTopic(settings: Settings, addedTiles: Set<Int>, onTile: (Int) -> Unit, onAddTile: (Int) -> Unit) {
    TopicPart(null, stringResource(R.string.tiles_explanation)) {
        val offered = (0 until Settings.TILE_SLOTS).filter { settings.tile(it).action != TileAction.NONE }
        PanelPreview(offered.map { settings.tile(it) to (it in addedTiles) })
        if (offered.any { it !in addedTiles }) Explanation(stringResource(R.string.tiles_preview_hint), Modifier.padding(vertical = 8.dp))
        repeat(Settings.TILE_SLOTS) { slot ->
            if (slot > 0) HorizontalDivider(color = LocalLook.current.rule)
            TileLine(settings.tile(slot), slot in addedTiles, onAdd = { onAddTile(slot) }) { onTile(slot) }
        }
        if (!TileSlots.canAsk) Explanation(stringResource(R.string.tiles_by_hand), Modifier.padding(top = 8.dp))
    }
    TopicPart(R.string.tiles_use) {
        Fact(stringResource(R.string.tiles_use_tap))
        Fact(stringResource(R.string.tiles_use_long))
        Fact(stringResource(R.string.tiles_use_place))
    }
}

@Composable
fun AboutTopic(library: Library) {
    val context = LocalContext.current
    TopicPart(null) {
        Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AppIcon()
            Column {
                Text(stringResource(R.string.app_name), style = Type.heading)
                Explanation(stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
            }
        }
        Text(importedSize(library), Modifier.padding(bottom = 6.dp), style = Type.small)
        ListLine(R.drawable.ic_globe, stringResource(R.string.about_page), stringResource(R.string.about_page_hint)) {
            context.open(Intent(Intent.ACTION_VIEW, HOME.toUri()))
        }
    }
    TopicPart(R.string.about_private_title) {
        Fact(stringResource(R.string.about_private_count))
        Fact(stringResource(R.string.about_private_files))
        Fact(stringResource(R.string.about_private_web))
    }
    TopicPart(R.string.about_licences_title, stringResource(R.string.about_licences)) { }
}

/** The icon of the app, cut as most phones do. */
@Composable
private fun AppIcon() = Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)), Alignment.Center) {
    // Android shows 72 of the 108 points of an icon.
    Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(96.dp))
    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(96.dp))
}

/** Some phones lack one of these pages: nothing happens there, the text around says what to look for. */
fun Context.open(page: Intent) {
    try {
        startActivity(page)
    } catch (_: ActivityNotFoundException) {
    }
}
