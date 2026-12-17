package com.mir2.android.server.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log

/**
 * M0 host lifecycle only. The six entries are logical service registrations;
 * real gate, login, world and database implementations are added in later milestones.
 */
class ServerHostService : Service() {
    private var worker: HandlerThread? = null
    private var handler: Handler? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        worker = HandlerThread("Mir2ServerHost").also { it.start() }
        handler = Handler(worker!!.looper)
        Log.i(TAG, "HOST_STARTED")
        registerSkeletonServices()
    }

    private fun registerSkeletonServices() {
        val services = listOf("LogGate", "GameGate", "SelGate", "LoginSrv", "GameSrv", "DBSrv")
        services.forEachIndexed { index, name ->
            handler?.postDelayed({
                Log.i(TAG, "SKELETON_READY service=$name index=${index + 1}/${services.size}")
            }, index * READY_INTERVAL_MS)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "HOST_START_COMMAND startId=$startId")
        return START_STICKY
    }

    override fun onDestroy() {
        Log.i(TAG, "HOST_STOPPING")
        worker?.quitSafely()
        worker = null
        handler = null
        Log.i(TAG, "HOST_STOPPED")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Mir2 local server",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Mir2 local server")
            .setContentText("M0 service skeleton is running")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "Mir2Server"
        private const val CHANNEL_ID = "mir2_local_server"
        private const val NOTIFICATION_ID = 27001
        private const val READY_INTERVAL_MS = 100L
    }
}
