package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.Wallpaper
import kotlin.math.roundToInt

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                title, Modifier.padding(start = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground,
            )
        }
        content()
    }
}

@Composable
fun LibraryPage(
    store: LibraryStore,
    library: Library,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
) = Page(stringResource(R.string.library), onBack) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottom + 16.dp),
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
                .trimFrame(if (selected) 1f else 0f)
                .padding(horizontal = if (selected) HANDLE_WIDTH else 0.dp, vertical = if (selected) FRAME_EDGE else 0.dp),
        ) {
            Thumbnail(store, wallpaper, Modifier.fillMaxSize().clip(MaterialTheme.shapes.extraSmall))
        }
        Text(
            titleOf(wallpaper), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SettingsPage(library: Library, onChange: ((Settings) -> Settings) -> Unit, onBack: () -> Unit) =
    Page(stringResource(R.string.settings), onBack) {
        val settings = library.settings
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = bottom + 24.dp)
                .widthIn(max = 640.dp),
        ) {
            Section(stringResource(R.string.battery_title), stringResource(R.string.battery_explanation), first = true) {
                Column(Modifier.selectableGroup()) {
                    fun pick(action: LowBatteryAction) = onChange { it.copy(lowBatteryAction = action) }
                    Choice(stringResource(R.string.battery_freeze), stringResource(R.string.battery_freeze_hint), settings.lowBatteryAction == LowBatteryAction.FREEZE) { pick(LowBatteryAction.FREEZE) }
                    Choice(stringResource(R.string.battery_slow), stringResource(R.string.battery_slow_hint), settings.lowBatteryAction == LowBatteryAction.SLOW) { pick(LowBatteryAction.SLOW) }
                    Choice(stringResource(R.string.battery_ignore), null, settings.lowBatteryAction == LowBatteryAction.IGNORE) { pick(LowBatteryAction.IGNORE) }
                }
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
                Segments(
                    listOf(15, 30, 60).map { it to stringResource(R.string.fps_value, it) },
                    settings.maxFps, onSelect = { fps -> onChange { it.copy(maxFps = fps) } },
                    Modifier.padding(top = 6.dp),
                )
            }

            Section(stringResource(R.string.double_tap_title), stringResource(R.string.double_tap_hint)) {
                Column(Modifier.selectableGroup()) {
                    fun pick(action: DoubleTap) = onChange { it.copy(doubleTap = action) }
                    Choice(stringResource(R.string.double_tap_next), null, settings.doubleTap == DoubleTap.NEXT) { pick(DoubleTap.NEXT) }
                    Choice(stringResource(R.string.double_tap_pause), null, settings.doubleTap == DoubleTap.PAUSE) { pick(DoubleTap.PAUSE) }
                    Choice(stringResource(R.string.double_tap_nothing), null, settings.doubleTap == DoubleTap.NOTHING) { pick(DoubleTap.NOTHING) }
                }
            }

            Section(stringResource(R.string.lock_title), stringResource(R.string.lock_explanation)) {}

            Section(stringResource(R.string.about_title), null) {
                val used = library.wallpapers.sumOf { it.sizeBytes }
                Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(stringResource(R.string.about_storage, formatSize(LocalContext.current, used)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                Gap(8.dp)
                Explanation(stringResource(R.string.about_private))
                Gap(8.dp)
                Explanation(stringResource(R.string.about_licences))
            }
        }
    }

@Composable
private fun Section(title: String, explanation: String?, first: Boolean = false, content: @Composable () -> Unit) {
    if (!first) HorizontalDivider(Modifier.padding(vertical = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        title, Modifier.padding(top = if (first) 4.dp else 0.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
    )
    if (explanation != null) Explanation(explanation)
    content()
}

@Composable
private fun Explanation(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Choice(title: String, hint: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(
            selected, onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.onBackground,
                unselectedColor = MaterialTheme.colorScheme.outline,
            ),
        )
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            if (hint != null) Explanation(hint)
        }
    }
}
