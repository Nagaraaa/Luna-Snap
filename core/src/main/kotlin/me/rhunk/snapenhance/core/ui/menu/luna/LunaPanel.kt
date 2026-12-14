package me.rhunk.snapenhance.core.ui.menu.luna

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Host dialogs do not have the manager's resource table or its private preferences.
internal object Night {
    val ink = Color(0xFF131127)
    val card = Color(0xFF211F3D)
    val line = Color(0xFF373355)
    val lilac = Color(0xFFC5B1FF)
    val muted = Color(0xFFB7B3D5)
    val sky = Color(0xFF99CAFF)
    val mint = Color(0xFF81EAD7)
    val rose = Color(0xFFFF9DBB)
    val snow = Color(0xFFF9F7FF)
    val scheme = darkColorScheme(
        primary = lilac, onPrimary = ink, secondary = mint, onSecondary = ink,
        surface = ink, onSurface = snow, surfaceVariant = card, onSurfaceVariant = muted,
        background = ink, onBackground = snow, outline = muted, outlineVariant = line,
        primaryContainer = Color(0xFF403567), onPrimaryContainer = snow
    )
}

internal fun DrawScope.star(x: Float, y: Float, r: Float, color: Color) {
    drawPath(Path().apply {
        moveTo(x, y - r)
        quadraticTo(x, y, x + .8f * r, y)
        quadraticTo(x, y, x, y + r)
        quadraticTo(x, y, x - .8f * r, y)
        quadraticTo(x, y, x, y - r)
        close()
    }, color)
}

@Composable
private fun Moonrise(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val moon = Offset(w - 56.dp.toPx(), h * .43f)
        val r = minOf(h * .185f, 20.dp.toPx())
        drawRect(Brush.radialGradient(listOf(Color(0xFF6950B6), Color(0xFF322D63), Night.ink),
            moon, h * 1.65f))
        repeat(72) { i ->
            val x = w * ((i * 193) % 797) / 797
            val y = h * ((i * i * 31 + 19) % 911) / 911
            if (x > w * .46f && (Offset(x,y) - moon).getDistance() > r * 1.2f) {
                drawCircle(Color.White.copy(.24f + (i % 5) * .10f), (.4f + .15f * (i % 4)).dp.toPx(), Offset(x, y))
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xAAD8BEFF), Color.Transparent), moon, r * 2.4f), r * 2.4f, moon)
        val disk = Path().apply { addOval(Rect(moon, r)) }
        val shade = Path().apply { addOval(Rect(moon + Offset(r * .39f, -r * .34f), r * .88f)) }
        drawPath(Path.combine(PathOperation.Difference, disk, shade), Night.snow)
        star(moon.x + r * .34f, moon.y - r * .26f, r * .39f, Color(0xFFFFE6B9))
        star(moon.x - r * 1.76f, moon.y - r * .89f, r * .23f, Night.mint)
        star(w - 21.dp.toPx(), h * .2f, r * .17f, Night.snow)
        val trail = Offset(moon.x - r * 2.1f, h * .51f)
        val tail = trail + Offset(r * 2f, -r * .92f)
        drawLine(Brush.linearGradient(listOf(Night.lilac, Color.Transparent), trail, tail),
            trail, tail, 1.dp.toPx(), StrokeCap.Round)
        star(trail.x, trail.y, 3.dp.toPx(), Night.snow)
        fun ridge(level: Float, tint: Color, seed: Int) {
            val path = Path().apply {
                moveTo(w * .25f, h)
                for (i in 0..32) {
                    val y = level + ((i * i + seed * i) % 13) * .007f - kotlin.math.sin(i * .49f + seed) * .066f
                    lineTo(w * (.25f + .75f * i / 32), h * y)
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, Brush.horizontalGradient(listOf(Night.ink, tint), w * .38f, w))
        }
        ridge(.63f, Color(0xFF7968BA), 6)
        ridge(.72f, Color(0xFF484384), 3)
        ridge(.78f, Color(0xFF2C2859), 1)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Night.ink), .63f * h, h))
    }
}

@Composable
internal fun LunaPanel(
    title: String, close: String? = null, onClose: () -> Unit = {},
    scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit
) {
    MaterialTheme(colorScheme = Night.scheme) {
        val shape = RoundedCornerShape(24.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(Night.ink).border(1.dp, Night.line, shape)
            .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
            Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.CenterStart) {
                Moonrise(Modifier.matchParentSize())
                Column(Modifier.padding(start = 20.dp, top = 17.dp, end = 96.dp, bottom = 17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(Modifier.size(13.dp)) { star(center.x, center.y, size.width * .5f, Night.lilac) }
                        Text("Luna Snap", fontSize = 13.sp, lineHeight = 17.sp, color = Night.lilac, fontWeight = FontWeight.SemiBold)
                    }
                    Text(title, Modifier.padding(top = 4.dp), fontSize = 23.sp, color = Night.snow,
                        fontWeight = FontWeight.Bold, lineHeight = 27.sp, letterSpacing = (-.6).sp)
                }
                if (close != null) {
                    IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) {
                        Icon(Icons.Rounded.Close, close, Modifier.size(29.dp).background(Night.ink.copy(.72f), CircleShape)
                            .padding(5.dp), tint = Night.snow)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 17.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp), content = content)
        }
    }
}

@Composable
internal fun Badge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Icon(icon, null, modifier.size(34.dp).background(tint.copy(.13f), RoundedCornerShape(11.dp))
        .padding(7.dp), tint = tint)
}
