package com.jungur1.todobriefing.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jungur1.todobriefing.domain.moved
import com.jungur1.todobriefing.domain.targetSlot
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

@Composable
internal fun OrderEditor(names: List<String>, sections: List<HomeSection>, palette: TimeGlassPalette,
    rows: List<com.jungur1.todobriefing.model.BriefingTodo>, cancel: () -> Unit, save: (List<String>, List<HomeSection>, List<String>) -> Unit) {
    var lists by remember { mutableStateOf(names) }
    var cards by remember { mutableStateOf(sections) }
    var tasks by remember { mutableStateOf(rows) }
    val done = { save(lists, cards, tasks.map { it.id }) }
    androidx.activity.compose.BackHandler(onBack = done)
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onClick = cancel) { Text("취소", color = palette.textSecondary) }
            Text("배치 편집", color = palette.textPrimary)
            TextButton(onClick = done) { Text("완료", color = palette.accent) }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("목록 · 오른쪽 손잡이를 끌어 이동", color = palette.accent)
            DragRows(lists, palette, { it }) { lists = it }
            Spacer(Modifier.height(18.dp))
            Text("홈 카드", color = palette.accent)
            DragRows(cards, palette, { it.label }) { cards = it }
            Text("선택한 날의 할 일 · 목록 안에서 정렬", color = palette.accent)
            DragRows(tasks, palette, { it.title }) { tasks = it }
        }
    }
}

@Composable
internal fun <T> DragRows(rows: List<T>, palette: TimeGlassPalette, label: (T) -> String, update: (List<T>) -> Unit) {
    val height = with(LocalDensity.current) { 52.dp.roundToPx().toFloat() }
    var source by remember { mutableIntStateOf(-1) }
    var target by remember { mutableIntStateOf(-1) }
    var distance by remember { mutableFloatStateOf(0f) }
    Column {
        rows.forEachIndexed { i, value ->
            val active = source == i
            val shift = when {
                source < 0 -> 0
                i > source && i <= target -> -1
                i < source && i >= target -> 1
                else -> 0
            }
            Row(Modifier.fillMaxWidth().height(52.dp).zIndex(if (active) 1f else 0f)
                .graphicsLayer { translationY = if (active) distance else shift * height }
                .background(if (active) palette.accent else palette.accentSoft)
                .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (active) choiceTextColor(palette.accent) else palette.textPrimary
                Text(label(value), Modifier.weight(1f), color = ink, maxLines = 1)
                if (active) Text("${target + 1} / ${rows.size}", color = ink)
                Box(Modifier.size(52.dp).pointerInput(rows, height) {
                    detectVerticalDragGestures(
                        onDragStart = { source = i; target = i; distance = 0f },
                        onDragCancel = { source = -1 },
                        onDragEnd = {
                            if (source == i && target != i) update(rows.moved(i, target))
                            source = -1
                        }
                    ) { change, delta ->
                        change.consume()
                        distance = (distance + delta).coerceIn(-i * height, (rows.lastIndex - i) * height)
                        target = targetSlot(i, distance, height, rows.lastIndex)
                    }
                }, contentAlignment = Alignment.Center) { Text("☰", color = ink) }
            }
        }
    }
}
