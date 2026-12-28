package io.github.burnout293.wallpapers.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Where one is in the settings: the list without a [topic], one of its pages, or the search over either. */
@Stable
class SettingsPlace(topic: Topic? = null, part: Int? = null, searching: Boolean = false, scrolled: Int = 0) {
    var topic by mutableStateOf(topic)
        private set

    /** Title the page has to show at once. */
    var part by mutableStateOf(part)
        private set
    var searching by mutableStateOf(searching)
        private set

    /** The list is found where it was left. */
    var list = ScrollState(scrolled)
        private set

    fun start() {
        list = ScrollState(0)
        open(null)
    }

    fun open(topic: Topic?, part: Int? = null) {
        this.topic = topic
        this.part = part
        searching = false
    }

    fun search() {
        searching = true
    }

    /** False when there is nothing left to go back to in the settings. */
    fun back(): Boolean {
        when {
            searching -> searching = false
            topic != null -> open(null)
            else -> return false
        }
        return true
    }

    companion object {
        val Saver = listSaver<SettingsPlace, Any?>(
            { listOf(it.topic?.name, it.part, it.searching, it.list.value) },
            { SettingsPlace(Topic.entries.find { topic -> topic.name == it[0] }, it[1] as Int?, it[2] as Boolean, it[3] as Int) },
        )
    }
}

/** The list of the pages, each with its [state] of now, and the pages themselves. */
@Composable
fun SettingsPage(place: SettingsPlace, state: @Composable (Topic) -> String, onBack: () -> Unit, content: @Composable (Topic) -> Unit) {
    val sheet = LocalLook.current.sheet
    AnimatedContent(
        Triple(place.topic, place.part, place.searching), Modifier.fillMaxSize().background(sheet),
        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) }, label = "settings",
    ) { (topic, part, searching) ->
        when {
            searching -> SearchPage(onBack = { place.back() }) { place.open(it.topic, it.part) }
            topic == null -> Page(stringResource(R.string.settings), onBack, Modifier) { TopicList(place, state) }
            else -> TopicPage(topic, part, onSearch = place::search, onBack = { place.back() }) { content(topic) }
        }
    }
}

@Composable
private fun Modifier.scrolled(state: ScrollState): Modifier {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return verticalScroll(state).padding(start = MARGIN, end = MARGIN, bottom = bottom + 24.dp).widthIn(max = 640.dp)
}

@Composable
private fun TopicList(place: SettingsPlace, state: @Composable (Topic) -> String) = Column(Modifier.fillMaxSize().scrolled(place.list)) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(look.card)
            .clickable(role = Role.Button, onClick = place::search).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Glyph(R.drawable.ic_search, null, size = 20.dp, tint = look.dim)
        Text(stringResource(R.string.find), style = Type.body, color = look.dim)
    }
    Gap(10.dp)
    Topic.entries.forEachIndexed { i, topic ->
        val first = topic.common && !Topic.entries[i - 1].common
        if (first) Text(stringResource(R.string.settings_app), Modifier.padding(top = 26.dp, bottom = 8.dp).semantics { heading() }, style = Type.small, color = look.dim)
        PageLine(topic, stringResource(topic.title), state(topic), line = i > 0 && !first) { place.open(topic) }
    }
}

@Composable
private fun PageLine(topic: Topic, name: String, detail: String, line: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    if (line) HorizontalDivider(color = look.rule)
    ListLine(topic.glyph, name, detail, end = { Glyph(R.drawable.ic_forward, null, size = 20.dp, tint = look.dim) }, onClick = onClick)
}

