package io.github.burnout293.wallpapers

import android.app.Application
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.LibraryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class WallpapersApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var store: LibraryStore
        private set
    lateinit var importer: Importer
        private set

    override fun onCreate() {
        super.onCreate()
        store = LibraryStore(this, scope)
        importer = Importer(this, store, scope)
    }
}
