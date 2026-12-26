package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.Playlist
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.data.TileConfig
import io.github.burnout293.wallpapers.data.TileIcon
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.Battery
import io.github.burnout293.wallpapers.tiles.Route
import io.github.burnout293.wallpapers.tiles.Situation
import io.github.burnout293.wallpapers.tiles.Status
import io.github.burnout293.wallpapers.tiles.viewOf
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun video(id: String, audio: Boolean = false) = Wallpaper(id, Kind.VIDEO, id, "$id.mp4", hasAudio = audio)

private val library = Library(
    listOf(video("a", audio = true), video("b"), video("c"), video("d")), activeId = "a",
    playlists = listOf(Playlist("p", "Playlist 1", listOf("d", "b"))),
)
private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

class PlaylistTest {
    private fun walk(from: Library, step: (Library) -> Library) =
        generateSequence(from, step).drop(1).take(3).map { it.activeId }.toList()

    @Test fun `next follows the order of the playlist, even from outside`() {
        assertEquals(listOf("d", "b", "d"), walk(library.copy(rotation = "p"), Library::withNextActive))
        assertEquals(listOf("b", "d", "b"), walk(library.copy(rotation = "p"), Library::withPreviousActive))
        assertEquals(listOf("d", "c", "b"), walk(library, Library::withPreviousActive))
    }

    @Test fun `favorites are a list like any other`() {
        val marked = library.withMembership(Library.FAVORITES, "c", true).copy(rotation = Library.FAVORITES)
        assertEquals(listOf("c", "c", "c"), walk(marked, Library::withNextActive))
        assertTrue(marked.withMembership(Library.FAVORITES, "c", false).members(Library.FAVORITES).isEmpty())
    }

    @Test fun `an empty list, or one with only the wallpaper in place, moves nothing`() {
        val empty = library.copy(rotation = Library.FAVORITES)
        assertFalse(empty.canMoveOn)
        assertEquals("a", empty.withNextActive().activeId)
        assertEquals("a", empty.withRandomActive().activeId)
    }

    @Test fun `chance always changes the wallpaper, within the list`() {
        val inList = library.copy(rotation = "p", activeId = "d")
        repeat(20) { assertEquals("b", inList.withRandomActive().activeId) }
    }

    @Test fun `the next list skips empty ones and shows itself at once`() {
        val next = library.withNextList()
        assertEquals("p" to "d", next.rotation to next.activeId)
        assertEquals("already in the list", "b", library.copy(activeId = "b").withNextList().activeId)
        assertEquals(Library.ALL to "d", next.withNextList().let { it.rotation to it.activeId })
    }

    @Test fun `picking adds at the end, once`() {
        val picked = library.withMembership("p", "a", true).withMembership("p", "d", true)
        assertEquals(listOf("b", "a", "d"), picked.playlist("p")!!.wallpaperIds)
    }

    @Test fun `deleting leaves nothing behind`() {
        assertEquals(listOf("b"), library.without("d").playlist("p")!!.wallpaperIds)
        assertEquals("b", library.copy(rotation = "p").without("a").activeId)
        assertEquals(Library.ALL, library.copy(rotation = "p").withoutPlaylist("p").rotation)
        val repaired = library.copy(rotation = "gone").repaired { it != "d.mp4" }
        assertEquals(Library.ALL, repaired.rotation)
        assertEquals(listOf("b"), repaired.playlist("p")!!.wallpaperIds)
    }
}

class TileTest {
    private fun view(action: TileAction, all: Library = library, paused: Boolean = false, battery: Battery = Battery(), locked: Boolean = false) =
        viewOf(action, Situation(all, paused, battery, locked = locked))

    @Test fun `a library from 0_2 gets the usual tiles and keeps its settings`() {
        val old = json.decodeFromString<Library>("""{"wallpapers":[{"id":"a","kind":"VIDEO"}],"activeId":"a","settings":{"maxFps":60,"look":"INK"}}""")
        assertEquals(listOf(TileAction.NEXT, TileAction.ECO, TileAction.SOUND, TileAction.NONE), List(4) { old.settings.tile(it).action })
        assertEquals(60, old.settings.maxFps)
        assertEquals(Library.ALL, old.rotation)
    }

    @Test fun `a tile survives being written and read`() {
        val changed = library.copy(settings = Settings().withTile(3, TileConfig(TileAction.LIST, "Mes fonds", TileIcon.STAR)))
        assertEquals(changed, json.decodeFromString<Library>(json.encodeToString(Library.serializer(), changed)))
        assertEquals(4, changed.settings.tiles.size)
    }

    @Test fun `eco goes back to the usual setting, even when set in the app`() {
        val usual = Settings().withFps(60)
        assertEquals(15, usual.withEcoToggled().maxFps)
        assertEquals(60, usual.withEcoToggled().withEcoToggled().maxFps)
        assertEquals(60, usual.withFps(15).withEcoToggled().maxFps)
        assertEquals("15 was already the setting in 0.2", 30, Settings(maxFps = 15).withEcoToggled().maxFps)
    }

    @Test fun `sound comes back at the same volume, or at half`() {
        val loud = library.find("a")!!.let { it.copy(adjustments = it.adjustments.copy(volume = .8f)) }
        assertEquals(.8f, loud.withSoundToggled().withSoundToggled().adjustments.volume)
        assertEquals(.5f, library.find("a")!!.withSoundToggled().adjustments.volume)
    }

    @Test fun `sound tells when there is none`() {
        assertEquals(Status.OFF, view(TileAction.SOUND).status)
        assertEquals(Status.UNAVAILABLE, view(TileAction.SOUND, library.copy(activeId = "b")).status)
    }

    @Test fun `motion says why it is frozen`() {
        assertEquals(Status.ON, view(TileAction.MOTION).status)
        assertNull(view(TileAction.MOTION, paused = true).opens)
        assertEquals(Status.OFF, view(TileAction.MOTION, paused = true).status)
        assertEquals(Route.SETTINGS, view(TileAction.MOTION, battery = Battery(5)).opens)
    }

    @Test fun `a press that cannot act leads somewhere`() {
        for (action in TileAction.entries) {
            assertEquals(Route.SET_WALLPAPER, viewOf(action, Situation(library, inPlace = false)).opens)
        }
        assertEquals(Route.LISTS, view(TileAction.NEXT, library.copy(rotation = Library.FAVORITES)).opens)
        assertEquals(Route.LISTS, view(TileAction.LIST, library.copy(playlists = emptyList())).opens)
        assertNull(view(TileAction.NEXT).opens)
    }

    @Test fun `names stay hidden on a locked phone`() {
        assertNotNull(view(TileAction.NEXT).note)
        assertNull(view(TileAction.NEXT, locked = true).note)
        assertNull(view(TileAction.LIST, locked = true).note)
    }
}
