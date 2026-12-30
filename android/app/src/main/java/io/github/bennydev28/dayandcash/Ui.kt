package io.github.bennydev28.dayandcash

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

object Ui {
    const val INK = 0xFF171717.toInt()
    const val PAPER = 0xFFF2F2F2.toInt()
    val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    fun night(c: Context) = when (Store(c).theme) { "dark" -> true; "light" -> false; else -> systemNight(c) }
    private fun systemNight(c: Context) = c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    fun back(c: Context) = if (night(c)) 0xFF121212.toInt() else 0xFFFFFFFF.toInt()
    fun band(c: Context) = Store(c).colour("band", if (night(c)) 0xFF1A1A1A.toInt() else 0xFFF6F6F6.toInt())
    fun page(c: Context) = Store(c).colour("back", back(c))
    fun ink(c: Context) = if (night(c)) PAPER else INK
    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
    fun row(c: Context, top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, top) }
    fun text(c: Context, s: String, size: Float, strong: Boolean = false, color: Int = ink(c)) =
        TextView(c).apply { text = s; textSize = size; setTextColor(color); if (strong) typeface = bold }

    fun button(c: Context, s: String, solid: Boolean, dark: Boolean = false, fill: Int = if (dark) PAPER else INK, on: Int = if (dark) INK else 0xFFFFFFFF.toInt(), click: (View) -> Unit) = Button(c).apply {
        text = s; isAllCaps = false; textSize = 17f; typeface = bold; stateListAnimator = null; minHeight = dp(c, 50)
        setTextColor(if (solid) on else fill)
        val shape = GradientDrawable().apply { cornerRadius = dp(c, 16).toFloat(); if (solid) setColor(fill) else { setColor(0); setStroke(dp(c, 2), fill) } }
        background = RippleDrawable(ColorStateList.valueOf(0x44888888), shape, null)
        setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10)); setOnClickListener(click)
    }

    /** Keeps content clear of the status bar, navigation bar and keyboard. */
    fun insets(v: View) {
        val l = v.paddingLeft; val t = v.paddingTop; val r = v.paddingRight; val b = v.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(v) { _, i ->
            val s = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(l + s.left, t + s.top, r + s.right, b + s.bottom); WindowInsetsCompat.CONSUMED
        }
    }

    fun bars(a: Activity, light: Boolean, lightBottom: Boolean = light) {
        WindowCompat.setDecorFitsSystemWindows(a.window, false)
        if (android.os.Build.VERSION.SDK_INT >= 29) a.window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(a.window, a.window.decorView).apply { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = lightBottom }
    }
}
