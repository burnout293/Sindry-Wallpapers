package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.link.AppLink

/** What Sindry Core can ask this app. */
class CoreLink : AppLink() {
    /** Android opens the provider before the application is ready, and Core may be the one that starts it. */
    private val app get() = (context!!.applicationContext as WallpapersApp).also { it.awaitReady() }

    override fun busy() = app.doing()

    override fun lines() = app.describe()

    override fun export() = app.backups.export()

    override fun restore(text: String) = app.backups.restore(text)
}
