package com.afnuke.realfeel.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.afnuke.realfeel.MainActivity
import java.time.LocalDate

/**
 * First-snow-of-the-season (v1.6, Bryan's feature, Nov 26, 2026).
 *
 * Why: the first day Greenville gets snow in a season is a day worth
 * marking. When the app's own weather data says snow today and this season
 * hasn't fired yet, the app celebrates on screen (the falling-snow overlay
 * plus a first-snow card) and sends ONE special notification. The season
 * flag lives in SharedPreferences, so it fires once per season and never
 * repeats — a season runs September through the following spring, keyed by
 * the year it starts.
 */
object FirstSnowStore {

    private const val PREFS_NAME = "first_snow"
    private const val KEY_FIRED_SEASON = "fired_season"
    private const val KEY_FIRED_DATE = "fired_date"

    fun seasonKeyFor(date: LocalDate): String {
        val startYear = if (date.monthValue >= 9) date.year else date.year - 1
        return "season-$startYear"
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasFired(context: Context, seasonKey: String): Boolean =
        prefs(context).getString(KEY_FIRED_SEASON, null) == seasonKey

    /** The date this season's first snow fired, if the season has fired. */
    fun firedDate(context: Context, seasonKey: String): LocalDate? {
        if (!hasFired(context, seasonKey)) return null
        val raw = prefs(context).getString(KEY_FIRED_DATE, null) ?: return null
        return try {
            LocalDate.parse(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun markFired(context: Context, seasonKey: String, date: LocalDate) {
        prefs(context).edit()
            .putString(KEY_FIRED_SEASON, seasonKey)
            .putString(KEY_FIRED_DATE, date.toString())
            .apply()
    }
}

object FirstSnowNotifier {

    private const val CHANNEL_ID = "first_snow"
    private const val NOTIFICATION_ID = 8641

    fun notifyFirstSnow(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return // No permission, no notification — the in-app celebration still shows.
        }

        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "First snow",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "The one-time first-snow-of-the-season announcement."
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("First snow of the season in the 864!")
            .setContentText("Greenville's first snow day is here — open Real Feel and watch it fall.")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and post — stay silent.
        }
    }
}
