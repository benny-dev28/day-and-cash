package io.github.bennydev28.dayandcash

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmTest {
    private val c: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private fun shot(n: String) { d.executeShellCommand("screencap -p /data/local/tmp/$n.png") }
    private fun until(ms: Long, ok: () -> Boolean): Boolean { val end = SystemClock.elapsedRealtime() + ms; while (SystemClock.elapsedRealtime() < end) { if (ok()) return true; Thread.sleep(200) }; return ok() }
    /** A running timer whose allocated minute ends in [s] seconds. */
    private fun due(s: Int) = JSONArray().put(JSONObject().put("id", "t$s${System.currentTimeMillis()}").put("title", "Client call").put("date", "2020-01-01").put("mins", 1).put("spent", 60 - s).put("running", System.currentTimeMillis()))

    @Before fun ready() {
        if (Build.VERSION.SDK_INT >= 33) d.executeShellCommand("pm grant ${c.packageName} android.permission.POST_NOTIFICATIONS")
        Store(c).signOut(); Store(c).setupSeen = true; d.wakeUp(); d.pressHome()
    }

    @Test fun ringsOnLockedPhoneUntilStopped() {
        Alarms.update(c, due(12))
        assertNotNull(c.getSystemService(AlarmManager::class.java).nextAlarmClock)
        d.sleep(); Thread.sleep(1500); assertFalse(d.isScreenOn)
        assertTrue("no sound", until(40_000) { AlarmService.sounding() })
        assertTrue("screen stayed off", until(8_000) { d.isScreenOn })
        assertNotNull("no full-screen alarm", d.wait(Until.findObject(By.text("Stop")), 10_000))
        Thread.sleep(800); shot("alarm")
        Thread.sleep(5_000); assertTrue("stopped by itself", AlarmService.sounding())
        d.executeShellCommand("wm dismiss-keyguard"); d.openNotification(); Thread.sleep(2_500); shot("panel")
        assertTrue("notification panel silenced it", AlarmService.sounding())
        d.executeShellCommand("cmd statusbar collapse"); Thread.sleep(1_000)
        d.wait(Until.findObject(By.text("Stop")), 5_000).click()
        assertTrue("Stop did not stop it", until(5_000) { !AlarmService.sounding() })
        assertTrue("rings twice", Store(c).queue.isEmpty())
    }

    @Test fun recalculatingAtTheDueMomentKeepsTheAlarm() {
        val s = Store(c); val t = due(5); s.tasks = t; Alarms.reschedule(c)
        c.getSystemService(AlarmManager::class.java).cancel(android.app.PendingIntent.getBroadcast(c, 1, Intent(c, AlarmReceiver::class.java), android.app.PendingIntent.FLAG_IMMUTABLE))
        Thread.sleep(6_000); assertFalse(AlarmService.sounding())
        Alarms.update(c, t)
        assertTrue("alarm lost", until(10_000) { AlarmService.sounding() })
        AlarmService.send(c, AlarmService.STOP); assertTrue(until(5_000) { !AlarmService.sounding() })
        Alarms.update(c, JSONArray()); assertTrue(Store(c).queue.isEmpty())
    }

    @Test fun snoozeRingsAgain() {
        AlarmService.ring(c, listOf(Ring("k", System.currentTimeMillis(), "Gym", "Starts at 5:00 PM")))
        assertTrue(until(8_000) { AlarmService.sounding() })
        AlarmService.send(c, AlarmService.SNOOZE)
        assertTrue(until(5_000) { !AlarmService.sounding() })
        val next = Store(c).queue.single()
        assertEquals("Gym", next.title)
        assertTrue(next.at - System.currentTimeMillis() in 280_000..300_000)
        Store(c).snoozes = listOf(next.copy(at = System.currentTimeMillis() + 4_000)); Alarms.reschedule(c)
        assertTrue("snooze did not ring", until(25_000) { AlarmService.sounding() })
        AlarmService.send(c, AlarmService.STOP); assertTrue(until(5_000) { !AlarmService.sounding() })
    }

    @Test fun siteSendsTasksToTheAlarm() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            var has = false
            assertTrue("site did not load", until(60_000) { s.onActivity { a -> a.web.evaluateJavascript("!!window.DayCashAndroid&&!!document.getElementById('q')") { has = it == "true" } }; has })
            Thread.sleep(3_000); shot("site")
            val start = java.time.LocalTime.now().plusHours(2); val day = java.time.LocalDateTime.now().plusHours(2).toLocalDate()
            val t = JSONArray().put(JSONObject().put("id", "w1").put("title", "From the site").put("date", "$day").put("start", "%02d:%02d".format(start.hour, start.minute)).put("mins", 30).put("remind", 10).put("repeat", ""))
            s.onActivity { it.web.evaluateJavascript("DayCashAndroid.postMessage(${JSONObject.quote(JSONObject().put("type", "tasks").put("tasks", t).toString())})", null) }
            assertTrue("bridge", until(8_000) { Store(c).queue.any { it.title == "From the site" } })
        }
    }

    @Test fun colourSetReachesTheAlarm() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            var has = false
            assertTrue("site did not load", until(60_000) { s.onActivity { a -> a.web.evaluateJavascript("!!window.DayCashAndroid&&!!document.getElementById('q')") { has = it == "true" } }; has })
            Thread.sleep(2_000)
            s.onActivity { it.web.evaluateJavascript("DayCashAndroid.postMessage(JSON.stringify({type:'theme',mode:'light',band:'#172a4f',bandLight:false,back:'#ffffff',alarm:'#1f5a4b',alarmInk:'#eafff7'}))", null) }
            assertTrue("colour", until(8_000) { Store(c).colour("alarm", 0) == 0xFF1F5A4B.toInt() }); Thread.sleep(800); shot("colours")
        }
        AlarmService.ring(c, listOf(Ring("c", System.currentTimeMillis(), "Gym", "Starts at 5:00 PM"))); assertTrue(until(8_000) { AlarmService.sounding() })
        c.startActivity(Intent(c, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); assertNotNull(d.wait(Until.findObject(By.text("Stop")), 10_000)); Thread.sleep(800); shot("alarmcolour")
        d.findObject(By.text("Stop")).click(); assertTrue(until(5_000) { !AlarmService.sounding() })
    }

    @Test fun setupScreen() {
        c.startActivity(Intent(c, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertNotNull(d.wait(Until.findObject(By.text("Phone alarms")), 10_000)); Thread.sleep(800); shot("setup"); d.pressBack()
    }

    /** Run alone, last: leaves an alarm behind. The script then checks it rings with the app closed. */
    @Test fun leaveAlarmForClosedApp() { Alarms.update(c, due(35)) }
}
