package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import com.jungur1.todobriefing.LiveDiagnostics

/** 진단: Now Bar(Live Update) 승격 상태와 권한 점검 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    diagnostics: LiveDiagnostics?,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenPromotionSettings: () -> Unit,
    onOpenChannelSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SubScreenHeader(
                title = "진단",
                subtitle = "Now Bar 승격과 알림 권한이 제대로 잡혔는지 확인합니다.",
                palette = palette,
                onBack = onBack
            )
        }

        // 4. Live Update 실시간 진단
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Live Update 실시간 진단", palette)
                    OutlinedButton(
                        onClick = onRefreshDiagnostics,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("새로고침", fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (diagnostics == null) {
                    Text("진단 정보를 불러오는 중...", color = palette.textSecondary, fontSize = 13.sp)
                } else {
                    DiagnosticRow(
                        label = "기기 API / targetSdk",
                        value = "API ${diagnostics.apiLevel} (Android ${diagnostics.releaseName}) / target ${diagnostics.targetSdk}",
                        ok = diagnostics.apiSupported,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "알림 권한 / 앱 알림",
                        value = "${if (diagnostics.hasPostNotificationPermission) "허용" else "거부"} · 활성화 ${diagnostics.areNotificationsEnabled}",
                        ok = diagnostics.hasPostNotificationPermission && diagnostics.areNotificationsEnabled,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "알림 채널 중요도",
                        value = diagnostics.channelImportanceLabel,
                        ok = diagnostics.channelOkForPromotion,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "canPostPromotedNotifications()",
                        value = diagnostics.canPostPromoted?.toString() ?: "N/A (API < 36)",
                        ok = diagnostics.canPostPromoted == true,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "hasPromotableCharacteristics()",
                        value = diagnostics.previewHasPromotableCharacteristics?.toString() ?: "N/A",
                        ok = diagnostics.previewHasPromotableCharacteristics == true,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "실제 승격(FLAG_PROMOTED_ONGOING)",
                        value = when {
                            !diagnostics.isActiveNotificationPosted -> "게시된 알림 없음"
                            diagnostics.isActuallyPromotedFlag == true -> "승격됨 (true)"
                            diagnostics.isActuallyPromotedFlag == false -> "미승격 (false · 개발자 옵션 확인)"
                            else -> "N/A (API < 36)"
                        },
                        ok = diagnostics.isActuallyPromotedFlag == true,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "배터리 최적화 제외",
                        value = if (diagnostics.isIgnoringBatteryOptimizations) "제외됨 (권장)" else "제한 가능 (절전 해제 권장)",
                        ok = diagnostics.isIgnoringBatteryOptimizations,
                        palette = palette
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onRequestNotificationPermission,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("알림 권한 요청", fontSize = 12.sp)
                    }
                    FilledTonalButton(
                        onClick = onOpenPromotionSettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("승격 설정 열기", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenChannelSettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("채널 설정", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("배터리 최적화 설정", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Galaxy S25(One UI 8) 사이드로드 빌드는 개발자 옵션 'Live notifications for all apps'를 켜야 Now Bar에 승격됩니다.",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}
