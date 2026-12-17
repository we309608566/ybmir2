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
import com.mir2.android.config.ServerRuntimeConfigLoader
import com.mir2.android.server.transport.AuthenticatedLocalSocketTransport
import com.mir2.android.server.transport.LocalSocketHost
import com.mir2.core.config.PacketSessionConfig
import com.mir2.core.protocol.PacketFrame
import com.mir2.core.protocol.PacketSessionRegistry
import com.mir2.core.server.LogicalServiceRegistry
import com.mir2.core.server.LogicalServiceState
import com.mir2.core.transport.ByteStreamConnection
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * M0 host lifecycle plus authenticated local stream dispatch.
 * The bounded handoff queue transfers accepted streams to the protocol/session owner.
 * The six entries remain logical registrations, not game business services.
 */
class ServerHostService : Service() {
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    @Volatile private var localSocketHost: LocalSocketHost? = null
    private val authenticatedConnections = ArrayBlockingQueue<ByteStreamConnection>(AUTHENTICATED_CONNECTION_CAPACITY)
    private val localBinder = HostBinder()
    @Volatile private var packetSessionRegistry: PacketSessionRegistry? = null
    @Volatile private var packetDispatcher: Thread? = null
    private val packetDispatcherRunning = AtomicBoolean(false)
    @Volatile private var stopping = false
    private val serviceRegistry = LogicalServiceRegistry { event ->
        val state = if (event.state == LogicalServiceState.READY) "SKELETON_READY" else "SKELETON_STOPPED"
        Log.i(TAG, "$state service=${event.service.displayName} ordinal=${event.ordinal}")
    }

    inner class HostBinder : Binder() {
        /** Returns an authenticated socket for an in-process local client component. */
        fun connectLocalClient() = checkNotNull(localSocketHost) {
            "local transport is not ready"
        }.connectClient()

        /** Core-facing client stream API; call from a dedicated IO worker. */
        fun connectTransport() = AuthenticatedLocalSocketTransport(checkNotNull(localSocketHost) {
            "local transport is not ready"
        }).connect()

        /**
         * Transfers one authenticated server-side stream to the protocol/session layer.
         * This is blocking up to timeoutMillis and must never be called on the UI thread.
         */
        @Throws(InterruptedException::class)
        fun takeAuthenticatedConnection(timeoutMillis: Long): ByteStreamConnection? {
            require(timeoutMillis >= 0) { "timeoutMillis must not be negative" }
            return authenticatedConnections.poll(timeoutMillis, TimeUnit.MILLISECONDS)
        }

        /** Explicit Binder entry point for a trusted in-process configuration owner. */
        fun startPacketSessionDispatch(
            config: PacketSessionConfig,
            onPacket: (Long, PacketFrame) -> Unit
        ) {
            this@ServerHostService.startPacketSessionDispatch(config, onPacket)
        }
    }

