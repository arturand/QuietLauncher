package com.quiet.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires when a time limit picked before opening a distracting app runs out. */
class LimitReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val label = i.getStringExtra("label") ?: "the app"
        val min = i.getIntExtra("min", 0)
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel("limits", "Time limits", NotificationManager.IMPORTANCE_HIGH)
        )
        val home = PendingIntent.getActivity(
            c, 0,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, "limits")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Time's up")
            .setContentText("Your $min min in $label are over. Tap to go home.")
            .setContentIntent(home)
            .setAutoCancel(true)
            .build()
        nm.notify(label.hashCode(), n)
    }
}
