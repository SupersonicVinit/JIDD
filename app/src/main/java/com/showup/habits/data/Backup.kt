package com.showup.habits.data

import org.json.JSONArray
import org.json.JSONObject

data class Backup(val habits: List<Habit>, val entries: List<Entry>, val settings: Settings)

fun Backup.toJson(): String = JSONObject().apply {
    put("app", "showup"); put("version", 1)
    put("settings", JSONObject().apply {
        put("pushStart", settings.pushStart); put("alarmAfter", settings.alarmAfter)
        put("repeatEvery", settings.repeatEvery); put("quietFrom", settings.quietFrom); put("rescueFrom", settings.rescueFrom); put("stronger", settings.stronger)
    })
    put("habits", JSONArray(habits.map { h ->
        JSONObject().apply {
            put("id", h.id); put("name", h.name); put("type", h.type.name); put("target", h.target)
            put("unit", h.unit); put("tiny", h.tiny); h.pushStart?.let { put("pushStart", it) }; put("createdDay", h.createdDay)
        }
    }))
    put("entries", JSONArray(entries.map { e ->
        JSONObject().apply {
            put("habitId", e.habitId); put("day", e.day); put("status", e.status.name)
            put("amount", e.amount); put("reason", e.reason)
        }
    }))
}.toString(1)

/** Throws on anything that is not a complete backup, so a bad file never reaches the database. */
fun parseBackup(text: String): Backup {
    val o = JSONObject(text)
    require(o.optString("app") == "showup") { "Not a Show Up backup" }
    require(o.getInt("version") == 1) { "Made by a newer version of the app" }
    val hs = o.getJSONArray("habits").objects().map {
        Habit(
            it.getLong("id"), it.getString("name"), HabitType.valueOf(it.getString("type")), it.getInt("target"),
            it.getString("unit"), it.getString("tiny"), if (it.has("pushStart")) it.getInt("pushStart") else null, it.getLong("createdDay"),
        )
    }
    val es = o.getJSONArray("entries").objects().map {
        Entry(it.getLong("habitId"), it.getLong("day"), Status.valueOf(it.getString("status")), it.getInt("amount"), it.getString("reason"))
    }
    val ids = hs.map { it.id }
    require(ids.toSet().size == ids.size && ids.all { it > 0 }) { "Damaged habit list" }
    require(es.all { it.habitId in ids } && es.distinctBy { it.habitId to it.day }.size == es.size) { "Damaged history" }
    val s = o.getJSONObject("settings")
    return Backup(hs, es, Settings(s.getInt("pushStart"), s.getInt("alarmAfter"), s.getInt("repeatEvery"), s.getInt("quietFrom"), s.getInt("rescueFrom"), s.optBoolean("stronger", true)))
}

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
