package me.rhunk.snapenhance.ui.manager.pages.gallery

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavBackStackEntry
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.*
import me.rhunk.snapenhance.gallery.*
import me.rhunk.snapenhance.ui.manager.*

internal class GalleryModel : ViewModel() {
    var selection by mutableStateOf(GallerySelection())
}

class GallerySection : Routes.Route() {
    override val title: @Composable () -> Unit = {
        Text(words("Galerie Luna", "Luna Gallery"), fontSize = 24.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-.65).sp)
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = { entry ->
        if (LocalActivityResultRegistryOwner.current == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button(onClick = {
                    context.androidContext.startActivity(Intent(context.androidContext, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("route", routeInfo.id))
                }) { Text(words("Ouvrir dans Luna Snap", "Open in Luna Snap")) }
            }
        } else {
            val model = remember(entry) { ViewModelProvider(entry)[GalleryModel::class.java] }
            Gallery(model)
        }
    }

    @Composable private fun Gallery(model: GalleryModel) {
        val scope = rememberCoroutineScope()
        val app = context.androidContext
        val tick = selectionTick()
        val selection = model.selection
        var reading by remember { mutableStateOf(false) }
        var exporting by remember { mutableStateOf<Job?>(null) }
        var progress by remember { mutableIntStateOf(0) }
        val busy = reading || exporting != null
        val send = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            if (uris.isNotEmpty() && !busy) {
                reading = true
                scope.launch {
                    try {
                        val items = withContext(Dispatchers.IO) {
                            uris.distinct().map { ensureActive(); GalleryMedia.inspect(app, it) }
                        }
                        model.selection = model.selection.add(items)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        context.shortToast(words("Sélection illisible · Photos ou vidéos MP4", "Choose readable photos or MP4 videos"))
                    } finally {
                        reading = false
                    }
                }
            }
        }
        fun pick() {
            if (busy) return
            tick()
            try {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            } catch (_: Exception) {
                context.shortToast(words("Sélecteur indisponible", "Photo picker unavailable"))
            }
        }
        fun share() {
            if (busy || selection.items.isEmpty()) return
            tick()
            progress = 1
            exporting = scope.launch {
                try {
                    val intent = withContext(Dispatchers.IO) {
                        GalleryMedia.share(app, selection.items) { progress = it }
                    }
                    ensureActive()
                    send.launch(Intent.createChooser(intent, null))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    context.shortToast(words("Partage impossible · Vérifie les fichiers", "Cannot share · Check the files"))
                } catch (_: LinkageError) {
                    context.shortToast(words("Recadrage vidéo indisponible", "Video crop unavailable"))
                } finally {
                    exporting = null
                }
            }
        }

