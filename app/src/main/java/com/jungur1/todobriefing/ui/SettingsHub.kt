package com.jungur1.todobriefing.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Feed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

private fun SettingPage.icon() = when (this) {
    SettingPage.STYLE -> Icons.Rounded.Palette
    SettingPage.HOME -> Icons.Rounded.Dashboard
    SettingPage.SWIPE -> Icons.Rounded.Swipe
    SettingPage.CALENDAR -> Icons.Rounded.CalendarMonth
    SettingPage.PLAN -> Icons.Rounded.AutoStories
    SettingPage.ALARM -> Icons.Rounded.Alarm
    SettingPage.WIDGET -> Icons.Rounded.Widgets
    SettingPage.BAR -> Icons.Rounded.Notifications
    SettingPage.CLOUD -> Icons.Rounded.Backup
    SettingPage.SERVER -> Icons.Rounded.CloudSync
    SettingPage.FEED -> Icons.AutoMirrored.Rounded.Feed
    SettingPage.REFRESH -> Icons.Rounded.CalendarMonth
    SettingPage.UPDATE -> Icons.Rounded.SystemUpdate
    SettingPage.PERMISSION -> Icons.Rounded.MonitorHeart
    SettingPage.LOCK -> Icons.Rounded.Lock
    SettingPage.ADVANCED -> Icons.Rounded.Tune
    SettingPage.ABOUT -> Icons.Rounded.Info
}

@Composable
internal fun SettingsHub(s: BriefingSettings, p: TimeGlassPalette, solid: Boolean, visible: Boolean,
    open: (SettingPage) -> Unit, back: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val prefs = LocalContext.current.getSharedPreferences("settings_hub", 0)
    var pins by remember { mutableStateOf(prefs.getStringSet("pins", emptySet()).orEmpty().toSet()) }
    val root = rememberLazyListState()
    val results = rememberLazyListState()
    LaunchedEffect(query) { results.scrollToItem(0) }
    if (!visible) return
    val searching = query.isNotBlank()
    androidx.activity.compose.BackHandler(searching) { query = "" }
    val pages = SettingPage.entries.filter { it.matches(query) }
    LazyColumn(state = if (searching) results else root, contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "header") {
            IconButton(onClick = { if (searching) query = "" else back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "뒤로", tint = p.textPrimary)
            }
            if (!searching) {
                Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("설정", color = p.textPrimary, fontSize = 38.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold)
                    Text(s.visualTheme.label + " · " + s.themeMode.label, color = p.textSecondary, fontSize = 14.sp)
                }
            }
            val fill = p.solidFallbackFill
            TextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = CircleShape, placeholder = { Text("설정 검색") },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = fill, unfocusedContainerColor = fill,
                    focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedPlaceholderColor = p.textSecondary, unfocusedPlaceholderColor = p.textSecondary,
                    focusedLeadingIconColor = p.textSecondary, unfocusedLeadingIconColor = p.textSecondary),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) {
                    Icon(Icons.Rounded.Close, "검색어 지우기", tint = p.textPrimary)
                } })
        }
        val favorites = pages.filter { it.name in pins }
        if (!searching && favorites.isNotEmpty()) item {
            SectionHeader("즐겨찾기", p)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(favorites.size) { i ->
                    val page = favorites[i]
                    FilledTonalButton({ open(page) }) { Text(page.title) }
                }
            }
        }
        if (pages.isEmpty()) item { Text("일치하는 설정이 없습니다. ‘알람’이나 ‘테마’를 검색해 보세요.", color = p.textSecondary) }
        pages.groupBy { it.group }.forEach { (group, list) ->
            item(key = group) {
                Text(group, Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
                    color = p.textSecondary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                GlassCard(p, solid, cornerRadius = 26.dp, contentPadding = 6.dp) {
                    list.forEachIndexed { i, page ->
                        val pinned = page.name in pins
                        val tone = when (page) {
                            SettingPage.ALARM, SettingPage.BAR -> 0xFFD45743
                            SettingPage.HOME, SettingPage.WIDGET, SettingPage.CALENDAR -> 0xFF248263
                            SettingPage.STYLE, SettingPage.PLAN, SettingPage.LOCK -> 0xFF7955BD
                            SettingPage.ADVANCED, SettingPage.ABOUT, SettingPage.PERMISSION -> 0xFF53647B
                            else -> 0xFF316CC5
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .clickable { open(page) }.padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(page.icon(), null, tint = Color.White, modifier = Modifier.size(36.dp)
                                .background(Color(tone), CircleShape).padding(7.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(page.title, color = p.textPrimary, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
                                Text(page.hint, color = p.textSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                            IconToggleButton(pinned, { checked ->
                                pins = if (checked) pins + page.name else pins - page.name
                                prefs.edit().putStringSet("pins", pins).apply()
                            }) {
                                Icon(if (pinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    page.title + " 즐겨찾기", tint = if (pinned) p.accent else p.textSecondary.copy(alpha = .65f), modifier = Modifier.size(20.dp))
                            }
                        }
                        if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 54.dp), color = p.textSecondary.copy(alpha = .15f))
                    }
                }
            }
        }
    }
}
