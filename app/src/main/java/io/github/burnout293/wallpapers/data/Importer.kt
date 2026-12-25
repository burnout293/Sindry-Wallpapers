package io.github.burnout293.wallpapers.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import com.bumptech.glide.gifdecoder.GifDecoder
import io.github.burnout293.wallpapers.engine.openGif
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** An import under way. [progress] is null while the total size is unknown. */
data class ImportJob(val id: String, val name: String, val progress: Float?)

enum class ImportProblem { NOT_MEDIA, WEB_PAGE, UNREADABLE, NO_SPACE, NETWORK, REFUSED, BAD_LINK }

sealed interface ImportOutcome {
    data class Added(val id: String) : ImportOutcome
    data class Failed(val name: String, val problem: ImportProblem) : ImportOutcome
}

private class ImportException(val problem: ImportProblem, cause: Throwable? = null) : Exception(problem.name, cause)

/**
 * Copies media into the app's own folder. A copy costs storage, but the wallpaper then
 * survives the original being moved or deleted, and needs no access to the gallery.
 */
class Importer(
    private val context: Context,
    private val store: LibraryStore,
    private val scope: CoroutineScope,
) {
    private val running = HashMap<String, Job>()
    private val oneAtATime = Semaphore(1)

    private val _jobs = MutableStateFlow<List<ImportJob>>(emptyList())
    val jobs: StateFlow<List<ImportJob>> = _jobs.asStateFlow()

    private val _outcomes = Channel<ImportOutcome>(Channel.UNLIMITED)
    val outcomes: Flow<ImportOutcome> = _outcomes.receiveAsFlow()

    fun fromUris(uris: List<Uri>) = uris.forEach { uri ->
        val (name, size) = describe(uri)
        start(name, fromLink = false) { target, report ->
            val input = try {
                context.contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                throw ImportException(ImportProblem.UNREADABLE, e)
            } ?: throw ImportException(ImportProblem.UNREADABLE)
            input.use { copy(it, target, size, report) }
        }
    }

    /** Returns false when [link] is not a usable address; nothing is started then. */
    fun fromLink(link: String): Boolean {
        val url = parseLink(link) ?: return false
        start(nameFromLink(url), fromLink = true) { target, report -> download(url, target, report) }
        return true
    }

    fun cancel(id: String) {
        synchronized(running) { running.remove(id) }?.cancel()
        _jobs.update { all -> all.filterNot { it.id == id } }
    }

    private fun start(name: String, fromLink: Boolean, fetch: suspend (File, (Float?) -> Unit) -> Unit) {
        val id = UUID.randomUUID().toString()
        _jobs.update { it + ImportJob(id, name, null) }
        val job = scope.launch(Dispatchers.IO) {
            val temporary = store.mediaFile("$id.part")
            try {
                oneAtATime.withPermit {
                    fetch(temporary) { progress ->
                        _jobs.update { all -> all.map { if (it.id == id) it.copy(progress = progress) else it } }
                    }
                    store.add(inspect(id, name, temporary, fromLink))
                }
                _outcomes.trySend(ImportOutcome.Added(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ImportException) {
                Log.w(TAG, "Import refused: ${e.problem}", e.cause)
                _outcomes.trySend(ImportOutcome.Failed(name, e.problem))
            } catch (e: Exception) {
                Log.w(TAG, "Import failed", e)
                _outcomes.trySend(ImportOutcome.Failed(name, ImportProblem.UNREADABLE))
            } finally {
                temporary.delete()
                _jobs.update { all -> all.filterNot { it.id == id } }
                synchronized(running) { running.remove(id) }
            }
        }
        if (job.isActive) synchronized(running) { running[id] = job }
    }

    private suspend fun copy(input: InputStream, target: File, total: Long, report: (Float?) -> Unit) {
        if (total > store.freeBytes() - RESERVE_BYTES) throw ImportException(ImportProblem.NO_SPACE)
        val buffer = ByteArray(256 * 1024)
        var done = 0L
        var lastReport = 0L
        target.outputStream().use { output ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                done += count
                if (done - lastReport >= REPORT_EVERY_BYTES) {
                    lastReport = done
                    report(if (total > 0) (done / total.toFloat()).coerceAtMost(1f) else null)
                    if (store.freeBytes() < RESERVE_BYTES) throw ImportException(ImportProblem.NO_SPACE)
                }
            }
        }
    }

    private suspend fun download(url: URL, target: File, report: (Float?) -> Unit) {
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "video/*, image/*, */*;q=0.5")
            if (connection.responseCode !in 200..299) throw ImportException(ImportProblem.REFUSED)
            connection.inputStream.use { copy(it, target, connection.contentLengthLong, report) }
        } catch (e: IOException) {
            throw ImportException(ImportProblem.NETWORK, e)
        } finally {
            connection.disconnect()
        }
    }

    /** Identifies the file, makes its thumbnail and moves it to its final place. */
    private fun inspect(id: String, name: String, temporary: File, fromLink: Boolean): Wallpaper {
        val head = temporary.inputStream().use { stream ->
            val buffer = ByteArray(MediaSniffer.HEADER_SIZE)
            var count = 0
            while (count < buffer.size) {
                val read = stream.read(buffer, count, buffer.size - count)
                if (read < 0) break
                count += read
            }
            buffer.copyOf(count)
        }
        val media = MediaSniffer.sniff(head) ?: throw ImportException(
            if (fromLink && MediaSniffer.looksLikeWebPage(head)) ImportProblem.WEB_PAGE else ImportProblem.NOT_MEDIA,
        )
        val base = Wallpaper(
            id = id,
            kind = media.kind,
            title = name.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { name },
            file = "$id.${media.extension}",
            sizeBytes = temporary.length(),
        )
        val (wallpaper, thumbnail) = when (media.kind) {
            Kind.VIDEO -> inspectVideo(base, temporary)
            Kind.GIF -> inspectGif(base, temporary)
            else -> {
                val picture = Images.decode(temporary, THUMB_EDGE) ?: throw ImportException(ImportProblem.UNREADABLE)
                val (width, height) = Images.uprightSize(temporary) ?: (picture.width to picture.height)
                base.copy(width = width, height = height) to picture
            }
        }
        Images.saveJpeg(Images.shrink(thumbnail, THUMB_EDGE), store.thumbFile(id))
        if (!temporary.renameTo(store.mediaFile(wallpaper))) throw ImportException(ImportProblem.UNREADABLE)
        return wallpaper
    }

    private fun inspectVideo(base: Wallpaper, file: File): Pair<Wallpaper, Bitmap> {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            fun number(key: Int) = retriever.extractMetadata(key)?.toLongOrNull() ?: 0L

            val duration = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
            var frame = retriever.getFrameAtTime(0)
            // Many clips open on black, which makes a useless thumbnail.
            if (frame != null && isNearlyBlack(frame) && duration > 0) {
                frame = retriever.getFrameAtTime(duration * 1000 / 4) ?: frame
            }
            if (frame == null) {
                // Some phones play videos they cannot take a picture from: only refuse those they cannot play.
                if (!hasDecoder(file)) throw ImportException(ImportProblem.UNREADABLE)
                val upright = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 == 0L
                val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt().coerceAtLeast(1)
                val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt().coerceAtLeast(1)
                frame = createBitmap(if (upright) width else height, if (upright) height else width)
            }
            val video = base.copy(
                width = frame.width,
                height = frame.height,
                durationMs = duration,
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes",
            )
            return video to frame
        } catch (e: RuntimeException) {
            throw ImportException(ImportProblem.UNREADABLE, e)
        } finally {
            retriever.release()
        }
    }

    private fun hasDecoder(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            (0 until extractor.trackCount).map(extractor::getTrackFormat).any {
                it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true && codecs.findDecoderForFormat(it) != null
            }
        } catch (_: IOException) {
            false
        } finally {
            extractor.release()
        }
    }

    private fun inspectGif(base: Wallpaper, file: File): Pair<Wallpaper, Bitmap> {
        val decoder: GifDecoder = openGif(file) ?: throw ImportException(ImportProblem.UNREADABLE)
        try {
            decoder.advance()
            val frame = decoder.nextFrame ?: throw ImportException(ImportProblem.UNREADABLE)
            val duration = (0 until decoder.frameCount).sumOf { decoder.getDelay(it).toLong() }
            return base.copy(width = frame.width, height = frame.height, durationMs = duration) to
                frame.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            decoder.clear()
        }
    }

    private fun isNearlyBlack(bitmap: Bitmap): Boolean {
        var sum = 0
        for (i in 0 until 64) {
            val pixel = bitmap[(i % 8) * (bitmap.width - 1) / 7, (i / 8) * (bitmap.height - 1) / 7]
            sum += maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        }
        return sum / 64 < 14
    }

    private fun describe(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        var size = -1L
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !cursor.isNull(it) }
                        ?.let { name = cursor.getString(it) }
                    cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                        ?.let { size = cursor.getLong(it) }
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "No description for this item", e)
        }
        return name to size
    }

    companion object {
        private const val TAG = "Importer"
        private const val THUMB_EDGE = 960
        private const val REPORT_EVERY_BYTES = 1024 * 1024
        private const val RESERVE_BYTES = 200L * 1024 * 1024

        /** Only https: a plain http address is upgraded, since most servers accept both. */
        fun parseLink(text: String): URL? {
            val trimmed = text.trim()
            val address = when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
                "://" in trimmed || trimmed.isEmpty() -> return null
                else -> "https://$trimmed"
            }
            return try {
                val uri = URI(address.replace(" ", "%20"))
                if (uri.host.isNullOrEmpty() || '.' !in uri.host) null else uri.toURL()
            } catch (_: Exception) {
                null
            }
        }

        fun nameFromLink(url: URL): String =
            url.toURI().path.trimEnd('/').substringAfterLast('/').ifEmpty { url.host }
    }
}
