package io.github.bennydev28.dayandcash

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import org.json.JSONArray
import java.time.ZoneId

object Alarms {
    /** Replaces the task list and sets the next alarm. */
    @Synchronized
    fun update(c: Context, tasks: JSONArray, catchUp: Boolean = false) {
        Store(c).tasks = tasks
        reschedule(c, catchUp)
    }

    /** Sets one real alarm for the next ring. Each time it fires, the one after it is set. */
    @Synchronized
    fun reschedule(c: Context, catchUp: Boolean = false) {
        val s = Store(c)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val fired = s.fired()
        // an alarm that is due this moment but has not rung yet must survive being recalculated
        val due = s.queue.filter { it.at <= now && it.at > now - Planner.LATE && it.key !in fired }
            .filter { q -> Planner.plan(s.tasks, q.at - 1, zone, fired).any { it.key == q.key } }.map { it.copy(at = now + 300) }
        val planned = Planner.plan(s.tasks, now, zone, fired, catchUp).filter { r -> due.none { it.key == r.key } }
        val rings = (due + planned + s.snoozes.map { if (it.at <= now) it.copy(at = now + 1000) else it }).sortedBy { it.at }
        s.queue = rings.take(100)
        val am = c.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(c, 1, Intent(c, AlarmReceiver::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val next = rings.firstOrNull()
        Log.i("dayandcash", "next alarm: ${next?.at?.minus(now)?.div(1000)}s, ${rings.size} waiting, ${due.size} due")
        if (next == null) { am.cancel(fire); return }
        val show = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT !in 31..32 || am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(next.at, show), fire)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, fire)
    }

    /** Rings everything that is due, then sets the next alarm. */
    @Synchronized
    fun fire(c: Context) {
        val s = Store(c)
        val now = System.currentTimeMillis()
        val due = s.queue.filter { it.at <= now + 1500 }
        Log.i("dayandcash", "alarm fired: ${due.size} due of ${s.queue.size}")
        if (due.isNotEmpty()) {
            s.markFired(due.map { it.key })
            s.snoozes = s.snoozes.filter { z -> due.none { it.key == z.key } }
            AlarmService.ring(c, due)
        }
        reschedule(c)
    }

    fun snooze(c: Context, rings: List<Ring>) {
        val s = Store(c)
        val at = System.currentTimeMillis() + s.snoozeMinutes * 60_000L
        s.snoozes = s.snoozes + rings.map { it.copy(key = "snooze|$at|${it.key.substringAfterLast("snooze|")}", at = at) }
        reschedule(c)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Alarms.fire(c)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Alarms.reschedule(c, catchUp = i.action == Intent.ACTION_BOOT_COMPLETED)
        SyncWorker.start(c)
    }
}
