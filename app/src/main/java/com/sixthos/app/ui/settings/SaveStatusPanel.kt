package com.sixthos.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.SaveStatus
import com.sixthos.app.ui.components.SecondaryButton
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

@Composable
internal fun SaveStatusPanel(status: SaveStatus, busy: Boolean, retry: () -> Unit) {
    val color = when (status) {
        SaveStatus.BOTH -> SixthPalette.Emerald
        SaveStatus.CHECKING -> SixthPalette.TextSecondary
        SaveStatus.FAILED -> SixthPalette.Rose
        else -> SixthPalette.Amber
    }
    val text = when (status) {
        SaveStatus.CHECKING -> "جارٍ التحقّق من الحفظ…"
        SaveStatus.BOTH -> "نجح آخر حفظ في الملف الداخلي والنسخة التلقائية."
        SaveStatus.INTERNAL_ONLY -> "حُفظ التقدّم داخلياً فقط. تعذّر تحديث النسخة التلقائية."
        SaveStatus.MIRROR_ONLY -> "حُفظ التقدّم في النسخة التلقائية فقط. تحقّق من مساحة الهاتف."
        SaveStatus.FAILED -> "تعذّر حفظ آخر التغييرات. صدّر نسخة الآن قبل إغلاق التطبيق."
    }
    Column(
        Modifier.fillMaxWidth().background(color.copy(alpha = .09f), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (status == SaveStatus.BOTH) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                null, tint = color, modifier = Modifier.size(20.dp))
            Text(text, style = SixthType.Meta, color = color, modifier = Modifier.weight(1f))
        }
        if (status != SaveStatus.BOTH && status != SaveStatus.CHECKING) {
            SecondaryButton("أعد محاولة الحفظ", icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth(),
                enabled = !busy, onClick = retry)
        }
    }
}
