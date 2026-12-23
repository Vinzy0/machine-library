package com.machinelibrary.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.machinelibrary.R
import com.machinelibrary.data.Entry
import com.machinelibrary.repository

@Composable
fun PhotoScreen(photo: Entry, onBack: () -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var failed by remember { mutableStateOf(false) }

    // White clock and battery over the dark background, then back to how they were.
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) bars.isAppearanceLightStatusBars = before }
    }

    // Keeps the point under the fingers in place, and the photo on the screen.
    fun zoom(size: IntSize, center: Offset, by: Float, pan: Offset = Offset.Zero) {
        val next = (scale * by).coerceIn(1f, 8f)
        val from = center - Offset(size.width / 2f, size.height / 2f)
        val moved = from - (from - offset) * (next / scale) + pan
        val x = size.width * (next - 1) / 2
        val y = size.height * (next - 1) / 2
        scale = next
        offset = Offset(moved.x.coerceIn(-x, x), moved.y.coerceIn(-y, y))
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF11171B))) {
        AsyncImage(
            // Decoded well above screen size, so a serial number on a nameplate stays sharp when enlarged.
            ImageRequest.Builder(context).data(context.repository.assetFile(photo.asset!!)).size(4096).build(),
            photo.title,
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTransformGestures { center, pan, by, _ -> zoom(size, center, by, pan) } }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom(size, it, if (scale > 1f) 0.01f else 3f) }) }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
            onError = { failed = true },
        )
        if (failed) Text("This photo can't be shown. The file may be damaged.", Modifier.align(Alignment.Center).padding(32.dp), Color.White)
        Row(
            Modifier.fillMaxWidth().background(Color(0xCC11171B)).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack) { Glyph(R.drawable.ic_arrow_left, "Back", tint = Color.White) }
            Text(photo.title, Modifier.padding(horizontal = 4.dp), Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (scale == 1f && !failed) Text(
            "Pinch or double-tap to enlarge",
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp), Color(0xFFD5DDE2), style = MaterialTheme.typography.bodySmall,
        )
    }
}
