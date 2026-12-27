package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.update.Github
import io.github.burnout293.wallpapers.update.Release
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The requests made to GitHub, without any network. */
class UpdateNetworkTest {
    private class Answer(val code: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap())

    private class Fake(address: String, private val answer: Answer, private val said: MutableMap<String, String>) : HttpURLConnection(URL(address)) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = answer.code
        override fun getInputStream() = answer.body.inputStream()
        override fun getHeaderField(name: String?) = answer.headers[name]
        override fun setRequestProperty(key: String, value: String) {
            said[key] = value
        }
    }

    private val asked = mutableListOf<String>()
    private val said = mutableMapOf<String, String>()
    private val bytes = ByteArray(100_000) { (it % 251).toByte() }

    private fun github(answers: Map<String, Answer>) = Github("SindryWallpapers") { address ->
        asked += address
        Fake(address, answers.getValue(address), said)
    }

    private fun release(size: Long = bytes.size.toLong()) = Release("0.5.0", "", FILE, size, null)

    private fun <T> withFile(test: (File) -> T): T {
        val file = File.createTempFile("update", ".apk")
        return try { test(file) } finally { file.delete() }
    }

    @Test fun `versions are compared by numbers`() {
        for ((a, b) in listOf("0.10.0" to "0.9.0", "1.0" to "0.9.9", "0.4.0.1" to "0.4.0")) assertTrue(a, Release.newer(a, b))
        for (a in listOf("0.4.0", "0.4", "0.3.9", "0.5.0-beta", "")) assertFalse(a, Release.newer(a, "0.4.0"))
    }

    @Test fun `asks the right repository and says nothing about the phone`() {
        val address = "https://api.github.com/repos/burnout293/Sindry-Wallpapers/releases/latest"
        assertEquals("{}", github(mapOf(address to Answer(200, "{}".encodeToByteArray()))).latest("burnout293/Sindry-Wallpapers"))
        assertEquals(listOf(address), asked)
        assertEquals(mapOf("User-Agent" to "SindryWallpapers", "Accept" to "application/vnd.github+json"), said)
    }

    @Test fun `follows GitHub to the place where the file is kept`() = withFile { file ->
        val parts = mutableListOf<Long>()
        github(mapOf(FILE to Answer(302, headers = mapOf("Location" to KEPT)), KEPT to Answer(200, bytes))).download(release(), file, parts::add)
        assertArrayEquals(bytes, file.readBytes())
        assertEquals(bytes.size.toLong(), parts.last())
    }

    @Test fun `never leaves https`() = withFile { file ->
        val github = github(mapOf(FILE to Answer(302, headers = mapOf("Location" to "http://example.org/a.apk"))))
        assertThrows(IOException::class.java) { github.download(release(), file) {} }
        assertEquals(listOf(FILE), asked)
    }

    @Test fun `stops when the file is longer than announced or cut`() = withFile { file ->
        assertThrows(Github.TooLong::class.java) { github(mapOf(FILE to Answer(200, bytes))).download(release(bytes.size - 1L), file) {} }
        val cut = Answer(200, bytes.copyOf(50_000), mapOf("Content-Length" to "100000"))
        assertThrows(IOException::class.java) { github(mapOf(FILE to cut)).download(release(), file) {} }
        assertEquals(404, assertThrows(Github.Refused::class.java) { github(mapOf(FILE to Answer(404))).download(release(), file) {} }.code)
    }

    private companion object {
        const val FILE = "https://github.com/burnout293/Sindry-Wallpapers/releases/download/v0.5.0/sindry-wallpapers-0.5.0.apk"
        const val KEPT = "https://objects.example.org/moved"
    }
}
