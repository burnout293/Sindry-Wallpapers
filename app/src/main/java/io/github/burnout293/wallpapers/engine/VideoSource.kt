package io.github.burnout293.wallpapers.engine

import android.content.Context
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Handler
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.util.EventLogger
import io.github.burnout293.wallpapers.BuildConfig
import io.github.burnout293.wallpapers.data.Adjustments
import java.io.File
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
internal class VideoSource(
    context: Context,
    private val file: File,
    thumbnail: File,
    width: Int,
    height: Int,
    private val handler: Handler,
    private val onFrame: () -> Unit,
    private val onFailure: () -> Unit,
) : Source, Player.Listener {
    /** Shown until the first picture is decoded, and for good if the video cannot be played. */
    private val still = ImageSource(thumbnail)
    private val texture = Textures.createExternal()
    private val video = Frame(texture, external = true, width, height, FloatArray(16))
    private val surfaceTexture = SurfaceTexture(texture)
    private val surface = Surface(surfaceTexture)

    private var hasPicture = false
    private var failed = false
    private var retries = 0
    private var trim: Triple<Long, Long, Boolean>? = null
    private var moving = false
    private var maxFps = 30
    private var lastDrawn = 0L

    override val frame: Frame?
        get() = if (hasPicture && !failed) video else still.frame

    private val player = ExoPlayer.Builder(
        context,
        // If the best decoder refuses the video (too large, too many in use), try the next one.
        DefaultRenderersFactory(context).setEnableDecoderFallback(true),
    )
        .setLooper(handler.looper)
        .setReleaseTimeoutMs(1500)
        // Some decoders never hand over their last pictures: do not stay stuck on the end of the video.
        .setStuckPlayingNotEndingTimeoutMs(4_000)
        // A wallpaper never interrupts music or a call: it does not ask for audio focus.
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            false,
        )
        .build()

    init {
        surfaceTexture.setOnFrameAvailableListener({ onPicture() }, handler)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.setVideoSurface(surface)
        player.addListener(this)
        if (BuildConfig.DEBUG) player.addAnalyticsListener(EventLogger())
    }

    private fun onPicture() {
        if (failed) return // Also covers a call already queued when the source was released.
        surfaceTexture.updateTexImage()
        surfaceTexture.getTransformMatrix(video.matrix)
        if (!hasPicture) {
            video.transfer = when (player.videoFormat?.colorInfo?.colorTransfer) {
                C.COLOR_TRANSFER_HLG -> Transfer.HLG
                C.COLOR_TRANSFER_ST2084 -> Transfer.PQ
                else -> Transfer.SDR
            }
        }
        hasPicture = true
        retries = 0
        val now = System.nanoTime()
        if (moving && now - lastDrawn < FrameLimiter.interval(maxFps)) return
        lastDrawn = now
        onFrame()
    }

    override fun update(adjustments: Adjustments, moving: Boolean, maxFps: Int, audible: Boolean) {
        this.moving = moving
        this.maxFps = maxFps
        if (failed) return

        val wantedTrim = Triple(adjustments.trimStartMs, adjustments.trimEndMs, adjustments.trimOnKeyFrame)
        if (wantedTrim != trim) {
            trim = wantedTrim
            val clip = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(wantedTrim.first)
                .setStartsAtKeyFrame(wantedTrim.third)
            if (wantedTrim.second > wantedTrim.first) clip.setEndPositionMs(wantedTrim.second)
            player.setMediaItem(MediaItem.Builder().setUri(Uri.fromFile(file)).setClippingConfiguration(clip.build()).build())
            player.prepare()
        }

        val volume = if (audible) adjustments.volume else 0f
        val silent = volume <= 0f
        if (silent != (C.TRACK_TYPE_AUDIO in player.trackSelectionParameters.disabledTrackTypes)) {
            // Not only quiet: with the track off, no sound is decoded at all.
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, silent).build()
        }
        player.volume = volume
        if (player.playbackParameters.speed != adjustments.speed) player.setPlaybackSpeed(adjustments.speed)
        if (moving && player.playbackState == Player.STATE_IDLE) player.prepare()
        player.playWhenReady = moving
    }

    /** Position and last picture are kept; [update] starts the decoder again. */
    override fun rest() {
        if (!failed) player.stop()
    }

    override fun onVideoSizeChanged(size: VideoSize) {
        if (size.width == 0 || size.height == 0) return
        video.width = (size.width * size.pixelWidthHeightRatio).roundToInt()
        video.height = size.height
    }

    override fun onTracksChanged(tracks: Tracks) {
        // The player skips a video track it has no decoder for, without raising an error.
        if (tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO, true)) fail()
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.w("VideoSource", "Playback error ${error.errorCodeName}", error)
        if (retries >= MAX_RETRIES) return fail()
        retries++
        handler.postDelayed({
            if (!failed && moving) {
                player.seekTo(0)
                player.prepare()
            }
        }, 600L * retries)
    }

    private fun fail() {
        if (failed) return
        failed = true
        player.stop()
        onFrame()
        onFailure()
    }

    override fun release() {
        failed = true
        surfaceTexture.setOnFrameAvailableListener(null)
        player.release()
        surface.release()
        surfaceTexture.release()
        Textures.delete(texture)
        still.release()
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
