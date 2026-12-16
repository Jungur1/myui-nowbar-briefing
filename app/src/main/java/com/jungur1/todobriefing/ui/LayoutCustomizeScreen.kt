package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.WeatherRegion

/** 배치 커스터마이징: 날씨·오늘/내일 일정 카드 표시 토글과 카드 순서 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayoutCustomizeScreen(
    settings: BriefingSettings,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onUpdateSettings: ((BriefingSettings) -> BriefingSettings) -> Unit,
    onRefreshWeather: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SubScreenHeader(
                title = "배치 커스터마이징",
                subtitle = "브리핑 화면에 보일 카드와 순서를 정합니다.",
                palette = palette,
                onBack = onBack
            )
        }

        // 카드 표시 토글(날씨 · 오늘/내일 일정) + 카드 순서
        item {
            val orderedSections = HomeSection.normalizeOrder(settings.homeSectionOrder)
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("화면 구성 커스터마이징", palette)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "투두 중심으로 보고 싶은 카드만 켜고 순서를 자유롭게 바꿀 수 있습니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                ToggleRow(
                    title = "오늘 날씨 카드 표시",
                    subtitle = "브리핑 화면에 현재 기온과 최저·최고 기온 카드를 표시합니다. 꺼도 비 예보 시 우산 안내는 브리핑에 나옵니다.",
                    checked = settings.showWeather,
                    palette = palette,
                    onCheckedChange = { show ->
                        onUpdateSettings { it.copy(showWeather = show) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "오늘 일정 카드 표시",
                    subtitle = "캘린더와 연동된 오늘 일정을 브리핑 화면에 표시합니다.",
                    checked = settings.showTodayEvents,
                    palette = palette,
                    onCheckedChange = { show ->
                        onUpdateSettings { it.copy(showTodayEvents = show) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "내일 일정 카드 표시",
                    subtitle = "다음날 예정된 일정을 미리 확인할 수 있는 카드를 표시합니다.",
                    checked = settings.showTomorrowEvents,
                    palette = palette,
                    onCheckedChange = { show ->
                        onUpdateSettings { it.copy(showTomorrowEvents = show) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "할 일 컴팩트 보기",
                    subtitle = "할 일 카드 여백을 줄여 한 화면에 더 많은 투두를 표시합니다.",
                    checked = settings.compactTodoLayout,
                    palette = palette,
                    onCheckedChange = { compact ->
                        onUpdateSettings { it.copy(compactTodoLayout = compact) }
                    }
                )

                run {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "날씨 지역 (외부 브리핑에 날씨 없을 때)",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = onRefreshWeather,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("갱신", fontSize = 11.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WeatherRegion.entries.forEach { region ->
                            FilterChip(
                                selected = settings.weatherRegion == region,
                                onClick = {
                                    onUpdateSettings { it.copy(weatherRegion = region) }
                                    onRefreshWeather()
                                },
                                label = { Text(region.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "홈 카드 배치 순서",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (orderedSections != HomeSection.defaultOrder) {
                        OutlinedButton(
                            onClick = {
                                onUpdateSettings { it.copy(homeSectionOrder = HomeSection.defaultOrder) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("기본 순서", fontSize = 11.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    orderedSections.forEachIndexed { index, section ->
                        val isEnabled = when (section) {
                            HomeSection.TODOS, HomeSection.WEEKLY -> true
                            HomeSection.WEATHER -> settings.showWeather
                            HomeSection.TODAY_EVENTS -> settings.showTodayEvents
                            HomeSection.TOMORROW_EVENTS -> settings.showTomorrowEvents
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${section.label}" + if (!isEnabled) " (숨김)" else "",
                                color = if (isEnabled) palette.textPrimary else palette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val nextOrder = orderedSections.toMutableList()
                                            val item = nextOrder.removeAt(index)
                                            nextOrder.add(index - 1, item)
                                            onUpdateSettings { it.copy(homeSectionOrder = nextOrder) }
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "위로 이동",
                                        tint = if (index > 0) palette.accent else palette.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < orderedSections.lastIndex) {
                                            val nextOrder = orderedSections.toMutableList()
                                            val item = nextOrder.removeAt(index)
                                            nextOrder.add(index + 1, item)
                                            onUpdateSettings { it.copy(homeSectionOrder = nextOrder) }
                                        }
                                    },
                                    enabled = index < orderedSections.lastIndex,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "아래로 이동",
                                        tint = if (index < orderedSections.lastIndex) palette.accent else palette.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
