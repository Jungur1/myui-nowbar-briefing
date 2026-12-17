package com.jungur1.todobriefing.domain

import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate

internal fun Series.ruleJson() = JSONObject().put("kind",cadence.name)
    .put("start",start.toString()).put("end",end.toString()).put("interval",interval)
    .put("days",JSONArray(days.sorted()))

internal fun JSONObject.readRule():Series? = optJSONObject("rule")?.let { r ->
    val days=r.getJSONArray("days")
    Series(LocalDate.parse(r.getString("start")), LocalDate.parse(r.getString("end")),
        Cadence.valueOf(r.getString("kind")),r.getInt("interval"), List(days.length()){days.getInt(it)}.toSet())
}
