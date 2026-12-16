package com.sixthos.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sixthos.app.domain.StudyCompanion
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import kotlinx.coroutines.delay
import kotlin.math.*

/** Pointer-free, short-lived feedback. No interaction is required to continue. */
@Composable
internal fun StudyWinBanner(win: StudyCompanion.Win, modifier: Modifier = Modifier, onFinish: () -> Unit) {
    val appear = remember(win) { Animatable(0f) }
    val latestFinish by rememberUpdatedState(onFinish)
    LaunchedEffect(win) {
        appear.animateTo(1f, tween(240))
        delay(2300)
        appear.animateTo(0f, tween(200))
        latestFinish()
    }
    val shape = RoundedCornerShape(24.dp)
    Row(modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        .graphicsLayer {
            alpha = appear.value
            translationY = -20.dp.toPx() * (1-appear.value)
        }
        .clip(shape).background(Brush.horizontalGradient(listOf(Color(0xFF0E2738),Color(0xFF154340))))
        .border(1.dp, SixthPalette.Emerald.copy(.5f), shape)
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        StarSeal(Modifier.size(50.dp), SixthPalette.Amber)
        Column(Modifier.weight(1f)) {
            Text(win.title, style = SixthType.CardTitle)
            Text(win.detail, style = SixthType.Meta, color = SixthPalette.Emerald)
        }
    }
}

@Composable
internal fun StarSeal(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val r = size.minDimension/2f
        drawCircle(Brush.radialGradient(listOf(color.copy(.38f), color.copy(0f))))
        drawCircle(color.copy(.48f),r*.79f,style = Stroke(.8.dp.toPx()))
        val star = Path()
        for (i in 0..15) {
            val angle = PI * i / 8
            val point = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * when {
                i%4 == 0 -> r*.93f
                i%2 == 0 -> r*.67f
                else -> r*.4f
            }
            if (i == 0) star.moveTo(point.x,point.y) else star.lineTo(point.x,point.y)
        }
        star.close()
        drawPath(star, Brush.verticalGradient(listOf(Color(0xFFFFECCC),color)))
        drawCircle(Color(0xFF362B24), r*.24f)
        drawCircle(Color(0xFFFFF7D8),r*.13f)
    }
}
