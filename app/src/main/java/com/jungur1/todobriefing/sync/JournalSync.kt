package com.jungur1.todobriefing.sync

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal suspend fun syncJournal(context: Context, url: String, token: String) = withContext(Dispatchers.IO) {
    val prefs = context.getSharedPreferences("journal",0)
    val base = TodoServerClient.normalizeBaseUrl(url)
    require(base.startsWith("https://", true))
    val state = context.getSharedPreferences("journal-sync-$base".replace("/", "_"),0)
    val pending = prefs.all.filter { (day,note) ->
        day.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && note is String && note != state.getString(day,null)
    }.entries.chunked(50).iterator()
    var cursor = ""
    var more = true
    var conflict = false
    do {
        val changes = JSONArray()
        if (pending.hasNext()) for ((day,note) in pending.next()) {
            changes.put(JSONObject().put("date",day).put("note",note).put("revision",state.getLong("rev$day",0)))
        }
        val conn = URL("$base/api/journals").openConnection() as HttpURLConnection
        val response = try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Authorization","Bearer ${token.trim()}")
            conn.setRequestProperty("Content-Type","application/json")
            val body = JSONObject().put("changes",changes).put("since",cursor)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally { conn.disconnect() }
        val entries = response.getJSONArray("entries")
        more = entries.length() == 50
        withContext(Dispatchers.Main) {
            for (rows in listOf(response.getJSONArray("saved"), entries)) {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val day = row.getString("date")
                    val note = row.getString("note")
                    if (rows === entries) {
                        cursor = day
                        val local = prefs.getString(day,null)
                        val old = state.getString(day,null)
                        if (local == null || local == old) prefs.edit().putString(day,note).apply()
                        else if (local != note && old != note) {
                            // Preserve both versions locally until the next upload.
                            prefs.edit().putString(day,local+"\n\n[서버 일기]\n"+note).apply()
                            conflict = true
                        }
                    }
                    state.edit().putString(day,note).putLong("rev$day",row.getLong("revision")).apply()
                }
            }
        }
    } while (more || pending.hasNext())
    if (conflict) " · 일기 두 버전 보관" else ""
}
