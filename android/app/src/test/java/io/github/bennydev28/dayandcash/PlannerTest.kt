package io.github.bennydev28.dayandcash

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PlannerTest {
    private val z = ZoneId.of("Africa/Lagos")
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()
    private fun task(date: String, start: String, remind: Int = 10, repeat: String = "") =
        JSONObject().put("id", "a").put("title", "Gym").put("date", date).put("start", start).put("mins", 60).put("remind", remind).put("repeat", repeat)
    private fun plan(t: JSONObject, now: String, fired: Set<String> = emptySet(), late: Boolean = false) = Planner.plan(JSONArray().put(t), ms(now), z, fired, late)

    @Test fun ringsBeforeStart() = assertEquals(listOf(ms("2026-12-30T16:50")), plan(task("2026-12-30", "17:00"), "2026-12-30T10:00").map { it.at })
    @Test fun ringsAtStartWhenReminderTimeHasGone() = assertEquals(ms("2026-12-30T17:00"), plan(task("2026-12-30", "17:00"), "2026-12-30T16:55").single().at)
    @Test fun ringsOnlyOnce() {
        val first = plan(task("2026-12-30", "17:00"), "2026-12-30T10:00").single()
        assertTrue(plan(task("2026-12-30", "17:00"), "2026-12-30T16:51", setOf(first.key)).isEmpty())
    }
    @Test fun changedTimeRingsAgain() {
        val first = plan(task("2026-12-30", "17:00"), "2026-12-30T10:00").single()
        assertEquals(1, plan(task("2026-12-30", "18:00"), "2026-12-30T16:51", setOf(first.key)).size)
    }
    @Test fun pastDoneAndSilentTasksDoNotRing() {
        assertTrue(plan(task("2026-12-29", "17:00"), "2026-12-30T10:00").isEmpty())
        assertTrue(plan(task("2026-12-30", "17:00").put("done", true), "2026-12-30T10:00").isEmpty())
        assertTrue(plan(task("2026-12-30", "17:00", -1), "2026-12-30T10:00").isEmpty())
        assertTrue(plan(task("2026-12-30", ""), "2026-12-30T10:00").isEmpty())
    }
    @Test fun lateTaskRingsAfterRestartOnly() {
        assertTrue(plan(task("2026-12-30", "17:00"), "2026-12-30T17:05").isEmpty())
        assertEquals(1, plan(task("2026-12-30", "17:00"), "2026-12-30T17:05", late = true).size)
        assertTrue(plan(task("2026-12-30", "17:00"), "2026-12-30T17:20", late = true).isEmpty())
    }
    @Test fun dailyKeepsRingingWhenOldDayWasMissed() =
        assertEquals(listOf(ms("2026-12-30T16:50"), ms("2026-12-31T16:50")), plan(task("2026-12-20", "17:00", repeat = "daily"), "2026-12-30T10:00").take(2).map { it.at })
    @Test fun weekdaysSkipWeekend() =
        assertEquals(listOf(ms("2027-01-01T08:50"), ms("2027-01-04T08:50")), plan(task("2026-12-28", "09:00", repeat = "weekdays"), "2026-12-31T12:00").take(2).map { it.at })
    @Test fun weeklyKeepsItsDay() =
        assertEquals(listOf(ms("2027-01-04T08:50"), ms("2027-01-11T08:50")), plan(task("2026-12-07", "09:00", repeat = "weekly"), "2026-12-30T12:00").take(2).map { it.at })
    @Test fun reminderBeforeMidnight() =
        assertEquals(ms("2026-12-30T23:55"), plan(task("2026-12-31", "00:05", repeat = "daily"), "2026-12-30T12:00").first { it.at > ms("2026-12-30T12:00") && it.key.contains("2026-12-31") }.at)
    @Test fun timerRingsWhenTimeIsUp() {
        val t = task("2026-12-30", "").put("running", ms("2026-12-30T10:00")).put("spent", 600)
        assertEquals(ms("2026-12-30T10:50"), plan(t, "2026-12-30T10:05").single().at)
    }
    @Test fun badTaskDoesNotStopTheOthers() =
        assertEquals(1, Planner.plan(JSONArray().put(JSONObject().put("id", "x").put("date", "bad").put("start", "99:99").put("remind", 5)).put(task("2026-12-30", "17:00")), ms("2026-12-30T10:00"), z, emptySet()).size)

    @Test fun readsFirestoreRows() {
        val rows = JSONArray("""[{"document":{"name":"projects/p/databases/(default)/documents/users/u/tasks/abc","fields":{"title":{"stringValue":"Gym"},"date":{"stringValue":"2026-12-30"},"start":{"stringValue":"17:00"},"mins":{"integerValue":"60"},"remind":{"integerValue":"10"},"done":{"booleanValue":false},"running":{"nullValue":null},"repeat":{"stringValue":""}}}},{"readTime":"x"}]""")
        val r = Planner.plan(SyncWorker.tasks(rows), ms("2026-12-30T10:00"), z, emptySet()).single()
        assertEquals("Gym", r.title); assertEquals(ms("2026-12-30T16:50"), r.at); assertTrue(r.key.startsWith("abc|"))
    }
}
