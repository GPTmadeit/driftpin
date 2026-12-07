package com.gptmadeit.driftpin.mock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.LifecycleService
import com.gptmadeit.driftpin.App
import com.gptmadeit.driftpin.MainActivity
import com.gptmadeit.driftpin.R
import kotlinx.coroutines.launch

/**
 * Keeps the spoofing feed alive with the screen off by running it as a foreground service. The
 * service owns nothing itself — the engine lives in [App] — it only promotes the process and shows
 * a notification with a Stop action, then follows the engine's state so it stops the moment the
 * feed does.
 */
class MockService : LifecycleService() {

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            App.instance.engine.stop()
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel(this)
        startForegroundCompat()

        // When the engine stops for any reason, take the notification down with it.
        lifecycleScope.launch {
            App.instance.engine.state.collect { state ->
                if (!state.running) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    notify(state)
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val notification = build(App.instance.engine.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(ID, notification)
        }
    }

    private fun notify(state: MockEngine.State) {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(ID, build(state))
    }

    private fun build(state: MockEngine.State): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, MockService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val fix = state.fix
        val where = fix?.let { "%.5f, %.5f".format(it.position.lat, it.position.lng) } ?: "starting…"
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle("Driftpin — ${state.modeLabel}")
            .setContentText(where)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    companion object {
        private const val ID = 42
        private const val CHANNEL = "driftpin.mock"
        const val ACTION_STOP = "com.gptmadeit.driftpin.STOP"

        fun start(context: Context) {
            val intent = Intent(context, MockService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, MockService::class.java).setAction(ACTION_STOP))
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL, "Mock location", NotificationManager.IMPORTANCE_LOW,
                ).apply { description = "Shown while Driftpin is feeding a mock location" }
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                    .createNotificationChannel(channel)
            }
        }
    }
}
