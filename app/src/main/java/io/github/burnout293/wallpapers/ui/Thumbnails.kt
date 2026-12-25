package io.github.burnout293.wallpapers.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Images
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Palette
import io.github.burnout293.wallpapers.data.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
fun Thumbnail(store: LibraryStore, wallpaper: Wallpaper, modifier: Modifier = Modifier) {
    if (wallpaper.kind == Kind.SCENE) {
        Image(
            painterResource(sceneThumbnail(wallpaper)), contentDescription = null,
            modifier = modifier, contentScale = ContentScale.Crop,
        )
        return
    }
    val picture by produceState(cache.get(wallpaper.id), wallpaper.id) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(store.thumbFile(wallpaper.id).path, options)?.asImageBitmap()
            }?.also { cache.put(wallpaper.id, it) }
        }
    }
    when (val ready = picture) {
        null -> Box(modifier.background(LocalLook.current.sheet))
        else -> Image(ready, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    }
}

private fun sceneThumbnail(wallpaper: Wallpaper): Int = when (wallpaper.id) {
    Library.RAIN -> when (wallpaper.adjustments.palette) {
        Palette.BOREALE -> R.drawable.thumb_rain_boreale
        Palette.BRAISE -> R.drawable.thumb_rain_braise
        Palette.LAGON -> R.drawable.thumb_rain_lagon
        Palette.CREPUSCULE -> R.drawable.thumb_rain_crepuscule
    }
    else -> when (wallpaper.adjustments.palette) {
        Palette.BOREALE -> R.drawable.thumb_aurora_boreale
        Palette.BRAISE -> R.drawable.thumb_aurora_braise
        Palette.LAGON -> R.drawable.thumb_aurora_lagon
        Palette.CREPUSCULE -> R.drawable.thumb_aurora_crepuscule
    }
}

/** Pictures spread along a video, for the trim bar; the list grows as they are read. */
fun videoStrip(store: LibraryStore, wallpaper: Wallpaper, count: Int): Flow<List<ImageBitmap>> = flow {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(store.mediaFile(wallpaper).path)
        val pictures = ArrayList<ImageBitmap>()
        for (i in 0 until count) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val time = wallpaper.durationMs * 1000 * (2 * i + 1) / (2 * count)
            val picture: Bitmap = retriever.getFrameAtTime(time) ?: continue
            pictures += Images.shrink(picture, 160).asImageBitmap()
            emit(pictures.toList())
        }
    } catch (_: RuntimeException) {
        // The bar stays plain: trimming still works without pictures.
    } finally {
        retriever.release()
    }
}.flowOn(Dispatchers.IO)
