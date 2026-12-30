package io.github.bennydev28.dayandcash

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject

/** Shows the Day and cash site and passes its tasks to the phone's alarms. */
class MainActivity : Activity() {
    lateinit var web: WebView
        private set
    private lateinit var root: FrameLayout
    private lateinit var offline: LinearLayout
    private var files: ValueCallback<Array<Uri>>? = null
    private var saving: String? = null
    private var reply: JavaScriptReplyProxy? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            setBackgroundColor(Ui.back(this@MainActivity))
            webViewClient = client
            webChromeClient = chrome
            setDownloadListener { u, _, _, _, _ -> if (u.startsWith("https:")) runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }
        }
        offline = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; visibility = View.GONE; setBackgroundColor(Ui.back(this@MainActivity))
            val g = Ui.dp(this@MainActivity, 32); setPadding(g, g, g, g)
            addView(Ui.text(context, "No connection", 28f, true).apply { gravity = Gravity.CENTER })
            addView(Ui.text(context, "Day and cash needs the internet the first time it opens. Alarms already set still ring.", 17f).apply { gravity = Gravity.CENTER }, Ui.row(context, 8))
            addView(Ui.button(context, "Try again", true, Ui.night(context)) { visibility = View.GONE; web.loadUrl(SITE) }, Ui.row(context, 20))
        }
        root = FrameLayout(this).apply { setBackgroundColor(Ui.band(this@MainActivity)); addView(web, -1, -1); addView(offline, -1, -1) }
        Ui.insets(root); setContentView(root); Ui.bars(this, Store(this).bandLight, !Ui.night(this))
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))
            WebViewCompat.addWebMessageListener(web, "DayCashAndroid", setOf(ORIGIN)) { _, m, _, mainFrame, r -> if (mainFrame) { reply = r; runCatching { receive(JSONObject(m.data!!)) } } }
        if (b == null || web.restoreState(b) == null) web.loadUrl(SITE)
        Alarms.reschedule(this)
        SyncWorker.start(this)
        if (!Store(this).setupSeen) startActivity(Intent(this, SetupActivity::class.java))
    }

    private fun receive(m: JSONObject) {
        val s = Store(this)
        when (m.getString("type")) {
            "hello" -> {}
            "theme" -> { s.theme = m.optString("mode"); s.colours(m); root.setBackgroundColor(Ui.band(this)); web.setBackgroundColor(Ui.page(this)); Ui.bars(this, s.bandLight, !Ui.night(this)) }
            "tasks" -> Alarms.update(this, m.getJSONArray("tasks"))
            "auth" -> s.auth = m
            "signout" -> { s.signOut(); Alarms.reschedule(this) }
            "settings" -> startActivity(Intent(this, SetupActivity::class.java))
            "save" -> { saving = m.getString("data"); startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(m.optString("mime", "text/plain")).putExtra(Intent.EXTRA_TITLE, m.getString("filename")), 2) }
        }
        tell()
    }

    /** Lets the page show the next alarm and whether anything still needs turning on. */
    private fun tell() {
        val n = Store(this).queue.firstOrNull()
        reply?.let { r -> runCatching { r.postMessage(JSONObject().put("type", "state").put("version", BuildConfig.VERSION_CODE).put("ready", SetupActivity.ready(this)).put("next", n?.json() ?: JSONObject.NULL).toString()) } }
    }

    override fun onResume() { super.onResume(); web.onResume(); tell() }
    override fun onPause() { web.onPause(); super.onPause() }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); web.saveState(o) }
    override fun onDestroy() { (web.parent as? ViewGroup)?.removeView(web); web.destroy(); super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else moveTaskToBack(true) }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        if (q == 1) { files?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r, d)); files = null }
        if (q == 2) { val t = saving; saving = null; if (r == RESULT_OK && t != null) d?.data?.let { u -> runCatching { contentResolver.openOutputStream(u)?.use { it.write(t.toByteArray()) } } } }
    }

    private val client = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, q: WebResourceRequest): Boolean {
            if (q.url.toString().startsWith(SITE)) return false
            if (q.url.scheme == "https") runCatching { startActivity(Intent(Intent.ACTION_VIEW, q.url)) }
            return true
        }
        override fun onReceivedError(v: WebView, q: WebResourceRequest, e: WebResourceError) { if (q.isForMainFrame) offline.visibility = View.VISIBLE }
    }

    private val chrome = object : WebChromeClient() {
        override fun onShowFileChooser(v: WebView, c: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
            files?.onReceiveValue(null); files = c
            return try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1); true } catch (e: Exception) { files = null; false }
        }
    }

    companion object {
        const val ORIGIN = "https://benny-dev28.github.io"
        const val SITE = "$ORIGIN/day-and-cash/"
    }
}
