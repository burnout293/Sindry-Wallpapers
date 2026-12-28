package io.github.burnout293.wallpapers

import android.content.Context
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.link.Hub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The look that Sindry Core gives to all the apps. Null while this one keeps its own. */
class SharedLook(private val context: Context, private val scope: CoroutineScope) {
    /** [color]: to use in the place of the one of the wallpaper. */
    data class Common(val style: LookStyle, val color: Int?)

    private val _common = MutableStateFlow(Hub.looked(context).known())
    val common: StateFlow<Common?> = _common.asStateFlow()

    private var watching = false

    /** One question at a time: the last answer is the one that stays. */
    private val asking = Mutex()

    /** To call on the main thread, when the app starts and each time it is shown. */
    fun ask() {
        // The wallpaper keeps the app running for weeks: Core may have arrived since.
        if (!watching && context.packageManager.resolveContentProvider(Hub.AUTHORITY, 0) != null) {
            watching = true
            Hub.watch(context, ::ask)
        }
        scope.launch(Dispatchers.IO) { asking.withLock { _common.value = Hub.look(context).known() } }
    }

    /** A style that this version does not know leaves the app with its own. */
    private fun Hub.Common?.known() = this?.let { all -> LookStyle.entries.find { it.name == all.style }?.let { Common(it, all.color) } }
}
