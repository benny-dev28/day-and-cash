package io.github.bennydev28.dayandcash

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** Permissions the alarm needs, plus sound, volume, snooze and a test. */
class SetupActivity : Activity() {
    private lateinit var box: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store(this).setupSeen = true
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val g = Ui.dp(this@SetupActivity, 20); setPadding(g, g, g, g * 2) }
        val scroll = ScrollView(this).apply { setBackgroundColor(Ui.back(this@SetupActivity)); addView(box) }
        Ui.insets(scroll); setContentView(scroll); Ui.bars(this, !Ui.night(this))
    }

    override fun onResume() { super.onResume(); draw() }
    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        if (r.firstOrNull() == PackageManager.PERMISSION_DENIED && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) notificationSettings()
        draw()
    }

    @SuppressLint("BatteryLife")
    private fun draw() {
        box.removeAllViews()
        val s = Store(this); val dark = Ui.night(this)
        box.addView(Ui.text(this, "Phone alarms", 32f, true))
        val next = s.queue.firstOrNull()
        box.addView(Ui.text(this, if (next == null) "No alarms set. Add a task with a start time and it rings here." else "Next: ${next.title}, ${DateUtils.formatDateTime(this, next.at, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)}", 17f), Ui.row(this, 6))

        check("Notifications", "Needed to show the alarm.", notificationsOn(this)) {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) else notificationSettings()
        }
        if (Build.VERSION.SDK_INT in 31..32) check("Exact time", "Lets the alarm ring at the right minute.", exactOn(this)) { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg())) }
        if (Build.VERSION.SDK_INT >= 34) check("Full screen", "Shows the alarm over the lock screen.", fullScreenOn(this)) { open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg())) }
        check("Background running", "Stops the phone from putting alarms to sleep to save battery.", batteryOn(this)) { open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg())) }

        box.addView(Ui.text(this, "Sound", 22f, true), Ui.row(this, 28))
        box.addView(Ui.text(this, s.soundName, 17f), Ui.row(this, 4))
        box.addView(Ui.button(this, "Choose sound", false, dark) {
            startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound"), 2)
        }, Ui.row(this, 8))
        if (s.soundFile.exists()) box.addView(Ui.button(this, "Use the app's own sound", false, dark) { s.soundFile.delete(); s.soundName = "Day and cash alarm"; draw() }, Ui.row(this, 8))
        box.addView(CheckBox(this).apply { text = "Always ring at full volume"; textSize = 17f; setTextColor(Ui.ink(this@SetupActivity)); isChecked = s.loud; minHeight = Ui.dp(this@SetupActivity, 52); setOnCheckedChangeListener { _, v -> s.loud = v } }, Ui.row(this, 8))
        box.addView(Ui.button(this, "Snooze for ${s.snoozeMinutes} minutes", false, dark) { val o = listOf(5, 10, 15, 30); s.snoozeMinutes = o[(o.indexOf(s.snoozeMinutes) + 1) % o.size]; draw() }, Ui.row(this, 4))

        box.addView(Ui.text(this, "Test", 22f, true), Ui.row(this, 28))
        box.addView(Ui.text(this, "Tap the button, then lock the phone. The alarm rings in 10 seconds.", 17f), Ui.row(this, 4))
        box.addView(Ui.button(this, "Ring in 10 seconds", true, dark) {
            s.snoozes = s.snoozes + Ring("test", System.currentTimeMillis() + 10_000, "Test alarm", "Your phone alarm works"); Alarms.reschedule(this)
            Toast.makeText(this, "Lock the phone now", Toast.LENGTH_LONG).show()
        }, Ui.row(this, 8))
        box.addView(Ui.text(this, "If your phone has an Auto-start or background app setting, turn it on for Day and cash. Don't use Force stop: Android then holds back all alarms until you open the app again.", 15f), Ui.row(this, 20))
        box.addView(Ui.button(this, "App settings", false, dark) { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg())) }, Ui.row(this, 8))
        box.addView(Ui.button(this, "Done", true, dark) { finish() }, Ui.row(this, 28))
    }

    private fun check(name: String, why: String, ok: Boolean, fix: () -> Unit) {
        box.addView(Ui.text(this, if (ok) "$name: on" else "$name: needs turning on", 19f, true), Ui.row(this, 20))
        box.addView(Ui.text(this, why, 16f), Ui.row(this, 2))
        if (!ok) box.addView(Ui.button(this, "Allow ${name.lowercase()}", true, Ui.night(this)) { fix() }, Ui.row(this, 8))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        if (q != 2 || r != RESULT_OK) return
        @Suppress("DEPRECATION") val uri = d?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) ?: return
        val s = Store(this)
        try {
            val tmp = java.io.File(filesDir, "alarm-sound.tmp")
            contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            check(tmp.length() > 0 && tmp.renameTo(s.soundFile))
            s.soundName = RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "Chosen sound"
        } catch (e: Exception) { Toast.makeText(this, "That sound can't be used. Pick another one.", Toast.LENGTH_LONG).show() }
        draw()
    }

    private fun pkg() = Uri.parse("package:$packageName")
    private fun open(i: Intent) { try { startActivity(i) } catch (e: Exception) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg())) } }
    private fun notificationSettings() = open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

    companion object {
        fun notificationsOn(c: Context): Boolean {
            AlarmService.channels(c)
            val nm = c.getSystemService(NotificationManager::class.java)
            return nm.areNotificationsEnabled() && nm.getNotificationChannel("ring").importance >= NotificationManager.IMPORTANCE_HIGH
        }
        fun exactOn(c: Context) = Build.VERSION.SDK_INT !in 31..32 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        fun fullScreenOn(c: Context) = Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        fun batteryOn(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        fun ready(c: Context) = notificationsOn(c) && exactOn(c) && fullScreenOn(c) && batteryOn(c)
    }
}
