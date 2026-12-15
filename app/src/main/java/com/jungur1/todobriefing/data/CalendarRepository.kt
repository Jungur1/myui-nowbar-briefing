package com.jungur1.todobriefing.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.jungur1.todobriefing.model.CalendarEvent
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
    ): List<CalendarEvent> = loadEventsForDayOffset(context, dayOffset = 0, nowMillis = nowMillis)

    suspend fun loadTomorrowEvents(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CalendarEvent> = loadEventsForDayOffset(context, dayOffset = 1, nowMillis = nowMillis)

    private suspend fun loadEventsForDayOffset(
        context: Context,
        dayOffset: Int,
        nowMillis: Long
    ): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) return@withContext emptyList()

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
        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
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

        results.distinctBy { "${it.id}_${it.startMillis}" }
    }
}
