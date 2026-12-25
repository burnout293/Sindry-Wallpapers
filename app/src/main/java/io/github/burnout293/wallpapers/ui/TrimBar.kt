package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Wallpaper
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

private const val PICTURES = 9

/** Keeps at least this much of the video. */
const val MIN_TRIM_MS = 500L

/** Moves one end of the extract, without crossing the other. An end at the very end is stored as 0. */
fun trimmed(start: Long, end: Long, duration: Long): Pair<Long, Long> {
    val safeEnd = end.coerceIn(minOf(MIN_TRIM_MS, duration), duration)
    val safeStart = start.coerceIn(0, max(0, safeEnd - MIN_TRIM_MS))
    return safeStart to if (safeEnd >= duration) 0 else safeEnd
}

/** The video laid flat, with the extract that loops inside the yellow frame. [onTrim] returns the start it kept. */
@Composable
fun TrimBar(store: LibraryStore, wallpaper: Wallpaper, onTrim: suspend (startMs: Long, endMs: Long) -> Long) {
    val scope = rememberCoroutineScope()
    val duration = wallpaper.durationMs.coerceAtLeast(1)
    val saved = wallpaper.adjustments
    // Follows the finger; the video is only cut again once it is lifted.
    var start by remember(wallpaper.id, saved.trimStartMs) { mutableLongStateOf(saved.trimStartMs) }
    var end by remember(wallpaper.id, saved.trimEndMs) {
        mutableLongStateOf(if (saved.trimEndMs == 0L) duration else saved.trimEndMs)
    }
    val pictures by produceState(emptyList<ImageBitmap>(), wallpaper.id) {
        videoStrip(store, wallpaper, PICTURES).collect { value = it }
    }
    val commit by rememberUpdatedState {
        val (from, to) = trimmed(start, end, duration)
        // The start may have moved a little, to a point where the video loops seamlessly.
        scope.launch { start = onTrim(from, to) }
    }

    fun nudge(startBy: Long, endBy: Long): Boolean {
        start = (start + startBy).coerceIn(0, max(0, end - MIN_TRIM_MS))
        end = (end + endBy).coerceIn(minOf(start + MIN_TRIM_MS, duration), duration)
        commit()
        return true
    }

    val title = stringResource(R.string.trim)
    val value = stringResource(R.string.trim_value, formatTime(start), formatTime(end))
    val actions = listOf(
        CustomAccessibilityAction(stringResource(R.string.trim_start_later)) { nudge(1000, 0) },
        CustomAccessibilityAction(stringResource(R.string.trim_start_earlier)) { nudge(-1000, 0) },
        CustomAccessibilityAction(stringResource(R.string.trim_end_later)) { nudge(0, 1000) },
        CustomAccessibilityAction(stringResource(R.string.trim_end_earlier)) { nudge(0, -1000) },
    )
    val shade = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.foundation.layout.Box(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .height(56.dp)
                .semantics {
                    contentDescription = title
                    stateDescription = value
                    customActions = actions
                }
                .pointerInput(wallpaper.id, duration) {
                    val inset = HANDLE_WIDTH.toPx()
                    val length = size.width - 2 * inset
                    fun xOf(ms: Long) = inset + ms / duration.toFloat() * length
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val holdsStart = abs(down.position.x - xOf(start)) <= abs(down.position.x - xOf(end))
                        // The handle stays under the finger from where the finger first landed.
                        val grip = down.position.x - xOf(if (holdsStart) start else end)
                        fun follow(change: PointerInputChange) {
                            change.consume()
                            val ms = ((change.position.x - grip - inset) / length * duration).roundToLong()
                            if (holdsStart) {
                                start = ms.coerceIn(0, max(0, end - MIN_TRIM_MS))
                            } else {
                                end = ms.coerceIn(minOf(start + MIN_TRIM_MS, duration), duration)
                            }
                        }
                        val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> follow(change) }
                            ?: return@awaitEachGesture
                        horizontalDrag(first.id, ::follow)
                        // Lifting the finger can carry one last move.
                        currentEvent.changes.firstOrNull { it.id == first.id }?.let(::follow)
                        commit()
                    }
                }
                .drawBehind {
                    val inset = HANDLE_WIDTH.toPx()
                    val edge = FRAME_EDGE.toPx()
                    val length = size.width - 2 * inset
                    val cell = length / PICTURES
                    drawRect(empty, Offset(inset, edge), Size(length, size.height - 2 * edge))
                    pictures.forEachIndexed { i, picture -> drawCropped(picture, inset + i * cell, edge, cell, size.height - 2 * edge) }

                    val from = inset + start / duration.toFloat() * length
                    val to = inset + end / duration.toFloat() * length
                    drawRect(shade, Offset(inset, edge), Size(from - inset, size.height - 2 * edge))
                    drawRect(shade, Offset(to, edge), Size(inset + length - to, size.height - 2 * edge))

                    val corner = CornerRadius(5.dp.toPx())
                    drawRect(Marker, Offset(from - 1, 0f), Size(to - from + 2, edge))
                    drawRect(Marker, Offset(from - 1, size.height - edge), Size(to - from + 2, edge))
                    drawRoundRect(Marker, Offset(from - inset, 0f), Size(inset, size.height), corner)
                    drawRoundRect(Marker, Offset(to, 0f), Size(inset, size.height), corner)
                    drawNotch(from - inset / 2)
                    drawNotch(to + inset / 2)
                },
        )
    }
}

private fun DrawScope.drawCropped(picture: ImageBitmap, x: Float, y: Float, width: Float, height: Float) {
    val scale = max(width / picture.width, height / picture.height)
    val w = picture.width * scale
    val h = picture.height * scale
    clipRect(x, y, x + width, y + height) {
        drawImage(
            picture,
            dstOffset = IntOffset((x + (width - w) / 2).roundToInt(), (y + (height - h) / 2).roundToInt()),
            dstSize = IntSize(w.roundToInt() + 1, h.roundToInt() + 1),
        )
    }
    drawLine(Color.Black.copy(alpha = 0.35f), Offset(x + width, y), Offset(x + width, y + height), 1f)
}
