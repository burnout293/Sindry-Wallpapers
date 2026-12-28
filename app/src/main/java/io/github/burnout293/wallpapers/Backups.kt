package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.data.Backup
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.update.UpdateMode
import io.github.burnout293.wallpapers.update.Updates

/** The backup of the settings, the same whether the user or Sindry Core asks for it. */
class Backups(private val store: LibraryStore, private val updates: Updates) {
    fun export(): String = updates.state.value.let { Backup.of(store.library.value, it.mode.name, it.mobile).write() }

    /** How many wallpapers it speaks of that are not on this phone. */
    fun missing(backup: Backup) = backup.missing(store.library.value)

    fun restore(backup: Backup) {
        store.change(backup::over)
        // A choice this version does not know leaves the one in place.
        UpdateMode.entries.find { it.name == backup.updates }?.let {
            updates.choose(it)
            updates.useMobile(backup.mobile)
        }
    }

    /** False, and nothing changed, when [text] is not a backup of this app. */
    fun restore(text: String): Boolean {
        restore(Backup.read(text) ?: return false)
        return true
    }
}
