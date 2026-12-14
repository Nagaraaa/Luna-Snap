package me.rhunk.snapenhance.ui.manager

import android.content.SharedPreferences
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rhunk.snapenhance.R
import kotlin.math.*

internal enum class Sky(
    @DrawableRes val art: Int, val fr: String, val en: String,
    val accent: Color, val surface: Color, val canvas: Color, val highlight: Color
) {
    AURORA(R.drawable.luna_aurora, "Aurore boréale", "Northern lights",
        Color(0xFF81EAD7), Color(0xFF141F34), Color(0xFF090F1E), Color(0xFF20414D)),
    DUSK(R.drawable.luna_dusk, "Crépuscule", "Afterglow",
        Color(0xFFFFB392), Color(0xFF291E30), Color(0xFF170F1F), Color(0xFF553044)),
    LUNAR(R.drawable.luna_lunar, "Clair de lune", "Moonlight",
        Color(0xFFC5B1FF), Color(0xFF1E1C38), Color(0xFF0F0D20), Color(0xFF383062));

    fun title(french: Boolean) = if (french) fr else en
}

@Stable
internal class SkyPreferences(private val prefs: SharedPreferences) {
    var sky by mutableStateOf(Sky.entries.firstOrNull {
        it.name == prefs.getString("luna_landscape", null)
    } ?: Sky.AURORA)
        private set
    var animate by mutableStateOf(prefs.getBoolean("luna_starlight", true))
        private set

    var haptics by mutableStateOf(prefs.getBoolean("luna_haptics", true))
        private set

    fun feedback(enabled: Boolean) {
        haptics = enabled
        prefs.edit().putBoolean("luna_haptics", enabled).apply()
    }

    fun choose(newSky: Sky) {
        if (sky == newSky) return
        sky = newSky
        prefs.edit().putString("luna_landscape", sky.name).apply()
    }

    fun motion(enabled: Boolean) {
        animate = enabled
        prefs.edit().putBoolean("luna_starlight", enabled).apply()
    }
}

internal val LocalSky = staticCompositionLocalOf<SkyPreferences> { error("Missing Luna palette") }

internal fun DrawScope.glint(x: Float, y: Float, r: Float, tint: Color) {
    val body = Path().apply {
        moveTo(x, y-r)
        quadraticTo(x, y, x+r*.79f, y)
        quadraticTo(x, y, x, y+r)
        quadraticTo(x, y, x-r*.79f, y)
        quadraticTo(x, y, x, y-r)
        close()
    }
    drawPath(body, tint)
}

@Composable
internal fun LunaMark(modifier: Modifier, color: Color, star: Color) {
    Canvas(modifier) {
        val w = size.minDimension
        val body = Path().apply { addOval(Rect(Offset(w*.465f, w*.548f), w*.432f)) }
        val cut = Path().apply { addOval(Rect(Offset(w*.60f, w*.385f), w*.364f)) }
        drawPath(Path.combine(PathOperation.Difference, body, cut), color)
        glint(w*.58f,w*.40f,w*.217f,star)
        glint(w*.866f,w*.15f,w*.103f,color)
    }
}

@Composable
internal fun SkyPicture(sky: Sky, modifier: Modifier) {
    Image(painterResource(sky.art), contentDescription = null, modifier = modifier,
        contentScale = ContentScale.Crop)
}

