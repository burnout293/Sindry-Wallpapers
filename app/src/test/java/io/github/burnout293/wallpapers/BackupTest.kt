package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.data.Backup
import io.github.burnout293.wallpapers.data.DoubleTap
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.Playlist
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.data.TileConfig
import io.github.burnout293.wallpapers.data.TileIcon
import io.github.burnout293.wallpapers.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    private val settings = Settings(
        LowBatteryAction.SLOW, 25, 15, DoubleTap.PAUSE, LookStyle.INK, 60,
        listOf(TileConfig(TileAction.RANDOM, "Hasard", TileIcon.MOON), TileConfig(TileAction.ECO), TileConfig(), TileConfig(TileAction.MOTION)),
    )
    private val full = Library(
        listOf(Wallpaper("a", Kind.VIDEO, "Titre secret", "secret.mp4", favorite = true), Wallpaper("b", Kind.IMAGE, file = "b.jpg", favorite = true)),
        "b", settings, listOf(Playlist("p", "Soir", listOf("b", "a")), Playlist("q", "Vide")), "p",
    ).repaired { true }

    private fun Library.saved() = Backup.of(this, "AUTO", true).write()

    private fun read(text: String) = Backup.read(text)!!

    @Test fun `everything comes back on the same phone`() {
        val changed = full.copy(wallpapers = full.wallpapers.map { it.copy(favorite = !it.favorite) }, settings = Settings(), playlists = emptyList(), rotation = Library.ALL)
        val backup = read(full.saved())
        assertEquals(full, backup.over(changed))
        assertEquals("AUTO" to true, backup.updates to backup.mobile)
        assertEquals(0, backup.missing(full))
    }

    @Test fun `no file and no title is written`() = assertFalse(full.saved().contains("secret"))

    @Test fun `what is not on this phone is left out`() {
        val other = Library(listOf(Wallpaper("b", Kind.IMAGE, file = "b.jpg")), "b").repaired { true }
        val backup = read(full.saved())
        val after = backup.over(other)
        assertEquals(1, backup.missing(other))
        assertEquals(other.wallpapers.map { it.id }, after.wallpapers.map { it.id })
        assertEquals(listOf("b"), after.members(Library.FAVORITES).map { it.id })
        assertEquals(listOf(listOf("b"), emptyList()), after.playlists.map { it.wallpaperIds })
        assertEquals("p", after.rotation)
        assertEquals(settings, after.settings)
    }

    @Test fun `the wallpaper in place stays`() {
        assertEquals("a", read(full.saved()).over(full.copy(activeId = "a")).activeId)
        // Without a choice, the first one is shown.
        assertEquals("a", read(full.saved()).over(full.copy(activeId = null)).active?.id)
    }

    @Test fun `anything else is refused`() {
        val good = full.saved()
        listOf(
            "", "{}", "[]", "texte", "null", "{\"settings\":{}}", "{\"format\":\"autre\",\"version\":1,\"settings\":{}}", good.dropLast(5),
            good.replace("\"version\":1", "\"version\":2"), "{\"format\":\"sindry-wallpapers\",\"version\":1}", good.replace("\"maxFps\":15", "\"maxFps\":\"x\""),
        ).forEach { assertNull(it, Backup.read(it)) }
    }

    @Test fun `only what the settings can show is taken`() {
        val text = """{"format":"sindry-wallpapers","version":1,"new":1,"rotation":"gone","settings":{"lowBatteryPercent":900,"maxFps":0,"usualFps":7,
            "look":"NEON","tiles":[{"action":"DANCE","name":"${"x".repeat(80)}"}]},"playlists":[{"id":"all","name":"Piège"},{"id":"p","name":"Un"},{"id":"p","name":"Deux"}]}"""
        val after = read(text).over(full)
        assertEquals(Settings(lowBatteryPercent = 50, tiles = listOf(TileConfig(name = "x".repeat(24)), TileConfig(), TileConfig(), TileConfig())), after.settings)
        assertEquals(listOf("Un"), after.playlists.map { it.name })
        assertEquals(Library.ALL, after.rotation)
        (5..50 step 5).forEach { assertEquals(it, read(full.copy(settings = Settings(lowBatteryPercent = it)).saved()).over(full).settings.lowBatteryPercent) }
    }
}
