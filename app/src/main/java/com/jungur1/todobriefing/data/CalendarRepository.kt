package com.jungur1.todobriefing.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.CalendarLoad
import com.jungur1.todobriefing.model.CalendarLoadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

object CalendarRepository {

    fun hasCalendarPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadTodayEvents(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CalendarEvent> = loadTodayEventsResult(context, nowMillis).events

    suspend fun loadTomorrowEvents(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CalendarEvent> = loadTomorrowEventsResult(context, nowMillis).events

    /** 오늘 일정 + 조회 상태(정상·권한 없음·읽기 실패). 화면이 빈 목록을 "일정 없음"으로 오해하지 않게 한다. */
    suspend fun loadTodayEventsResult(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarLoad = loadEventsForDayOffset(context, dayOffset = 0, nowMillis = nowMillis)

    suspend fun loadTomorrowEventsResult(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarLoad = loadEventsForDayOffset(context, dayOffset = 1, nowMillis = nowMillis)

    private suspend fun loadEventsForDayOffset(
        context: Context,
        dayOffset: Int,
        nowMillis: Long
    ): CalendarLoad = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            return@withContext CalendarLoad(emptyList(), CalendarLoadStatus.NO_PERMISSION)
        }

        val startOfDay = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfDay = Calendar.getInstance().apply {
            timeInMillis = startOfDay
            add(Calendar.DAY_OF_YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }.timeInMillis

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startOfDay)
        ContentUris.appendId(builder, endOfDay)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION
        )

        val results = mutableListOf<CalendarEvent>()
        val queried = runCatching {
            val opened = context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            ) ?: error("캘린더 제공자가 응답하지 않음")
            opened.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val idxLocation = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)

                while (cursor.moveToNext()) {
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle)?.trim().orEmpty() else ""
                    if (title.isEmpty()) continue
                    val id = if (idxId >= 0) cursor.getLong(idxId) else 0L
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else startOfDay
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else begin
                    val allDay = if (idxAllDay >= 0) cursor.getInt(idxAllDay) == 1 else false
                    val location = if (idxLocation >= 0) cursor.getString(idxLocation)?.trim()?.takeIf { it.isNotEmpty() } else null

                    results += CalendarEvent(
                        id = id,
                        title = title,
                        startMillis = begin,
                        endMillis = end,
                        isAllDay = allDay,
                        location = location
                    )
                }
            }
        }

        if (queried.isFailure) {
            // 조회 중 권한이 철회됐으면(SecurityException) 권한 없음으로, 그 밖은 읽기 실패로 알린다.
            val status = if (queried.exceptionOrNull() is SecurityException) {
                CalendarLoadStatus.NO_PERMISSION
            } else {
                CalendarLoadStatus.FAILED
            }
            return@withContext CalendarLoad(emptyList(), status)
        }
        CalendarLoad(results.distinctBy { "${it.id}_${it.startMillis}" }, CalendarLoadStatus.OK)
    }
}
