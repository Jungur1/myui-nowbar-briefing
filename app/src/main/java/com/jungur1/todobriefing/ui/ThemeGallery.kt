package com.jungur1.todobriefing.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.components.*
import com.jungur1.todobriefing.ui.theme.*

@Composable
internal fun ThemeGallery(settings: BriefingSettings, p: TimeGlassPalette, solid: Boolean, choose: (VisualTheme) -> Unit) {
    val base = TimePalettes.forSlot(p.slot, when (settings.themeMode) {
        ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    })
    Column(Modifier.selectableGroup().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VisualTheme.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { style ->
                    val sample = base.styled(style).personalize(PersonalStyle(), style == VisualTheme.OLED)
                    val active = style == settings.visualTheme
                    val shape = RoundedCornerShape(16.dp)
                    Column(Modifier.weight(1f).clip(shape).selectable(active, role = Role.RadioButton) { choose(style) }) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 106.dp).height(114.dp).clip(shape)
                            .border(if (active) 2.dp else 1.dp, if (active) p.accent else p.accentSoft, shape)) {
                            LiquidGlassBackground(palette = sample, reduceTransparency = solid) {
                                GlassCard(sample, solid, modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                                    contentPadding = 8.dp, cornerRadius = sample.appearance.cardRadius / 2f) {
                                    Text("오늘", fontWeight = FontWeight.Bold, color = sample.textPrimary, fontSize = 13.sp)
                                    Text("3 / 5", color = sample.accent, fontSize = 12.sp)
                                }
                            }
                        }
                        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(style.label, color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            if (active) Icon(Icons.Rounded.CheckCircle, null, tint = p.accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
