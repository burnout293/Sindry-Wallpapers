package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Wallpaper

fun listIds(library: Library): List<String> = listOf(Library.ALL, Library.FAVORITES) + library.playlists.map { it.id }

/** Every wallpaper, or those of one list. While [picking], a touch puts a wallpaper in the list or takes it out. */
@Composable
fun LibraryPage(
    store: LibraryStore,
    library: Library,
    selectedId: String?,
    shownList: String,
    picking: Boolean,
    backdrop: Backdrop,
    onShowList: (String) -> Unit,
    onPicking: (Boolean) -> Unit,
    onNewList: () -> Unit,
    onListActions: () -> Unit,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
) = Page(stringResource(R.string.library), onBack, Modifier.glass(backdrop, LocalLook.current.page)) {
    val resources = LocalResources.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val members = library.members(shownList)
    if (picking) {
        Row(Modifier.fillMaxWidth().padding(start = MARGIN, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.list_pick_hint, listName(resources, library, shownList)), Modifier.weight(1f), style = Type.small)
            PlainButton(stringResource(R.string.done)) { onPicking(false) }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = MARGIN).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listIds(library).forEach { id -> Chip(listName(resources, library, id), id == shownList) { onShowList(id) } }
            PlainButton(stringResource(R.string.list_new), onClick = onNewList)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = MARGIN, end = MARGIN, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shownList == library.rotation) {
                Row(
                    Modifier.weight(1f).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Glyph(R.drawable.ic_check, null, size = 19.dp)
                    Text(stringResource(R.string.list_in_use), style = Type.label)
                }
            } else {
                PillButton(stringResource(R.string.list_use), Modifier.weight(1f), main = true, enabled = members.isNotEmpty()) {
                    store.change { it.copy(rotation = shownList) }
                }
            }
            if (shownList != Library.ALL) PillButton(stringResource(R.string.list_pick)) { onPicking(true) }
            if (library.playlist(shownList) != null) GlyphButton(R.drawable.ic_more, stringResource(R.string.list_actions), onClick = onListActions)
        }
    }
    if (!picking && members.isEmpty()) Explanation(stringResource(R.string.list_empty), Modifier.padding(horizontal = MARGIN, vertical = 18.dp))
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = MARGIN, end = MARGIN, top = 14.dp, bottom = bottom + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(if (picking) library.wallpapers else members, key = { it.id }) { wallpaper ->
            val rank = if (picking) members.indexOfFirst { it.id == wallpaper.id } else -1
            GridCell(
                store, wallpaper,
                selected = if (picking) rank >= 0 else wallpaper.id == selectedId,
                // The order matters in a playlist: it is the one they come in.
                badge = if (rank >= 0 && shownList != Library.FAVORITES) "${rank + 1}" else null,
                role = if (picking) Role.Checkbox else Role.RadioButton,
            ) {
                if (picking) store.change { it.withMembership(shownList, wallpaper.id, rank < 0) } else onSelect(wallpaper.id)
            }
        }
    }
}

@Composable
private fun GridCell(store: LibraryStore, wallpaper: Wallpaper, selected: Boolean, badge: String?, role: Role, onClick: () -> Unit) {
    val look = LocalLook.current
    Column(
        Modifier.selectable(selected, role = role, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .trimFrame(look, if (selected) 1f else 0f)
                .padding(horizontal = if (selected) HANDLE_WIDTH else 0.dp, vertical = if (selected) FRAME_EDGE else 0.dp),
        ) {
            Thumbnail(store, wallpaper, Modifier.fillMaxSize().clip(PICTURE_SHAPE))
            if (badge != null) {
                Text(
                    badge,
                    Modifier.align(Alignment.TopEnd).padding(6.dp).background(look.accent, CircleShape)
                        .widthIn(min = 24.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                    style = Type.caption, color = look.onAccent, textAlign = TextAlign.Center,
                )
            }
        }
        Text(titleOf(wallpaper), style = Type.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
