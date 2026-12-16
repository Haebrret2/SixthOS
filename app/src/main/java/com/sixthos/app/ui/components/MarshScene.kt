package com.sixthos.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

/** Four light conditions on the same stretch of water. The illustration is static,
 * in its own display layer, separate from the clock and any progress animations. */
internal enum class Sky(val top: Color, val middle: Color, val horizon: Color, val light: Color, val shore: Color) {
    DAWN(Color(0xFF192339), Color(0xFF81599C), Color(0xFFFFA47B), Color(0xFFFFE4A4), Color(0xFF492D54)),
    DAY(Color(0xFF0C2937), Color(0xFF127F96), Color(0xFF74DACA), Color(0xFFFFE6A1), Color(0xFF15516A)),
    DUSK(Color(0xFF211D3D), Color(0xFF6D4AA4), Color(0xFFFF887D), Color(0xFFFFE0AB), Color(0xFF462958)),
    NIGHT(Color(0xFF111735), Color(0xFF313E86), Color(0xFF9F8FCB), Color(0xFFFEEDCE), Color(0xFF242B5D));

    companion object {
        fun at(hour: Int) = when (hour) {
            in 5..8 -> DAWN
            in 9..15 -> DAY
            in 16..18 -> DUSK
            else -> NIGHT
        }
    }
}

@Composable
internal fun LandscapeCard(sky: Sky, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(sky.top)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(.16f), sky.horizon.copy(.34f),
                Color.White.copy(.06f))), shape),
        content = content,
    )
}

@Composable
internal fun MarshScene(sky: Sky, modifier: Modifier = Modifier, centerSun: Boolean = false) {
    Canvas(modifier.fillMaxWidth().graphicsLayer { clip = true }) {
        // All coordinates below are in a 360 × 200 artboard, independent of layout direction.
        val sx = size.width / 360f
        val sy = size.height / 200f
        withTransform({ scale(sx, sy, Offset.Zero) }) {
            val night = sky == Sky.NIGHT
            val rng = Random(31)
            val sunX = if (centerSun) 177f else 306f
            val sunY = if (night) 68f else 89f
            val sunR = if (night) 12f else 16f
            val ink = Color(0xFF06131F)
            val ember = Color(0xFFFFCD7B)
            val edge = Color(0xFF0B1724)
            fun glow(x: Float, y: Float, radius: Float, color: Color) {
                val p = Offset(x,y)
                drawCircle(Brush.radialGradient(listOf(color, color.copy(0f)), p, radius),radius,p)
            }
            fun line(x: Float, y: Float, u: Float, v: Float, color: Color, width: Float) =
                drawLine(color,Offset(x,y),Offset(u,v),width,StrokeCap.Round)
            drawRect(Brush.verticalGradient(0f to sky.top, .56f to sky.middle, 1f to sky.horizon, endY = 125f),
                size = Size(360f,126f))
            glow(sunX, sunY, 98f, sky.light.copy(if (night) .23f else .58f))
            for (i in 0..65) {
                val x = rng.nextFloat()*360
                val y = rng.nextFloat()*86
                if (abs(sunX-x) < 21 && abs(sunY-y) < 20) continue
                val a = (rng.nextFloat() * .65f + .2f) * if (night) 1f else .68f
                drawCircle(Color.White.copy(a), if (i%9==0) .93f else .52f, Offset(x,y))
                if (i%9==0) {
                    glow(x,y,5f, sky.light.copy(.3f))
                    line(x-2.3f,y,x+2.3f,y,Color.White.copy(a),.45f)
                    line(x,y-3.1f,x,y+3.1f,Color.White.copy(a),.5f)
                }
            }
            withTransform({ scale(min(1f,sy/sx),min(1f,sx/sy),Offset(sunX,sunY)) }) {
                for (n in 1..3) drawCircle(sky.light.copy(.085f),sunR+n*6f,Offset(sunX,sunY),style=Stroke(.8f))
                if (night) {
                    val full = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(sunX,sunY),sunR)) }
                    val shade = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(sunX+5f,sunY-4f),sunR)) }
                    drawPath(Path.combine(PathOperation.Difference,full,shade), sky.light)
                } else drawCircle(sky.light,sunR,Offset(sunX,sunY))
            }
            // Thin evening haze. Layers are translucent so that the waterline stays distinct.
            repeat(19) {
                val x = rng.nextFloat()*380-22
                val y = 63f+rng.nextFloat()*44
                val w = 16f+rng.nextFloat()*61
                drawPath(Path().apply {
                    moveTo(x,y)
                    quadraticTo(x+w*.52f,y-rng.nextFloat()*4,x+w,y-2.2f)
                    quadraticTo(x+w*.3f,y+1.6f,x,y)
                },sky.light.copy(.15f))
            }
            for (i in 0..2) {
                val ridge = Path().apply {
                    moveTo(0f,126f)
                    for (x in 0..360 step 3) {
                        val wave = sin(x*.046f+i*2)*4f+sin(x*.09f+i)*2.5f
                        lineTo(x.toFloat(), 108f+i*6f + wave + rng.nextFloat()*3)
                    }
                    lineTo(360f,126f); close()
                }
                drawPath(ridge, sky.shore.copy(.34f+i*.23f))
            }
            for ((x,y,w) in listOf(Triple(266f,70f,4.6f), Triple(278f,60f,6f),Triple(274f,76f,3.3f))) {
                drawPath(Path().apply {
                    moveTo(x-w,y-2); quadraticTo(x-1,y-1.8f,x,y)
                    quadraticTo(x+1,y-3,x+w,y-3)
                }, ink.copy(.78f),style=Stroke(.96f,cap=StrokeCap.Round))
            }
            drawRect(Brush.verticalGradient(listOf(sky.horizon,sky.middle,edge),125f,196f),
                Offset(0f,125f),Size(360f,75f))
            repeat(175) {
                val x = rng.nextFloat()*360
                val y = 125+rng.nextFloat()*57
                line(x,y,x+1+rng.nextFloat()*20,y, if (it%3==0) ink.copy(.13f) else Color.White.copy(.21f),.55f)
            }
            for (i in 0..32) {
                val y = 126f + i*1.42f
                val x = sunX + (rng.nextFloat()-.5f)*(6+i*.95f)
                val w = 1f+rng.nextFloat()*(14f-i*.28f)
                line(x-w,y,x+w,y,sky.light.copy(.84f-i*.023f),.9f)
            }
            drawPath(Path().apply {
                moveTo(0f,128f); cubicTo(38f,123f,43f,135f,102f,137f)
                lineTo(0f,139f);close()
            },sky.shore)
            for (i in 0..22) drawCircle(ink.copy(.8f),rng.nextFloat()*4+2,Offset(rng.nextFloat()*69,133f))
            palm(44f,133f,1f,ink)
            palm(14f,134f,.72f,ink)
            palm(71f,135f,.39f,ink.copy(.88f))
            drawPath(Path().apply {
                moveTo(0f,131f);quadraticTo(50f,130f,94f,138f)
                lineTo(0f,141f);close()
            },ink)
            // Mashhoof and a single lantern.
            val boat = if (centerSun) 210f else 283f
            withTransform({ translate(boat,151f) }) {
                drawPath(Path().apply {
                    moveTo(-23f,-7f);cubicTo(-15f,-1f,10f,-1f,24f,-9f)
                    quadraticTo(17f,0f,9f,0f);lineTo(-12f,0f);quadraticTo(-20f,-1f,-23f,-7f)
                },ink)
                line(-11f,-4f,-11f,-16f,ink,1.1f)
                line(-11f,-16f,-6f,-16f,ink,.85f)
                line(-6f,-16f,-6f,-13f,ink,.8f)
                glow(-6f,-11f,10f,ember.copy(.78f))
                drawCircle(ember,1.7f,Offset(-6f,-11f))
                drawCircle(Color.White,1f,Offset(-6f,-11f))
                repeat(6) { i -> line(-8f,2f+i*1.6f,-1f-rng.nextFloat()*4,2f+i*1.6f,ember.copy(.65f-i*.09f),.8f) }
            }
            for (i in 0..100) {
                val side = if (i%2==0) 1 else -1
                val distance = rng.nextFloat()*95
                val x = if (side == 1) distance else 360-distance
                val h = (1-distance/108f)*(rng.nextFloat()*45+11)
                val tip = x + (rng.nextFloat()-.5f)*h*.56f
                val y = 181f-h
                drawPath(Path().apply {
                    moveTo(x-1,186f);quadraticTo(x-1,y+7,tip,y)
                    quadraticTo(x+1,y+9,x+1,186f)
                },ink)
                if (i%5==0) line(tip,y,tip+(tip-x)*.17f,y-6,ink,2f)
            }
            drawRect(Brush.verticalGradient(listOf(edge.copy(0f),edge),151f,190f),Offset(0f,151f),Size(360f,49f))
            drawRect(Brush.verticalGradient(listOf(sky.top,sky.top.copy(0f)),0f,44f),size=Size(360f,45f))
        }
    }
}

