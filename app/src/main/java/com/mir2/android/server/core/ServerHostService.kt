package com.mir2.android.server.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import com.mir2.android.server.transport.AuthenticatedLocalSocketTransport
import com.mir2.android.server.transport.LocalSocketHost
import com.mir2.core.server.LogicalServiceRegistry
import com.mir2.core.server.LogicalServiceState
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * M0 host lifecycle plus the authenticated local transport bootstrap.
 * The six entries remain logical registrations, not game business services.
 */
class ServerHostService : Service() {
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    @Volatile private var localSocketHost: LocalSocketHost? = null
    private val localBinder = HostBinder()
    private val serviceRegistry = LogicalServiceRegistry { event ->
        val state = if (event.state == LogicalServiceState.READY) "SKELETON_READY" else "SKELETON_STOPPED"
        Log.i(TAG, "$state service=${event.service.displayName} ordinal=${event.ordinal}")
    }

    inner class HostBinder : Binder() {
        /** Returns an authenticated socket for an in-process client component. */
        fun connectLocalClient() = checkNotNull(localSocketHost) {
            "local transport is not ready"
        }.connectClient()

        /** Core-facing stream API; call from a dedicated IO worker. */
        fun connectTransport() = AuthenticatedLocalSocketTransport(checkNotNull(localSocketHost) {
            "local transport is not ready"
        }).connect()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        worker = HandlerThread("Mir2ServerHost").also { it.start() }
        handler = Handler(checkNotNull(worker).looper)
        Log.i(TAG, "HOST_STARTED")
        checkNotNull(handler).post {
            serviceRegistry.startAll()
            try {
                localSocketHost = LocalSocketHost().also { it.start() }
            } catch (error: Exception) {
                Log.e(TAG, "LOCAL_TRANSPORT_START_FAILED", error)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "HOST_START_COMMAND startId=$startId")
        return START_STICKY
    }

    override fun onDestroy() {
        Log.i(TAG, "HOST_STOPPING")
        val stopped = CountDownLatch(1)
        val posted = handler?.post {
            try {
                localSocketHost?.close()
                localSocketHost = null
                serviceRegistry.stopAll()
            } catch (error: Exception) {
                Log.e(TAG, "HOST_CLEANUP_FAILED", error)
            } finally {
                stopped.countDown()
            }
        } ?: false

        if (posted && !stopped.await(CLEANUP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            Log.e(TAG, "HOST_CLEANUP_TIMEOUT")
        }
        worker?.quitSafely()
        worker?.join(WORKER_JOIN_TIMEOUT_MILLIS)
        worker = null
        handler = null
        Log.i(TAG, "HOST_STOPPED")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = localBinder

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
            .setContentText("Local host transport is active")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "Mir2Server"
        private const val CHANNEL_ID = "mir2_local_server"
        private const val NOTIFICATION_ID = 27001
        private const val CLEANUP_TIMEOUT_SECONDS = 3L
        private const val WORKER_JOIN_TIMEOUT_MILLIS = 2_000L
    }
}
