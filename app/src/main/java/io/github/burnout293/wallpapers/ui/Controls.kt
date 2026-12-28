package io.github.burnout293.wallpapers.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R

val MARGIN = 18.dp
val HANDLE_WIDTH = 11.dp
val FRAME_EDGE = 4.dp
val PICTURE_SHAPE = RoundedCornerShape(10.dp)
private val BUTTON_SHAPE = RoundedCornerShape(9.dp)

/** The app's one ornament: the selection of a video editor, a frame with two handles to hold. */
fun Modifier.trimFrame(look: Look, amount: Float = 1f): Modifier = drawBehind {
    if (amount <= 0f) return@drawBehind
    drawRoundRect(look.accent.copy(alpha = amount), Offset.Zero, Size(size.width, size.height), CornerRadius(12.dp.toPx()))
    drawNotch(HANDLE_WIDTH.toPx() / 2, look.onAccent.copy(alpha = amount))
    drawNotch(size.width - HANDLE_WIDTH.toPx() / 2, look.onAccent.copy(alpha = amount))
}

fun DrawScope.drawNotch(x: Float, color: Color) = drawLine(
    color,
    Offset(x, size.height / 2 - 7.dp.toPx()),
    Offset(x, size.height / 2 + 7.dp.toPx()),
    strokeWidth = 2.dp.toPx(),
    cap = StrokeCap.Round,
)

@Composable
fun Glyph(@DrawableRes id: Int, label: String?, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = Color.White) =
    Icon(painterResource(id), label, modifier.size(size), tint)

@Composable
fun GlyphButton(@DrawableRes id: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).clip(CircleShape).then(modifier).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Glyph(id, label) }

/** [color]: for a deletion, instead of the usual surfaces. */
@Composable
fun PillButton(
    text: String, modifier: Modifier = Modifier, @DrawableRes glyph: Int? = null, main: Boolean = false,
    enabled: Boolean = true, color: Color? = null, onClick: () -> Unit,
) {
    val look = LocalLook.current
    val ink = if (!enabled) look.dim else if (main) look.onAccent else Color.White
    val surface = color ?: if (main && enabled) look.accent else look.card
    Row(
        modifier.heightIn(min = 46.dp).clip(BUTTON_SHAPE).background(surface)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) Glyph(glyph, null, size = 19.dp, tint = ink)
        Text(text, style = Type.label, color = ink, textAlign = TextAlign.Center)
    }
}

/** A button without a surface, for what matters less. */
@Composable
fun PlainButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 44.dp).clip(BUTTON_SHAPE).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center,
) { Text(text, style = Type.label, maxLines = 1) }

@Composable
fun Chip(text: String, on: Boolean, role: Role = Role.RadioButton, onClick: () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.heightIn(min = 44.dp).clip(shape)
            .then(if (on) Modifier.background(look.accent) else Modifier.border(1.dp, look.rule, shape))
            .selectable(on, role = role, onClick = onClick).padding(horizontal = if (role == Role.Tab) 13.dp else 15.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.small, color = if (on) look.onAccent else Color.White) }
}

/** A few exclusive choices. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) = FlowRow(
    Modifier.fillMaxWidth().selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
) { options.forEach { (value, text) -> Chip(text, value == chosen) { onChoose(value) } } }

class Choice<T>(val value: T, val name: String, val hint: String)

/** A few exclusive choices, each with what it does. */
@Composable
fun <T> RadioLines(choices: List<Choice<T>>, chosen: T, onChoose: (T) -> Unit) = Column(Modifier.fillMaxWidth().selectableGroup()) {
    val look = LocalLook.current
    choices.forEach { choice ->
        val on = choice.value == chosen
        Row(
            Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton) { onChoose(choice.value) }.padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.padding(top = 1.dp).size(22.dp).border(if (on) 7.dp else 1.5.dp, if (on) look.accent else look.dim, CircleShape))
            Column(Modifier.weight(1f)) {
                Text(choice.name, style = if (on) Type.strong else Type.body)
                Explanation(choice.hint)
            }
        }
    }
}

/** What is true, or with [yes] false what is not. */
@Composable
fun Fact(text: String, yes: Boolean = true) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(if (yes) R.drawable.ic_check else R.drawable.ic_close, if (yes) null else stringResource(R.string.no_mark), size = 20.dp, tint = if (yes) Color.White else look.dim)
        Text(text, Modifier.weight(1f), style = Type.small.copy(fontSize = Type.label.fontSize, lineHeight = Type.label.lineHeight), color = if (yes) Color.White else look.dim)
    }
}

@Composable
fun ListLine(
    @DrawableRes icon: Int, title: String, detail: String? = null, end: @Composable () -> Unit = {}, onClick: () -> Unit,
) = Row(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Glyph(icon, null)
    Column(Modifier.weight(1f)) {
        Text(title, style = if (detail != null) Type.strong else Type.body)
        if (detail != null) Text(detail, style = Type.small, color = LocalLook.current.dim)
    }
    end()
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, lines: Int = 1, options: KeyboardOptions = KeyboardOptions.Default) {
    val look = LocalLook.current
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = hint }, textStyle = Type.body,
        singleLine = lines == 1, maxLines = lines, cursorBrush = SolidColor(look.accent), keyboardOptions = options,
        // The surface belongs to the field: touching its edge starts typing too.
        decorationBox = { text ->
            Box(
                Modifier.heightIn(min = 50.dp).background(look.card, RoundedCornerShape(25.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(hint, style = Type.body, color = look.dim)
                text()
            }
        },
    )
}

/** A label, its value, and a slider. */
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
    val look = LocalLook.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = Type.smallStrong)
            Text(valueText, style = Type.small, color = look.dim)
        }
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
            thumb = { Box(Modifier.size(22.dp).background(look.accent, CircleShape)) },
            track = {
                val colors = SliderDefaults.colors(
                    activeTrackColor = Color.White,
                    inactiveTrackColor = look.rule,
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

/** Icon above a short label, for one-shot actions in the panel. */
@Composable
fun RowScope.ActionTile(@DrawableRes icon: Int, label: String, active: Boolean = false, onClick: () -> Unit) {
    val look = LocalLook.current
    val ink = if (active) look.onAccent else Color.White
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 60.dp)
            .clip(BUTTON_SHAPE)
            .background(if (active) look.accent else look.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Glyph(icon, null, size = 20.dp, tint = ink)
        Text(label, style = Type.caption, color = ink, textAlign = TextAlign.Center)
    }
}

@Composable
fun Gap(size: Dp) = Box(Modifier.width(size).height(size))
