package com.jungur1.todobriefing.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ModeTabs(labels: List<String>, selected: Int, ink: Color = LocalContentColor.current, change: (Int) -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(Modifier.fillMaxWidth().selectableGroup().background(ink.copy(alpha = .07f), pill).padding(4.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).clip(pill)
                .background(if (active) ink.copy(alpha = .16f) else Color.Transparent)
                .selectable(active, role = Role.Tab) { change(index) }
                .heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (active) ink else ink.copy(alpha = .72f),
                    fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun DetailRow(title: String, value: String, ink: Color = LocalContentColor.current,
                       accent: Color = MaterialTheme.colorScheme.primary, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = .055f))
        .clickable(role = Role.Button, onClick = open).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(value, color = accent, fontSize = 14.sp, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Text("›", color = ink.copy(alpha = .55f), fontSize = 26.sp)
    }
}

@Composable
internal fun OptionPicker(title: String, labels: List<String>, index: Int,
                          ink: Color = LocalContentColor.current, accent: Color = MaterialTheme.colorScheme.primary,
                          fallback: String = "선택 안 함", choose: (Int) -> Unit) {
    var showing by remember { mutableStateOf(false) }
    DetailRow(title, labels.getOrNull(index) ?: fallback, ink, accent) { showing = true }
    if (showing) AlertDialog(
        onDismissRequest = { showing = false },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                labels.forEachIndexed { i, label ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 48.dp), color = LocalContentColor.current.copy(alpha = .12f))
                    Row(Modifier.fillMaxWidth().selectable(i == index, role = Role.RadioButton) {
                        showing = false
                        choose(i)
                    }.heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(i == index, null, Modifier.padding(horizontal = 12.dp))
                        Text(label, fontSize = 16.sp, color = if (i == index) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                }
            }
        },
        confirmButton = { TextButton({ showing = false }) { Text("닫기") } }
    )
}
