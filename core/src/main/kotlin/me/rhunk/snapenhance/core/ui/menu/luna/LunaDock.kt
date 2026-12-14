package me.rhunk.snapenhance.core.ui.menu.luna

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// Only the crescent accepts gestures. The remainder of the host window stays interactive.
@Composable
fun DockOrb(
    label: String, startX: Float, startY: Float,
    onMove: (Float, Float) -> Unit, onOpen: () -> Unit
) {
    var x by remember { mutableFloatStateOf(dockFraction(startX, 1f)) }
    var y by remember { mutableFloatStateOf(dockFraction(startY, .38f)) }
    val diameter = 50.dp
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().padding(10.dp)) {
        val sizePx = with(androidx.compose.ui.platform.LocalDensity.current) { diameter.roundToPx() }
        val w = (constraints.maxWidth - sizePx).coerceAtLeast(1)
        val h = (constraints.maxHeight - sizePx).coerceAtLeast(1)
        Box(Modifier.absoluteOffset { IntOffset((x * w).roundToInt(), (y * h).roundToInt()) }
            .size(diameter).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xF6564085), Night.ink)))
            .border(1.dp, Night.lilac.copy(.75f), CircleShape)
            .pointerInput(w, h) {
                detectDragGestures(onDragEnd = { onMove(x, y) }) { change, movement ->
                    change.consume()
                    x = (x + movement.x / w).coerceIn(0f, 1f)
                    y = (y + movement.y / h).coerceIn(0f, 1f)
                }
            }
            .clickable(role = Role.Button, onClickLabel = label, onClick = onOpen),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.NightlightRound, label, Modifier.size(28.dp), tint = Night.snow)
            Canvas(Modifier.matchParentSize()) {
                star(size.width * .68f, size.height * .35f, 5.dp.toPx(), Night.mint)
                star(size.width * .75f, size.height * .58f, 2.dp.toPx(), Night.lilac)
            }
        }
    }
}

@Composable
internal fun DockPanel(
    text: (String) -> String, pin: String?, preset: SendPreset?,
    onPin: (String?) -> Unit, onOpen: (DockLink) -> Unit, onClose: () -> Unit, onHide: () -> Unit,
    onPreset: (() -> Unit)? = null, onTools: (() -> Unit)? = null
) {
    var customize by remember { mutableStateOf(false) }
    LunaPanel(text("luna_menu.shortcuts"), text("luna_menu.close"), onClose) {
        if (!customize && (onPreset != null || onTools != null)) {
            MenuGroup {
                if (onPreset != null) {
                    MenuAction(Icons.Rounded.Tune, text("luna_menu.choice"),
                        Modifier.clickable(role = Role.Button, onClick = onPreset), Night.mint) {
                        if (preset != null) {
                            val value = if (isSnap(preset.mode)) {
                                durationLabel(selectedDuration(preset.mode, preset.duration), "∞")
                            } else text("luna_menu." + preset.mode)
                            Text(value, color = Night.mint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Night.muted)
                    }
                }
                if (onTools != null) {
                    if (onPreset != null) HorizontalDivider(color = Night.line)
                    MenuAction(Icons.Rounded.Forum, text("luna_menu.tools"),
                        Modifier.clickable(role = Role.Button, onClick = onTools), Night.sky) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Night.muted)
                    }
                }
            }
        }
        // Keep tiles stationary while editing to avoid accidental launches.
        val links = if (customize) DockLink.entries.toList() else orderedLinks(pin)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            links.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    pair.forEach { link ->
                        val pinned = pin == link.route
                        val (icon, tint) = when (link) {
                            DockLink.GALLERY -> Icons.Rounded.PhotoLibrary to Night.lilac
                            DockLink.FEATURES -> Icons.Rounded.AutoAwesome to Night.sky
                            DockLink.PROFILES -> Icons.Rounded.Layers to Night.rose
                            DockLink.DIAGNOSTIC -> Icons.Rounded.HealthAndSafety to Night.mint
                        }
                        val shape = RoundedCornerShape(19.dp)
                        val action = text(if (pinned) "luna_menu.unpin" else "luna_menu.pin")
                        Box(Modifier.weight(1f).clip(shape).background(Brush.linearGradient(
                            listOf(lerp(Night.card, tint, .09f), Night.card)))
                            .border(1.dp, if (pinned) tint.copy(.65f) else Night.line, shape)
                            .clickable(role = Role.Button, onClickLabel = if (customize) action else null) {
                                if (customize) onPin(if (pinned) null else link.route) else onOpen(link)
                            }) {
                            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Badge(icon, tint)
                                Text(text("luna_menu." + link.route), fontSize = 15.sp, lineHeight = 19.sp,
                                    fontWeight = FontWeight.SemiBold, color = Night.snow)
                            }
                            if (customize || pinned) Icon(
                                if (pinned) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                if (customize) action else null, Modifier.align(Alignment.TopEnd).padding(11.dp).size(19.dp),
                                tint = if (pinned) tint else Night.muted)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { customize = !customize }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                border = BorderStroke(1.dp, Night.line)) {
                Icon(if (customize) Icons.Rounded.Check else Icons.Rounded.Tune, null, Modifier.size(18.dp))
                Text(text(if (customize) "luna_menu.done" else "luna_menu.edit_dock"),
                    Modifier.padding(start = 9.dp), color = Night.snow)
            }
            IconButton(onClick = onHide) {
                Icon(Icons.Rounded.VisibilityOff, text("luna_menu.hide"), tint = Night.muted)
            }
        }
    }
}
