package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.BuildConfig
import com.jungur1.todobriefing.domain.TodoServerMerge
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.domain.ruleJson
import com.jungur1.todobriefing.domain.readRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class SyncMeta {
    var cursor: Long? = null
    val deleted = mutableSetOf<String>()
    var days: JSONObject? = null
}

sealed class TodoServerOutcome {
    data class Success(
        val todos: List<BriefingTodo>,
        val failedIds: Set<String>,
        val pushed: Int, val calendar: Boolean = true,
        val meta: SyncMeta = SyncMeta()
    ) : TodoServerOutcome()

    data class Error(val message: String, val retryable: Boolean, val httpCode: Int? = null, val timedOut: Boolean = false) : TodoServerOutcome()
}

/**
 * 전용 투두 서버(`todo-server/`, Cloudflare Worker) 동기화 클라이언트.
 * `POST {base}/api/sync` 한 번으로 바뀐 항목을 올리고 오늘 목록을 받는다.
 */
object TodoServerClient {

    private const val MAX_RESPONSE_BYTES = 16 * 1024 * 1024

    /** 사용자가 `/mcp`나 끝 슬래시까지 붙여 넣어도 서버 기본 주소로 맞춘다. */
    fun normalizeBaseUrl(raw: String): String {
        var url = raw.trim().trimEnd('/')
        for (suffix in listOf("/mcp", "/api/sync", "/api/todos", "/api")) {
            if (url.endsWith(suffix, ignoreCase = true)) {
                url = url.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        return url
    }

    fun buildRequestBody(today: String, push: TodoServerMerge.Push): JSONObject {
        val upserts = JSONArray()
        push.upserts.forEach { todo ->
            upserts.put(
                JSONObject().apply {
                    put("id", todo.id)
                    put("title", todo.title)
                    put("details", JSONObject().apply {
                        with(todo.details) {
                            put("weekdays", JSONArray(weekdays.toList()))
                            put("monthDay", monthDay)
                            put("rule", rule?.ruleJson() ?: JSONObject.NULL); put("skip",skip)
                            put("completedDates", JSONArray(completedDates.toList()))
                            put("skippedDates", JSONArray(skippedDates.toList()))
                            put("status",status)
                            put("emoji",emoji)
                            put("elapsed",elapsed)
                            put("started",started)
                            put("steps",JSONArray(steps.map { JSONObject().put("label",it.label).put("checked",it.checked) }))
                        }
                    })
                    todo.memo?.let { put("memo", it) }
                    put("done", todo.isDone)
                    put("priority", todo.isPriority)
                    put("list", todo.listName ?: JSONObject.NULL)
                    put("listColor", todo.listColor)
                    put("routine", todo.isDailyRoutine)
                    put("due", todo.due?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                    todo.date?.takeIf { it.isNotBlank() }?.let { put("date", if(it=="backlog") JSONObject.NULL else it) }
                    put("createdAt", todo.createdAt)
                }
            )
        }
        push.doneOnly.forEach { id ->
            upserts.put(JSONObject().apply { put("id", id); put("done", true) })
        }
        return JSONObject().apply {
            put("today", today)
            put("planner", true)
            put("includeReminders", true)
            put("calendar", true)
            put("upserts", upserts)
            put("deletes", JSONArray(push.deletes))
        }
    }

    fun parseResponse(body: String): Pair<List<BriefingTodo>, Set<String>> {
        val root = JSONObject(body)
        val array = root.optJSONArray("todos") ?: JSONArray()
        val todos = buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                add(
                    BriefingTodo(
                        id = id,
                        title = title,
                        isDone = obj.optBoolean("done", false),
                        isPriority = obj.optBoolean("priority", false),
                        due = obj.optString("due").takeIf { !obj.isNull("due") }?.trim()?.ifEmpty { null },
                        isDailyRoutine = obj.optBoolean("routine", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        hasServerDetails = obj.has("details"),
                        details = (obj.optJSONObject("details") ?: JSONObject()).run {
                            fun dates(key:String) = optJSONArray(key)?.let { a -> List(a.length()){ a.getString(it) }.toSet() }.orEmpty()
                            com.jungur1.todobriefing.model.TaskDetails(
                                weekdays=optJSONArray("weekdays")?.let { a -> List(a.length()){ a.getInt(it) }.toSet() }.orEmpty(),
                                rule=readRule(), monthDay=optInt("monthDay"), skip=optString("skip"), status=optString("status"),
                                emoji=optString("emoji"), elapsed=optLong("elapsed"), started=optLong("started"),
                                completedDates=dates("completedDates"), skippedDates=dates("skippedDates"),
                                steps=optJSONArray("steps")?.let { a -> List(a.length()){ i ->
                                    val step=a.getJSONObject(i)
                                    com.jungur1.todobriefing.model.Step(step.getString("label"),step.optBoolean("checked"))
                                } }.orEmpty())
                        },
                        memo = obj.optString("memo").takeUnless { obj.isNull("memo") },
                        date = if(obj.has("date") && obj.isNull("date")) "backlog" else obj.optString("date").trim().ifEmpty { null },
                        reminder = obj.optJSONArray("reminder")?.let { times ->
                            List(times.length()) { times.optString(it) }
                        }.orEmpty(),
                        listColor = obj.optInt("listColor", -1).takeIf { it in 0..7 },
                    listName = obj.optString("list").takeUnless { obj.isNull("list") }?.trim()?.ifEmpty { null }
                    )
                )
            }
        }
        val failed = mutableSetOf<String>()
        root.optJSONObject("applied")?.optJSONArray("errors")?.let { errors ->
            for (i in 0 until errors.length()) {
                errors.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }?.let(failed::add)
            }
        }
        return todos to failed
    }

    suspend fun sync(
        baseUrl: String,
        token: String,
        today: String,
        push: TodoServerMerge.Push,
        since: Long? = null, refreshWindow: Boolean = false, selected: String? = null, month: String? = null
    ): TodoServerOutcome = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        if (!base.startsWith("https://", ignoreCase = true)) {
            return@withContext TodoServerOutcome.Error("투두 서버 주소는 https://만 허용됩니다.", retryable = false)
        }
        if (token.isBlank()) {
            return@withContext TodoServerOutcome.Error("투두 서버 토큰을 입력해 주세요.", retryable = false)
        }
        val url = runCatching { URL("$base/api/sync") }.getOrNull()
            ?: return@withContext TodoServerOutcome.Error("투두 서버 주소 형식이 올바르지 않습니다.", retryable = false)
        runCatching {
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 8_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "TodoBriefing/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
            }
            try {
                conn.outputStream.use { it.write(buildRequestBody(today, push).apply {
                    put("scoped", true)
                    put("since", since)
                    put("refreshWindow", refreshWindow)
                    put("selected", selected)
                    put("month", month)
                }.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                when {
                    code == 401 || code == 403 ->
                        return@runCatching TodoServerOutcome.Error("투두 서버 인증 실패($code): 토큰을 확인해 주세요.", retryable = false)
                    code !in 200..299 ->
                        return@runCatching TodoServerOutcome.Error("투두 서버 응답 오류($code)", retryable = code >= 500, httpCode = code)
                }
                val meta = SyncMeta()
                val (todos, failed, calendar) = try {
                    readSync(conn.inputStream, meta)
                } catch (e: ResponseTooLarge) {
                    return@runCatching TodoServerOutcome.Error(
                        "투두 서버 응답이 너무 큽니다. 최소 ${e.size} B / 상한 $MAX_RESPONSE_BYTES B", retryable = false
                    )
                }
                if (calendar) TodoServerOutcome.Success(todos, failed, push.upserts.size + push.deletes.size + push.doneOnly.size, meta = meta)
                else {
                    // Older servers ignore list/date changes and omit future rows.
                    val received = todos.associateBy { it.id }
                    val pending = push.upserts.filter { local ->
                        val remote = received[local.id]
                        remote == null || (local.date != null && local.date != remote.date) ||
                            (local.memo != null && local.memo.trim() != remote.memo.orEmpty()) || local.listName != remote.listName || local.listColor != null
                    }
                    TodoServerOutcome.Success(todos, failed + pending.map { it.id }, push.upserts.size - pending.size, false)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { e ->
            when (e) {
                is kotlinx.coroutines.CancellationException -> throw e
                is java.net.SocketTimeoutException -> TodoServerOutcome.Error(
                    "투두 서버 응답이 늦어 동기화를 중단했습니다. 다음 동기화 때 이어서 시도합니다.",
                    retryable = true, timedOut = true)
                else -> TodoServerOutcome.Error("투두 서버 연결 실패: ${e.javaClass.simpleName}", retryable = true)
            }
        }
    }

    internal class ResponseTooLarge(val size: Int) : java.io.IOException()

    internal fun readSync(input: InputStream, meta: SyncMeta = SyncMeta()): Triple<List<BriefingTodo>, Set<String>, Boolean> {
        val limited = object : FilterInputStream(input) {
            private var total = 0
            private fun count(n: Int) {
                if (n > 0) total += n
                if (total > MAX_RESPONSE_BYTES) throw ResponseTooLarge(total)
            }
            override fun read() = super.read().also { if (it >= 0) count(1) }
            override fun read(b: ByteArray, off: Int, len: Int) =
                super.read(b, off, len).also { count(it) }
        }
        val todos = mutableListOf<BriefingTodo>()
        var failed = emptySet<String>()
        var calendar = false
        var found = false
        JsonReader(limited.reader(Charsets.UTF_8)).use { reader ->
            reader.strictness = Strictness.STRICT
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "cursor" -> meta.cursor = reader.nextLong()
                    "days" -> meta.days = JSONObject(JsonParser.parseReader(reader).toString())
                    "tombstones" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val row = JsonParser.parseReader(reader).asJsonObject
                            if (row.get("deleted_at")?.asLong != null) meta.deleted.add(row.get("id").asString)
                        }
                        reader.endArray()
                    }
                    "calendar" -> calendar = reader.nextBoolean()
                    "todos" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val row = JsonParser.parseReader(reader)
                            todos.addAll(parseResponse("""{"todos":[$row]}""").first)
                        }
                        reader.endArray()
                        found = true
                    }
                    "applied" -> failed = parseResponse("""{"applied":${JsonParser.parseReader(reader)}}""").second
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            require(found && reader.peek() == JsonToken.END_DOCUMENT)
        }
        return Triple(todos, failed, calendar)
    }
}