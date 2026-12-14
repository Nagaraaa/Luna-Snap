package me.rhunk.snapenhance.core.ui.menu.luna

import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Each dialog owns its choices. Composing, changing a switch or cancelling never writes to disk.
@Composable
internal fun SendReview(
    text: (String) -> String, initial: SendPreset?, canRemember: Boolean,
    onCancel: () -> Unit, confirm: (SendPreset, Boolean) -> Unit,
    editing: Boolean = false, preview: (@Composable () -> Unit)? = null
) {
    var choice by remember { mutableStateOf(initial ?: SendPreset()) }
    var keep by remember { mutableStateOf(initial != null || editing) }
    SendMenu(text, choice.mode, choice.duration,
        onMode = { choice = choice.copy(mode = it) },
        onDuration = { choice = choice.copy(duration = it) },
        onCancel = onCancel, onSend = { confirm(choice, keep) },
        rememberChoice = keep.takeIf { canRemember }, onRemember = { keep = it },
        editing = editing, preview = preview)
}

// Never infer the selection from the most recent image on the device.
internal fun previewUri(refs: List<*>?): Uri? {
    val uri = refs?.singleOrNull() as? Uri ?: return null
    return uri.takeIf { it.scheme == "content" && it.authority == "media" }
}

@Composable
internal fun SendPreview(text: (String) -> String, count: Int, media: Uri?, name: () -> String?) {
    val resolver = LocalContext.current.contentResolver
    val title by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { name() }.getOrNull() }
    }
    var image by remember(media) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(media) {
        if (media == null || Build.VERSION.SDK_INT < 29) return@LaunchedEffect
        image = withContext(Dispatchers.IO) {
            runCatching { resolver.loadThumbnail(media, Size(240, 240), null) }.getOrNull()
        }
    }
    if (count < 1 && image == null) return
    Row(Modifier.fillMaxWidth().background(Night.card, RoundedCornerShape(16.dp)).padding(11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        image?.let {
            Image(it.asImageBitmap(), text("luna_menu.media"), Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop)
        } ?: Badge(if (count > 1) Icons.Rounded.Groups else Icons.Rounded.Person, Night.sky)
        val label = when {
            count > 1 -> "$count " + text("luna_menu.recipients")
            count == 1 -> title?.takeIf { it.isNotBlank() } ?: text("luna_menu.recipient")
            else -> text("luna_menu.media")
        }
        Text(label, color = Night.snow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
