package me.rhunk.snapenhance.core.ui.menu.luna

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

@Composable
fun MenuGroup(content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(colorScheme = Night.scheme) {
        val shape = RoundedCornerShape(20.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(Night.card).border(1.dp, Night.line, shape),
            content = content)
    }
}

@Composable
fun MenuAction(
    icon: ImageVector, label: String, modifier: Modifier = Modifier,
    tint: Color = Night.lilac, destructive: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(Modifier.fillMaxWidth().then(modifier).heightIn(min = 55.dp)
        .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Badge(icon, if (destructive) Night.rose else tint)
        Text(label, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 19.sp,
            color = if (destructive) Night.rose else Night.snow, fontWeight = FontWeight.Medium)
        trailing()
    }
}

@Composable
fun VideoMenu(text: (String) -> String, onCancel: () -> Unit, onSelect: (Boolean) -> Unit) {
    LunaPanel(text("luna_menu.video_format")) {
        MenuGroup {
            listOf(false, true).forEach { audioOnly ->
                if (audioOnly) HorizontalDivider(Modifier.padding(start = 60.dp), color = Night.line)
                MenuAction(
                    if (audioOnly) Icons.Rounded.GraphicEq else Icons.Rounded.VideoCameraBack,
                    text(if (audioOnly) "luna_menu.audio_only" else "luna_menu.with_sound"),
                    Modifier.clickable(role = Role.Button) { onSelect(audioOnly) }.heightIn(min = 64.dp),
                    if (audioOnly) Night.mint else Night.lilac
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Night.muted)
                }
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 49.dp),
            border = BorderStroke(1.dp, Night.line)) {
            Text(text("button.cancel"), fontSize = 15.sp, color = Night.snow)
        }
    }
}

@Composable
fun PlaybackControl(label: String, speed: Float, onSpeed: (Float) -> Unit) {
    MenuGroup {
        Column(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Badge(Icons.Rounded.Speed, Night.mint)
                Text(label, Modifier.weight(1f), color = Night.snow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("×" + speed.toString().take(4), color = Night.mint, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(Night.mint.copy(.1f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Slider(value = speed, onValueChange = onSpeed, valueRange = 0.1F..4.0F, steps = 0,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
        }
    }
}

@Composable
fun <T> EditHistoryMenu(
    text: (String) -> String, edits: List<T>, message: (T) -> String, timestamp: (T) -> Date,
    onClose: () -> Unit, onCopy: (T) -> Unit
) {
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM) }
    LunaPanel(text("luna_menu.history"), text("luna_menu.close"), onClose, scroll = false) {
        LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(edits) { index, edit ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Night.card)
                    .pointerInput(edit) { detectTapGestures(onLongPress = { onCopy(edit) }) }
                    .semantics { onLongClick { onCopy(edit); true } }
                    .padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("#${index + 1}", color = Night.lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(dates.format(timestamp(edit)), Modifier.weight(1f), color = Night.muted, fontSize = 13.sp)
                    }
                    Text(message(edit), color = Night.snow, fontSize = 16.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}

@Composable
fun ToolMenu(text: (String) -> String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    LunaPanel(text("luna_menu.tools"), text("luna_menu.close"), onClose, content = content)
}

@Composable
fun ToolSection(title: String, expanded: Boolean, toggle: () -> Unit, content: @Composable () -> Unit) {
    MenuGroup {
        MenuAction(Icons.Rounded.Widgets, title, Modifier.clickable(role = Role.Button, onClick = toggle)) {
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Night.lilac)
        }
        if (expanded) {
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Night.line)
            Column(Modifier.fillMaxWidth().padding(14.dp)) { content() }
        }
    }
}