@Composable
private fun SearchPage(onBack: () -> Unit, onFound: (Found) -> Unit) {
    val look = LocalLook.current
    val resources = LocalResources.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    var asked by rememberSaveable { mutableStateOf("") }
    val found = remember(asked, resources) { find(asked, resources::getString) }
    val label = stringResource(R.string.find)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.fillMaxSize().pointerInput(Unit) { }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = MARGIN, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GlyphButton(R.drawable.ic_back, stringResource(R.string.find_close), onClick = onBack)
            Row(
                Modifier.weight(1f).heightIn(min = 46.dp).background(look.card, RoundedCornerShape(23.dp)).padding(start = 16.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Glyph(R.drawable.ic_search, null, size = 20.dp, tint = look.dim)
                BasicTextField(
                    asked, { asked = it }, Modifier.weight(1f).padding(vertical = 11.dp).focusRequester(focus).semantics { contentDescription = label },
                    textStyle = Type.body, singleLine = true, cursorBrush = SolidColor(look.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard.clearFocus() }),
                    decorationBox = { text ->
                        Box {
                            if (asked.isEmpty()) Text(label, style = Type.body, color = look.dim)
                            text()
                        }
                    },
                )
                if (asked.isNotEmpty()) GlyphButton(R.drawable.ic_close, stringResource(R.string.find_clear)) { asked = "" }
            }
        }
        Column(Modifier.fillMaxSize().scrolled(rememberScrollState())) {
            if (found.isEmpty()) Explanation(stringResource(R.string.find_nothing), Modifier.padding(top = 8.dp))
            found.forEachIndexed { i, one ->
                val page = stringResource(one.topic.title)
                val where = when {
                    one.name == one.topic.title -> stringResource(R.string.find_whole)
                    one.part == one.topic.title || one.part == one.name -> page
                    else -> stringResource(R.string.find_inside, page, stringResource(one.part))
                }
                PageLine(one.topic, stringResource(one.name), where, line = i > 0) { onFound(one) }
            }
        }
    }
}

/** Where the search leads in the page being shown. */
private class Goal(val title: Int?) {
    /** Where each part begins, once it is laid out. */
    val places = mutableStateMapOf<Int, Int>()
    var shown by mutableStateOf(false)
}

private val LocalGoal = staticCompositionLocalOf { Goal(null) }

@Composable
private fun TopicPage(topic: Topic, part: Int?, onSearch: () -> Unit, onBack: () -> Unit, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    val goal = remember { Goal(part.takeIf { it != topic.title }) }
    // Turning the phone must not lead there again.
    var reached by rememberSaveable { mutableStateOf(goal.title == null) }
    LaunchedEffect(Unit) {
        if (reached) return@LaunchedEffect
        // Some parts are only there at times: the top of the page then says why.
        val place = withTimeoutOrNull(1_000) { snapshotFlow { goal.places[goal.title] }.filterNotNull().first() }
        reached = true
        if (place == null) return@LaunchedEffect
        scroll.scrollTo(place)
        goal.shown = true
        delay(1_400)
        goal.shown = false
    }
    CompositionLocalProvider(LocalGoal provides goal) {
        Page(
            stringResource(topic.title), onBack, Modifier,
            action = { GlyphButton(R.drawable.ic_search, stringResource(R.string.find), onClick = onSearch) },
        ) { Column(Modifier.fillMaxSize().scrolled(scroll).padding(top = 4.dp)) { content() } }
    }
}

/** A part of a page of settings. The [first] one has no [title] when it would repeat the one of the page. */
@Composable
fun TopicPart(title: Int?, why: String? = null, first: Boolean = title == null, content: @Composable ColumnScope.() -> Unit) {
    val goal = LocalGoal.current
    val lit by animateColorAsState(
        if (goal.shown && title != null && goal.title == title) Color.White.copy(alpha = .14f) else Color.Transparent, tween(300), label = "found",
    )
    Column(
        Modifier.fillMaxWidth().onPlaced { if (title != null) goal.places[title] = it.positionInParent().y.roundToInt() }
            .background(lit, RoundedCornerShape(12.dp)).padding(bottom = 20.dp),
    ) {
        if (title != null) {
            if (!first) HorizontalDivider(Modifier.padding(bottom = 16.dp), color = LocalLook.current.rule)
            Text(stringResource(title), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Type.section)
        }
        if (why != null) Explanation(why, Modifier.padding(bottom = 10.dp))
        content()
    }
}
