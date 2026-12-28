package io.github.burnout293.wallpapers.ui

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.burnout293.wallpapers.Backups
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.SharedLook
import io.github.burnout293.wallpapers.data.ImportOutcome
import io.github.burnout293.wallpapers.data.ImportProblem
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.FrameMath
import io.github.burnout293.wallpapers.engine.SystemWallpaper
import io.github.burnout293.wallpapers.engine.WallpaperGuard
import io.github.burnout293.wallpapers.tiles.Route
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.update.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { STUDIO, LIBRARY, SETTINGS }

private enum class Tray { STRIP, ADD, ADJUST }

private enum class Prompt { LINK, ACTIONS, RENAME, DELETE, LISTS, NEW_LIST, LIST_ACTIONS, RENAME_LIST, DELETE_LIST, TILE, LOST }

/** The whole app: the selected wallpaper, live and full screen, with a tray to choose and tune it. */
@Composable
fun Studio(
    store: LibraryStore, importer: Importer, tileSlots: TileSlots, updates: Updates, guard: WallpaperGuard, backups: Backups, sharedLook: SharedLook, route: MutableStateFlow<Route?>,
    onTrimming: (Boolean) -> Unit,
) {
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
    var shownList by rememberSaveable { mutableStateOf(store.library.value.rotation) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // Creating a list from a wallpaper puts it in at once; from the library, one picks right after.
    var listForSelected by rememberSaveable { mutableStateOf(false) }
    var tileSlot by rememberSaveable { mutableIntStateOf(0) }
    var startOnSound by rememberSaveable { mutableStateOf(false) }
    val addedTiles by tileSlots.added.collectAsStateWithLifecycle()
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

    val settingsPlace = rememberSaveable(saver = SettingsPlace.Saver) { SettingsPlace() }
    // The lists were opened from the settings: going back leads there.
    var listsFromSettings by rememberSaveable { mutableStateOf(false) }

    fun openLists(fromSettings: Boolean = false) {
        listsFromSettings = fromSettings
        shownList = library.rotation
        picking = false
        screen = Screen.LIBRARY
    }

    fun addTile(slot: Int) {
        if (Build.VERSION.SDK_INT >= 33) {
            tileSlots.ask(slot, library.settings.tile(slot)) { say(resources.getString(R.string.tiles_by_hand)) }
        }
    }

    fun leaveLibrary() {
        screen = if (listsFromSettings) Screen.SETTINGS else Screen.STUDIO
        listsFromSettings = false
    }

    fun openSettings(topic: Topic?) {
        settingsPlace.start()
        settingsPlace.open(topic)
        screen = Screen.SETTINGS
    }

    val wanted by route.collectAsStateWithLifecycle()
    LaunchedEffect(wanted) {
        val target = wanted ?: return@LaunchedEffect
        route.value = null
        prompt = null
        bare = false
        picking = false
        tray = Tray.STRIP
        screen = Screen.STUDIO
        when (target) {
            Route.SET_WALLPAPER -> if (!SystemWallpaper.askToSet(context)) say(resources.getString(R.string.no_live_wallpaper))
            Route.LISTS -> openLists()
            Route.BATTERY -> openSettings(Topic.BATTERY)
            Route.UPDATES -> openSettings(Topic.UPDATES)
            Route.TILES -> openSettings(Topic.TILES)
            Route.SOUND -> {
                selectedId = library.active?.id
                startOnSound = true
                tray = Tray.ADJUST
            }
        }
    }

    val lost by guard.lost.collectAsStateWithLifecycle()
    LaunchedEffect(lost, wanted) {
        // A tile or a notification leads somewhere first.
        if (!lost || wanted != null) return@LaunchedEffect
        guard.heard()
        prompt = Prompt.LOST
    }

    BackHandler(prompt != null || screen != Screen.STUDIO || tray != Tray.STRIP || bare) {
        when {
            prompt != null -> prompt = null
            screen == Screen.LIBRARY && picking -> picking = false
            screen == Screen.LIBRARY -> leaveLibrary()
            screen == Screen.SETTINGS -> if (!settingsPlace.back()) screen = Screen.STUDIO
            bare -> bare = false
            else -> tray = Tray.STRIP
        }
    }

    val trimming = tray == Tray.ADJUST && selected?.kind == Kind.VIDEO
    DisposableEffect(trimming) {
        onTrimming(trimming)
        onDispose { onTrimming(false) }
    }

    val shared by sharedLook.common.collectAsStateWithLifecycle()
    val style = shared?.style ?: library.settings.look
    val pictureColor by produceState<Int?>(null, style, selected?.id, screen == Screen.SETTINGS) {
        // The settings show what each style would do.
        value = if ((style == LookStyle.WALLPAPER || screen == Screen.SETTINGS) && selected != null && selected.kind != Kind.SCENE) withContext(Dispatchers.IO) { mainColorOf(store, selected) } else null
    }
    // The colour of a scene is known at once: no flash of another one when the app opens.
    val mainColor = if (selected?.kind == Kind.SCENE) selected.adjustments.palette.a else pictureColor
    val lookColor = shared?.color ?: mainColor
    val look = remember(style, lookColor) { Look.of(style, lookColor) }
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
                    onLibrary = { screen = Screen.LIBRARY; shownList = Library.ALL; picking = false; listsFromSettings = false },
                    onSettings = { openSettings(null) },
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
                                        PillButton(stringResource(R.string.adjust), glyph = R.drawable.ic_adjust) {
                                            startOnSound = false
                                            tray = Tray.ADJUST
                                        }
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
                                AdjustPanel(store, selected, { change -> store.adjust(selected.id, change) }, onDone = { tray = Tray.STRIP }, startOnSound = startOnSound)
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(screen == Screen.LIBRARY, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            LibraryPage(
                store, library, selected?.id, shownList, picking, backdrop,
                onShowList = { shownList = it },
                onPicking = { picking = it },
                onNewList = {
                    listForSelected = false
                    prompt = Prompt.NEW_LIST
                },
                onListActions = { prompt = Prompt.LIST_ACTIONS },
                onSelect = {
                    selectedId = it
                    screen = Screen.STUDIO
                },
                onBack = { if (picking) picking = false else leaveLibrary() },
            )
        }
        AnimatedVisibility(screen == Screen.SETTINGS, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            SettingsPage(settingsPlace, { stateOf(it, library, addedTiles, updates, shared != null) }, onBack = { screen = Screen.STUDIO }) { topic ->
                when (topic) {
                    Topic.BATTERY -> BatteryTopic(library.settings, store::changeSettings)
                    Topic.ROTATION -> RotationTopic(
                        library, onRotation = { list -> store.change { it.copy(rotation = list) } }, onLists = { openLists(fromSettings = true) }, store::changeSettings,
                    )
                    Topic.LOCK -> LockTopic(mainColor) { if (!SystemWallpaper.askToSet(context)) say(resources.getString(R.string.no_live_wallpaper)) }
                    Topic.LOOK -> if (shared != null) SharedLookTopic(library.settings.look) else LookTopic(style, mainColor) { chosen -> store.changeSettings { it.copy(look = chosen) } }
                    Topic.TILES -> TilesTopic(
                        library.settings, addedTiles,
                        onTile = {
                            tileSlot = it
                            prompt = Prompt.TILE
                        },
                        onAddTile = ::addTile,
                    )
                    Topic.UPDATES -> UpdatesTopic(updates)
                    Topic.BACKUP -> BackupTopic(backups, ::say)
                    Topic.ABOUT -> AboutTopic(library)
                }
            }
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
                Prompt.LOST -> {
                    SheetTitle(stringResource(R.string.lost_title))
                    Explanation(stringResource(R.string.lost_explanation), Modifier.padding(top = 6.dp, bottom = 14.dp))
                    PillButton(stringResource(R.string.lost_back), Modifier.fillMaxWidth(), main = true) {
                        prompt = null
                        if (!SystemWallpaper.askToSet(context)) say(resources.getString(R.string.no_live_wallpaper))
                    }
                }
                Prompt.ACTIONS -> if (selected != null) {
                    SheetTitle(titleOf(selected))
                    Gap(8.dp)
                    ListLine(R.drawable.ic_heart, stringResource(if (selected.favorite) R.string.favorite_remove else R.string.favorite_add)) {
                        store.change { it.withMembership(Library.FAVORITES, selected.id, !selected.favorite) }
                        prompt = null
                    }
                    HorizontalDivider(color = look.rule)
                    ListLine(R.drawable.ic_list, stringResource(R.string.lists)) { prompt = Prompt.LISTS }
                    if (selected.kind != Kind.SCENE) {
                        HorizontalDivider(color = look.rule)
                        ListLine(R.drawable.ic_rename, stringResource(R.string.rename)) { prompt = Prompt.RENAME }
                        HorizontalDivider(color = look.rule)
                        ListLine(R.drawable.ic_delete, stringResource(R.string.delete)) { prompt = Prompt.DELETE }
                    }
                }
                Prompt.LISTS -> if (selected != null) {
                    SheetTitle(stringResource(R.string.lists))
                    Explanation(stringResource(R.string.lists_hint), Modifier.padding(top = 6.dp, bottom = 8.dp))
                    library.playlists.forEach { list ->
                        val inside = selected.id in list.wallpaperIds
                        ListLine(R.drawable.ic_list, list.name, end = { if (inside) Glyph(R.drawable.ic_check, stringResource(R.string.tile_added)) }) {
                            store.change { it.withMembership(list.id, selected.id, !inside) }
                        }
                        HorizontalDivider(color = look.rule)
                    }
                    ListLine(R.drawable.ic_add, stringResource(R.string.list_new)) {
                        listForSelected = true
                        prompt = Prompt.NEW_LIST
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        PillButton(stringResource(R.string.done), Modifier.weight(1f), main = true) { prompt = null }
                    }
                }
                Prompt.NEW_LIST -> NameSheet(
                    stringResource(R.string.list_new), stringResource(R.string.list_default_name, library.playlists.size + 1),
                    stringResource(R.string.list_name), stringResource(R.string.list_create), onDismiss = { prompt = null },
                ) { name ->
                    if (listForSelected) {
                        store.createPlaylist(name, listOfNotNull(selected?.id))
                        prompt = Prompt.LISTS
                    } else {
                        shownList = store.createPlaylist(name)
                        picking = true
                        prompt = null
                    }
                }
                Prompt.LIST_ACTIONS -> library.playlist(shownList)?.let { list ->
                    SheetTitle(list.name)
                    Gap(8.dp)
                    ListLine(R.drawable.ic_rename, stringResource(R.string.rename)) { prompt = Prompt.RENAME_LIST }
                    HorizontalDivider(color = look.rule)
                    ListLine(R.drawable.ic_delete, stringResource(R.string.delete)) { prompt = Prompt.DELETE_LIST }
                }
                Prompt.RENAME_LIST -> library.playlist(shownList)?.let { list ->
                    RenameSheet(list.name, onDismiss = { prompt = null }) { name ->
                        store.change { all -> all.withPlaylist(list.id) { it.copy(name = name) } }
                        prompt = null
                    }
                }
                Prompt.DELETE_LIST -> library.playlist(shownList)?.let { list ->
                    DeleteSheet(list.name, stringResource(R.string.list_delete_explanation), onDismiss = { prompt = null }) {
                        prompt = null
                        shownList = Library.ALL
                        store.change { it.withoutPlaylist(list.id) }
                    }
                }
                Prompt.TILE -> TileSheet(
                    tileSlot, library.settings.tile(tileSlot), tileSlot in addedTiles,
                    onChange = { tile -> store.changeSettings { it.withTile(tileSlot, tile) } },
                    onAdd = { addTile(tileSlot) },
                    onDone = { prompt = null },
                )
                Prompt.RENAME -> if (selected != null) {
                    RenameSheet(titleOf(selected), onDismiss = { prompt = null }) {
                        store.rename(selected.id, it)
                        prompt = null
                    }
                }
                Prompt.DELETE -> if (selected != null) {
                    DeleteSheet(titleOf(selected), stringResource(R.string.delete_explanation), onDismiss = { prompt = null }) {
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
        if (selected != null) {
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
fun SheetTitle(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.heading)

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
private fun RenameSheet(name: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) =
    NameSheet(stringResource(R.string.rename), name, stringResource(R.string.name_label), stringResource(R.string.save), onDismiss, onConfirm)

@Composable
private fun NameSheet(title: String, name: String, hint: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    SheetTitle(title)
    Gap(16.dp)
    Field(text, { text = it }, hint)
    SheetButtons(confirm, text.isNotBlank(), null, onDismiss) { onConfirm(text.trim()) }
}

@Composable
private fun DeleteSheet(name: String, explanation: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SheetTitle(stringResource(R.string.delete_question, name))
    Explanation(explanation, Modifier.padding(top = 10.dp))
    SheetButtons(stringResource(R.string.delete), true, Color(0xFFC93A36), onDismiss, onConfirm)
}
