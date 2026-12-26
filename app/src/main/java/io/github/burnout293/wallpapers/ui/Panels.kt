package io.github.burnout293.wallpapers.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Adjustments
import io.github.burnout293.wallpapers.data.Fit
import io.github.burnout293.wallpapers.data.KeyFrames
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Palette
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.FrameMath
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AddPanel(onGallery: () -> Unit, onFiles: () -> Unit, onLink: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGIN)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.add_title), Modifier.weight(1f), style = Type.heading)
            GlyphButton(R.drawable.ic_close, stringResource(R.string.close), onClick = onClose)
        }
        ListLine(R.drawable.ic_gallery, stringResource(R.string.add_gallery), stringResource(R.string.add_gallery_hint), onClick = onGallery)
        HorizontalDivider(color = LocalLook.current.rule)
        ListLine(R.drawable.ic_folder, stringResource(R.string.add_files), stringResource(R.string.add_files_hint), onClick = onFiles)
        HorizontalDivider(color = LocalLook.current.rule)
        ListLine(R.drawable.ic_link, stringResource(R.string.add_link), stringResource(R.string.add_link_hint), onClick = onLink)
    }
}

private enum class Tab(@param:StringRes val title: Int) {
    SCENE(R.string.tab_scene), FRAME(R.string.tab_frame), LOOK(R.string.tab_look), PLAYBACK(R.string.tab_playback);

    companion object {
        fun of(kind: Kind) = when (kind) {
            Kind.SCENE -> listOf(SCENE, LOOK, FRAME)
            Kind.IMAGE -> listOf(FRAME, LOOK)
            else -> listOf(FRAME, LOOK, PLAYBACK)
        }
    }
}

@Composable
fun AdjustPanel(
    store: LibraryStore,
    wallpaper: Wallpaper,
    onChange: ((Adjustments) -> Adjustments) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    startOnSound: Boolean = false,
) {
    val tabs = Tab.of(wallpaper.kind)
    var index by rememberSaveable(wallpaper.kind, startOnSound) {
        mutableIntStateOf(if (startOnSound) tabs.indexOf(Tab.PLAYBACK).coerceAtLeast(0) else 0)
    }
    val tab = tabs[index.coerceIn(tabs.indices)]

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = MARGIN, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tabs.forEachIndexed { i, item -> Chip(stringResource(item.title), item == tab, Role.Tab) { index = i } }
            }
            PlainButton(stringResource(R.string.done), onClick = onDone)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 296.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MARGIN, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val a = wallpaper.adjustments
            when (tab) {
                Tab.FRAME -> FrameTab(wallpaper, onChange)
                Tab.LOOK -> LookTab(a, onChange)
                Tab.PLAYBACK -> PlaybackTab(store, wallpaper, onChange)
                Tab.SCENE -> SceneTab(wallpaper, onChange)
            }
        }
    }
}

@Composable
private fun FrameTab(wallpaper: Wallpaper, onChange: ((Adjustments) -> Adjustments) -> Unit) {
    val a = wallpaper.adjustments
    val isScene = wallpaper.kind == Kind.SCENE
    if (!isScene) {
        Choices(
            listOf(Fit.FILL to stringResource(R.string.fit_fill), Fit.CONTAIN to stringResource(R.string.fit_contain)),
            a.fit,
        ) { fit -> onChange { it.copy(fit = fit) } }
    }
    LabeledSlider(
        stringResource(R.string.zoom),
        stringResource(R.string.times, formatFactor(a.zoom, 1)),
        a.zoom, FrameMath.MIN_ZOOM..FrameMath.MAX_ZOOM, { zoom -> onChange { it.copy(zoom = zoom) } },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isScene) {
            ActionTile(R.drawable.ic_rotate, stringResource(R.string.rotate)) {
                onChange { it.copy(quarterTurns = (it.quarterTurns + 1) % 4, panX = 0f, panY = 0f) }
            }
        }
        ActionTile(R.drawable.ic_mirror, stringResource(R.string.mirror), active = a.mirrored) {
            onChange { it.copy(mirrored = !it.mirrored) }
        }
        ActionTile(R.drawable.ic_recenter, stringResource(R.string.recenter)) {
            onChange { it.copy(panX = 0f, panY = 0f, zoom = 1f) }
        }
    }
    Text(stringResource(R.string.drag_hint), style = Type.small, color = LocalLook.current.dim)
}

