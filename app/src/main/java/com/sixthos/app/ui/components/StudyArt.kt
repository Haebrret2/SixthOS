package com.sixthos.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.sixthos.app.ui.theme.SixthPalette
import java.time.LocalDateTime
import kotlin.math.*

/** The dial shows the actual next alarm in Baghdad. The digital time beside it is authoritative. */
@Composable
internal fun AlarmDial(time: LocalDateTime) {
    Canvas(Modifier.size(99.dp)) {
        val r = size.minDimension / 2
        val light = if (time.hour in 6..17) SixthPalette.Amber else SixthPalette.Violet
        drawCircle(Brush.radialGradient(listOf(light.copy(.35f),light.copy(0f))))
        drawCircle(Color(0xFF0A192A),r*.88f)
        drawCircle(Brush.linearGradient(listOf(light,light.copy(.25f),light)),r*.88f,style=Stroke(1.5.dp.toPx()))
        drawCircle(light.copy(.3f),r*.96f,style=Stroke(.55.dp.toPx()))
        fun point(turn: Double, length: Float): Offset = center + Offset(
            sin(turn*2*PI).toFloat(),-cos(turn*2*PI).toFloat()) * (length*r)
        for (i in 0..59) {
            val major = i%5==0
            drawLine(if (major) light else Color.White.copy(.4f),
                point(i/60.0,if (major) .68f else .76f),point(i/60.0,.81f),
                if (major) 1.75.dp.toPx() else .7.dp.toPx(),StrokeCap.Round)
        }
        drawLine(SixthPalette.TextPrimary,center,point((time.hour%12 + time.minute/60.0)/12,.45f),
            3.2.dp.toPx(), StrokeCap.Round)
        drawLine(light,center,point(time.minute/60.0,.65f),2.4.dp.toPx(), StrokeCap.Round)
        drawCircle(light,4.dp.toPx())
        drawCircle(Color(0xFF0A192A),1.65.dp.toPx())
    }
}

@Composable
internal fun OpenBook() {
    Canvas(Modifier.size(105.dp)) {
        withTransform({ scale(size.minDimension/100f,size.minDimension/100f,Offset.Zero) }) {
            val gold = SixthPalette.Amber
            drawCircle(Brush.radialGradient(listOf(SixthPalette.Cyan.copy(.4f),SixthPalette.Blue.copy(0f)),
                Offset(50f,50f),50f),50f,Offset(50f,50f))
            drawCircle(SixthPalette.Cyan.copy(.2f),38f,Offset(50f,48f),style=Stroke(.7f))
            for (side in listOf(1f,-1f)) withTransform({ scale(side,1f,Offset(50f,0f)) }) {
                drawPath(Path().apply {
                    moveTo(50f,55f);lineTo(6f,45f);lineTo(3f,78f)
                    quadraticTo(30f,78f,50f,88f);close()
                }, Color(0xFF449BAC))
                for (i in 0..2) {
                    val d = i*3f
                    drawPath(Path().apply {
                        moveTo(50f,53f);quadraticTo(31f,42f-d,9f+d,43f-d)
                        lineTo(7f+d,75f-d);quadraticTo(32f,75f-d,50f,84f);close()
                    },Brush.horizontalGradient(listOf(listOf(Color(0xFF9ED7ED),Color(0xFFBFEAF4),Color(0xFFFFF6DB))[i],
                        Color(0xFF77ABCE)),5f,51f))
                }
                for (i in 0..4) {
                    val y = 44f + i*4.65f
                    drawPath(Path().apply {
                        moveTo(19f,y);quadraticTo(33f,y+.4f,44f,y+8f)
                    },Color(0xFF27618C).copy(.5f),style=Stroke(1.05f))
                }
                drawPath(Path().apply {
                    moveTo(24f,19f);lineTo(25.5f,24f);lineTo(29f,25f);lineTo(25.5f,26f)
                    lineTo(24f,31f);lineTo(22.5f,26f);lineTo(19f,25f);lineTo(22.5f,24f);close()
                },gold)
            }
            drawPath(Path().apply {
                moveTo(50f,6f);quadraticTo(52f,21f,65f,24f);quadraticTo(52f,26f,50f,43f)
                quadraticTo(47f,26f,35f,24f);quadraticTo(47f,21f,50f,6f)
            },Brush.verticalGradient(listOf(Color(0xFFFFEFC0),gold),6f,43f))
            drawPath(Path().apply {
                moveTo(64f,46f);lineTo(71f,43f);lineTo(71f,83f);lineTo(67f,79f);lineTo(64f,86f)
            },Color(0xFFE76D56))
        }
    }
}
