package com.rossweather.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rossweather.ui.theme.Yaru

val CardShape = RoundedCornerShape(12.dp)

/** Scheda Yaru: superficie #2B2B2B, bordo #3A3A3A, angoli 12. */
@Composable
fun YaruCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Yaru.Surface, CardShape)
            .border(1.dp, Yaru.Border, CardShape)
            .padding(padding),
        content = content,
    )
}
