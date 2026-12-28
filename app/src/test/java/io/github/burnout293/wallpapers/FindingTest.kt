package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.tiles.Route
import io.github.burnout293.wallpapers.tiles.home
import io.github.burnout293.wallpapers.ui.SettingsPlace
import io.github.burnout293.wallpapers.ui.Topic
import io.github.burnout293.wallpapers.ui.find
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class FindingTest {
    /** The real texts of the app, by their number. */
    private val texts: Map<Int, String> = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/strings.xml"))
        .getElementsByTagName("string").let { all -> (0 until all.length).map { all.item(it) as Element } }
        .associate { R.string::class.java.getField(it.getAttribute("name")).getInt(null) to it.textContent }

    private fun search(asked: String) = find(asked, texts::getValue)

    @Test fun `nothing asked shows every page, in order`() = assertEquals(Topic.entries.toList(), search("  ").map { it.topic })

    @Test fun `accents, capitals and hyphens do not matter`() {
        assertEquals(search("Mises à jour"), search("MISES A JOUR"))
        assertEquals(search("wi-fi"), search("wifi"))
        assertTrue(search("wifi").isNotEmpty())
        assertEquals(R.string.battery_slow, search("ralentir").first().name)
    }

    @Test fun `a page comes before what it holds`() {
        assertEquals(R.string.look, search("apparence").first().name)
        val battery = search("batterie")
        assertEquals(listOf(R.string.topic_battery, R.string.battery_title), battery.take(2).map { it.name })
    }

    @Test fun `each setting is found where it is`() {
        val places = mapOf(
            "seuil" to R.string.battery_title, "30" to R.string.fps_title, "favoris" to R.string.rotation_title, "double appui" to R.string.double_tap_title,
            "encre" to R.string.look, "volet" to R.string.tiles_title, "donnees mobiles" to R.string.updates_title, "verifier" to R.string.updates_installed,
            "archivo" to R.string.about_licences_title, "samsung" to R.string.lock_help, "exporter" to R.string.backup_title,
        )
        places.forEach { (asked, part) -> assertTrue(asked, search(asked).any { it.part == part }) }
        assertTrue(search("zzz").isEmpty())
    }

    @Test fun `back closes the search, then the page, then the settings`() {
        val place = SettingsPlace()
        place.open(Topic.LOOK)
        place.search()
        assertTrue(place.back())
        assertEquals(Topic.LOOK, place.topic)
        assertTrue(place.back())
        assertEquals(null, place.topic)
        assertFalse(place.back())
    }

    @Test fun `a long press on a tile leads to its page`() {
        assertEquals(Route.BATTERY, TileAction.ECO.home)
        assertEquals(Route.BATTERY, TileAction.MOTION.home)
        assertEquals(Route.TILES, TileAction.NONE.home)
        assertEquals(Route.SOUND, TileAction.SOUND.home)
        assertEquals(Route.LISTS, TileAction.NEXT.home)
    }
}
