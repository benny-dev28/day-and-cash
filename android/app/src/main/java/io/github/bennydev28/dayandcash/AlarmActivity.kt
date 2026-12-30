package io.github.bennydev28.dayandcash

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/** The full-screen alarm, shown over the lock screen. */
class AlarmActivity : Activity() {
    private lateinit var title: TextView
    private lateinit var text: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ink = Store(this).colour("alarmInk", Ui.PAPER); val back = Store(this).colour("alarm", 0xFF121212.toInt())
        val clock = TextClock(this).apply { textSize = 68f; setTextColor(ink); gravity = Gravity.CENTER; typeface = Ui.bold }
        title = Ui.text(this, "", 32f, true, ink).apply { gravity = Gravity.CENTER; maxLines = 5 }
        text = Ui.text(this, "", 19f, false, ink).apply { gravity = Gravity.CENTER }
        val stop = Ui.button(this, "Stop", true, fill = ink, on = back) { AlarmService.send(this, AlarmService.STOP); finish() }.apply { textSize = 24f; minHeight = Ui.dp(this@AlarmActivity, 84) }
        val snooze = Ui.button(this, "Snooze ${Store(this).snoozeMinutes} minutes", false, fill = ink) { AlarmService.send(this, AlarmService.SNOOZE); finish() }.apply { textSize = 20f; minHeight = Ui.dp(this@AlarmActivity, 68) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(back)
            val g = Ui.dp(this@AlarmActivity, 24); setPadding(g, g, g, g)
            addView(View(context), LinearLayout.LayoutParams(-1, 0, 1f))
            addView(clock, -1, -2); addView(title, Ui.row(this@AlarmActivity, 20)); addView(text, Ui.row(this@AlarmActivity, 8))
            addView(View(context), LinearLayout.LayoutParams(-1, 0, 1f))
            addView(snooze, Ui.row(this@AlarmActivity, 0)); addView(stop, Ui.row(this@AlarmActivity, 14))
        }
        Ui.insets(root); setContentView(root); Ui.bars(this, false)
        AlarmService.onChange = { runOnUiThread { refresh() } }
        refresh()
    }

    private fun refresh() {
        val r = AlarmService.current
        if (r.isEmpty()) { finish(); return }
        title.text = r.joinToString("\n") { it.title }
        text.text = r.first().text
    }

    override fun onKeyDown(k: Int, e: KeyEvent) = k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP || super.onKeyDown(k, e)
    override fun onDestroy() { AlarmService.onChange = null; super.onDestroy() }
}
