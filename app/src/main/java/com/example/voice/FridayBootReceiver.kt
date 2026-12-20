package com.example.voice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Android 14+ prohibits launching microphone foreground services directly from BOOT_COMPLETED.
 * Compliant path: post a tap-to-resume notification so the user can reactivate Hey Friday safely.
 */
class FridayBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                WakeWordForegroundService.CHANNEL_ID,
                context.getString(R.string.wake_word_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        val openApp = PendingIntent.getActivity(
            context,
            201,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, WakeWordForegroundService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_friday_logo)
            .setContentTitle(context.getString(R.string.wake_word_boot_title))
            .setContentText(context.getString(R.string.wake_word_boot_text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(4202, notif) }
    }
}