        val item = selection.current
        if (item == null) {
            Empty(reading, ::pick)
        } else {
            val sky = LocalSky.current.sky
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
                val wide = maxWidth > maxHeight && maxWidth >= 500.dp
                val controls: @Composable ColumnScope.() -> Unit = {
                    Filmstrip(selection, !busy, ::pick) {
                        tick()
                        model.selection = model.selection.select(it)
                    }
                    Row(Modifier.fillMaxWidth().clip(CircleShape).background(sky.surface)
                        .padding(4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(false, true).forEach { vertical ->
                            val active = item.vertical == vertical
                            val enabled = !busy && (!vertical || item.canFrame)
                            Row(Modifier.weight(1f).clip(CircleShape)
                                .background(if (active) sky.accent.copy(.16f) else Color.Transparent)
                                .selectable(active, enabled, Role.RadioButton) {
                                    if (!active) {
                                        tick()
                                        model.selection = selection.edit(item.copy(vertical = vertical))
                                    }
                                }.heightIn(min = 45.dp).padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                val tint = if (!enabled) Luna.muted.copy(.5f) else if (active) sky.accent else Luna.muted
                                Icon(if (vertical) Icons.Rounded.CropPortrait else Icons.Rounded.CropOriginal,
                                    null, Modifier.size(19.dp), tint = tint)
                                Text(if (vertical) "9:16" else "Original", Modifier.padding(start = 7.dp),
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tint)
                            }
                        }
                    }
                    if (exporting != null) {
                        OutlinedButton(onClick = { exporting?.cancel() }, modifier = Modifier.fillMaxWidth().heightIn(min = 53.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(words("Annuler", "Cancel") + " · $progress/${selection.items.size}", Modifier.padding(start = 10.dp))
                        }
                    } else {
                        Button(enabled = !busy, onClick = ::share, modifier = Modifier.fillMaxWidth().heightIn(min = 53.dp)) {
                            if (reading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Rounded.Share, null, Modifier.size(20.dp))
                                Text(words("Partager", "Share") + if (selection.items.size > 1) " · ${selection.items.size}" else "",
                                    Modifier.padding(start = 9.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                val preview: @Composable (Modifier) -> Unit = { modifier ->
                    key(item.uri) {
                        Preview(item, modifier, !busy, selection.index, selection.items.size, { transform ->
                            val active = model.selection.current
                            if (active?.uri == item.uri) model.selection = model.selection.edit(active.transform())
                        }, {
                            tick()
                            model.selection = model.selection.remove()
                        })
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        preview(Modifier.weight(1f).fillMaxHeight())
                        Column(Modifier.weight(1f).align(Alignment.CenterVertically).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp), content = controls)
                    }
                } else {
                    val compact = maxHeight < 405.dp
                    Column(Modifier.fillMaxWidth().then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier.fillMaxHeight()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        preview(Modifier.fillMaxWidth().then(if (compact) Modifier.height(276.dp) else Modifier.weight(1f)))
                        controls()
                    }
                }
            }
        }
    }

    @Composable private fun Empty(loading: Boolean, pick: () -> Unit) {
        val sky = LocalSky.current.sky
        val order = Sky.entries.filter { it != sky } + sky
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(1.05f), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(Brush.radialGradient(listOf(sky.accent.copy(.17f), Color.Transparent)), radius = size.minDimension / 2)
                    glint(size.width * .19f, size.height * .09f, 9.dp.toPx(), sky.accent)
                    glint(size.width * .85f, size.height * .15f, 6.dp.toPx(), Luna.gold)
                    glint(size.width * .83f, size.height * .9f, 8.dp.toPx(), sky.accent)
                }
                order.forEachIndexed { index, theme ->
                    val shape = RoundedCornerShape(22.dp)
                    val shift = when (index) { 0 -> -1; 1 -> 1; else -> 0 }
                    Box(Modifier.offset(x = (shift * 61).dp, y = if (index == 2) 12.dp else 0.dp)
                        .rotate(shift * 15f).fillMaxWidth(.48f).aspectRatio(.70f)
                        .clip(shape).background(sky.canvas).border(2.dp, Color.White.copy(.65f), shape)) {
                        SkyPicture(theme, Modifier.matchParentSize())
                        if (index == 2) LunaMark(Modifier.align(Alignment.BottomCenter).padding(18.dp).size(34.dp),
                            Color.White, sky.accent)
                    }
                }
            }
            Button(onClick = pick, enabled = !loading, modifier = Modifier.heightIn(min = 54.dp)) {
                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else {
                    Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(22.dp))
                    Text(words("Choisir des médias", "Choose media"), Modifier.padding(start = 9.dp),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    @Composable private fun Filmstrip(selection: GallerySelection, enabled: Boolean, add: () -> Unit, select: (Int) -> Unit) {
        val sky = LocalSky.current.sky
        val list = rememberLazyListState()
        val motion = LocalSky.current.animate
        LaunchedEffect(selection.index, selection.items.size) {
            if (motion) list.animateScrollToItem(selection.index) else list.scrollToItem(selection.index)
        }
        val shape = RoundedCornerShape(15.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(60.dp).clip(shape).background(sky.surface).border(1.dp, sky.accent.copy(.32f), shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = add), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, words("Ajouter", "Add"), tint = sky.accent)
            }
            LazyRow(Modifier.weight(1f).selectableGroup(), state = list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(selection.items, key = { _, it -> it.uri }) { index, item ->
                    val current = selection.index == index
                    Box(Modifier.size(66.dp).clip(shape).selectable(current, enabled, Role.Tab) { select(index) }
                        .border(2.dp, if (current) sky.accent else Color.Transparent, shape).padding(4.dp)
                        .clip(RoundedCornerShape(11.dp)).background(sky.surface)) {
                        Picture(item, Modifier.matchParentSize(), ContentScale.Crop, 192, words("Média", "Media") + " " + (index + 1))
                        if (item.video || item.vertical) Icon(if (item.video) Icons.Rounded.PlayArrow else Icons.Rounded.CropPortrait,
                            null, Modifier.align(Alignment.BottomEnd).padding(3.dp).size(19.dp)
                                .background(Color.Black.copy(.62f), CircleShape).padding(3.dp), tint = Color.White)
                    }
                }
            }
        }
    }

    @Composable internal fun Picture(item: GalleryItem, modifier: Modifier, scale: ContentScale, pixels: Int, description: String?) {
        val request = remember(item.uri, pixels) {
            ImageRequest.Builder(context.androidContext).data(Uri.parse(item.uri)).size(pixels)
                .scale(coil.size.Scale.FIT).diskCachePolicy(CachePolicy.DISABLED).build()
        }
        AsyncImage(model = request, imageLoader = context.imageLoader, contentDescription = description,
            modifier = modifier, contentScale = scale)
    }
}
