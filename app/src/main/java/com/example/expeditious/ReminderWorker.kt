package com.example.expeditious

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDate

/** Nudges you at about 8 PM, but only if you haven't filed a postcard today. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val c = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val today = LocalDate.now().toString()
        if (Store(c).loadPostcards().any { it.day == today }) return Result.success()

        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("reminders", "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, "reminders")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("No postcard yet today")
            .setContentText("Snap one photo and write one line.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(7001, n)
        return Result.success()
    }
}
