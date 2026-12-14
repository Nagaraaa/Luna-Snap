package me.rhunk.snapenhance.core.ui.menu.luna

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun ModeArt(value: String) {
    val tint = when (value) {
        "ORIGINAL" -> Night.sky
        "SNAP" -> Color(0xFFFFB392)
        else -> Night.mint
    }
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
        val icon = when (value) {
            "ORIGINAL" -> Icons.Rounded.Forum
            "SNAP" -> Icons.Rounded.PhotoCamera
            else -> Icons.Rounded.GraphicEq
        }
        Icon(icon, null, Modifier.size(33.dp), tint = tint)
        Canvas(Modifier.matchParentSize()) {
            star(size.width * .9f, size.height * .16f, 4.dp.toPx(), Night.snow)
            star(size.width * .09f, size.height * .73f, 2.dp.toPx(), tint)
        }
    }
}

@Composable
fun SendMenu(
    text: (String) -> String, mode: String, duration: Float, onMode: (String) -> Unit,
    onDuration: (Float) -> Unit, onCancel: () -> Unit, onSend: () -> Unit
) {
    LunaPanel(text("luna_menu.send")) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ORIGINAL", "SNAP", "NOTE").forEach { value ->
                val selected = mode == value || (value == "SNAP" && isSnap(mode))
                val shape = RoundedCornerShape(18.dp)
                val color = if (selected) Night.lilac else Night.line
                val wash = if (selected) Color(0xFF45376E) else Color(0xFF282545)
                Box(Modifier.weight(1f).clip(shape).background(Brush.verticalGradient(listOf(wash, Night.card)))
                    .border(if (selected) 1.6.dp else 1.dp, color, shape)
                    .selectable(selected, role = Role.RadioButton) { onMode(value) },
                    contentAlignment = Alignment.Center) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 93.dp).padding(horizontal = 3.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        ModeArt(value)
                        Text(text("luna_menu.$value"), color = if (selected) Night.snow else Night.muted,
                            fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
                    }
                    if (selected) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .size(15.dp).background(Night.lilac, CircleShape).padding(2.dp), tint = Night.ink)
                }
            }
        }
        if (isSnap(mode)) {
            val saveable = mode == "SAVEABLE_SNAP"
            val label = text("luna_menu.duration")
            val shown = durationLabel(selectedDuration(mode, duration), text("send_override_dialog.unlimited_duration"))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Night.card)) {
                Row(Modifier.fillMaxWidth().toggleable(saveable, role = Role.Switch) {
                    onMode(if (it) "SAVEABLE_SNAP" else "SNAP")
                }.padding(start = 14.dp, end = 12.dp).heightIn(min = 59.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (saveable) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null,
                        Modifier.size(21.dp), tint = Night.lilac)
                    Text(text("luna_menu.save"), Modifier.weight(1f).padding(vertical = 8.dp),
                        color = Night.snow, fontSize = 15.sp, lineHeight = 19.sp)
                    Switch(checked = saveable, onCheckedChange = null)
                }
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Night.line)
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 3.dp)) {
                    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Rounded.Timer, null, Modifier.size(21.dp), tint = Night.lilac)
                        Text(label, Modifier.weight(1f), color = Night.snow, fontSize = 15.sp)
                        Text(shown, Modifier.background(Night.lilac.copy(.12f), CircleShape)
                            .padding(horizontal = 11.dp, vertical = 4.dp), color = Night.lilac,
                            fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(value = duration, onValueChange = onDuration, enabled = !saveable,
                        valueRange = -2f..11f, modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = label
                            stateDescription = shown
                        })
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val pad = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                border = BorderStroke(1.dp, Night.line), contentPadding = pad) {
                Text(text("button.cancel"), color = Night.snow, fontSize = 15.sp)
            }
            Button(onClick = onSend, modifier = Modifier.weight(1.31f).heightIn(min = 50.dp), contentPadding = pad) {
                Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
                Text(text("button.send"), Modifier.padding(start = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
