package io.github.burnout293.wallpapers.ui

import android.app.Activity
import android.os.Build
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.ImportOutcome
import io.github.burnout293.wallpapers.data.ImportProblem
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.FrameMath
import io.github.burnout293.wallpapers.engine.SystemWallpaper
import kotlinx.coroutines.launch

private enum class Screen { STUDIO, LIBRARY, SETTINGS }

private enum class Tray { STRIP, ADD, ADJUST }

private enum class Prompt { LINK, RENAME, DELETE }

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

    BackHandler(screen != Screen.STUDIO || tray != Tray.STRIP || bare) {
        when {
            screen != Screen.STUDIO -> screen = Screen.STUDIO
            bare -> bare = false
            else -> tray = Tray.STRIP
        }
    }
    BarIcons(statusDark = screen != Screen.STUDIO, navigationDark = screen != Screen.STUDIO || !bare)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LivePreview(
            store, selected, library.settings.maxFps,
            visible = screen == Screen.STUDIO,
            onUnplayable = { id -> unplayable = unplayable + id },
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
                    selected, onLeft = onSide,
                    onLibrary = { screen = Screen.LIBRARY },
                    onSettings = { screen = Screen.SETTINGS },
                    onRename = { prompt = Prompt.RENAME },
                    onDelete = { prompt = Prompt.DELETE },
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
                    TrayBody(tray) { current ->
                        when (current) {
                            Tray.STRIP -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (selected != null) {
                                        if (isCurrent) InPlace(Modifier.weight(1f))
                                        else MarkerButton(stringResource(R.string.set_wallpaper), { setAsWallpaper(selected) }, Modifier.weight(1f))
                                        OutlineButton(stringResource(R.string.adjust), R.drawable.ic_adjust, { tray = Tray.ADJUST })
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
            LibraryPage(store, library, selected?.id, onSelect = {
                selectedId = it
                screen = Screen.STUDIO
            }, onBack = { screen = Screen.STUDIO })
        }
        AnimatedVisibility(screen == Screen.SETTINGS, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            SettingsPage(library, store::changeSettings, onBack = { screen = Screen.STUDIO })
        }
        SnackbarHost(
            messages,
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp),
        )
    }

    when (prompt) {
        Prompt.LINK -> LinkDialog(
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
        Prompt.RENAME -> if (selected != null) {
            RenameDialog(titleOf(selected), onDismiss = { prompt = null }) {
                store.rename(selected.id, it)
                prompt = null
            }
        }
        Prompt.DELETE -> if (selected != null) {
            DeleteDialog(titleOf(selected), onDismiss = { prompt = null }) {
                store.delete(selected.id)
                selectedId = store.library.value.active?.id
                prompt = null
            }
        }
        null -> Unit
    }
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
    onLibrary: () -> Unit,
    onSettings: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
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
        OverlayButton(R.drawable.ic_grid, stringResource(R.string.library), onLibrary)
        OverlayButton(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        if (selected != null && selected.kind != Kind.SCENE) {
            var open by remember { mutableStateOf(false) }
            Box {
                OverlayButton(R.drawable.ic_more, stringResource(R.string.more_actions), { open = true })
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem(
                        { Text(stringResource(R.string.rename), style = MaterialTheme.typography.bodyLarge) },
                        { open = false; onRename() },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_rename), null, Modifier.size(20.dp)) },
                    )
                    DropdownMenuItem(
                        { Text(stringResource(R.string.delete), style = MaterialTheme.typography.bodyLarge) },
                        { open = false; onDelete() },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(20.dp)) },
                    )
                }
            }
        }
    }
}

/** Name of the wallpaper, straight on the picture, above the tray. */
@Composable
private fun Caption(wallpaper: Wallpaper, isUnplayable: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(titleOf(wallpaper), style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            if (isUnplayable) stringResource(R.string.unplayable) else detailOf(wallpaper),
            style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.86f),
        )
    }
}

@Composable
private fun TrayBody(tray: Tray, content: @Composable (Tray) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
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
            .heightIn(min = 52.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(R.string.in_place), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Dark or light icons in the system bars, depending on what lies behind them. */
@Composable
private fun BarIcons(statusDark: Boolean, navigationDark: Boolean) {
    val view = LocalView.current
    val lightTheme = !isSystemInDarkTheme()
    LaunchedEffect(statusDark, navigationDark, lightTheme) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = statusDark && lightTheme
        bars.isAppearanceLightNavigationBars = navigationDark && lightTheme
        // The tray already lies behind the buttons: Android's own veil would only grey it.
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    }
}

@Composable
private fun DialogButton(text: String, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) =
    TextButton(onClick, enabled = enabled) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) color else color.copy(alpha = 0.4f))
    }

/** The marker yellow is unreadable as text on a light background: fields use ink instead. */
@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
private fun LinkDialog(onDismiss: () -> Unit, onConfirm: (String) -> Boolean) {
    var link by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismiss,
        title = { Text(stringResource(R.string.link_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    link, { link = it; invalid = false }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.link_label)) },
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(stringResource(R.string.link_invalid)) }) else null,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = fieldColors(),
                )
                Text(stringResource(R.string.link_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { DialogButton(stringResource(R.string.download), link.isNotBlank()) { invalid = !onConfirm(link) } },
        dismissButton = { DialogButton(stringResource(R.string.cancel), onClick = onDismiss) },
    )
}

@Composable
private fun RenameDialog(name: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    AlertDialog(
        onDismiss,
        title = { Text(stringResource(R.string.rename), style = MaterialTheme.typography.titleLarge) },
        text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name_label)) }, singleLine = true, colors = fieldColors()) },
        confirmButton = { DialogButton(stringResource(R.string.save), text.isNotBlank()) { onConfirm(text.trim()) } },
        dismissButton = { DialogButton(stringResource(R.string.cancel), onClick = onDismiss) },
    )
}

@Composable
private fun DeleteDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismiss,
    title = { Text(stringResource(R.string.delete_question, name), style = MaterialTheme.typography.titleLarge) },
    text = { Text(stringResource(R.string.delete_explanation), style = MaterialTheme.typography.bodyMedium) },
    confirmButton = { DialogButton(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error, onClick = onConfirm) },
    dismissButton = { DialogButton(stringResource(R.string.cancel), onClick = onDismiss) },
)
