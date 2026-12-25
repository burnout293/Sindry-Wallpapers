package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.KeyFrames
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.MediaSniffer
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.TrimStart
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.Battery
import io.github.burnout293.wallpapers.engine.DoubleTapDetector
import io.github.burnout293.wallpapers.engine.Pace
import io.github.burnout293.wallpapers.engine.paceFor
import io.github.burnout293.wallpapers.ui.formatTime
import io.github.burnout293.wallpapers.ui.trimmed
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceTest {
    private val freeze = Settings(lowBatteryAction = LowBatteryAction.FREEZE, lowBatteryPercent = 15, maxFps = 30)

    @Test fun `runs normally on a good battery`() = assertEquals(Pace(true, 30), paceFor(freeze, Battery(16)))

    @Test fun `freezes at the threshold`() = assertFalse(paceFor(freeze, Battery(15)).moving)

    @Test fun `a charging phone is never low`() = assertTrue(paceFor(freeze, Battery(3, charging = true)).moving)

    @Test fun `power saver counts as low at any level`() = assertFalse(paceFor(freeze, Battery(90, saver = true)).moving)

    @Test fun `slowing down never speeds up`() {
        val slow = freeze.copy(lowBatteryAction = LowBatteryAction.SLOW)
        assertEquals(Pace(true, 15), paceFor(slow.copy(maxFps = 60), Battery(5)))
        assertEquals(Pace(true, 15), paceFor(slow.copy(maxFps = 15), Battery(5)))
    }

    @Test fun `ignoring changes nothing`() =
        assertEquals(Pace(true, 30), paceFor(freeze.copy(lowBatteryAction = LowBatteryAction.IGNORE), Battery(1, saver = true)))
}

class DoubleTapTest {
    private var count = 0
    private val detector = DoubleTapDetector(20f) { count++ }

    private fun touch(time: Long, x: Float = 100f, y: Float = 100f, held: Long = 50) {
        detector.onTouchDown(time, x, y)
        detector.onTouchUp(time + held, x, y)
    }

    @Test fun `two quick taps`() {
        touch(1000); touch(1200)
        assertEquals(1, count)
    }

    @Test fun `three taps make one double tap`() {
        touch(1000); touch(1200); touch(1400)
        assertEquals(1, count)
    }

    @Test fun `slow, distant or long presses do not count`() {
        touch(1000); touch(1600)
        touch(5000); touch(5200, x = 600f)
        touch(9000, held = 500); touch(9600, held = 500)
        assertEquals(0, count)
    }

    @Test fun `a swipe is not a tap`() {
        repeat(2) {
            detector.onTouchDown(1000L + it * 200, 100f, 100f)
            detector.onTouchUp(1050L + it * 200, 300f, 100f)
        }
        assertEquals(0, count)
    }

    @Test fun `a launcher that announces taps is not counted twice`() {
        // Each tap arrives as a touch, then as a launcher tap.
        touch(1000); detector.onLauncherTap(1055, 100f, 100f)
        assertEquals("a single tap", 0, count)
        touch(1200); detector.onLauncherTap(1255, 100f, 100f)
        assertEquals(1, count)
    }

    @Test fun `once the launcher announces taps, touches on icons are ignored`() {
        detector.onLauncherTap(1000, 100f, 100f)
        touch(5000); touch(5200)
        assertEquals(0, count)
    }
}

class MediaSnifferTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
    private fun text(value: String) = value.toByteArray(Charsets.ISO_8859_1)

    @Test fun `common formats`() {
        assertEquals(Kind.GIF, MediaSniffer.sniff(text("GIF89a......"))?.kind)
        assertEquals("jpg", MediaSniffer.sniff(bytes(0xFF, 0xD8, 0xFF, 0xE0))?.extension)
        assertEquals("png", MediaSniffer.sniff(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D))?.extension)
        assertEquals("webp", MediaSniffer.sniff(text("RIFF....WEBPVP8 "))?.extension)
        assertEquals(Kind.VIDEO, MediaSniffer.sniff(text("RIFF....AVI LIST"))?.kind)
        assertEquals("mkv", MediaSniffer.sniff(bytes(0x1A, 0x45, 0xDF, 0xA3))?.extension)
    }

    @Test fun `mp4 and heic share a container but not a kind`() {
        assertEquals(Kind.VIDEO, MediaSniffer.sniff(text("\u0000\u0000\u0000\u0020ftypisom"))?.kind)
        assertEquals(Kind.VIDEO, MediaSniffer.sniff(text("\u0000\u0000\u0000\u0014ftypqt  "))?.kind)
        assertEquals("heic", MediaSniffer.sniff(text("\u0000\u0000\u0000\u0018ftypheic"))?.extension)
        assertEquals("avif", MediaSniffer.sniff(text("\u0000\u0000\u0000\u0018ftypavif"))?.extension)
    }

    @Test fun `other files are refused`() {
        assertNull(MediaSniffer.sniff(text("%PDF-1.7 whatever")))
        assertNull(MediaSniffer.sniff(ByteArray(0)))
        assertTrue(MediaSniffer.looksLikeWebPage(text("\n  <!DOCTYPE html><html>")))
        assertFalse(MediaSniffer.looksLikeWebPage(text("GIF89a")))
    }
}

