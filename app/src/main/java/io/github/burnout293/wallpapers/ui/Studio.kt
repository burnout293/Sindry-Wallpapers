package io.github.burnout293.wallpapers.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.ImportOutcome
import io.github.burnout293.wallpapers.data.ImportProblem
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.FrameMath
import io.github.burnout293.wallpapers.engine.SystemWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { STUDIO, LIBRARY, SETTINGS }

private enum class Tray { STRIP, ADD, ADJUST }

private enum class Prompt { LINK, ACTIONS, RENAME, DELETE }

/** The whole app: the selected wallpaper, live and full screen, with a tray to choose and tune it. */
@Composable
fun Studio(store: LibraryStore, importer: Importer) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    fun say(text: String) {
        scope.launch {
            messages.currentSnackbarData?.dismiss()
            messages.showSnackbar(text)
        }
    }

    val library by store.library.collectAsStateWithLifecycle()
    val jobs by importer.jobs.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf(store.library.value.active?.id) }
    var screen by rememberSaveable { mutableStateOf(Screen.STUDIO) }
    var tray by rememberSaveable { mutableStateOf(Tray.STRIP) }
    var prompt by rememberSaveable { mutableStateOf<Prompt?>(null) }
    var bare by rememberSaveable { mutableStateOf(false) }
    var unplayable by remember { mutableStateOf(emptySet<String>()) }
    var inPlace by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        inPlace = SystemWallpaper.isInPlace(context)
        onPauseOrDispose { }
    }

    // A double tap on the home screen may have moved on to another wallpaper since.
    var lastActiveId by rememberSaveable { mutableStateOf(store.library.value.activeId) }
    LaunchedEffect(library.activeId) {
        if (library.activeId != lastActiveId) {
            lastActiveId = library.activeId
            selectedId = library.active?.id
        }
    }

    val selected = library.find(selectedId) ?: library.active
    val isCurrent = inPlace && selected != null && selected.id == library.active?.id

    LaunchedEffect(importer) {
        importer.outcomes.collect { outcome ->
            when (outcome) {
                is ImportOutcome.Added -> {
                    selectedId = outcome.id
                    tray = Tray.STRIP
                }
                is ImportOutcome.Failed -> say(resources.getString(outcome.problem.message, outcome.name))
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) {
            importer.fromUris(uris)
            tray = Tray.STRIP
        }
    }
    val files = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            importer.fromUris(uris)
            tray = Tray.STRIP
        }
    }

    fun setAsWallpaper(wallpaper: Wallpaper) {
        store.activate(wallpaper.id)
        // Once our wallpaper is in place, changing the picture needs no confirmation from Android.
        if (inPlace) say(resources.getString(R.string.applied))
        else if (!SystemWallpaper.askToSet(context)) say(resources.getString(R.string.no_live_wallpaper))
    }

    BackHandler(prompt != null || screen != Screen.STUDIO || tray != Tray.STRIP || bare) {
        when {
            prompt != null -> prompt = null
            screen != Screen.STUDIO -> screen = Screen.STUDIO
            bare -> bare = false
            else -> tray = Tray.STRIP
        }
    }

    val style = library.settings.look
    val mainColor by produceState<Int?>(null, style, selected?.id, selected?.adjustments?.palette) {
        value = if (style == LookStyle.WALLPAPER && selected != null) withContext(Dispatchers.IO) { mainColorOf(store, selected) } else null
    }
    val look = remember(style, mainColor) { Look.of(style, mainColor) }
    val backdrop = remember { Backdrop() }
    SideEffect { backdrop.wanted = look.glass && !bare && screen == Screen.STUDIO }

    WallpapersTheme(look) { Box(Modifier.fillMaxSize().background(Color.Black)) {
        LivePreview(
            store, selected, library.settings.maxFps,
            visible = screen == Screen.STUDIO,
            onUnplayable = { id -> unplayable = unplayable + id },
            backdrop = backdrop,
            modifier = Modifier.fillMaxSize(),
        )
        PreviewGestures(
            selected, adjusting = tray == Tray.ADJUST, bare = bare,
            onTap = { bare = !bare }, onAdjust = { id, change -> store.adjust(id, change) },
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Lying down, or on a tablet, the tray stands on the side.
            val onSide = maxWidth > maxHeight && maxWidth >= 600.dp
            AnimatedVisibility(!bare, Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
                TopButtons(
                    selected, onLeft = onSide, backdrop,
                    onLibrary = { screen = Screen.LIBRARY },
                    onSettings = { screen = Screen.SETTINGS },
                    onMore = { prompt = Prompt.ACTIONS },
                )
            }
            AnimatedVisibility(
                !bare,
                Modifier.align(if (onSide) Alignment.BottomEnd else Alignment.BottomCenter)
                    .then(if (onSide) Modifier.widthIn(max = 400.dp) else Modifier),
                enter = slideInVertically { it / 3 } + fadeIn(),
                exit = slideOutVertically { it / 3 } + fadeOut(),
            ) {
                Column {
                    if (selected != null && tray != Tray.ADJUST) {
                        Caption(selected, isUnplayable = selected.id in unplayable)
                    }
                    TrayBody(tray, backdrop) { current ->
                        when (current) {
                            Tray.STRIP -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(Modifier.padding(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (selected != null) {
                                        if (isCurrent) InPlace(Modifier.weight(1f))
                                        else PillButton(stringResource(R.string.set_wallpaper), Modifier.weight(1f), main = true) { setAsWallpaper(selected) }
                                        PillButton(stringResource(R.string.adjust), glyph = R.drawable.ic_adjust) { tray = Tray.ADJUST }
                                    }
                                }
                                Filmstrip(
                                    store, library.wallpapers, jobs, selected?.id,
                                    onSelect = { selectedId = it },
                                    onAdd = { tray = Tray.ADD },
                                    onCancelImport = importer::cancel,
                                )
                            }
                            Tray.ADD -> AddPanel(
                                onGallery = { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) },
                                onFiles = { files.launch(arrayOf("video/*", "image/*")) },
                                onLink = { prompt = Prompt.LINK },
                                onClose = { tray = Tray.STRIP },
                            )
                            Tray.ADJUST -> if (selected != null) {
                                AdjustPanel(store, selected, { change -> store.adjust(selected.id, change) }, onDone = { tray = Tray.STRIP })
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(screen == Screen.LIBRARY, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            LibraryPage(store, library, selected?.id, backdrop, onSelect = {
                selectedId = it
                screen = Screen.STUDIO
            }, onBack = { screen = Screen.STUDIO })
        }
        AnimatedVisibility(screen == Screen.SETTINGS, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            SettingsPage(library, store::changeSettings, onBack = { screen = Screen.STUDIO })
        }
        SnackbarHost(
            messages,
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp, start = 24.dp, end = 24.dp),
        ) { Message(it.visuals.message) }

        PromptSheet(prompt, onDismiss = { prompt = null }) { shown ->
            when (shown) {
                Prompt.LINK -> LinkSheet(
                    onDismiss = { prompt = null },
                    onConfirm = { link ->
                        importer.fromLink(link).also { accepted ->
                            if (accepted) {
                                prompt = null
                                tray = Tray.STRIP
                            }
                        }
                    },
                )
                Prompt.ACTIONS -> if (selected != null) {
                    SheetTitle(titleOf(selected))
                    Gap(8.dp)
                    ListLine(R.drawable.ic_rename, stringResource(R.string.rename)) { prompt = Prompt.RENAME }
                    HorizontalDivider(color = look.rule)
                    ListLine(R.drawable.ic_delete, stringResource(R.string.delete)) { prompt = Prompt.DELETE }
                }
                Prompt.RENAME -> if (selected != null) {
                    RenameSheet(titleOf(selected), onDismiss = { prompt = null }) {
                        store.rename(selected.id, it)
                        prompt = null
                    }
                }
                Prompt.DELETE -> if (selected != null) {
                    DeleteSheet(titleOf(selected), onDismiss = { prompt = null }) {
                        prompt = null
                        store.delete(selected.id)
                        selectedId = store.library.value.active?.id
                    }
                }
            }
        }
    } }
}

private val ImportProblem.message: Int
    get() = when (this) {
        ImportProblem.NOT_MEDIA -> R.string.error_not_media
        ImportProblem.WEB_PAGE -> R.string.error_web_page
        ImportProblem.UNREADABLE -> R.string.error_unreadable
        ImportProblem.NO_SPACE -> R.string.error_no_space
        ImportProblem.NETWORK -> R.string.error_network
        ImportProblem.REFUSED -> R.string.error_refused
        ImportProblem.BAD_LINK -> R.string.link_invalid
    }

/** Tap: hide or show the controls. While adjusting: one finger moves the picture, two zoom. */
@Composable
private fun PreviewGestures(
    wallpaper: Wallpaper?,
    adjusting: Boolean,
    bare: Boolean,
    onTap: () -> Unit,
    onAdjust: (String, (io.github.burnout293.wallpapers.data.Adjustments) -> io.github.burnout293.wallpapers.data.Adjustments) -> Unit,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val current by rememberUpdatedState(wallpaper)
    val label = stringResource(if (bare) R.string.show_controls else R.string.hide_controls)
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .semantics { onClick(label) { onTap(); true } }
            .pointerInput(Unit) { detectTapGestures { onTap() } }
            .then(
                if (!adjusting) Modifier else Modifier.pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val target = current ?: return@detectTransformGestures
                        val scene = target.kind == Kind.SCENE
                        onAdjust(target.id) {
                            FrameMath.dragged(
                                it.copy(zoom = (it.zoom * zoom).coerceIn(FrameMath.MIN_ZOOM, FrameMath.MAX_ZOOM)),
                                pan.x / size.width, pan.y / size.height, size.width, size.height,
                                if (scene) size.width else target.width, if (scene) size.height else target.height,
                            )
                        }
                    }
                },
            ),
    )
}

