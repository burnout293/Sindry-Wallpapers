package io.github.burnout293.wallpapers.data

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** Where an extract really starts, and whether this is a key frame. */
data class TrimStart(val ms: Long, val onKeyFrame: Boolean)

object KeyFrames {
    /** Further than this from a key frame, what the person chose matters more than a perfect loop. */
    const val SNAP_MS = 750L

    fun snap(file: File, wantedMs: Long): TrimStart {
        if (wantedMs <= 0) return TrimStart(0, true)
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            extractor.selectTrack(track)
            extractor.seekTo(wantedMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            choose(wantedMs, extractor.sampleTime)
        } catch (_: IOException) {
            TrimStart(wantedMs, false)
        } catch (_: NoSuchElementException) {
            TrimStart(wantedMs, false)
        } finally {
            extractor.release()
        }
    }

    /** [keyFrameUs] is negative when there is none. Rounded up, so as never to fall just before the key frame. */
    fun choose(wantedMs: Long, keyFrameUs: Long): TrimStart {
        val keyFrameMs = (keyFrameUs + 999) / 1000
        return if (keyFrameUs >= 0 && abs(keyFrameMs - wantedMs) <= SNAP_MS) TrimStart(keyFrameMs, true) else TrimStart(wantedMs, false)
    }
}
