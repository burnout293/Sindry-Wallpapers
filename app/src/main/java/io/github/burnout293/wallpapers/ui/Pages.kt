package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R

@Composable
fun Page(title: String, onBack: () -> Unit, background: Modifier, action: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .then(background)
            // Swallow touches between the controls, which would otherwise reach the studio.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(R.drawable.ic_back, stringResource(R.string.back), onClick = onBack)
            Text(title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = Type.title)
            action()
        }
        content()
    }
}

@Composable
fun Explanation(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Type.small, color = LocalLook.current.dim)
