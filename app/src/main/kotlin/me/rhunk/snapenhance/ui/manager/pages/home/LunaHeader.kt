package me.rhunk.snapenhance.ui.manager.pages.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rhunk.snapenhance.ui.manager.*
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LunaHeader(french: Boolean, onFiles: () -> Unit, onSettings: () -> Unit) {
    val settings = LocalSky.current
    val sky = settings.sky
    val tick = selectionTick()
    var showPicker by remember { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = sky.ordinal) { Sky.entries.size }
    // A choice made in Themes takes precedence over a restored scroll position.
    LaunchedEffect(pager) {
        pager.scrollToPage(settings.sky.ordinal)
        snapshotFlow { pager.settledPage }.drop(1).collect {
            if (settings.sky.ordinal != it) {
                settings.choose(Sky.entries[it])
                tick()
            }
        }
    }
    LaunchedEffect(sky) {
        if (pager.settledPage != sky.ordinal && !pager.isScrollInProgress) pager.scrollToPage(sky.ordinal)
    }
    if (showPicker) {
        ModalBottomSheet(onDismissRequest = { showPicker=false }, containerColor=sky.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=22.dp)) {
                Text(if(french) "Apparence et gestes" else "Appearance and gestures",
                    fontSize=23.sp, fontWeight=FontWeight.Bold,letterSpacing=(-.6).sp)
                Spacer(Modifier.height(20.dp))
                SkyChooser(french)
                Button(onClick={showPicker=false},modifier=Modifier.fillMaxWidth()
                    .padding(top=16.dp,bottom=28.dp).heightIn(min=50.dp)) {
                    Text(if (french) "Terminé" else "Done",fontWeight=FontWeight.Bold)
                }
            }
        }
    }

    Box(Modifier.fillMaxWidth().aspectRatio(1.6f)) {
        HorizontalPager(pager,modifier=Modifier.matchParentSize(),beyondViewportPageCount=1) { index ->
            val option=Sky.entries[index]
            Box(Modifier.fillMaxSize()) {
                SkyPicture(option, Modifier.matchParentSize().graphicsLayer())
                if (index==pager.currentPage) SkyLights(option,Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color(0xB5080A18),.32f to Color.Transparent,.67f to Color.Transparent,
                    .87f to option.canvas.copy(.66f),1f to option.canvas)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start=19.dp,end=13.dp,top=9.dp),
            verticalAlignment=Alignment.CenterVertically) {
            LunaMark(Modifier.size(33.dp), Color.White, sky.accent)
            Text("Luna Snap",Modifier.weight(1f).padding(start=9.dp),
                fontSize=24.sp, lineHeight=27.sp,fontWeight=FontWeight.Bold, color=Color.White,
                letterSpacing=(-.95).sp)
            val disk = Modifier.padding(4.dp).size(40.dp).background(Color(0x720D1026),CircleShape)
                .border(1.dp,Color.White.copy(.18f),CircleShape).padding(9.dp)
            IconButton(onClick=onFiles) {
                Icon(Icons.Rounded.FolderOpen,if(french) "Fichiers importés" else "Imported files",disk,tint=Color.White)
            }
            IconButton(onClick=onSettings) {
                Icon(Icons.Rounded.Settings,if(french) "Réglages" else "Settings",disk,tint=Color.White)
            }
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start=18.dp,end=21.dp,bottom=5.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Box(Modifier.heightIn(min=48.dp).clip(CircleShape).clickable(
                role=Role.Button, onClickLabel=if(french) "Changer d’ambiance" else "Choose appearance"
            ){showPicker=true},contentAlignment=Alignment.Center) {
                Row(Modifier.background(Color(0xB2070A1B),CircleShape)
                    .border(1.dp,Color.White.copy(.21f),CircleShape)
                    .padding(horizontal=13.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome,null,Modifier.size(16.dp),tint=sky.accent)
                    Text(sky.title(french),Modifier.padding(start=7.dp,end=5.dp),
                        fontWeight=FontWeight.SemiBold,fontSize=13.sp,lineHeight=17.sp,color=Color.White)
                    Icon(Icons.Rounded.ExpandMore,null,Modifier.size(17.dp),tint=Color.White)
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Sky.entries.forEach { option ->
                    val active = option.ordinal == pager.currentPage
                    val width by animateDpAsState(if(active) 22.dp else 6.dp,tween(if (settings.animate) 210 else 0),label="Sky index")
                    Box(Modifier.size(width,6.dp).background(
                        if(active) option.accent else Color.White.copy(.48f),CircleShape))
                }
            }
        }
    }
}

internal enum class TileArt { FEATURES, GALLERY, THEMES }

