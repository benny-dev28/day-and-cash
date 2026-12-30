package io.github.bennydev28.dayandcash

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What the phone remembers: tasks that can ring, what has rung, snoozes and alarm choices. */
class Store(private val c: Context) {
    private val p = c.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    var tasks: JSONArray
        get() = array("tasks")
        set(v) = p.edit().putString("tasks", v.toString()).apply()
    var queue: List<Ring>
        get() = Ring.list(array("queue"))
        set(v) = p.edit().putString("queue", Ring.array(v).toString()).commit().let { }
    var snoozes: List<Ring>
        get() = Ring.list(array("snoozes"))
        set(v) = p.edit().putString("snoozes", Ring.array(v).toString()).commit().let { }
    var auth: JSONObject?
        get() = p.getString("auth", null)?.let { JSONObject(it) }
        set(v) = p.edit().putString("auth", v?.toString()).apply()
    var loud: Boolean
        get() = p.getBoolean("loud", true)
        set(v) = p.edit().putBoolean("loud", v).apply()
    var snoozeMinutes: Int
        get() = p.getInt("snooze", 5)
        set(v) = p.edit().putInt("snooze", v).apply()
    var soundName: String
        get() = p.getString("soundName", null) ?: "Day and cash alarm"
        set(v) = p.edit().putString("soundName", v).apply()
    var theme: String
        get() = p.getString("theme", "")!!
        set(v) = p.edit().putString("theme", v).apply()
    /** Colours of the set chosen in the page: header, page, alarm screen and its text. */
    fun colour(k: String, or: Int) = p.getInt("colour-$k", or)
    val bandLight get() = p.getBoolean("bandLight", true)
    fun colours(m: JSONObject) {
        val e = p.edit()
        for (k in listOf("band", "back", "alarm", "alarmInk")) runCatching { e.putInt("colour-$k", android.graphics.Color.parseColor(m.getString(k))) }
        if (m.has("bandLight")) e.putBoolean("bandLight", m.getBoolean("bandLight"))
        e.apply()
    }
    var setupSeen: Boolean
        get() = p.getBoolean("setup", false)
        set(v) = p.edit().putBoolean("setup", v).apply()
    val soundFile get() = File(c.filesDir, "alarm-sound")

    fun fired(): Set<String> = JSONObject(p.getString("fired", "{}")!!).keys().asSequence().toSet()

    fun markFired(keys: List<String>, now: Long = System.currentTimeMillis()) {
        val old = JSONObject(p.getString("fired", "{}")!!)
        val o = JSONObject()
        old.keys().forEach { if (now - old.getLong(it) < 3 * 86_400_000L) o.put(it, old.getLong(it)) }
        keys.forEach { o.put(it, now) }
        p.edit().putString("fired", o.toString()).commit()
    }

    fun signOut() = p.edit().remove("tasks").remove("queue").remove("snoozes").remove("auth").apply()

    private fun array(k: String) = JSONArray(p.getString(k, "[]"))
}
