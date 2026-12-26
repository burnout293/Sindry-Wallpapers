package io.github.burnout293.wallpapers

import android.app.Application
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.tiles.TileSlots
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WallpapersApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var store: LibraryStore
        private set
    lateinit var importer: Importer
        private set
    lateinit var tileSlots: TileSlots
        private set

    override fun onCreate() {
        super.onCreate()
        store = LibraryStore(this, scope)
        importer = Importer(this, store, scope)
        tileSlots = TileSlots(this)
        scope.launch { store.library.map { it.settings.tiles }.distinctUntilChanged().collect(tileSlots::follow) }
    }
}
