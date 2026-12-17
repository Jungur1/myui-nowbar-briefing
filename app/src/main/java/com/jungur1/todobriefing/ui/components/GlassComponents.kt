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
import androidx.compose.ui.graphics.Path
import com.jungur1.todobriefing.ui.theme.Backdrop
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

@Composable
fun LiquidGlassBackground(
    weather: com.jungur1.todobriefing.model.WeatherInfo? = null,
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
        if (palette.appearance.personal.backdrop == "photo") {
            com.jungur1.todobriefing.ui.PhotoBackdrop(palette.appearance.personal.photo)
        }
        if (!reduceTransparency && palette.appearance.backdrop == Backdrop.HILLS) {
            LandscapeBackground(palette, if (palette.appearance.personal.effectEnabled) palette.appearance.personal.weather.ifEmpty { weather?.conditionText.orEmpty() } else "")
        } else if (!reduceTransparency && palette.appearance.backdrop == Backdrop.DOTS) {
            Canvas(Modifier.fillMaxSize()) {
                val grid = 16.dp.toPx()
                for (x in 0..(size.width/grid).toInt()) for (y in 0..(size.height/grid).toInt()) {
                    drawCircle(palette.accent.copy(alpha = .16f), .85.dp.toPx(), Offset(x*grid,y*grid))
                }
            }
        } else if (!reduceTransparency && palette.appearance.backdrop == Backdrop.ORBS) {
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
    cornerRadius: Dp = palette.appearance.cardRadius,
    contentPadding: Dp = 18.dp,
    task: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val opacity = palette.appearance.taskOpacity
    val fillColor = when {
        reduceTransparency -> palette.solidFallbackFill
        task && opacity != null -> palette.solidFallbackFill.copy(alpha = opacity)
        else -> palette.glassFill
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(palette.glassBorderStart, palette.glassBorderEnd)
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = fillColor,
        border = BorderStroke(1.dp, borderBrush),
        shadowElevation = palette.appearance.personal.shadow.takeIf { it in 0..12 }?.dp ?: if (palette.isDark || task && opacity != null) 0.dp else 4.dp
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

@Composable
private fun LandscapeBackground(palette: TimeGlassPalette, condition: String) {
    val scene = palette.appearance
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = minOf(300.dp.toPx(), size.height * .48f)
        val dark = palette.isDark
        drawRect(Brush.verticalGradient(
            listOf(scene.sky.copy(alpha = if (dark) .26f else .50f),
                scene.sun.copy(alpha = if (dark) .13f else .32f), Color.Transparent),
            endY = h))
        val center = Offset(w * .76f, h * .51f)
        val r = minOf(w * .085f, h * .14f)
        drawCircle(Brush.radialGradient(listOf(scene.sun.copy(alpha = .36f), Color.Transparent),
            center, r * 2.3f), r * 2.3f, center)
        drawCircle(scene.sun.copy(alpha = if (dark) .36f else .9f), r, center)
        val snow = "눈" in condition || condition.contains("snow", true)
        val rain = "비" in condition || "소나기" in condition || condition.contains("rain", true)
        if (snow || rain || "흐" in condition || "구름" in condition || condition.contains("cloud", true)) {
            val fog = palette.textPrimary.copy(alpha=.10f)
            for(i in 0..3) {
                drawCircle(fog, r * (.7f + (i%2)*.22f), Offset(w*.61f+i*r*.85f,h*.38f))
            }
            if (snow || rain) repeat(scene.personal.intensity.coerceIn(1, 45)) {
                val pos=Offset(w*(.54f+(it*37%42)/100f), h*(.44f+(it*17%24)/100f))
                if (snow) drawCircle(palette.textPrimary.copy(alpha=.20f),1.7.dp.toPx(),pos)
                else drawLine(fog,pos,pos+Offset(-3.dp.toPx(),7.dp.toPx()),1.4.dp.toPx())
            }
        }
        fun hills(y: Float, bend: Float, color: Color) {
            val path = Path().apply {
                moveTo(0f, h * y)
                cubicTo(w * .32f, h * (y + bend), w * .63f, h * (y - bend), w, h * (y + bend * .25f))
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(path, Brush.verticalGradient(listOf(color, Color.Transparent),
                startY = h * (y - .06f), endY = h))
        }
        hills(.58f, .28f, scene.ridge.copy(alpha = .43f))
        hills(.66f, -.32f, scene.ridge.copy(alpha = .52f))
        hills(.73f, .24f, palette.bgMid)
    }
}
