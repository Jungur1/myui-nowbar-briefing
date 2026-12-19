package com.jungur1.todobriefing.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.TimePalettes
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ko-rKR-w411dp-h915dp")
class CategoryUiTest {
    @get:Rule val ui = createComposeRule()
    private val palette = TimePalettes.forSlot(TimeOfDaySlot.NIGHT)
    private val day = BriefingEngine.formatTodayDateKey()
    private var added = ""
    private var moved = ""
    private fun tasks() {
        val rows = listOf(BriefingTodo("one","세탁하기",listName="집",listColor=2,date=day),
            BriefingTodo("two","발표 준비",listName="학교",date=day))
        val prefs = BriefingSettings(bottomTabs=true, todoServerEnabled=false,
            controls=Controls(start="CALENDAR",tap=RowAction.CATEGORY))
        ui.setContent {
            MaterialTheme {
                BriefingScreen({}, {_,_->}, rows, { ids,name,_-> moved=ids.single()+":"+name },
                    emptyMap(),emptyList(),rows,emptyList(),emptyList(),null,prefs,SyncedBriefingSnapshot(),
                    diagnostics=null,palette=palette,reduceTransparency=true,lastSyncLabel="",
                    onToggleLive={},onRefreshNow={},onRefreshWeather={},onRequestCalendarPermission={},
                    onToggleTodo={ fail("Unexpected toggle") },onTogglePriority={},onDeleteTodo={},
                    onCreateRows={},onShift={_,_->},onEditTodo={},
                    onAddTodo={title,_,_,_,date,name,color -> added="$title/$date/$name/$color"},
                    onAddBulkTodos={_,_,_,_,_,_->}, onOpenScreen={})
            }
        }
    }
    private fun reveal(matcher: SemanticsMatcher) {
        ui.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(matcher)
    }
    @Test fun addFromHeader() {
        tasks()
        reveal(hasContentDescription("집에 추가"))
        ui.onNodeWithContentDescription("집에 추가").performClick()
        ui.onNodeWithText("할 일 내용").performTextInput("새 할 일")
        ui.onNodeWithText("추가하고 Now Bar 반영").performScrollTo().performClick()
        ui.runOnIdle { assertEquals("새 할 일/$day/집/2",added) }
    }
    @Test fun foldWithoutAdding() {
        tasks()
        reveal(hasContentDescription("집 접기"))
        ui.onNodeWithContentDescription("집 접기").performClick()
        ui.onNodeWithContentDescription("집 펼치기").assertExists()
        ui.onNodeWithText("할 일 내용").assertDoesNotExist()
        ui.onNodeWithContentDescription("집 펼치기").performClick()
        ui.onNodeWithContentDescription("집 접기").assertExists()
    }
    @Test fun moveSingleTask() {
        tasks()
        val task = com.jungur1.todobriefing.domain.KoreanLineBreak.keepWords("세탁하기")
        reveal(hasText(task))
        ui.onNodeWithText(task).performClick()
        ui.onAllNodes(hasText("학교") and hasClickAction()).onLast().performClick()
        ui.onNodeWithText("변경").performClick()
        ui.runOnIdle { assertEquals("one:학교",moved) }
    }
    @Test fun advancedFromSearch() {
        ui.setContent {
            MaterialTheme {
                SettingsScreen({},emptyList(),{},BriefingSettings(),null,UpdaterUiState(),BriefingSyncUiState(),
                    palette,true,false,true,{},{},{},{},{},{_,_,_,_,_->},{},{},{},{},{_,_->},{},{},{},{},{},{})
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput("GitHub")
        ui.onNodeWithText("고급 옵션").performClick()
        ui.onNodeWithText("투두 서버").assertExists()
        reveal(hasText("GitHub 인증"))
        ui.onNodeWithText("GitHub 인증").assertIsDisplayed()
    }
    @Test fun updateButton() {
        var clicked = false
        val release = com.jungur1.todobriefing.updater.ReleaseInfo("v2.0.0","2.0.0","","",true,
            com.jungur1.todobriefing.updater.UpdateAsset("test", 3, "test"))
        ui.setContent {
            MaterialTheme {
                SettingsScreen({},emptyList(),{},BriefingSettings(),null,UpdaterUiState(latestRelease = release),BriefingSyncUiState(),
                    palette,true,false,true,{},{},{},{},{},{_,_,_,_,_->},{},{},{},{},{_,_->},{},{},{},{},{},{},onInstallUpdate = { clicked = true })
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput("릴리스")
        ui.onNodeWithText("앱 업데이트").performClick()
        reveal(hasText("v2.0.0 다운로드 및 설치"))
        ui.onNodeWithText("v2.0.0 다운로드 및 설치").performClick()
        ui.runOnIdle { assertTrue(clicked) }
    }
    private fun settingsHome(initial: BriefingSettings = BriefingSettings()) {
        ui.setContent {
            MaterialTheme {
                SettingsScreen({},emptyList(),{},initial,null,UpdaterUiState(),BriefingSyncUiState(),
                    palette,true,false,true,{},{},{},{},{},{_,_,_,_,_->},{},{},{},{},{_,_->},{},{},{},{},{},{})
            }
        }
    }

    @Test fun gestureGroupsAndBack() {
        settingsHome()
        ui.onNode(hasSetTextAction()).performTextInput("제스처")
        ui.onNodeWithText("누르기와 스와이프").performClick()
        ui.onNodeWithText("한 번 누르기").assertDoesNotExist()
        ui.onNodeWithText("누르기 동작").performClick()
        ui.onNodeWithText("한 번 누르기").performClick()
        ui.onNodeWithText("닫기").performClick()
        ui.onNodeWithContentDescription("뒤로").performClick()
        ui.onNodeWithText("밀기 동작").assertExists()
        ui.onNodeWithText("한 번 누르기").assertDoesNotExist()
    }

    @Test fun calendarSingleChoice() {
        settingsHome()
        ui.onNode(hasSetTextAction()).performTextInput("주 시작")
        ui.onNodeWithText("달력").performClick()
        ui.onNodeWithText("달력 구성").performClick()
        ui.onNodeWithText("주 시작 요일").performClick()
        ui.onAllNodesWithText("월요일").onLast().assertExists()
        ui.onAllNodesWithText("일요일").onLast().assertExists()
    }

    @Test fun advancedShortcutReturnsToUpdate() {
        settingsHome()
        ui.onNode(hasSetTextAction()).performTextInput("릴리스")
        ui.onNodeWithText("앱 업데이트").performClick()
        ui.onNodeWithText("고급 옵션에서 GitHub 인증 관리").performClick()
        ui.onNodeWithText("토큰 저장").assertExists()
        ui.onNodeWithText("투두 서버").assertDoesNotExist()
        ui.onNodeWithContentDescription("뒤로").performClick()
        ui.onNodeWithText("업데이트 확인").assertExists()
    }

    @Test fun driveShowsRecoveryInsteadOfRawException() {
        settingsHome(BriefingSettings(syncSourceMode = BriefingSyncSourceMode.DOCUMENT_FILE,
            syncDocumentName = "briefing.json", syncDocumentUri = "content://test/document/1",
            lastBriefingSyncErrorKind = BriefingSyncErrorKind.CONFIG,
            lastBriefingSyncStatus = "파일 읽기 실패: SecurityException"))
        ui.onNode(hasSetTextAction()).performTextInput("Drive")
        ui.onNodeWithText("뮤이 브리핑").performClick()
        ui.onNodeWithText("briefing.json").assertExists()
        ui.onNodeWithText("파일 다시 선택").assertIsEnabled()
        reveal(hasText("파일 읽기 권한을 확인", substring = true))
        ui.onNodeWithText("SecurityException", substring = true).assertDoesNotExist()
    }

    @Test fun plannerCalendarReturnsThroughBothLevels() {
        settingsHome()
        ui.onNode(hasSetTextAction()).performTextInput("자동 이월")
        ui.onNodeWithText("플래너와 기록").performClick()
        ui.onNodeWithText("달력").performClick()
        ui.onNodeWithText("색상과 목록").performClick()
        ui.onNodeWithContentDescription("뒤로").performClick()
        ui.onNodeWithText("날짜별 표시").assertExists()
        ui.onNodeWithContentDescription("뒤로").performClick()
        ui.onNodeWithText("휴지통").assertExists()
    }

    @Test fun multiSelectionKeepsDialogOpen() {
        val selected = androidx.compose.runtime.mutableStateOf(listOf("학교"))
        ui.setContent {
            MaterialTheme {
                MultipleOptions("제외할 목록", listOf("학교", "집"), selected.value, palette) { name ->
                    selected.value = if (name in selected.value) selected.value - name else selected.value + name
                }
            }
        }
        ui.onNodeWithText("제외할 목록").performClick()
        ui.onNodeWithText("집").performClick()
        ui.onNodeWithText("학교").performClick()
        ui.onNodeWithText("완료").performClick()
        ui.runOnIdle { assertEquals(listOf("집"), selected.value) }
    }
}