// Keep the landscape static in its own layer. Only the small light effects use the frame clock.
@Composable
internal fun SkyLights(sky: Sky, modifier: Modifier) {
    val context = LocalContext.current
    if (!LocalSky.current.animate || !remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }) return
    val cycle = rememberInfiniteTransition(label = "Luna")
    val clock = cycle.animateFloat(0f,1f,infiniteRepeatable(tween(10000, easing=LinearEasing)),label="Sky time")
    Canvas(modifier) {
        val t = clock.value
        val w = size.width
        val h = size.height
        if (sky == Sky.DUSK) {
            // Warm drifting motes near the flowering cliffs, and a pulse at the lighthouse.
            repeat(17) { i ->
                val life = (t * 2f + i*.381f) % 1f
                val x = ((i*1369)%113)/113f + .026f*sin(6.283f*life+i)
                val p = Offset(x*w, h*(.95f-.39f*life))
                drawCircle(Color(0xFFFFDD9E).copy(alpha=.86f*sin(life*PI.toFloat())), (1+i%3*.42f).dp.toPx(), p)
            }
            val lamp = Offset(w*.769f,h*.366f)
            val a = (.5f+.5f*cos(6f*PI.toFloat()*t)).pow(3f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.78f*a),
                Color(0x00FFAA54)), lamp, w*.074f),w*.074f,lamp)
        } else {
            repeat(23) { i ->
                val twinkle = .5f + .5f*sin(2f*PI.toFloat()*(t*(2+i%4)+i*.61f))
                val x = w * (.065f+((i*37+9)%103)*.0085f)
                val y = h * (.19f+((i*19+5)%79)*.00385f)
                if (i%3 == 0) glint(x,y,(1f+3.1f*twinkle).dp.toPx(),Color.White.copy(alpha=twinkle*.94f))
                else drawCircle(Color.White.copy(alpha=twinkle*.85f),.8.dp.toPx(), Offset(x,y))
            }
            val progress = ((t*2f)%1f-.15f)/.32f
            if (progress in 0f..1f) {
                val x = if (t < .5f) .63f else .49f
                val head = Offset(w*(x-progress*.32f), h*(.11f+progress*.27f))
                val tail = head+Offset(w*.12f,-h*.10125f)
                val ink = Color.White.copy(alpha=sin(PI*progress).toFloat().coerceIn(0f,1f))
                drawLine(Brush.linearGradient(listOf(ink, Color.Transparent),head,tail),head,tail,1.dp.toPx())
                glint(head.x,head.y,2.4.dp.toPx(),ink)
            }
            if (sky == Sky.AURORA) {
                repeat(13) { i ->
                    val pulse = .5f+.5f*sin((3*t + i*.41f)*6.283f)
                    val x = w*(.682f+sin(i*1.24f)*.04f)
                    val y = h*(.72f+i*.0094f)
                    drawLine(Color(0xFFFFFADE).copy(alpha=.65f*pulse), Offset(x,y),
                        Offset(x+w*.025f*pulse,y),.8.dp.toPx())
                }
            }
        }
    }
}

@Composable
internal fun SkyChooser(french: Boolean, onPicked: (Sky) -> Unit = {}) {
    val settings = LocalSky.current
    val chosen = settings.sky
    val tick = selectionTick()
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Sky.entries.forEach { option ->
            val selected = option == chosen
            val label = option.title(french)
            Column(Modifier.weight(1f).clip(shape).selectable(selected, role=Role.RadioButton) {
                if (!selected) tick()
                settings.choose(option)
                onPicked(option)
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(.89f).clip(shape)
                    .border(if(selected) 2.dp else 1.dp,
                        if(selected) option.accent else Color.White.copy(.18f),shape)) {
                    SkyPicture(option, Modifier.matchParentSize())
                    if (selected) {
                        Icon(Icons.Rounded.Check, null,Modifier.align(Alignment.TopEnd).padding(8.dp)
                            .size(22.dp).background(option.accent,CircleShape).padding(3.dp),tint=Luna.ink)
                    }
                }
                Text(label, color=if(selected) chosen.accent else Luna.muted,
                    fontWeight=FontWeight.SemiBold,fontSize=12.sp,lineHeight=16.sp,
                    letterSpacing=(-.2).sp, maxLines=2, overflow=TextOverflow.Ellipsis,
                    modifier=Modifier.padding(vertical=9.dp),
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).clip(Luna.shape)
        .toggleable(settings.animate,role=Role.Switch) { settings.motion(it); tick() }
        .padding(horizontal=5.dp), verticalAlignment=Alignment.CenterVertically) {
        Icon(Icons.Rounded.AutoAwesome,null,Modifier.size(20.dp),tint=chosen.accent)
        Text(if (french) "Animations et transitions" else "Animations and transitions",
            Modifier.weight(1f).padding(horizontal=12.dp),fontWeight=FontWeight.Medium,fontSize=15.sp)
        Switch(checked=settings.animate,onCheckedChange=null)
    }
    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).clip(Luna.shape)
        .toggleable(settings.haptics, role=Role.Switch) { settings.feedback(it); if (it) tick() }
        .padding(horizontal=5.dp), verticalAlignment=Alignment.CenterVertically) {
        Icon(Icons.Rounded.Vibration, null, Modifier.size(20.dp), tint=chosen.accent)
        Text(if (french) "Retours haptiques" else "Haptic feedback",
            Modifier.weight(1f).padding(horizontal=12.dp),fontWeight=FontWeight.Medium,fontSize=15.sp)
        Switch(checked=settings.haptics,onCheckedChange=null)
    }
}