@Composable
private fun TopButtons(
    selected: Wallpaper?,
    onLeft: Boolean,
    backdrop: Backdrop,
    onLibrary: () -> Unit,
    onSettings: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // Keeps the clock and the battery readable over a bright picture.
            .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (onLeft) Alignment.Start else Alignment.End),
    ) {
        GlyphButton(R.drawable.ic_grid, stringResource(R.string.library), Modifier.glass(backdrop, LocalLook.current.veil), onLibrary)
        GlyphButton(R.drawable.ic_settings, stringResource(R.string.settings), Modifier.glass(backdrop, LocalLook.current.veil), onSettings)
        if (selected != null && selected.kind != Kind.SCENE) {
            GlyphButton(R.drawable.ic_more, stringResource(R.string.more_actions), Modifier.glass(backdrop, LocalLook.current.veil), onMore)
        }
    }
}

/** Name of the wallpaper, straight on the picture, above the tray. */
@Composable
private fun Caption(wallpaper: Wallpaper, isUnplayable: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, .45f to Color.Black.copy(alpha = 0.45f), 1f to Color.Black.copy(alpha = 0.62f)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = MARGIN, end = MARGIN, top = 44.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(titleOf(wallpaper), style = Type.titleOnPicture, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            if (isUnplayable) stringResource(R.string.unplayable) else detailOf(wallpaper),
            style = Type.smallOnPicture, color = Color.White.copy(alpha = 0.9f),
        )
    }
}

