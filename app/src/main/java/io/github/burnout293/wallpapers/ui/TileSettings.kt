package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.data.TileConfig
import io.github.burnout293.wallpapers.data.TileIcon
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.tiles.drawable
import io.github.burnout293.wallpapers.tiles.explanation
import io.github.burnout293.wallpapers.tiles.label
import io.github.burnout293.wallpapers.tiles.shownIcon
import io.github.burnout293.wallpapers.tiles.shownName

private const val NAME_LENGTH = 24

/** One of the four tiles, in the settings. */
@Composable
fun TileLine(tile: TileConfig, added: Boolean, onAdd: () -> Unit, onClick: () -> Unit) = ListLine(
    tile.drawable, tile.shownName(LocalResources.current), stringResource(tile.action.explanation),
    end = {
        when {
            tile.action == TileAction.NONE -> Unit
            added -> Text(stringResource(R.string.tile_added), style = Type.small, color = LocalLook.current.dim)
            TileSlots.canAsk -> PillButton(stringResource(R.string.add), onClick = onAdd)
        }
    },
    onClick = onClick,
)

/** What a tile does, its name and its icon; every change applies at once. */
@Composable
fun TileSheet(slot: Int, tile: TileConfig, added: Boolean, onChange: (TileConfig) -> Unit, onAdd: () -> Unit, onDone: () -> Unit) {
    val resources = LocalResources.current
    SheetTitle(stringResource(R.string.tile_number, slot + 1))
    Label(stringResource(R.string.tile_action))
    // A name and an icon chosen for one action would lie about another.
    Choices(TileAction.entries.map { it to stringResource(it.label) }, tile.action) { if (it != tile.action) onChange(TileConfig(it)) }
    Explanation(stringResource(tile.action.explanation), Modifier.padding(top = 8.dp))
    if (tile.action != TileAction.NONE) {
        Label(stringResource(R.string.name_label))
        var name by rememberSaveable(slot, tile.action) { mutableStateOf(tile.shownName(resources)) }
        val usual = stringResource(tile.action.label)
        Field(name, {
            name = it.take(NAME_LENGTH)
            onChange(tile.copy(name = name.trim().takeIf { typed -> typed != usual }.orEmpty()))
        }, usual)
        Label(stringResource(R.string.tile_icon))
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TileIcon.entries.forEachIndexed { i, icon ->
                IconChoice(icon, stringResource(R.string.tile_icon_number, i + 1), icon == tile.shownIcon) { onChange(tile.copy(icon = icon)) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val canAdd = tile.action != TileAction.NONE && !added && TileSlots.canAsk
        if (canAdd) PillButton(stringResource(R.string.tile_add), Modifier.weight(1f), onClick = onAdd)
        PillButton(stringResource(R.string.done), Modifier.weight(1f), main = true, onClick = onDone)
    }
}

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(top = 16.dp, bottom = 8.dp), style = Type.smallStrong)

@Composable
private fun IconChoice(icon: TileIcon, label: String, on: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (on) look.accent else look.card)
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon.drawable, label, tint = if (on) look.onAccent else Color.White) }
}
