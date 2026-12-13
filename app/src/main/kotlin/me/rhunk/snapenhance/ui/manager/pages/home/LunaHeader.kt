package me.rhunk.snapenhance.ui.manager.pages.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
internal fun LunaHeader(version: String, onSettings: () -> Unit) {
    val french = Locale.getDefault().language == "fr"
    Box(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(28.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF282653), Color(0xFF493878), Color(0xFF202745))))) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * .79f, size.height * .5f)
            val radius = minOf(size.width * .125f, size.height * .29f)
            val pale = Color(0xFFEDE4FF)
            fun star(x: Float, y: Float, r: Float, color: Color) {
                val path = Path().apply {
                    moveTo(x, y-r)
                    quadraticBezierTo(x, y, x+r, y)
                    quadraticBezierTo(x, y, x, y+r)
                    quadraticBezierTo(x, y, x-r, y)
                    quadraticBezierTo(x, y, x, y-r)
                    close()
                }
                drawPath(path, color)
            }
            repeat(36) {
                val x = ((it * 53 + 15) % 97) / 100f
                if (x > .49f) drawCircle(pale.copy(alpha = .46f), (if (it%3==0) 1.2f else .7f).dp.toPx(),
                    Offset(size.width*x, size.height*((it*37+7)%96)/100f))
            }
            drawCircle(Brush.radialGradient(listOf(Color(0x559FA5FF), Color.Transparent), center, radius*2), radius*2, center)
            rotate(-28f,center) {
                drawOval(pale.copy(alpha=.36f), center-Offset(radius*1.83f, radius*.79f),
                    Size(radius*3.66f, radius*1.58f), style=Stroke(1.dp.toPx()))
            }
            val moon = Path().apply {
                moveTo(center.x+radius*.12f, center.y-radius)
                cubicTo(center.x-radius*1.40f, center.y-radius*.88f, center.x-radius*1.23f, center.y+radius*1.34f, center.x+radius*.23f, center.y+radius*.96f)
                quadraticBezierTo(center.x+radius*.83f, center.y+radius*.79f, center.x+radius, center.y+radius*.24f)
                cubicTo(center.x+radius*.06f, center.y+radius*.87f, center.x-radius*.69f, center.y-radius*.38f, center.x+radius*.12f, center.y-radius)
                close()
            }
            drawPath(moon, Brush.linearGradient(listOf(Color.White,Color(0xFFB7A1FF)),center-Offset(radius,radius),center+Offset(0f,radius)))
            star(center.x+radius*.50f,center.y-radius*.43f,radius*.45f,Color(0xFF96F2EA))
            star(center.x+radius*.90f,center.y-radius*.95f,radius*.15f,pale)
        }
        Column(Modifier.fillMaxWidth(.65f).padding(start=22.dp,top=22.dp,bottom=22.dp)) {
            Text("LUNA   /   v" + version, color=Color(0xFFB5F2ED),fontWeight=FontWeight.Bold,
                fontSize=11.sp,letterSpacing=1.6.sp)
            Text("Luna Snap",fontWeight=FontWeight.Bold,fontSize=30.sp,lineHeight=36.sp,
                letterSpacing=(-1).sp, color=Color.White,modifier=Modifier.padding(vertical=10.dp))
            FilledTonalButton(onClick=onSettings,colors=ButtonDefaults.filledTonalButtonColors(
                containerColor=Color(0xFFE8E1FF),contentColor=Color(0xFF32245A))) {
                Text(if(french) "Réglages" else "Settings")
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward,null,Modifier.size(17.dp))
            }
        }
    }
}
