package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.model.*
import com.google.gson.Gson
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import kotlinx.coroutines.*

internal data class PortableProfile(
    val theme:String, val mode:String, val compact:Boolean, val bottomTabs:Boolean, val weather:Boolean,
    val scene:Boolean, val reports:Boolean, val accent:String, val scale:Int, val radius:Int, val gap:Int,
    val shadow:Int, val alpha:Int, val motion:Int, val week:Boolean, val monday:Boolean, val limit:Int, val steps:Boolean
) {
    fun applyTo(s:BriefingSettings):BriefingSettings {
        require(VisualTheme.entries.any { it.key==theme } && accent.matches(Regex("([0-9a-fA-F]{6})?")))
        require(scale in 90..130 && radius in -1..36 && gap in 0..24 && shadow in -1..12 &&
            (alpha==0 || alpha in 55..100) && motion in 0..200 && limit in 1..30)
        return s.copy(visualTheme=VisualTheme.restore(theme),themeMode=ThemeMode.valueOf(mode),
            compactTodoLayout=compact,bottomTabs=bottomTabs,showWeather=weather,weatherScene=scene,showReports=reports,
            personal=s.personal.copy(accent=accent,scale=scale,radius=radius,gap=gap,shadow=shadow,alpha=alpha,motion=motion),
            planner=s.planner.copy(week=week,monday=monday,steps=steps), controls=s.controls.copy(limit=limit))
    }
    fun encode()=Gson().toJson(this)
    companion object {
        fun from(s:BriefingSettings) = with(s) { PortableProfile(visualTheme.key,themeMode.name,compactTodoLayout,
            bottomTabs,showWeather,weatherScene,showReports,personal.accent,personal.scale,personal.radius,personal.gap,
            personal.shadow,personal.alpha,personal.motion,planner.week,planner.monday,controls.limit,planner.steps) }
        fun decode(text:String):PortableProfile {
            require(text.length<=8192)
            val gson=Gson()
            val obj=com.google.gson.JsonParser.parseString(text).asJsonObject
            val result=gson.fromJson(obj,PortableProfile::class.java)
            require(obj==gson.toJsonTree(result))
            result.applyTo(BriefingSettings())
            return result
        }
    }
}

internal data class RemoteProfile(val revision:Int,val profile:PortableProfile?,val cadence:Int,val retention:Int,val conflict:Boolean)

internal suspend fun profileRequest(url:String,token:String,send:RemoteProfile?=null) = withContext(Dispatchers.IO) {
    val base=TodoServerClient.normalizeBaseUrl(url)
    require(base.startsWith("https://",true) && token.isNotBlank())
    val conn=URL("$base/api/preferences").openConnection() as HttpURLConnection
    try {
        conn.instanceFollowRedirects=false
        conn.connectTimeout=7000
        conn.readTimeout=9000
        conn.setRequestProperty("Authorization","Bearer ${token.trim()}")
        if (send!=null) {
            conn.requestMethod="POST"
            conn.doOutput=true
            conn.setRequestProperty("Content-Type","application/json")
            val payload=JSONObject().put("revision",send.revision).put("profile",JSONObject(requireNotNull(send.profile).encode()))
                .put("cadence",send.cadence).put("retention",send.retention)
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }
        }
        val status=conn.responseCode
        check(status==200 || status==409) { "HTTP $status" }
        val bytes=(if(status==409) conn.errorStream else conn.inputStream).use { it.readNBytes(16385) }
        require(bytes.size<=16384)
        val reply=JSONObject(String(bytes,Charsets.UTF_8))
        if(send!=null && status==200) send.copy(revision=reply.getInt("revision"),conflict=false)
        else RemoteProfile(reply.getInt("revision"),reply.optJSONObject("profile")?.let { PortableProfile.decode(it.toString()) },
            reply.getInt("cadence"),reply.getInt("retention"),status==409)
    } finally { conn.disconnect() }
}
