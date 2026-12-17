package com.jungur1.todobriefing.model

import java.time.*
import com.google.gson.Gson

data class AlertPrefs(
    val updates:Int = 0, val times: Map<Int,Int> = emptyMap(), val quietStart:Int = -1, val quietEnd:Int = 7,
    val evening:Int = -1, val parts:List<String> = emptyList(), val privacy:Int = 0,
    val widgetTheme:String = "", val opacity:Int = 100, val scale:Int = 100
) {
    fun quiet(hour:Int):Boolean = when {
        quietStart<0 -> false
        quietStart<quietEnd -> hour in quietStart until quietEnd
        else -> hour>=quietStart || hour<quietEnd
    }
    fun next(now:ZonedDateTime, fallback:Int):Long? {
        for (delta in 0L..7L) {
            val date=now.toLocalDate().plusDays(delta)
            val minute=times[date.dayOfWeek.value] ?: fallback
            if(minute !in 0..1439) continue
            val at=date.atTime(minute/60,minute%60).atZone(now.zone)
            if(at>now) return at.toInstant().toEpochMilli()
        }
        return null
    }
    fun encode()=Gson().toJson(this)
    companion object {
        fun decode(s:String?)=runCatching { Gson().fromJson(s,AlertPrefs::class.java)?.copy() }.getOrNull() ?: AlertPrefs()
    }
}