class LibraryTest {
    private fun video(id: String) = Wallpaper(id, Kind.VIDEO, id, "$id.mp4")
    private val library = Library(listOf(video("a"), video("b"))).repaired { true }

    @Test fun `scenes are always there, once`() {
        assertEquals(listOf("a", "b", Library.RAIN, Library.AURORA), library.wallpapers.map { it.id })
        assertEquals(library, library.repaired { true })
    }

    @Test fun `an import whose file is gone disappears`() =
        assertEquals(listOf("b", Library.RAIN, Library.AURORA), library.repaired { it == "b.mp4" }.wallpapers.map { it.id })

    @Test fun `next goes round`() {
        var current = library.copy(activeId = "a")
        val seen = List(5) { current.active!!.id.also { current = current.withNextActive() } }
        assertEquals(listOf("a", "b", Library.RAIN, Library.AURORA, "a"), seen)
    }

    @Test fun `deleting the active wallpaper moves on to the next one`() {
        assertEquals("b", library.copy(activeId = "a").without("a").activeId)
        assertEquals("a", library.copy(activeId = "a").without("b").activeId)
    }

    @Test fun `survives being written and read, and unknown fields`() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        assertEquals(library, json.decodeFromString<Library>(json.encodeToString(Library.serializer(), library)))
        val future = """{"wallpapers":[{"id":"x","kind":"VIDEO","hologram":true}],"settings":{"doubleTap":"DANCE"}}"""
        assertEquals("x", json.decodeFromString<Library>(future).wallpapers.single().id)
    }
}

class LinksAndTimeTest {
    @Test fun `links are cleaned up`() {
        assertEquals("https://exemple.fr/a.mp4", Importer.parseLink("  http://exemple.fr/a.mp4 ").toString())
        assertEquals("https://exemple.fr/a.mp4", Importer.parseLink("exemple.fr/a.mp4").toString())
        assertEquals("https://exemple.fr/ma%20video.mp4", Importer.parseLink("https://exemple.fr/ma video.mp4").toString())
        for (bad in listOf("", "bonjour", "file:///data/secret", "ftp://exemple.fr/a.mp4", "https://")) {
            assertNull(bad, Importer.parseLink(bad))
        }
    }

    @Test fun `the name comes from the link`() {
        assertEquals("ma video.mp4", Importer.nameFromLink(Importer.parseLink("https://exemple.fr/d/ma%20video.mp4?x=1")!!))
        assertEquals("exemple.fr", Importer.nameFromLink(Importer.parseLink("https://exemple.fr/")!!))
    }

    @Test fun `times read like a clock`() {
        assertEquals("0:07", formatTime(6_600))
        assertEquals("2:05", formatTime(125_000))
        assertEquals("1:00:00", formatTime(3_600_000))
    }

    @Test fun `an extract starts on a key frame when one is close`() {
        assertEquals(TrimStart(4_000, true), KeyFrames.choose(4_132, 4_000_000))
        assertEquals("rounded up, not to miss it", TrimStart(4_034, true), KeyFrames.choose(4_132, 4_033_333))
        assertEquals("too far", TrimStart(3_000, false), KeyFrames.choose(3_000, 0))
        assertEquals("none at all", TrimStart(100, false), KeyFrames.choose(100, -1_000_000))
    }

    @Test fun `an extract keeps a minimum length and an open end`() {
        assertEquals(2_000L to 0L, trimmed(2_000, 10_000, 10_000))
        assertEquals(4_500L to 5_000L, trimmed(9_000, 5_000, 10_000))
        assertEquals(0L to 500L, trimmed(0, 0, 10_000))
    }
}
