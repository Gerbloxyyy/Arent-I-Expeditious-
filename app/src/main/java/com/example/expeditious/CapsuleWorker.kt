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

/** Fires when a time capsule's lock date arrives and posts a "letter" notification. */
class CapsuleWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val c = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("capsules", "Time capsules", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, "capsules")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("A letter from your past self")
            .setContentText("Your time capsule is ready to open.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify((inputData.getString("id") ?: "").hashCode(), n)
        return Result.success()
    }
}
