package io.github.burnout293.wallpapers.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.ImportJob
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Wallpaper
import kotlin.math.roundToInt

private val CELL_WIDTH = 56.dp
private val CELL_HEIGHT = 100.dp

@Composable
fun Filmstrip(
    store: LibraryStore,
    wallpapers: List<Wallpaper>,
    jobs: List<ImportJob>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onCancelImport: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    LaunchedEffect(selectedId, wallpapers.size) {
        val index = wallpapers.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: return@LaunchedEffect
        val item = index + 1 + jobs.size
        val visible = list.layoutInfo.visibleItemsInfo
        val whole = visible.any { it.index == item && it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset }
        if (!whole) list.animateScrollToItem(item, -120)
    }
    LazyRow(
        modifier = modifier.fillMaxWidth().height(CELL_HEIGHT + FRAME_EDGE * 2),
        state = list,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "add") { AddCell(onAdd) }
        items(jobs, key = { "job-${it.id}" }) { job -> JobCell(job) { onCancelImport(job.id) } }
        items(wallpapers, key = { it.id }) { wallpaper ->
            FilmCell(store, wallpaper, wallpaper.id == selectedId, Modifier.animateItem()) { onSelect(wallpaper.id) }
        }
    }
}

@Composable
private fun FilmCell(store: LibraryStore, wallpaper: Wallpaper, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val amount by animateFloatAsState(if (selected) 1f else 0f, tween(180), label = "selection")
    val title = titleOf(wallpaper)
    Box(
        modifier
            .fillMaxHeight()
            .trimFrame(amount)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = title }
            .padding(horizontal = HANDLE_WIDTH * amount, vertical = FRAME_EDGE),
    ) {
        Thumbnail(store, wallpaper, Modifier.size(CELL_WIDTH, CELL_HEIGHT).clip(MaterialTheme.shapes.extraSmall))
    }
}

@Composable
private fun AddCell(onClick: () -> Unit) {
    Column(
        Modifier
            .padding(vertical = FRAME_EDGE)
            .size(CELL_WIDTH + 8.dp, CELL_HEIGHT)
            .clip(MaterialTheme.shapes.extraSmall)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(R.string.add), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun JobCell(job: ImportJob, onCancel: () -> Unit) {
    val label = stringResource(R.string.cancel_import, job.name)
    Box(
        Modifier
            .padding(vertical = FRAME_EDGE)
            .size(CELL_WIDTH, CELL_HEIGHT)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(Ink)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onCancel)
            .semantics { contentDescription = label },
    ) {
        // The cell fills up as the file arrives.
        val progress by animateFloatAsState(job.progress ?: 0f, label = "import")
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(progress).background(Marker.copy(alpha = 0.35f)))
        Column(
            Modifier.fillMaxSize().padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            if (job.progress == null) {
                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Text(
                    stringResource(R.string.percent, (job.progress * 100).roundToInt()),
                    style = MaterialTheme.typography.labelMedium, color = Color.White,
                )
            }
            Icon(painterResource(R.drawable.ic_close), null, Modifier.width(16.dp), tint = Color.White)
        }
    }
}
