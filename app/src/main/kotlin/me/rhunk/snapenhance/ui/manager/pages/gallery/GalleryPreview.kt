package me.rhunk.snapenhance.ui.manager.pages.gallery

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.rhunk.snapenhance.gallery.Framing
import me.rhunk.snapenhance.gallery.GalleryItem
import me.rhunk.snapenhance.ui.manager.*
import java.util.Locale
import kotlin.math.min

@Composable
internal fun GallerySection.Preview(
    item: GalleryItem, modifier: Modifier, enabled: Boolean, index: Int, total: Int,
    update: (GalleryItem.() -> GalleryItem) -> Unit, remove: () -> Unit
) {
    val sky = LocalSky.current.sky
    var started by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(true) }
    val edit by rememberUpdatedState(update)
    val dark = Color(0xB0080A17)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) playing = false }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(enabled) { if (!enabled) playing = false }
    BoxWithConstraints(modifier.clip(Luna.shape).background(Color.Black).border(1.dp, sky.accent.copy(.15f), Luna.shape),
        contentAlignment = Alignment.Center) {
        SkyPicture(sky, Modifier.matchParentSize().graphicsLayer { alpha = .19f })
        val aspect = if (item.vertical) 9f / 16 else item.width.toFloat() / item.height
        val frameW = minOf(maxWidth, maxHeight * aspect)
        val frameH = frameW / aspect
        val bounds = item.window
        val media = Modifier.size(frameW, frameH).graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = item.width.toFloat() / bounds.width
            scaleY = item.height.toFloat() / bounds.height
            translationX = -bounds.left.toFloat() * size.width / bounds.width
            translationY = -bounds.top.toFloat() * size.height / bounds.height
        }
        Picture(item, media, ContentScale.FillBounds, 2048, words("Aperçu", "Preview"))
        if (item.video && started) {
            Movie(item.uri, media, playing, muted, { playing = false; started = false }) {
                playing = false
                started = false
                context.shortToast(words("Lecture impossible", "Playback failed"))
            }
        }
        if (item.vertical) {
            Canvas(Modifier.matchParentSize().pointerInput(enabled, item.uri) {
                if (!enabled) return@pointerInput
                detectTransformGestures { center, pan, scale, _ ->
                    val w = min(size.width.toFloat(), size.height * 9f / 16)
                    val h = w * 16f / 9
                    if (w > 0) {
                        val x = (.5f + (center.x - size.width / 2f) / w).coerceIn(0f, 1f)
                        val y = (.5f + (center.y - size.height / 2f) / h).coerceIn(0f, 1f)
                        edit { move(pan.x / w, pan.y / h, scale, x, y) }
                    }
                }
            }) {
                val w = frameW.toPx()
                val h = frameH.toPx()
                val x = (size.width - w) / 2
                val y = (size.height - h) / 2
                val mask = Color(0xAC070817)
                if (x > 0) {
                    drawRect(mask, size = Size(x, size.height))
                    drawRect(mask, Offset(x + w, 0f), Size(x, size.height))
                }
                if (y > 0) {
                    drawRect(mask, size = Size(size.width, y))
                    drawRect(mask, Offset(0f, y + h), Size(size.width, y))
                }
                val edge = Color.White.copy(.65f)
                drawRect(edge, Offset(x, y), Size(w, h), style = Stroke(1.dp.toPx()))
                for (i in 1..2) {
                    val line = Color.White.copy(.24f)
                    drawLine(line, Offset(x + i*w/3, y), Offset(x + i*w/3, y+h), 1.dp.toPx())
                    drawLine(line, Offset(x, y + i*h/3), Offset(x+w, y + i*h/3), 1.dp.toPx())
                }
                for (a in listOf(1, -1)) for (b in listOf(1, -1)) {
                    val point = Offset(if (a > 0) x else x + w, if (b > 0) y else y + h)
                    drawLine(Color.White, point, point + Offset(a * 14.dp.toPx(), 0f), 4.dp.toPx())
                    drawLine(Color.White, point, point + Offset(0f, b * 14.dp.toPx()), 4.dp.toPx())
                }
            }
        }
        Text("${index + 1} / $total", modifier = Modifier.align(Alignment.TopStart).padding(13.dp)
            .background(dark, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
            color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)
        IconButton(onClick = remove, enabled = enabled, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)) {
            Icon(Icons.Rounded.Close, words("Retirer de la sélection", "Remove from selection"),
                Modifier.size(36.dp).background(dark, CircleShape).padding(7.dp), tint = Color.White)
        }
        if (item.vertical && item.framing != Framing()) {
            IconButton(onClick = { update { copy(framing = Framing()) } }, enabled = enabled,
                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)) {
                Icon(Icons.Rounded.RestartAlt, words("Recentrer", "Reset framing"),
                    Modifier.size(36.dp).background(dark, CircleShape).padding(7.dp), tint = Color.White)
            }
        }
        if (item.video) {
            IconButton(onClick = { started = true; playing = !playing }, enabled = enabled,
                modifier = Modifier.align(if (playing) Alignment.BottomCenter else Alignment.Center).padding(6.dp)
                    .size(if (playing) 48.dp else 58.dp).background(dark, CircleShape)) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) words("Pause", "Pause") else words("Lire", "Play"),
                    Modifier.size(32.dp), tint = Color.White)
            }
            if (playing) {
                IconButton(onClick = { muted = !muted }, modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)) {
                    Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        if (muted) words("Activer le son", "Unmute") else words("Couper le son", "Mute"),
                        Modifier.size(36.dp).background(dark, CircleShape).padding(7.dp), tint = Color.White)
                }
            } else {
                val seconds = item.durationMs / 1000
                Text(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
                    modifier = Modifier.align(Alignment.BottomStart).padding(13.dp)
                        .background(dark, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                    fontSize = 13.sp, color = Color.White, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun Movie(uri: String, modifier: Modifier, playing: Boolean, muted: Boolean, end: () -> Unit, error: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val player = remember(uri) { MediaPlayer() }
    var prepared by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        onDispose {
            player.setOnPreparedListener(null)
            player.setOnCompletionListener(null)
            player.setOnErrorListener(null)
            player.release()
        }
    }
    LaunchedEffect(prepared, playing, muted) {
        if (!prepared) return@LaunchedEffect
        val level = if (muted) 0f else 1f
        try {
            player.setVolume(level, level)
            if (playing && !player.isPlaying) player.start()
            if (!playing && player.isPlaying) player.pause()
        } catch (_: IllegalStateException) {
            error()
        }
    }
    AndroidView(modifier = modifier, factory = { ctx ->
        TextureView(ctx).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                    try {
                        prepared = false
                        player.reset()
                        val surface = Surface(texture)
                        try { player.setSurface(surface) } finally { surface.release() }
                        player.setOnPreparedListener { prepared = true }
                        player.setOnCompletionListener { end() }
                        player.setOnErrorListener { _, _, _ -> error(); true }
                        player.setDataSource(app, Uri.parse(uri))
                        player.prepareAsync()
                    } catch (_: Exception) {
                        error()
                    }
                }
                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = Unit
                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture) = true
            }
        }
    })
}