@Composable
internal fun ExploreTile(title: String, art: TileArt, modifier: Modifier, onClick: () -> Unit) {
    val sky = LocalSky.current.sky
    val tint = when (art) {
        TileArt.FEATURES -> if (sky == Sky.LUNAR) Luna.sky else Luna.lilac
        TileArt.GALLERY -> if (sky == Sky.DUSK) Luna.mint else Luna.rose
        TileArt.THEMES -> sky.accent
    }
    val shades = listOf(lerp(sky.surface,tint,.19f),lerp(sky.surface,tint,.025f))
    Box(modifier.clip(Luna.shape).background(Brush.linearGradient(shades))
        .border(1.dp,tint.copy(.18f),Luna.shape).clickable(role=Role.Button,onClick=onClick)) {
        Canvas(Modifier.matchParentSize()) {
            val p = Offset(size.width*.05f,size.height*.10f)
            repeat(4) { i ->
                drawCircle(tint.copy(.10f),size.width*(.53f+.105f*i),p,
                    style=androidx.compose.ui.graphics.drawscope.Stroke(.7.dp.toPx()))
            }
            glint(size.width*.50f,size.height*.40f,4.dp.toPx(),tint)
            glint(size.width*.40f,size.height*.21f,2.dp.toPx(),Color.White)
        }
        Icon(Icons.Rounded.NorthEast,null,Modifier.align(Alignment.TopEnd).padding(10.dp).size(15.dp),tint=tint)
        Column(Modifier.padding(start=12.dp,end=6.dp,top=12.dp,bottom=13.dp)) {
            Canvas(Modifier.size(46.dp)) {
                scale(size.width/54f,size.height/54f,Offset.Zero) {
                    if (art == TileArt.GALLERY) {
                        val radius = androidx.compose.ui.geometry.CornerRadius(6f)
                        val card = androidx.compose.ui.geometry.Size(39f, 35f)
                        rotate(-14f, Offset(24f, 24f)) {
                            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFD798), Color(0xFFFF78A3))),
                                Offset(4f, 4f), card, radius)
                        }
                        rotate(7f, Offset(29f, 31f)) {
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE6FC), Color(0xFFFF95BF))),
                                Offset(11f, 14f), card, radius)
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7248C6), Color(0xFFFF99B4)), 17f, 42f),
                                Offset(14f, 17f), androidx.compose.ui.geometry.Size(33f, 25f),
                                androidx.compose.ui.geometry.CornerRadius(4f))
                            drawCircle(Color(0xFFFFEEC7), 4f, Offset(24f, 25f))
                            drawPath(Path().apply {
                                moveTo(14f, 38f); lineTo(23f, 31f); lineTo(29f, 35f)
                                lineTo(37f, 26f); lineTo(47f, 36f); lineTo(47f, 39f)
                                quadraticTo(47f, 42f, 43f, 42f); lineTo(18f, 42f)
                                quadraticTo(14f, 42f, 14f, 38f)
                            }, Color(0xFF523378))
                            glint(39f, 19f, 7f, Color.White)
                        }
                    } else if (art == TileArt.THEMES) {
                        // Three enamel swatches pivot around the same point.
                        listOf(-7f,30f,67f).forEachIndexed { index,angle ->
                            val colors = listOf(Color(0xFF9B93FF),Color(0xFFFFABD0),Color(0xFF81F1DE))
                            val c = colors[index]
                            rotate(angle,Offset(12f,41f)) {
                                drawRoundRect(Brush.verticalGradient(listOf(c,lerp(c,Color.Black,.48f)),5f,47f),
                                    Offset(4f,3f),androidx.compose.ui.geometry.Size(16f,46f),
                                    androidx.compose.ui.geometry.CornerRadius(5f))
                                listOf(14f,25f).forEach { y ->
                                    drawLine(Color(0x88FFFFFF),Offset(5f,y),Offset(19f,y),.8f)
                                }
                            }
                        }
                        drawCircle(Color(0xFFE0FFFC),3.5f,Offset(12f,41f))
                        drawCircle(Color(0xFF195B71),1.6f,Offset(12f,41f))
                    } else {
                        val stack = listOf(Color(0xFF7556DB),Color(0xFFA187FF),Color(0xFFDFD4FF))
                        stack.forEachIndexed { i,c ->
                            val y=25f-i*10
                            val slab=Path().apply {
                                moveTo(4f,y+9); lineTo(23f,y); quadraticTo(26f,y-1.6f,29f,y)
                                lineTo(48f,y+9); quadraticTo(53f,y+11.5f,48f,y+14)
                                lineTo(29f,y+24); quadraticTo(26f,y+25.5f,23f,y+24)
                                lineTo(4f,y+14); quadraticTo(-1f,y+11.5f,4f,y+9); close()
                            }
                            drawPath(slab, Brush.linearGradient(listOf(c,lerp(c,Color(0xFF4A24D8),.54f)),
                                Offset(12f,y+3),Offset(39f,y+26)))
                        }
                        glint(26f,16f,7f,Color.White)
                    }
                }
            }
            Text(title,Modifier.padding(top=7.dp),fontWeight=FontWeight.Bold,
                fontSize=16.sp,lineHeight=20.sp,letterSpacing=(-.4).sp)
        }
    }
}
