package com.jungur1.todobriefing.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

@Composable
fun LiquidGlassBackground(
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
                )
            )
    ) {
        if (!reduceTransparency) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.orbPrimary, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.14f),
                        radius = size.width * 0.75f
                    ),
                    radius = size.width * 0.75f,
                    center = Offset(size.width * 0.85f, size.height * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.orbSecondary, Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.58f),
                        radius = size.width * 0.7f
                    ),
                    radius = size.width * 0.7f,
                    center = Offset(size.width * 0.12f, size.height * 0.58f)
                )
            }
        }
        content()
    }
}

@Composable
fun GlassCard(
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val fillColor = if (reduceTransparency) palette.solidFallbackFill else palette.glassFill
    val borderBrush = Brush.linearGradient(
        colors = listOf(palette.glassBorderStart, palette.glassBorderEnd)
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = fillColor,
        border = BorderStroke(1.dp, borderBrush),
        shadowElevation = if (palette.isDark) 0.dp else 4.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun FloatingGlassTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    modifier: Modifier = Modifier
) {
    val barFill = if (reduceTransparency) {
        palette.solidFallbackFill
    } else if (palette.isDark) {
        Color(0xD91A2242)
    } else {
        Color(0xE6FFFFFF)
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = barFill,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(palette.glassBorderStart, palette.glassBorderEnd))
        ),
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabPillItem(
                selected = selectedTab == 0,
                label = "브리핑",
                icon = Icons.Rounded.AutoAwesome,
                palette = palette,
                onClick = { onSelectTab(0) }
            )
            TabPillItem(
                selected = selectedTab == 1,
                label = "설정 · 진단",
                icon = Icons.Rounded.Tune,
                palette = palette,
                onClick = { onSelectTab(1) }
            )
        }
    }
}

@Composable
private fun TabPillItem(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: TimeGlassPalette,
    onClick: () -> Unit
) {
    val bg = if (selected) palette.accent else Color.Transparent
    val fg = if (selected) Color.White else palette.textSecondary

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = fg,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}