@Composable
private fun TrayBody(tray: Tray, backdrop: Backdrop, content: @Composable (Tray) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .glass(backdrop, LocalLook.current.page)
            // Swallow touches between the controls, which would otherwise reach the picture.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(top = 14.dp, bottom = 12.dp),
    ) {
        AnimatedContent(
            tray,
            transitionSpec = { fadeIn(tween(160, delayMillis = 60)) togetherWith fadeOut(tween(90)) },
            contentAlignment = Alignment.BottomCenter,
            label = "tray",
        ) { content(it) }
    }
}

@Composable
private fun InPlace(modifier: Modifier) {
    Row(
        modifier
            .heightIn(min = 46.dp)
            .background(LocalLook.current.card, RoundedCornerShape(9.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Glyph(R.drawable.ic_check, null, size = 20.dp)
        Text(stringResource(R.string.in_place), style = Type.label)
    }
}

@Composable
private fun Message(text: String) = Text(
    text,
    Modifier.background(Color(0xFFF4F6F8), RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
    style = Type.label, color = Color(0xFF16202B),
)

/** A sheet that rises from the bottom, over a veil that closes it. */
@Composable
private fun BoxScope.PromptSheet(prompt: Prompt?, onDismiss: () -> Unit, content: @Composable (Prompt) -> Unit) {
    val look = LocalLook.current
    // Still shown while it slides away.
    var last by remember { mutableStateOf<Prompt?>(null) }
    if (prompt != null) last = prompt
    AnimatedVisibility(prompt != null, enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
        Box(Modifier.fillMaxSize().background(look.scrim).clickable(remember { MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.close), onClick = onDismiss))
    }
    AnimatedVisibility(
        prompt != null, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(220)) { it }, exit = slideOutVertically(tween(180)) { it },
    ) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(look.sheet)
                // Touches between the controls must not close the sheet.
                .pointerInput(Unit) { detectTapGestures { } }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(start = MARGIN, end = MARGIN, top = 22.dp, bottom = 16.dp),
        ) { last?.let { content(it) } }
    }
}

@Composable
private fun SheetTitle(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.heading)

@Composable
private fun SheetButtons(confirm: String, enabled: Boolean, color: Color?, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(stringResource(R.string.cancel), Modifier.weight(1f), onClick = onDismiss)
        PillButton(confirm, Modifier.weight(1f), main = color == null, enabled = enabled, color = color, onClick = onConfirm)
    }

@Composable
private fun LinkSheet(onDismiss: () -> Unit, onConfirm: (String) -> Boolean) {
    var link by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    SheetTitle(stringResource(R.string.link_title))
    Gap(16.dp)
    Field(link, { link = it; invalid = false }, stringResource(R.string.link_label), lines = 4, options = KeyboardOptions(keyboardType = KeyboardType.Uri))
    Text(
        stringResource(if (invalid) R.string.link_invalid else R.string.link_hint), Modifier.padding(top = 12.dp).semantics { if (invalid) liveRegion = LiveRegionMode.Polite },
        style = Type.small, color = if (invalid) Color(0xFFFF9B8F) else LocalLook.current.dim,
    )
    SheetButtons(stringResource(R.string.download), link.isNotBlank(), null, onDismiss) { invalid = !onConfirm(link) }
}

@Composable
private fun RenameSheet(name: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    SheetTitle(stringResource(R.string.rename))
    Gap(16.dp)
    Field(text, { text = it }, stringResource(R.string.name_label))
    SheetButtons(stringResource(R.string.save), text.isNotBlank(), null, onDismiss) { onConfirm(text.trim()) }
}

@Composable
private fun DeleteSheet(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SheetTitle(stringResource(R.string.delete_question, name))
    Text(stringResource(R.string.delete_explanation), Modifier.padding(top = 10.dp), style = Type.small, color = LocalLook.current.dim)
    SheetButtons(stringResource(R.string.delete), true, Color(0xFFC93A36), onDismiss, onConfirm)
}
