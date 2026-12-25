package io.github.burnout293.wallpapers.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val HANDLE_WIDTH = 11.dp
val FRAME_EDGE = 4.dp

/** The app's one ornament: the selection of a video editor, a frame with two handles to hold. */
fun Modifier.trimFrame(amount: Float = 1f): Modifier = drawBehind { drawTrimFrame(0f, size.width, amount) }

fun DrawScope.drawTrimFrame(left: Float, right: Float, amount: Float) {
    if (amount <= 0f) return
    drawRoundRect(
        Marker.copy(alpha = amount),
        topLeft = Offset(left, 0f),
        size = androidx.compose.ui.geometry.Size(right - left, size.height),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )
    drawNotch(left + HANDLE_WIDTH.toPx() / 2, amount)
    drawNotch(right - HANDLE_WIDTH.toPx() / 2, amount)
}

fun DrawScope.drawNotch(x: Float, amount: Float = 1f) = drawLine(
    Ink.copy(alpha = amount),
    Offset(x, size.height / 2 - 7.dp.toPx()),
    Offset(x, size.height / 2 + 7.dp.toPx()),
    strokeWidth = 2.dp.toPx(),
    cap = StrokeCap.Round,
)

@Composable
fun MarkerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.Center)
    }
}

@Composable
fun OutlineButton(text: String, @DrawableRes icon: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** A round button that stays readable over any picture. */
@Composable
fun OverlayButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick, modifier,
        colors = IconButtonDefaults.iconButtonColors(containerColor = Ink.copy(alpha = 0.55f), contentColor = Color.White),
    ) { Icon(painterResource(icon), label, Modifier.size(22.dp)) }
}

/** A label, its value, and a slider whose handle is the same marker as everywhere else. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val ink = MaterialTheme.colorScheme.onSurface
        val rail = MaterialTheme.colorScheme.outlineVariant
        val state = remember(range, steps) { SliderState(value, steps, range) }
        state.value = value
        Slider(
            state = state,
            onValueChange = onChange,
            modifier = Modifier
                .height(40.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                },
            thumb = {
                Box(
                    Modifier
                        .size(width = 14.dp, height = 28.dp)
                        .background(Marker, RoundedCornerShape(4.dp))
                        .border(1.5.dp, Ink, RoundedCornerShape(4.dp)),
                )
            },
            track = {
                val colors = SliderDefaults.colors(
                    activeTrackColor = ink,
                    inactiveTrackColor = rail,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                )
                if (range.start < 0) {
                    SliderDefaults.CenteredTrack(it, Modifier.height(4.dp), colors = colors, thumbTrackGapSize = 0.dp, drawStopIndicator = null)
                } else {
                    SliderDefaults.Track(it, Modifier.height(4.dp), colors = colors, thumbTrackGapSize = 0.dp, drawStopIndicator = null)
                }
            },
        )
    }
}

/** A few exclusive choices side by side. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .selectableGroup()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, text) -> Segment(text, value == selected) { onSelect(value) } }
    }
}

@Composable
private fun RowScope.Segment(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Box(
        Modifier
            .weight(1f)
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** Icon above a short label, for one-shot actions in the panel. */
@Composable
fun RowScope.ActionTile(@DrawableRes icon: Int, label: String, active: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 60.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (active) colors.secondary else colors.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        val ink = if (active) colors.onSecondary else colors.onSurface
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = ink)
        Text(label, style = MaterialTheme.typography.labelMedium, color = ink, textAlign = TextAlign.Center)
    }
}

@Composable
fun Gap(size: Dp) = Box(Modifier.width(size).height(size))
