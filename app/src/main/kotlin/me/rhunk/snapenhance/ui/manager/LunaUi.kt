package me.rhunk.snapenhance.ui.manager

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object Luna {
    val ink = Color(0xFF0B0D1C)
    val panel = Color(0xFF181C34)
    val muted = Color(0xFFB4B9D5)
    val edge = Color(0xFF2B304C)
    val lilac = Color(0xFFC5B1FF)
    val mint = Color(0xFF79E8DB)
    val rose = Color(0xFFFFADD0)
    val sky = Color(0xFF92C7FF)
    val gold = Color(0xFFFFCC96)
    val shape = RoundedCornerShape(20.dp)

    fun color(key: String) = when (key) {
        "messaging", "export_chat_messages", "change_language" -> sky
        "user_interface", "camera", "export_memories", "disclaimer_statement" -> rose
        "downloader", "rules", "manage_friend_list" -> mint
        "streaks_reminder", "experimental", "bulk_messaging_action" -> gold
        else -> lilac
    }
}

internal fun Routes.Route.words(fr: String, en: String): String =
    if (context.translation.loadedLocale.language == "fr") fr else en

@Composable
internal fun LunaBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.size(42.dp)
        .background(Brush.linearGradient(listOf(tint.copy(.21f), tint.copy(.07f))), shape)
        .border(1.dp, tint.copy(.12f), shape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
    }
}

@Composable
internal fun LunaEmpty(icon: ImageVector, tint: Color, title: String, hint: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(154.dp,112.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.height*.45f
                drawCircle(Brush.radialGradient(listOf(tint.copy(.28f), tint.copy(.0f)),center,r),r)
                rotate(-24f) {
                    drawOval(tint.copy(.42f), center-Offset(1.33f*r,.40f*r),
                        Size(2.66f*r,.8f*r), style=Stroke(1.dp.toPx()))
                    drawCircle(tint,3.dp.toPx(),center+Offset(1.33f*r,0f))
                }
                glint(size.width*.19f,size.height*.23f,8.dp.toPx(),tint)
                glint(size.width*.8f,size.height*.76f,5.dp.toPx(),Luna.rose)
                glint(size.width*.74f,size.height*.87f,2.dp.toPx(),Color.White)
            }
            Box(Modifier.size(62.dp).background(Color(0xFF282949),CircleShape)
                .border(1.dp,tint.copy(.4f),CircleShape), contentAlignment=Alignment.Center) {
                Icon(icon,null,Modifier.size(31.dp),tint=tint)
            }
        }
        Text(title,fontSize=20.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
        if (!hint.isNullOrBlank()) {
            Text(hint, Modifier.padding(top=7.dp), textAlign=TextAlign.Center,
                color=Luna.muted, fontSize=14.sp, lineHeight=20.sp)
        }
    }
}
