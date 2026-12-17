package com.jungur1.todobriefing.domain

import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate

internal fun Series.ruleJson() = JSONObject().put("kind",cadence.name)
    .put("start",start.toString()).put("end",end.toString()).put("interval",interval)
    .put("days",JSONArray(days.sorted()))

// 규칙 하나가 깨져도 전체 목록 파싱이 실패해 저장 시 할 일이 지워지지 않도록 null로 넘긴다.
internal fun JSONObject.readRule():Series? = optJSONObject("rule")?.let { r -> runCatching {
    val days=r.getJSONArray("days")
    Series(LocalDate.parse(r.getString("start")), LocalDate.parse(r.getString("end")),
        Cadence.valueOf(r.getString("kind")),r.getInt("interval"), List(days.length()){days.getInt(it)}.toSet())
}.getOrNull() }
