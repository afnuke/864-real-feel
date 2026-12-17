package com.afnuke.realfeel.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Off-Play-Store update check — the same pattern as the flagship
 * GroundTruth v1.0.15 updater (Bryan's call, Dec 1, 2026), brought to
 * Real Feel in v1.6 (Bryan's call, Dec 5, 2026).
 *
 * Why: people find the app on the GitHub repo, install it, and never come
 * back — so the app itself has to speak up when a newer build exists.
 * On launch the app fetches one tiny JSON file from the project's GitHub
 * Pages site; if it names a higher versionCode than the installed build,
 * the UI offers a one-tap trip to the new APK. Android still asks the user
 * to confirm the install — that part is the system's, by design.
 *
 * Real Feel reads its OWN update file (realfeel-update.json) on the same
 * GitHub Pages host the flagship uses, so the two apps never collide.
 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

object UpdateCheck {

    private const val UPDATE_JSON_URL =
        "https://afnuke.github.io/groundtruth-privacy/realfeel-update.json"

    fun installedVersionCode(context: Context): Int {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        return info.versionCode
    }

    /** Blocking network call — always invoke from a background thread. */
    fun fetchUpdate(context: Context): UpdateInfo? {
        return try {
            val conn = URL(UPDATE_JSON_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Cache-Control", "no-cache")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(text)
            val remote = UpdateInfo(
                versionCode = json.getInt("versionCode"),
                versionName = json.optString("versionName", ""),
                apkUrl = json.getString("apkUrl"),
                notes = json.optString("notes", "")
            )
            if (remote.versionCode > installedVersionCode(context)) remote else null
        } catch (e: Exception) {
            null // Offline, file missing, bad JSON — stay silent, never nag.
        }
    }

    fun checkAsync(context: Context, onUpdate: (UpdateInfo) -> Unit) {
        val appContext = context.applicationContext
        thread(name = "rf-update-check") {
            fetchUpdate(appContext)?.let(onUpdate)
        }
    }

    fun openDownload(context: Context, info: UpdateInfo) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
