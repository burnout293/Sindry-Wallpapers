package io.github.burnout293.wallpapers.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** The two requests made to GitHub. They say the name of the app and nothing about the phone or its user. */
internal class Github(private val agent: String, private val open: (String) -> HttpURLConnection) {
    class Refused(val code: Int) : IOException("HTTP $code")

    fun latest(repository: String): String = get("https://api.github.com/repos/$repository/releases/latest", "application/vnd.github+json") { stream ->
        val all = ByteArrayOutputStream()
        copy(stream, MOST_TEXT) { bytes, count -> all.write(bytes, 0, count) }
        all.toString("UTF-8")
    }

    /** Writes the file, never more than its announced size. [onPart] can throw to stop. */
    fun download(release: Release, into: File, onPart: (Long) -> Unit) = get(release.address, "application/octet-stream") { stream ->
        into.outputStream().use { out ->
            var done = 0L
            copy(stream, release.size) { bytes, count ->
                out.write(bytes, 0, count)
                done += count
                onPart(done)
            }
        }
    }

    private fun <T> get(address: String, accept: String, read: (InputStream) -> T): T {
        var url = address
        repeat(6) {
            if (!url.startsWith("https://")) throw IOException("Not encrypted")
            val connection = open(url)
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", agent)
                connection.setRequestProperty("Accept", accept)
                val code = connection.responseCode
                if (code in 300..399) {
                    url = URL(URL(url), connection.getHeaderField("Location") ?: throw Refused(code)).toString()
                    return@repeat
                }
                if (code != 200) throw Refused(code)
                return connection.inputStream.use { read(Whole(it, connection.getHeaderField("Content-Length")?.toLongOrNull())) }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirections")
    }

    private fun copy(stream: InputStream, most: Long, write: (ByteArray, Int) -> Unit) {
        val part = ByteArray(32 * 1024)
        var all = 0L
        while (true) {
            val count = stream.read(part)
            if (count < 0) return
            all += count
            if (all > most) throw TooLong()
            write(part, count)
        }
    }

    /** A connection cut in the middle can look like the end of the file: it must not pass for a wrong file. */
    private class Whole(stream: InputStream, private val promised: Long?) : FilterInputStream(stream) {
        private var got = 0L

        override fun read(bytes: ByteArray, from: Int, most: Int): Int {
            val count = super.read(bytes, from, most)
            if (count > 0) got += count
            if (count < 0 && promised != null && got < promised) throw IOException("Cut")
            return count
        }
    }

    class TooLong : IOException("Longer than announced")

    private companion object {
        const val MOST_TEXT = 1024L * 1024
    }
}
