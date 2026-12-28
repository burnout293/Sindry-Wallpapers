package io.github.burnout293.wallpapers.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.burnout293.wallpapers.R
import java.text.Normalizer

/** The pages of the settings, in their order. [common]: the same in all the Sindry apps. */
enum class Topic(@param:StringRes val title: Int, @param:DrawableRes val glyph: Int, val common: Boolean = true) {
    BATTERY(R.string.topic_battery, R.drawable.ic_battery, common = false),
    ROTATION(R.string.topic_rotation, R.drawable.ic_stack, common = false),
    LOCK(R.string.lock_title, R.drawable.ic_lock, common = false),
    LOOK(R.string.look, R.drawable.ic_palette),
    TILES(R.string.tiles_title, R.drawable.ic_tiles),
    UPDATES(R.string.updates_title, R.drawable.ic_refresh),
    BACKUP(R.string.backup_title, R.drawable.ic_backup),
    ABOUT(R.string.about_title, R.drawable.ic_info),
}

/** A place the search can lead to: a title in a page, the names of the settings under it, then other [words] for them. */
private class Spot(val topic: Topic, val part: Int, val names: List<Int> = emptyList(), val words: Int)

private val SPOTS = listOf(
    Spot(
        Topic.BATTERY, R.string.battery_title,
        listOf(R.string.battery_freeze, R.string.battery_slow, R.string.battery_ignore, R.string.battery_threshold), R.string.find_battery,
    ),
    Spot(Topic.BATTERY, R.string.fps_title, words = R.string.find_fps),
    Spot(Topic.ROTATION, R.string.rotation_title, listOf(R.string.rotation_manage), R.string.find_rotation),
    Spot(
        Topic.ROTATION, R.string.double_tap_title,
        listOf(R.string.double_tap_next, R.string.double_tap_pause, R.string.double_tap_nothing), R.string.find_double_tap,
    ),
    Spot(Topic.LOCK, R.string.lock_title, listOf(R.string.lock_set), R.string.find_lock),
    Spot(Topic.LOCK, R.string.lock_help, words = R.string.find_lock_help),
    Spot(Topic.LOOK, R.string.look, listOf(R.string.style_glass, R.string.style_ink, R.string.style_wallpaper), R.string.find_look),
    Spot(Topic.TILES, R.string.tiles_title, words = R.string.find_tiles),
    Spot(Topic.TILES, R.string.tiles_use, words = R.string.tiles_use_long),
    Spot(
        Topic.UPDATES, R.string.updates_title,
        listOf(R.string.updates_auto, R.string.updates_tell, R.string.updates_off, R.string.updates_mobile), R.string.find_updates,
    ),
    Spot(Topic.UPDATES, R.string.updates_installed, listOf(R.string.updates_check), R.string.find_version),
    Spot(Topic.UPDATES, R.string.updates_news, words = R.string.find_news),
    Spot(Topic.BACKUP, R.string.backup_title, listOf(R.string.backup_export, R.string.backup_restore), R.string.find_backup),
    Spot(Topic.BACKUP, R.string.backup_inside, words = R.string.find_backup_inside),
    Spot(Topic.ABOUT, R.string.about_title, listOf(R.string.about_page), R.string.find_about),
    Spot(Topic.ABOUT, R.string.about_private_title, words = R.string.find_private),
    Spot(Topic.ABOUT, R.string.about_licences_title, words = R.string.find_licences),
)

/** What the search shows: [name], under the title [part] of [topic]. All are texts of the app. */
data class Found(val topic: Topic, @param:StringRes val part: Int, @param:StringRes val name: Int)

/** Without accents, capitals nor hyphens: "wifi" finds "Wi-Fi". */
private fun flat(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
    .replace('’', '\'').replace('\u00A0', ' ').replace(Regex("(\\w)-(?=\\w)"), "$1")

/** Pages first, then the titles inside them, the settings, and last the other words. [say] reads a text of the app. */
fun find(asked: String, say: (Int) -> String): List<Found> {
    val key = flat(asked.trim())
    if (key.isEmpty()) return Topic.entries.map { Found(it, it.title, it.title) }

    /** Lower is better; null when it is not there. The start of a word counts more than its middle. */
    fun rank(weight: Int, text: Int): Int? {
        val flat = flat(say(text))
        val at = flat.indexOf(key)
        return if (at < 0) null else if (at == 0 || !flat[at - 1].isLetterOrDigit()) weight else weight + 1
    }

    val all = mutableListOf<Pair<Int, Found>>()
    Topic.entries.forEach { topic -> rank(0, topic.title)?.let { all += it to Found(topic, topic.title, topic.title) } }
    SPOTS.forEach { spot ->
        rank(2, spot.part)?.let { all += it to Found(spot.topic, spot.part, spot.part) }
        val names = spot.names.mapNotNull { name -> rank(4, name)?.let { it to Found(spot.topic, spot.part, name) } }
        all += names
        if (names.isEmpty()) rank(8, spot.words)?.let { all += it to Found(spot.topic, spot.part, spot.part) }
    }
    return all.sortedBy { it.first }.map { it.second }.distinctBy { it.topic to it.name }
}