    @Synchronized
    private fun startPacketSessionDispatch(
        config: PacketSessionConfig,
        onPacket: (Long, PacketFrame) -> Unit
    ) {
        check(packetSessionRegistry == null) { "packet session dispatcher already configured" }
        check(packetDispatcherRunning.compareAndSet(false, true)) { "packet session dispatcher is stopping" }
        val registry = PacketSessionRegistry.configured(
            config = config,
            onPacket = onPacket,
            onSessionClosed = { id, cause ->
                if (cause == null) Log.i(TAG, "PACKET_SESSION_CLOSED id=$id")
                else Log.w(TAG, "PACKET_SESSION_CLOSED_WITH_ERROR id=$id", cause)
            }
        )
        try {
            packetSessionRegistry = registry
            packetDispatcher = Thread(
                { dispatchAuthenticatedConnections(registry) },
                "Mir2PacketSessionDispatch"
            ).apply { isDaemon = true; start() }
        } catch (error: Throwable) {
            packetDispatcherRunning.set(false)
            packetSessionRegistry = null
            registry.close()
            throw error
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        worker = HandlerThread("Mir2ServerHost").also { it.start() }
        handler = Handler(checkNotNull(worker).looper)
        Log.i(TAG, "HOST_STARTED")
        checkNotNull(handler).post {
            synchronized(this@ServerHostService) {
                if (!stopping) {
                    try {
                        val config = ServerRuntimeConfigLoader().load()
                        startPacketSessionDispatch(config) { sessionId, packet ->
                            Log.w(TAG, "PACKET_RECEIVED_WITHOUT_BUSINESS_HANDLER session=$sessionId opcode=0x${packet.opcode.toString(16)}")
                        }
                        localSocketHost = LocalSocketHost(
                            onAuthenticatedConnection = ::enqueueAuthenticatedConnection
                        ).also { it.start() }
                        serviceRegistry.startAll()
                        Log.i(TAG, "SERVER_RUNTIME_CONFIG_LOADED")
                    } catch (error: Exception) {
                        Log.e(TAG, "SERVER_RUNTIME_NOT_READY; verify /sdcard/mir2/app.json", error)
                        localSocketHost?.close()
                        localSocketHost = null
                        packetDispatcherRunning.set(false)
                        packetDispatcher?.interrupt()
                        packetDispatcher = null
                        packetSessionRegistry?.close()
                        packetSessionRegistry = null
                        serviceRegistry.stopAll()
                        stopSelf()
                    }
                } else {
                    Log.i(TAG, "HOST_START_SKIPPED_SERVICE_STOPPING")
                }
            }
        }
    }

    private fun dispatchAuthenticatedConnections(registry: PacketSessionRegistry) {
        try {
            while (packetDispatcherRunning.get()) {
                val connection = authenticatedConnections.poll(DISPATCH_POLL_MILLIS, TimeUnit.MILLISECONDS)
                    ?: continue
                if (!packetDispatcherRunning.get()) {
                    connection.close()
                    break
                }
                try {
                    val sessionId = registry.register(connection)
                    if (sessionId == null) {
                        Log.w(TAG, "PACKET_SESSION_REJECTED capacity_or_shutdown")
                    } else {
                        Log.i(TAG, "PACKET_SESSION_STARTED id=$sessionId active=${registry.activeSessionCount()}")
                    }
                } catch (error: Throwable) {
                    Log.e(TAG, "PACKET_SESSION_START_FAILED", error)
                    try { connection.close() } catch (_: Throwable) { }
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            while (true) {
                val pending = authenticatedConnections.poll() ?: break
                try { pending.close() } catch (_: Throwable) { }
            }
        }
    }

    private fun enqueueAuthenticatedConnection(connection: ByteStreamConnection) {
        if (!authenticatedConnections.offer(connection)) {
            Log.w(TAG, "LOCAL_SOCKET_SESSION_QUEUE_FULL")
            connection.close()
        } else {
            Log.i(TAG, "LOCAL_SOCKET_SESSION_QUEUED")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "HOST_START_COMMAND startId=$startId")
        return START_STICKY
    }

    override fun onDestroy() {
        synchronized(this) { stopping = true }
        Log.i(TAG, "HOST_STOPPING")
        localSocketHost?.close()
        localSocketHost = null
        packetDispatcherRunning.set(false)
        packetDispatcher?.interrupt()
        packetDispatcher?.join(DISPATCHER_JOIN_TIMEOUT_MILLIS)
        packetDispatcher = null
        packetSessionRegistry?.close()
        packetSessionRegistry = null
        val stopped = CountDownLatch(1)
        val posted = handler?.post {
            try {
                localSocketHost?.close()
                localSocketHost = null
                while (true) {
                    val connection = authenticatedConnections.poll() ?: break
                    try { connection.close() } catch (error: Exception) {
                        Log.w(TAG, "LOCAL_SOCKET_QUEUED_CONNECTION_CLOSE_FAILED", error)
                    }
                }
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
        private const val AUTHENTICATED_CONNECTION_CAPACITY = 16
        private const val CLEANUP_TIMEOUT_SECONDS = 3L
        private const val DISPATCH_POLL_MILLIS = 100L
        private const val DISPATCHER_JOIN_TIMEOUT_MILLIS = 2_000L
        private const val WORKER_JOIN_TIMEOUT_MILLIS = 2_000L
    }
}
