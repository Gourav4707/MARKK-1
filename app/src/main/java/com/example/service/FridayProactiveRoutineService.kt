package com.example.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import java.util.Calendar

/**
 * Proactive Routine & Contextual Briefing Foreground Service for FRIDAY AI.
 * Automatically runs time-and-location routines, contextual briefings, and proactive check-ins.
 */
class FridayProactiveRoutineService : Service() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_friday_logo)
            .setContentTitle("FRIDAY // PROACTIVE ROUTINE ENGINE")
            .setContentText("Monitoring scheduled routines, time briefings, and context.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIFICATION_ID, notification)
        scheduleNextRoutineCheck()
        return START_STICKY
    }

    private fun scheduleNextRoutineCheck() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(this, FridayProactiveRoutineService::class.java)
        val pendingIntent = PendingIntent.getService(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val triggerAt = System.currentTimeMillis() + (30 * 60 * 1000L) // check every 30 mins
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FRIDAY Proactive Routines",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Automated routines, proactive briefings, and context monitoring"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "friday_proactive_channel"
        const val NOTIFICATION_ID = 4301

        fun start(context: Context) {
            val intent = Intent(context, FridayProactiveRoutineService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }
    }
}
