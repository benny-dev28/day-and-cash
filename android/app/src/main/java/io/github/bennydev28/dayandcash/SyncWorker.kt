package io.github.bennydev28.dayandcash

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Every 15 minutes or so, picks up tasks added on other devices so this phone rings for them too. */
class SyncWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val c = applicationContext
        val s = Store(c)
        val a = s.auth ?: return Result.success()
        try {
            val t = JSONObject(post("https://securetoken.googleapis.com/v1/token?key=${enc(a.getString("apiKey"))}", "application/x-www-form-urlencoded", "grant_type=refresh_token&refresh_token=${enc(a.getString("refreshToken"))}", null))
            val body = """{"structuredQuery":{"from":[{"collectionId":"tasks"}],"where":{"fieldFilter":{"field":{"fieldPath":"done"},"op":"EQUAL","value":{"booleanValue":false}}},"limit":500}}"""
            val rows = JSONArray(post("https://firestore.googleapis.com/v1/projects/${a.getString("projectId")}/databases/(default)/documents/users/${a.getString("uid")}:runQuery", "application/json", body, t.getString("id_token")))
            // signed out, or switched account, while this was loading
            if (s.auth?.optString("uid") != a.getString("uid")) return Result.success()
            Alarms.update(c, tasks(rows), catchUp = true)
        } catch (e: Exception) {
            Alarms.reschedule(c)   // keep the alarms already known
        }
        return Result.success()
    }

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    private fun post(url: String, type: String, body: String, token: String?): String {
        val h = URL(url).openConnection() as HttpURLConnection
        try {
            h.requestMethod = "POST"; h.connectTimeout = 15_000; h.readTimeout = 20_000; h.doOutput = true
            h.setRequestProperty("Content-Type", type)
            token?.let { h.setRequestProperty("Authorization", "Bearer $it") }
            h.outputStream.use { it.write(body.toByteArray()) }
            check(h.responseCode == 200) { "HTTP ${h.responseCode}" }
            return h.inputStream.bufferedReader().readText()
        } finally { h.disconnect() }
    }

    companion object {
        fun start(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())

        /** Turns Firestore's typed fields into the plain task list the planner reads. */
        fun tasks(rows: JSONArray): JSONArray {
            val out = JSONArray()
            for (i in 0 until rows.length()) {
                val d = rows.getJSONObject(i).optJSONObject("document") ?: continue
                val f = d.optJSONObject("fields") ?: continue
                val t = JSONObject().put("id", d.getString("name").substringAfterLast('/'))
                for (k in f.keys()) {
                    val v = f.getJSONObject(k)
                    when {
                        v.has("stringValue") -> t.put(k, v.getString("stringValue"))
                        v.has("integerValue") -> t.put(k, v.getString("integerValue").toLong())
                        v.has("doubleValue") -> t.put(k, v.getDouble("doubleValue"))
                        v.has("booleanValue") -> t.put(k, v.getBoolean("booleanValue"))
                    }
                }
                out.put(t)
            }
            return out
        }
    }
}