private fun DrawScope.palm(x: Float,y: Float,s: Float,c: Color) {
    withTransform({ translate(x,y); scale(s,s,Offset.Zero) }) {
        drawPath(Path().apply {
            moveTo(-3f,0f);quadraticTo(-10f,-42f,1f,-77f)
            lineTo(3.8f,-77f);quadraticTo(-6f,-43f,3f,0f)
        },c)
        for (i in -5..5) {
            val angle = i*.436f
            val dx = sin(angle)*(32f+(abs(i)%2)*6f)
            val dy = -cos(angle)*24f+7f
            val p = Offset(2f,-75f)
            val mid = Offset(dx*.63f,-75f+dy*.45f-19f)
            val end = Offset(dx,-75f+dy)
            fun at(t: Float) = p*((1-t)*(1-t)) + mid*(2*t*(1-t)) + end*(t*t)
            drawPath(Path().apply {
                moveTo(p.x,p.y);quadraticTo(mid.x,mid.y,end.x,end.y)
            },c,style=Stroke(1.25f))
            for (k in 1..15) {
                val t = k/16f
                val a = at(t)
                val b = at(t+.115f)+Offset(dx*.075f, (1.1f-t)*7f+k%3)
                drawLine(c,a,b,1.45f-t*.67f)
            }
        }
    }
}

@Composable
internal fun RestCard(sky: Sky, content: @Composable ColumnScope.() -> Unit) {
    LandscapeCard(sky) {
        MarshScene(sky, Modifier.height(162.dp), centerSun = true)
        Column(Modifier.fillMaxWidth().background(Color(0xFF0B1724))
            .padding(horizontal = 20.dp).padding(bottom = 20.dp), content = content)
    }
}