@Composable
private fun LookTab(a: Adjustments, onChange: ((Adjustments) -> Adjustments) -> Unit) {
    SignedSlider(R.string.brightness, a.brightness) { value -> onChange { it.copy(brightness = value) } }
    SignedSlider(R.string.contrast, a.contrast) { value -> onChange { it.copy(contrast = value) } }
    SignedSlider(R.string.saturation, a.saturation) { value -> onChange { it.copy(saturation = value) } }
    // Its text, not its edge, lines up with the sliders.
    PlainButton(stringResource(R.string.reset), Modifier.offset(x = (-10).dp)) {
        onChange { it.copy(brightness = 0f, contrast = 0f, saturation = 0f) }
    }
}

/** -100 % to +100 %, with a small notch at 0 so that it is easy to come back to. */
@Composable
private fun SignedSlider(@StringRes label: Int, value: Float, onChange: (Float) -> Unit) {
    val percent = (value * 100).roundToInt()
    LabeledSlider(
        stringResource(label),
        if (percent == 0) stringResource(R.string.percent, 0) else stringResource(R.string.percent_signed, percent),
        value, -1f..1f, { onChange(if (abs(it) < 0.04f) 0f else it) },
    )
}

@Composable
private fun PlaybackTab(store: LibraryStore, wallpaper: Wallpaper, onChange: ((Adjustments) -> Adjustments) -> Unit) {
    if (wallpaper.kind == Kind.VIDEO && wallpaper.durationMs > 2 * MIN_TRIM_MS) {
        TrimBar(store, wallpaper) { wantedStart, end ->
            val start = withContext(Dispatchers.IO) { KeyFrames.snap(store.mediaFile(wallpaper), wantedStart) }
            onChange { it.copy(trimStartMs = start.ms, trimOnKeyFrame = start.onKeyFrame, trimEndMs = end) }
            start.ms
        }
        Gap(2.dp)
    }
    SpeedSlider(wallpaper.adjustments.speed, onChange)
    if (wallpaper.kind != Kind.VIDEO) return
    if (wallpaper.hasAudio) {
        val percent = (wallpaper.adjustments.volume * 100).roundToInt()
        LabeledSlider(
            stringResource(R.string.volume),
            if (percent == 0) stringResource(R.string.volume_off) else stringResource(R.string.percent, percent),
            wallpaper.adjustments.volume, 0f..1f, { volume -> onChange { it.copy(volume = volume) } },
        )
    } else {
        Text(stringResource(R.string.volume_none), style = Type.small, color = LocalLook.current.dim)
    }
}

@Composable
private fun SpeedSlider(speed: Float, onChange: ((Adjustments) -> Adjustments) -> Unit) = LabeledSlider(
    stringResource(R.string.speed),
    stringResource(R.string.times, formatFactor(speed, 2)),
    speed, 0.25f..2f,
    { value -> onChange { it.copy(speed = (value * 20).roundToInt() / 20f) } },
)

@Composable
private fun SceneTab(wallpaper: Wallpaper, onChange: ((Adjustments) -> Adjustments) -> Unit) {
    val a = wallpaper.adjustments
    val look = LocalLook.current
    Text(stringResource(R.string.colors), style = Type.smallStrong)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.entries.forEach { palette ->
            val selected = palette == a.palette
            Column(
                Modifier
                    .weight(1f)
                    .clip(PICTURE_SHAPE)
                    .selectable(selected, role = Role.RadioButton) { onChange { it.copy(palette = palette) } }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val tones = listOf(palette.a, palette.b, palette.c).map { Color(it or 0xFF000000.toInt()) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .then(if (selected) Modifier.border(2.dp, look.accent, PICTURE_SHAPE).padding(4.dp) else Modifier)
                        .background(Brush.horizontalGradient(tones), RoundedCornerShape(if (selected) 6.dp else 10.dp)),
                )
                Text(
                    stringResource(palette.title), style = Type.caption,
                    color = if (selected) Color.White else look.dim,
                )
            }
        }
    }
    LabeledSlider(
        stringResource(if (wallpaper.id == Library.RAIN) R.string.rain_amount else R.string.aurora_amount),
        stringResource(R.string.percent, (a.intensity * 100).roundToInt()),
        a.intensity, 0f..1f, { value -> onChange { it.copy(intensity = value) } },
    )
    SpeedSlider(a.speed, onChange)
}

private val Palette.title: Int
    @StringRes get() = when (this) {
        Palette.BOREALE -> R.string.palette_boreale
        Palette.BRAISE -> R.string.palette_braise
        Palette.LAGON -> R.string.palette_lagon
        Palette.CREPUSCULE -> R.string.palette_crepuscule
    }
