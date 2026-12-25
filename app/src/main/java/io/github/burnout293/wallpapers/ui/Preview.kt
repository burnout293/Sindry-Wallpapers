package io.github.burnout293.wallpapers.ui

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Wallpaper
import io.github.burnout293.wallpapers.engine.RenderOrder
import io.github.burnout293.wallpapers.engine.WallpaperRenderer

/** The wallpaper, live, drawn by the very engine that draws it on the home screen. */
@Composable
fun LivePreview(
    store: LibraryStore,
    wallpaper: Wallpaper?,
    maxFps: Int,
    visible: Boolean,
    onUnplayable: (String) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val report by rememberUpdatedState(onUnplayable)
    val renderer = remember { WallpaperRenderer(context, store) { report(it) } }
    DisposableEffect(renderer) { onDispose { renderer.release() } }

    var started by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        started = true
        onStopOrDispose { started = false }
    }
    LaunchedEffect(wallpaper, maxFps, visible, started) {
        renderer.submit(RenderOrder(wallpaper, visible = visible && started, moving = true, maxFps, audible = true))
    }

    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var surface: Surface? = null

                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        surface = Surface(texture).also { renderer.attach(it, width, height) }
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                        surface?.let { renderer.attach(it, width, height) }
                    }

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        renderer.detach()
                        surface?.release()
                        surface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = backdrop.onFrame(this@apply)
                }
            }
        },
        modifier = modifier,
    )
}
