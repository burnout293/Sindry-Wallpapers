package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.BuildConfig
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.DoubleTap
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.Wallpaper
import kotlin.math.roundToInt

@Composable
private fun Page(title: String, onBack: () -> Unit, background: Modifier, content: @Composable () -> Unit) {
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
fun LibraryPage(
    store: LibraryStore,
    library: Library,
    selectedId: String?,
    backdrop: Backdrop,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
) = Page(stringResource(R.string.library), onBack, Modifier.glass(backdrop, LocalLook.current.page)) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = MARGIN, end = MARGIN, top = 4.dp, bottom = bottom + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(library.wallpapers, key = { it.id }) { wallpaper ->
            GridCell(store, wallpaper, wallpaper.id == selectedId) { onSelect(wallpaper.id) }
        }
    }
}

@Composable
private fun GridCell(store: LibraryStore, wallpaper: Wallpaper, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .trimFrame(LocalLook.current, if (selected) 1f else 0f)
                .padding(horizontal = if (selected) HANDLE_WIDTH else 0.dp, vertical = if (selected) FRAME_EDGE else 0.dp),
        ) {
            Thumbnail(store, wallpaper, Modifier.fillMaxSize().clip(PICTURE_SHAPE))
        }
        Text(titleOf(wallpaper), style = Type.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SettingsPage(library: Library, onChange: ((Settings) -> Settings) -> Unit, onBack: () -> Unit) =
    Page(stringResource(R.string.settings), onBack, Modifier.background(LocalLook.current.sheet)) {
        val settings = library.settings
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
                Choices(listOf(15, 30, 60).map { it to stringResource(R.string.fps_value, it) }, settings.maxFps) { fps -> onChange { it.copy(maxFps = fps) } }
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

            Section(stringResource(R.string.lock_title), stringResource(R.string.lock_explanation)) {}

            Section(stringResource(R.string.about_title)) {
                val used = library.wallpapers.sumOf { it.sizeBytes }
                Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = Type.small)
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
private fun Explanation(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Type.small, color = LocalLook.current.dim)
