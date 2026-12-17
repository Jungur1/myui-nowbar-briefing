package com.jungur1.todobriefing

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import com.jungur1.todobriefing.ui.theme.personalize
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.LineBreak
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.data.CalendarRepository
import com.jungur1.todobriefing.data.StoredBriefingState
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.CalendarLoadStatus
import com.jungur1.todobriefing.scheduler.BriefingScheduler
import com.jungur1.todobriefing.sync.BriefingSyncOutcome
import com.jungur1.todobriefing.sync.TodoServerClient
import com.jungur1.todobriefing.sync.TodoServerOutcome
import com.jungur1.todobriefing.sync.BriefingSyncSecretStore
import com.jungur1.todobriefing.ui.AppScreen
import com.jungur1.todobriefing.ui.BriefingScreen
import com.jungur1.todobriefing.ui.DiagnosticsScreen
import com.jungur1.todobriefing.ui.LayoutCustomizeScreen
import com.jungur1.todobriefing.ui.BriefingSyncUiState
import com.jungur1.todobriefing.ui.QuickCaptureRequest
import com.jungur1.todobriefing.ui.SettingsScreen
import com.jungur1.todobriefing.ui.UpdaterUiState
import com.jungur1.todobriefing.ui.components.LiquidGlassBackground
import com.jungur1.todobriefing.ui.theme.TimePalettes
import com.jungur1.todobriefing.ui.theme.styled
import com.jungur1.todobriefing.updater.GitHubReleaseUpdater
import com.jungur1.todobriefing.updater.InstallLaunchOutcome
import com.jungur1.todobriefing.updater.ReleaseInfo
import com.jungur1.todobriefing.updater.UpdateCheckOutcome
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_QUICK_ADD_TODO = "com.jungur1.todobriefing.ACTION_QUICK_ADD_TODO"
    }

    private lateinit var store: BriefingStore
    private val snackbarHostState = SnackbarHostState()
    private var undoSnackbarJob: Job? = null
    private lateinit var secretStore: BriefingSyncSecretStore

    private var todayEventsState by mutableStateOf<List<CalendarEvent>>(emptyList())
    private var tomorrowEventsState by mutableStateOf<List<CalendarEvent>>(emptyList())
    private var todayCalendarStatusState by mutableStateOf(CalendarLoadStatus.OK)
    private var tomorrowCalendarStatusState by mutableStateOf(CalendarLoadStatus.OK)
    private var canScheduleExactAlarmsState by mutableStateOf(true)
    private var diagnosticsState by mutableStateOf<LiveDiagnostics?>(null)
    private var lastSyncLabelState by mutableStateOf("동기화 대기")
    /** 화면을 켜 둔 동안 분이 바뀔 때마다 갱신되는 현재 시각(임박·마감 지남, 시간대 색, 하루 마감 카드용). */
    private var nowTickMillis by mutableStateOf(System.currentTimeMillis())
    private var updaterUiState by mutableStateOf(UpdaterUiState())
    private var briefingSyncUiState by mutableStateOf(BriefingSyncUiState())
    private var quickCaptureRequestState by mutableStateOf<QuickCaptureRequest?>(null)
    private var pendingApkFile: File? = null

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(this, "알림 권한이 허용되었습니다.", Toast.LENGTH_SHORT).show()
            syncNow(forceIfDismissed = true)
        } else {
            Toast.makeText(this, "알림 권한이 거부되었습니다.", Toast.LENGTH_SHORT).show()
            refreshDiagnosticsOnly()
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) syncNow(forceIfDismissed = false)
    }

    private val calendarPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(this, "캘린더 일정이 연동되었습니다.", Toast.LENGTH_SHORT).show()
            syncNow(forceIfDismissed = false)
        } else {
            Toast.makeText(this, "캘린더 권한이 거부되었습니다.", Toast.LENGTH_SHORT).show()
            refreshDiagnosticsOnly()
        }
    }

    private val briefingDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val displayName = resolveDocumentDisplayName(uri)
        lifecycleScope.launch {
            store.updateSettings {
                it.copy(
                    syncSourceMode = BriefingSyncSourceMode.DOCUMENT_FILE,
                    syncDocumentUri = uri.toString(),
                    syncDocumentName = displayName
                )
            }
            syncExternalBriefingNow()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        store = BriefingStore(applicationContext)
        secretStore = BriefingSyncSecretStore(applicationContext)
        refreshSecretUiState()
        LiveBriefingNotifier.ensureChannel(this)
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        lifecycleScope.launch {
            val preferences=store.ensureInitializedAndRollover().settings
            val days=preferences.alerts.updates
            val checks=getSharedPreferences("update_checks",0)
            if(days>0 && System.currentTimeMillis()-checks.getLong("last",0)>=days*86400000L) {
                checks.edit().putLong("last",System.currentTimeMillis()).apply()
                checkGitHubUpdate()
            }
            BriefingScheduler.schedulePeriodicRefresh(applicationContext,preferences.interval)
            syncNow(forceIfDismissed = false)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    val now = System.currentTimeMillis()
                    nowTickMillis = now
                    delay(BriefingEngine.millisUntilNextMinute(now))
                }
            }
        }
        handleIncomingIntent(intent)

        setContent {
            com.jungur1.todobriefing.ui.ScreenGate("app") {
            var pending by remember { mutableStateOf(emptyMap<String, Pair<Any, Boolean>>()) }
            val stored by store.stateFlow.collectAsState(
                initial = StoredBriefingState(emptyList(), BriefingSettings())
            )
            var currentScreen by rememberSaveable { mutableStateOf(AppScreen.BRIEFING) }
            BackHandler(enabled = currentScreen != AppScreen.BRIEFING) {
                currentScreen = AppScreen.BRIEFING
            }

            val hour = Calendar.getInstance().apply { timeInMillis = nowTickMillis }.get(Calendar.HOUR_OF_DAY)
            val timeSlot = BriefingEngine.resolveTimeOfDaySlot(hour)
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val style = stored.settings.personal.copy(effectEnabled = stored.settings.weatherScene)
            val weekday = java.time.Instant.ofEpochMilli(nowTickMillis).atZone(java.time.ZoneId.systemDefault()).dayOfWeek.value
            val effectiveTheme = style.resolve(stored.settings.visualTheme, hour, weekday >= 6)
            val forceDark = if (style.autoDark) style.isNight(hour) else when (stored.settings.themeMode) {
                com.jungur1.todobriefing.model.ThemeMode.SYSTEM -> systemDark
                com.jungur1.todobriefing.model.ThemeMode.LIGHT -> false
                com.jungur1.todobriefing.model.ThemeMode.DARK -> true
            }
            val palette = remember(timeSlot, forceDark, effectiveTheme, style) {
                TimePalettes.forSlot(timeSlot, forceDark).styled(effectiveTheme)
                    .personalize(style, effectiveTheme == com.jungur1.todobriefing.model.VisualTheme.OLED)
            }

            val powerManager = remember { getSystemService(PowerManager::class.java) }
            val isPowerSaveMode = powerManager?.isPowerSaveMode == true
            val effectiveReduceTransparency = stored.settings.reduceTransparency || isPowerSaveMode

            val colorScheme = if (palette.isDark) {
                darkColorScheme(primary = palette.accent)
            } else {
                lightColorScheme(primary = palette.accent)
            }

            LaunchedEffect(stored.todos, stored.settings, stored.syncedSnapshot) {
                refreshDiagnosticsOnly(stored)
            }

            val mergedEvents = remember(todayEventsState, stored.syncedSnapshot.events) {
                BriefingEngine.mergeEvents(todayEventsState, stored.syncedSnapshot.events)
            }
            val mergedTomorrowEvents = remember(tomorrowEventsState, stored.syncedSnapshot.tomorrowEvents) {
                BriefingEngine.mergeEvents(tomorrowEventsState, stored.syncedSnapshot.tomorrowEvents)
            }
            val effectiveWeather = stored.syncedSnapshot.weather ?: stored.cachedWeather

            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    density.density, density.fontScale * style.scale.coerceIn(90,130) / 100f)
            ) {
            MaterialTheme(colorScheme = colorScheme) {
                // 한국어 줄바꿈: 어절(띄어쓰기) 단위로 줄을 나누고 문단 품질 줄바꿈을 쓴다.
                ProvideTextStyle(
                    LocalTextStyle.current.copy(
                        fontWeight = if (style.bold) androidx.compose.ui.text.font.FontWeight.Bold else LocalTextStyle.current.fontWeight,
                        lineBreak = LineBreak(
                            strategy = LineBreak.Strategy.HighQuality,
                            strictness = LineBreak.Strictness.Strict,
                            wordBreak = LineBreak.WordBreak.Phrase
                        )
                    )
                ) {
                LiquidGlassBackground(
                    weather = effectiveWeather.takeIf { stored.settings.showWeather && stored.settings.weatherScene },
                    palette = palette,
                    reduceTransparency = effectiveReduceTransparency
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        when (currentScreen) {
                            AppScreen.BRIEFING -> BriefingScreen(
                                saveRows = { ids -> lifecycleScope.launch {
                                    store.updateSettings { s -> s.copy(controls=s.controls.copy(taskOrder=(ids + s.controls.taskOrder).distinct().take(2000))) }
                                } },
                                saveOrder = { names, cards -> lifecycleScope.launch { store.saveOrder(names, cards) } },
                                pendingDone = pending.mapValues { it.value.second },
                                todos = stored.todos, scheduled = stored.scheduled, allTodos = stored.allTodos,
                                onMoveList = { ids, name, color -> lifecycleScope.launch {
                                    store.moveList(ids, name, color)
                                    scheduleTodoSync(true)
                                } },
                                events = mergedEvents,
                                tomorrowEvents = mergedTomorrowEvents,
                                weather = effectiveWeather,
                                settings = stored.settings,
                                syncedSnapshot = stored.syncedSnapshot,
                                completionHistory = stored.completionHistory,
                                diagnostics = diagnosticsState,
                                palette = palette,
                                reduceTransparency = effectiveReduceTransparency,
                                lastSyncLabel = lastSyncLabelState,
                                todayCalendarStatus = todayCalendarStatusState,
                                tomorrowCalendarStatus = tomorrowCalendarStatusState,
                                nowMillis = nowTickMillis,
                                quickCaptureRequest = quickCaptureRequestState,
                                onQuickCaptureConsumed = { quickCaptureRequestState = null },
                                onToggleLive = { enabled ->
                                    lifecycleScope.launch {
                                        store.updateSettings {
                                            it.copy(
                                                isLiveEnabled = enabled,
                                                dismissedDate = if (enabled) "" else it.dismissedDate
                                            )
                                        }
                                        if (enabled) {
                                            if (!LiveBriefingNotifier.hasNotificationPermission(this@MainActivity)) {
                                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                syncNow(forceIfDismissed = true)
                                            }
                                        } else {
                                            LiveBriefingNotifier.dismiss(this@MainActivity)
                                            refreshDiagnosticsOnly()
                                        }
                                    }
                                },
                                onRefreshNow = {
                                    syncNow(forceIfDismissed = true)
                                    Toast.makeText(this@MainActivity, "브리핑과 Now Bar를 갱신했습니다.", Toast.LENGTH_SHORT).show()
                                },
                                onRefreshWeather = {
                                    refreshWeatherNow(showToast = true)
                                },
                                onRequestCalendarPermission = {
                                    requestCalendarPermission()
                                },
                                onToggleTodo = { id ->
                                    lifecycleScope.launch {
                                        val current = pending[id]?.second
                                            ?: stored.allTodos.firstOrNull { it.id == id }?.isDone
                                            ?: return@launch
                                        val token = Any()
                                        pending = pending + (id to (token to !current))
                                        try {
                                            store.toggleTodo(id)
                                            scheduleTodoSync(true)
                                            withTimeoutOrNull(1000) {
                                                snapshotFlow { stored.allTodos }.first { rows ->
                                                    rows.firstOrNull { it.id == id }?.isDone != current
                                                }
                                            }
                                        } catch (e: java.io.IOException) {
                                            Toast.makeText(this@MainActivity, "저장 실패", Toast.LENGTH_SHORT).show()
                                        } finally {
                                            if (pending[id]?.first === token) pending = pending - id
                                        }
                                    }
                                },
                                onTogglePriority = { id ->
                                    lifecycleScope.launch {
                                        store.togglePriority(id)
                                        scheduleTodoSync(true)
                                    }
                                },
                                onDeleteTodo = { id ->
                                    lifecycleScope.launch {
                                        val deleted = store.deleteTodo(id)
                                        scheduleTodoSync(false)
                                        if (deleted != null) showDeleteUndoSnackbar(deleted, stored.settings.controls.undo)
                                    }
                                },
                                onCreateRows = { rows -> lifecycleScope.launch { store.addRows(rows); scheduleTodoSync(true) } },
                                onShift = { ids, date ->
                                    lifecycleScope.launch {
                                        val previous = store.shift(ids, date)
                                        if (previous.isNotEmpty()) {
                                            scheduleTodoSync(true)
                                            val label = if (date == "backlog") "보관함" else date
                                            val result = withTimeoutOrNull(stored.settings.controls.undo * 1000L) {
                                                snackbarHostState.showSnackbar(
                                                    message = "${previous.size}건 이동 · $label",
                                                    actionLabel = "되돌리기", duration = SnackbarDuration.Indefinite)
                                            }
                                            if (result == SnackbarResult.ActionPerformed) {
                                                store.shift(previous.keys, date, previous)
                                                scheduleTodoSync(true)
                                            }
                                        }
                                    }
                                },
                                onEditTodo = { draft ->
                                    lifecycleScope.launch {
                                        store.editTodo(draft)
                                        scheduleTodoSync(false)
                                    }
                                },
                                onAddTodo = { title, priority, due, isDailyRoutine, day, name, color ->
                                    lifecycleScope.launch {
                                        store.addTodo(title, priority, due, isDailyRoutine, day, name, color)
                                        scheduleTodoSync(true)
                                    }
                                },
                                onAddBulkTodos = { rawText, day, name, color ->
                                    val parsed = BriefingEngine.parseBulkTodos(rawText)
                                    lifecycleScope.launch {
                                        store.addTodosBulk(parsed, day, name, color)
                                        scheduleTodoSync(true)
                                    }
                                },
                                onCloseOutDay = { discardIds ->
                                    lifecycleScope.launch {
                                        store.closeOutDay(discardIds)
                                        scheduleTodoSync(false)
                                        Toast.makeText(
                                            this@MainActivity,
                                            "오늘 하루 마감을 기록했습니다.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onOpenScreen = { screen ->
                                    currentScreen = screen
                                    if (screen == AppScreen.DIAGNOSTICS) refreshDiagnosticsOnly()
                                }
                            )

                            AppScreen.LAYOUT -> LayoutCustomizeScreen(
                                settings = stored.settings,
                                palette = palette,
                                reduceTransparency = effectiveReduceTransparency,
                                onUpdateSettings = { transform ->
                                    lifecycleScope.launch {
                                        store.updateSettings(transform)
                                        syncNow(forceIfDismissed = false, includeExternalSync = false, includeTodoSync = false)
                                    }
                                },
                                onRefreshWeather = {
                                    refreshWeatherNow(showToast = true)
                                },
                                onBack = { currentScreen = AppScreen.BRIEFING }
                            )

                            AppScreen.DIAGNOSTICS -> DiagnosticsScreen(
                                diagnostics = diagnosticsState,
                                palette = palette,
                                reduceTransparency = effectiveReduceTransparency,
                                onRequestNotificationPermission = {
                                    requestNotificationPermission()
                                },
                                onOpenPromotionSettings = {
                                    openPromotionSettings()
                                },
                                onOpenChannelSettings = {
                                    openChannelSettings()
                                },
                                onOpenBatterySettings = {
                                    openBatterySettings()
                                },
                                onRefreshDiagnostics = {
                                    refreshDiagnosticsOnly()
                                    Toast.makeText(this@MainActivity, "진단 정보를 새로고침했습니다.", Toast.LENGTH_SHORT).show()
                                },
                                onBack = { currentScreen = AppScreen.BRIEFING }
                            )

                            AppScreen.SETTINGS -> SettingsScreen(
                                openDiagnostics={ currentScreen=AppScreen.DIAGNOSTICS; refreshDiagnosticsOnly() },
                                trash=stored.trash, restore={ task -> lifecycleScope.launch {
                                    store.restoreTodo(BriefingStore.DeletedTodo(task,0))
                                    scheduleTodoSync(true)
                                } },
                                settings = stored.settings,
                                diagnostics = diagnosticsState,
                                updaterState = updaterUiState,
                                briefingSyncState = briefingSyncUiState,
                                palette = palette,
                                reduceTransparency = effectiveReduceTransparency,
                                isPowerSaveMode = isPowerSaveMode,
                                canScheduleExactAlarms = canScheduleExactAlarmsState,
                                onUpdateSettings = { transform ->
                                    lifecycleScope.launch {
                                        store.updateSettings(transform)
                                        syncNow(forceIfDismissed = false, includeExternalSync = false, includeTodoSync = false)
                                    }
                                },
                                onApplyAndPostNow = {
                                    syncNow(forceIfDismissed = true, includeExternalSync = true)
                                    Toast.makeText(this@MainActivity, "Now Bar에 즉시 반영했습니다.", Toast.LENGTH_SHORT).show()
                                },
                                onPickMorningAlarmTime = {
                                    openMorningAlarmTimePicker(
                                        initialHour = stored.settings.morningAlarmHour,
                                        initialMinute = stored.settings.morningAlarmMinute
                                    )
                                },
                                onTestMorningAlarm = {
                                    testMorningBriefingAlarm()
                                },
                                onOpenExactAlarmSettings = {
                                    openExactAlarmSettings()
                                },
                                onSaveApiSyncAndPull = { url, authMode, bearer, cfId, cfSecret ->
                                    lifecycleScope.launch {
                                        secretStore.saveSecrets(bearer, cfId, cfSecret)
                                        refreshSecretUiState()
                                        store.updateSettings {
                                            it.copy(
                                                syncSourceMode = BriefingSyncSourceMode.HTTPS_API,
                                                syncFeedUrl = url,
                                                syncAuthMode = authMode
                                            )
                                        }
                                        syncExternalBriefingNow()
                                    }
                                },
                                onClearSyncSecrets = {
                                    secretStore.clearSecrets()
                                    refreshSecretUiState()
                                    Toast.makeText(this@MainActivity, "저장된 인증 토큰을 삭제했습니다.", Toast.LENGTH_SHORT).show()
                                },
                                onPickBriefingDocument = {
                                    briefingDocumentLauncher.launch(
                                        arrayOf("application/json", "text/markdown", "text/plain", "*/*")
                                    )
                                },
                                onSyncBriefingNow = {
                                    syncExternalBriefingNow()
                                },
                                onSaveTodoServer = { url, token ->
                                    saveTodoServerAndSync(url, token)
                                },
                                onSyncTodoServerNow = {
                                    syncTodoServerNow()
                                },
                                onDisableTodoServer = {
                                    lifecycleScope.launch {
                                        secretStore.clearTodoServerToken()
                                        store.updateSettings { it.copy(todoServerEnabled = false) }
                                        store.resetTodoServerBase()
                                        store.recordTodoServerStatus("투두 서버 연동을 껐습니다. 앱 할 일은 그대로 남아 있습니다.", failed = false)
                                        refreshSecretUiState()
                                    }
                                },
                                onClearSyncedBriefing = {
                                    lifecycleScope.launch {
                                        store.clearSyncedBriefing()
                                        syncNow(forceIfDismissed = false, includeExternalSync = false)
                                        Toast.makeText(this@MainActivity, "연동된 브리핑 데이터를 초기화했습니다.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onRequestCalendarPermission = {
                                    requestCalendarPermission()
                                },
                                onCheckUpdate = {
                                    checkGitHubUpdate()
                                },
                                onDownloadAndInstallUpdate = { release ->
                                    downloadAndInstall(release)
                                },
                                onOpenUnknownSourcesSettings = {
                                    openUnknownSourcesSettings()
                                },
                                onBack = { currentScreen = AppScreen.BRIEFING }
                            )
                        }
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                        )
                    }
                }
                }
            }
            }
        }
    }

    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    val (isBulk, cleaned) = BriefingEngine.parseSharedCaptureText(subject, sharedText)
                    if (cleaned.isNotBlank()) {
                        quickCaptureRequestState = QuickCaptureRequest(
                            id = System.currentTimeMillis(),
                            isBulk = isBulk,
                            initialText = cleaned
                        )
                    }
                }
            }
            ACTION_QUICK_ADD_TODO -> {
                quickCaptureRequestState = QuickCaptureRequest(
                    id = System.currentTimeMillis(),
                    isBulk = false,
                    initialText = ""
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        canScheduleExactAlarmsState = BriefingScheduler.canScheduleExactAlarms(applicationContext)
        lifecycleScope.launch {
            reloadCalendarEvents()
            refreshDiagnosticsOnly()
            // 알 수 없는 앱 설치 권한을 방금 허용하고 돌아온 경우 대기 중인 APK 자동 실행
            val pending = pendingApkFile
            if (pending != null && pending.exists() && packageManager.canRequestPackageInstalls()) {
                pendingApkFile = null
                updaterUiState = updaterUiState.copy(needsInstallPermission = false)
                GitHubReleaseUpdater.launchApkInstaller(this@MainActivity, pending)
            }
        }
    }

    /** 삭제 직후 5초 동안 되돌리기 스낵바를 보여준다. 새로 지우면 이전 스낵바는 닫고 새로 띄운다. */
    private fun showDeleteUndoSnackbar(deleted: BriefingStore.DeletedTodo, seconds: Int) {
        undoSnackbarJob?.cancel()
        snackbarHostState.currentSnackbarData?.dismiss()
        undoSnackbarJob = lifecycleScope.launch {
            val result = withTimeoutOrNull(seconds * 1000L) {
                snackbarHostState.showSnackbar(
                    message = "'${deleted.todo.title}' 삭제됨",
                    actionLabel = "되돌리기",
                    duration = SnackbarDuration.Indefinite
                )
            }
            if (result == SnackbarResult.ActionPerformed) {
                store.restoreTodo(deleted)
                scheduleTodoSync(false)
            }
        }
    }

    /** 기기 캘린더를 다시 읽고, 빈 목록이 "일정 없음"인지 "권한 없음·읽기 실패"인지 상태도 함께 둔다. */
    private suspend fun reloadCalendarEvents() {
        val today = CalendarRepository.loadTodayEventsResult(applicationContext)
        val tomorrow = CalendarRepository.loadTomorrowEventsResult(applicationContext)
        todayEventsState = today.events
        todayCalendarStatusState = today.status
        tomorrowEventsState = tomorrow.events
        tomorrowCalendarStatusState = tomorrow.status
    }

    private var todoSyncDelay: Job? = null
    private var needsExternal = false

    private fun scheduleTodoSync(external: Boolean) {
        needsExternal = needsExternal || external
        todoSyncDelay?.cancel()
        todoSyncDelay = lifecycleScope.launch {
            delay(750)
            val includeExternal = needsExternal
            needsExternal = false
            syncNow(false, includeExternal)
        }
    }

    // Main-thread entry points merge bursts into at most one follow-up pass.
    private var refreshingBriefing = false
    private var queuedRefresh = false
    private var queuedForce = false
    private var queuedExternal = false
    private var queuedTodos = false

    private fun syncNow(forceIfDismissed: Boolean, includeExternalSync: Boolean = true, includeTodoSync: Boolean = true) {
        queuedRefresh = true
        queuedForce = queuedForce || forceIfDismissed
        queuedExternal = queuedExternal || includeExternalSync
        queuedTodos = queuedTodos || includeTodoSync
        if (refreshingBriefing) return
        refreshingBriefing = true
        lifecycleScope.launch {
            try {
                while (queuedRefresh) {
                    val force = queuedForce
                    val external = queuedExternal
                    val todos = queuedTodos
                    queuedRefresh = false
                    queuedForce = false
                    queuedExternal = false
                    queuedTodos = false
                    reloadCalendarEvents()
                    BriefingScheduler.syncAndPost(applicationContext, force, external, todos)
                    lastSyncLabelState = "최근 갱신 ${SimpleDateFormat("HH:mm", Locale.KOREA).format(Date())}"
                    refreshDiagnosticsOnly()
                }
            } finally {
                refreshingBriefing = false
            }
        }
    }

    private fun refreshWeatherNow(showToast: Boolean = false) {
        lifecycleScope.launch {
            val result = BriefingScheduler.refreshWeatherIfNeeded(applicationContext, force = true)
            if (showToast) {
                val msg = if (result != null) {
                    "날씨를 갱신했습니다: ${result.formatCompactSummary()}"
                } else {
                    "날씨 정보를 불러오지 못했습니다. 네트워크를 확인해 주세요."
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openMorningAlarmTimePicker(initialHour: Int, initialMinute: Int) {
        TimePickerDialog(
            this,
            { _, hourOfDay, minute ->
                lifecycleScope.launch {
                    store.updateSettings {
                        it.copy(
                            morningAlarmEnabled = true,
                            morningAlarmHour = hourOfDay,
                            morningAlarmMinute = minute
                        )
                    }
                    syncNow(forceIfDismissed = false, includeExternalSync = false)
                    val formatted = BriefingEngine.formatAlarmTimeKorean(hourOfDay, minute)
                    Toast.makeText(
                        this@MainActivity,
                        "아침 브리핑 알람을 $formatted 로 설정했습니다.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            initialHour,
            initialMinute,
            false
        ).show()
    }

    private fun testMorningBriefingAlarm() {
        if (!LiveBriefingNotifier.hasNotificationPermission(this)) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        lifecycleScope.launch {
            val posted = BriefingScheduler.triggerMorningBriefingAlarm(applicationContext)
            val msg = if (posted) {
                "아침 브리핑 테스트 알림을 보냈습니다."
            } else {
                "알림 권한을 확인해 주세요."
            }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:$packageName")
            )
            if (runCatching { startActivity(intent) }.isSuccess) return
        }
        openAppDetailsSettings()
    }

    private fun syncExternalBriefingNow() {
        lifecycleScope.launch {
            briefingSyncUiState = briefingSyncUiState.copy(isSyncing = true)
            val outcome = BriefingScheduler.syncExternalBriefing(applicationContext, forceManual = true)
            briefingSyncUiState = briefingSyncUiState.copy(isSyncing = false)
            reloadCalendarEvents()
            BriefingScheduler.syncAndPost(
                applicationContext,
                forceIfDismissed = true,
                includeExternalSync = false
            )
            lastSyncLabelState = "최근 갱신 ${SimpleDateFormat("HH:mm", Locale.KOREA).format(Date())}"
            refreshDiagnosticsOnly()
            when (outcome) {
                is BriefingSyncOutcome.Success -> {
                    Toast.makeText(this@MainActivity, "뮤이 브리핑을 동기화해 Now Bar에 반영했습니다.", Toast.LENGTH_SHORT).show()
                }
                is BriefingSyncOutcome.Error -> {
                    Toast.makeText(this@MainActivity, outcome.message, Toast.LENGTH_LONG).show()
                }
                null -> Unit
            }
        }
    }

    private fun saveTodoServerAndSync(url: String, token: String) {
        val clean = TodoServerClient.normalizeBaseUrl(url)
        if (!clean.startsWith("https://", ignoreCase = true)) {
            Toast.makeText(this, "투두 서버 주소는 https://로 시작해야 합니다.", Toast.LENGTH_LONG).show()
            return
        }
        if (token.isBlank()) {
            Toast.makeText(this, "앱 토큰을 입력해 주세요.", Toast.LENGTH_LONG).show()
            return
        }
        lifecycleScope.launch {
            val previous = store.getState().settings
            if (previous.todoServerUrl.isNotBlank() && TodoServerClient.normalizeBaseUrl(previous.todoServerUrl) != clean) {
                // 다른 서버로 바꾸면 맞춘 기록을 지워 앱 할 일을 새 서버에 다시 올린다.
                store.resetTodoServerBase()
            }
            secretStore.saveTodoServerToken(token)
            store.updateSettings { it.copy(todoServerEnabled = true, todoServerUrl = clean) }
            refreshSecretUiState()
            syncTodoServerNow()
        }
    }

    private fun syncTodoServerNow() {
        if (briefingSyncUiState.isTodoServerSyncing) return
        lifecycleScope.launch {
            briefingSyncUiState = briefingSyncUiState.copy(isTodoServerSyncing = true)
            val outcome = try {
                BriefingScheduler.syncTodoServer(applicationContext, manual = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                TodoServerOutcome.Error("동기화 처리 실패 · ${e.javaClass.simpleName}", retryable = true)
            } finally {
                briefingSyncUiState = briefingSyncUiState.copy(isTodoServerSyncing = false)
            }
            BriefingScheduler.syncAndPost(applicationContext, includeExternalSync = false, includeTodoSync = false)
            val message = when (outcome) {
                is TodoServerOutcome.Success -> if (outcome.failedIds.isEmpty()) "투두 서버 동기화 완료 · 처리 ${outcome.pushed}건"
                    else "동기화 일부 실패 · ${outcome.failedIds.size}건"
                is TodoServerOutcome.Error -> outcome.message
                null -> "투두 서버 연동이 꺼져 있습니다."
            }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshSecretUiState() {
        briefingSyncUiState = briefingSyncUiState.copy(
            todoServerTokenPreview = secretStore.getTodoServerToken(),
            hasSavedSecrets = secretStore.hasAnySecret(),
            bearerTokenPreview = secretStore.getBearerToken(),
            cfClientIdPreview = secretStore.getCfAccessClientId(),
            cfClientSecretPreview = secretStore.getCfAccessClientSecret()
        )
    }

    private fun resolveDocumentDisplayName(uri: Uri): String {
        val cursor = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        }.getOrNull()
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = it.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "선택된 브리핑 파일"
    }

    private fun refreshDiagnosticsOnly(overrideState: StoredBriefingState? = null) {
        lifecycleScope.launch {
            val state = overrideState ?: store.getState()
            val now = System.currentTimeMillis()
            val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
            val mergedEvents = BriefingEngine.mergeEvents(todayEventsState, state.syncedSnapshot.events)
            val payload = BriefingEngine.buildNotificationPayload(
                todos = state.todos,
                events = mergedEvents,
                settings = state.settings,
                nowMillis = now,
                hourOfDay = hour,
                syncedSummaryLines = state.syncedSnapshot.summaryLines,
                syncedTitle = state.syncedSnapshot.title,
                syncedChipText = state.syncedSnapshot.chipText
            )
            diagnosticsState = LiveBriefingNotifier.readDiagnostics(this@MainActivity, payload)
        }
    }

    private fun requestNotificationPermission() {
        if (LiveBriefingNotifier.hasNotificationPermission(this)) {
            Toast.makeText(this, "이미 알림 권한이 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
            refreshDiagnosticsOnly()
            return
        }
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun requestCalendarPermission() {
        if (CalendarRepository.hasCalendarPermission(this)) {
            syncNow(forceIfDismissed = false)
            Toast.makeText(this, "캘린더 일정을 새로고침했습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
    }

    private fun openPromotionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val promoIntent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
            if (runCatching { startActivity(promoIntent) }.isSuccess) return
        }
        val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        if (runCatching { startActivity(fallback) }.isFailure) {
            openAppDetailsSettings()
        }
    }

    private fun openChannelSettings() {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, LiveBriefingNotifier.CHANNEL_ID)
        }
        if (runCatching { startActivity(intent) }.isFailure) {
            openAppDetailsSettings()
        }
    }

    private fun openBatterySettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (runCatching { startActivity(intent) }.isFailure) {
            openAppDetailsSettings()
        }
    }

    private fun openUnknownSourcesSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        if (runCatching { startActivity(intent) }.isFailure) {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        runCatching { startActivity(intent) }
    }

    private fun checkGitHubUpdate() {
        lifecycleScope.launch {
            updaterUiState = updaterUiState.copy(
                isChecking = true,
                statusMessage = "최신 버전을 확인하는 중..."
            )
            when (val outcome = GitHubReleaseUpdater.checkLatestRelease(this@MainActivity, BriefingSettings.DEFAULT_GITHUB_REPO, BuildConfig.VERSION_NAME)) {
                is UpdateCheckOutcome.Success -> {
                    val rel = outcome.release
                    val msg = when {
                        !rel.isNewerAvailable -> "현재 최신 버전(v${BuildConfig.VERSION_NAME})을 사용 중입니다. (최신 릴리스: ${rel.tagName})"
                        rel.apkDownloadUrl == null -> "새 버전(${rel.tagName})이 있지만 릴리스에 APK 파일이 첨부되지 않았습니다."
                        else -> "새 버전 ${rel.tagName} 업데이트가 준비되었습니다."
                    }
                    updaterUiState = updaterUiState.copy(
                        isChecking = false,
                        latestRelease = rel,
                        statusMessage = msg
                    )
                }
                is UpdateCheckOutcome.NoReleaseYet -> {
                    updaterUiState = updaterUiState.copy(
                        isChecking = false,
                        latestRelease = null,
                        statusMessage = outcome.message
                    )
                }
                is UpdateCheckOutcome.Error -> {
                    updaterUiState = updaterUiState.copy(
                        isChecking = false,
                        statusMessage = outcome.message
                    )
                }
            }
        }
    }

    private fun downloadAndInstall(release: ReleaseInfo) {
        lifecycleScope.launch {
            updaterUiState = updaterUiState.copy(
                isDownloading = true,
                downloadProgress = 0f,
                statusMessage = "APK 다운로드 중..."
            )
            val result = GitHubReleaseUpdater.downloadApk(
                context = applicationContext,
                release = release,
                onProgress = { progress ->
                    updaterUiState = updaterUiState.copy(downloadProgress = progress)
                }
            )
            result.onSuccess { file ->
                updaterUiState = updaterUiState.copy(
                    isDownloading = false,
                    downloadProgress = 1f
                )
                when (val launch = GitHubReleaseUpdater.launchApkInstaller(this@MainActivity, file)) {
                    InstallLaunchOutcome.Launched -> {
                        updaterUiState = updaterUiState.copy(
                            statusMessage = "설치 화면을 열었습니다. 업데이트 완료 후 Now Bar가 자동 복구됩니다."
                        )
                    }
                    InstallLaunchOutcome.NeedsInstallPermission -> {
                        pendingApkFile = file
                        updaterUiState = updaterUiState.copy(
                            needsInstallPermission = true,
                            statusMessage = "APK 설치를 위해 '출처를 알 수 없는 앱 설치' 권한을 허용해 주세요."
                        )
                    }
                    is InstallLaunchOutcome.Error -> {
                        updaterUiState = updaterUiState.copy(statusMessage = launch.message)
                    }
                }
            }.onFailure { ex ->
                val rawMsg = ex.localizedMessage.orEmpty()
                val safeMsg = if (rawMsg.isBlank() ||
                    rawMsg.contains("github", ignoreCase = true) ||
                    rawMsg.contains("http", ignoreCase = true)
                ) {
                    "APK 다운로드 중 오류가 발생했습니다. 네트워크를 확인해 주세요."
                } else {
                    rawMsg
                }
                updaterUiState = updaterUiState.copy(
                    isDownloading = false,
                    statusMessage = safeMsg
                )
            }
        }
    }
}
