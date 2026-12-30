package io.github.bennydev28.dayandcash

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One moment the phone should ring. */
data class Ring(val key: String, val at: Long, val title: String, val text: String) {
    fun json(): JSONObject = JSONObject().put("key", key).put("at", at).put("title", title).put("text", text)

    companion object {
        fun of(o: JSONObject) = Ring(o.getString("key"), o.getLong("at"), o.optString("title"), o.optString("text"))
        fun list(a: JSONArray) = (0 until a.length()).map { of(a.getJSONObject(it)) }
        fun array(l: List<Ring>) = JSONArray().apply { l.forEach { put(it.json()) } }
    }
}

/** Works out when to ring from the task list. No Android code, so it can be tested on its own. */
object Planner {
    private const val MINUTE = 60_000L
    const val LATE = 15 * MINUTE

    fun plan(tasks: JSONArray, now: Long, zone: ZoneId, fired: Set<String>, catchUp: Boolean = false): List<Ring> {
        val out = ArrayList<Ring>()
        for (i in 0 until tasks.length()) {
            val t = tasks.optJSONObject(i) ?: continue
            if (t.optBoolean("done")) continue
            runCatching { reminders(t, now, zone, fired, catchUp, out) }
            runCatching { timer(t, now, fired, out) }
        }
        return out.sortedBy { it.at }.take(200)
    }

    private fun reminders(t: JSONObject, now: Long, zone: ZoneId, fired: Set<String>, catchUp: Boolean, out: MutableList<Ring>) {
        val remind = t.optInt("remind", -1)
        val start = t.optString("start")
        if (remind < 0 || start.length != 5) return
        val time = LocalTime.parse(start)
        for (d in days(LocalDate.parse(t.getString("date")), t.optString("repeat"), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())) {
            val key = "${t.getString("id")}|$d|$start|$remind"
            if (key in fired) continue
            val begins = d.atTime(time).atZone(zone).toInstant().toEpochMilli()
            val ring = begins - remind * MINUTE
            val at = when {
                ring > now -> ring
                begins > now -> begins          // reminder time has gone, but the task has not begun
                catchUp && begins > now - LATE -> now + 1000
                else -> continue
            }
            val mins = t.optInt("mins")
            val clock = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
            out += Ring(key, at, t.optString("title"), (if (begins > at) "Starts at $clock" else "Time to start, $clock") + if (mins > 0) ", ${length(mins)}" else "")
        }
    }

    private fun timer(t: JSONObject, now: Long, fired: Set<String>, out: MutableList<Ring>) {
        val running = t.optLong("running")
        val mins = t.optInt("mins")
        if (running <= 0 || mins <= 0) return
        val at = running + (mins * 60L - t.optLong("spent")) * 1000
        val key = "${t.getString("id")}|timer|$running|$mins"
        if (at > now && key !in fired) out += Ring(key, at, t.optString("title"), "Time's up: ${length(mins)} used")
    }

    /** The task's own day, or its coming days when it repeats. */
    private fun days(first: LocalDate, repeat: String, today: LocalDate): List<LocalDate> {
        // begin a day early so a reminder that falls before midnight is not lost
        val from = maxOf(first, today.minusDays(1))
        return when (repeat) {
            "daily" -> (0L..45L).map { from.plusDays(it) }
            "weekdays" -> (0L..45L).map { from.plusDays(it) }.filter { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }
            "weekly" -> generateSequence(first) { it.plusWeeks(1) }.dropWhile { it < from }.take(12).toList()
            else -> listOf(first)
        }
    }

    fun length(m: Int) = if (m < 60) "$m min" else "${m / 60}h" + if (m % 60 > 0) " ${m % 60}m" else ""
}
