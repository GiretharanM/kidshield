package com.example.kidshieldapp.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.kidshieldapp.MainActivity
import com.example.kidshieldapp.R
import com.example.kidshieldapp.ml.AppCategoryClassifier
import com.example.kidshieldapp.ml.AppCategory

/**
 * Foreground service that polls [UsageStatsManager] every [POLL_INTERVAL_MS]
 * to detect when a child opens a monitored app, and launches the
 * [AppInterceptActivity] face-auth flow on top of it.
 *
 * ## Lifecycle
 * - Started by [MainActivity] when the user taps "Start Protection"
 * - Started on boot by [BootReceiver]
 * - Runs as a foreground service with a persistent notification
 * - Polls via a [Handler] on the main looper
 */
class AppMonitorService : Service() {

    companion object {
        private const val TAG = "KidShield-Monitor"
        private const val CHANNEL_ID = "kidshield_monitor_channel"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 800L // 800ms polling

        /** The set of package names we actively monitor. */
        val MONITORED_PACKAGES = setOf(
            "com.instagram.android",
            "com.facebook.katana",
            "com.twitter.android",
            "com.flipkart.android",
            "in.amazon.mShop.android.shopping",
            "com.google.android.youtube"
        )

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AppMonitorService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isMonitoring = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return

            try {
                checkForegroundApp()
            } catch (e: Exception) {
                Log.e(TAG, "Error checking foreground app", e)
            }

            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Log.d(TAG, "AppMonitorService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        startMonitoring()
        return START_STICKY // Restart if killed
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopMonitoring()
        SessionManager.clearAll()
        Log.d(TAG, "AppMonitorService destroyed")
        super.onDestroy()
    }

    // ── Monitoring ──────────────────────────────────────────────────

    private fun startMonitoring() {
        if (isMonitoring) return
        isMonitoring = true
        handler.post(pollRunnable)
        Log.d(TAG, "Foreground app monitoring started (poll every ${POLL_INTERVAL_MS}ms)")
    }

    private fun stopMonitoring() {
        isMonitoring = false
        handler.removeCallbacks(pollRunnable)
        Log.d(TAG, "Foreground app monitoring stopped")
    }

    private fun checkForegroundApp() {
        val fgPackage = ForegroundAppDetector.getForegroundPackage(this) ?: return

        // Skip our own app
        if (fgPackage == packageName) return

        // Is this a monitored app?
        if (fgPackage !in MONITORED_PACKAGES) return

        // Is there already an auth flow in progress?
        if (SessionManager.isAnyIntercepting()) return

        // Does this app already have an authorized session?
        if (SessionManager.isAuthorized(fgPackage)) {
            SessionManager.markForeground(fgPackage)
            return
        }

        // ── Intercept! Launch the auth flow on top ──
        Log.d(TAG, "INTERCEPTING monitored app: $fgPackage")
        SessionManager.markIntercepting(fgPackage)

        val interceptIntent = Intent(this, AppInterceptActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppInterceptActivity.EXTRA_INTERCEPTED_PACKAGE, fgPackage)
        }
        startActivity(interceptIntent)
    }

    // ── Notification ────────────────────────────────────────────────

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "KidShield Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "KidShield is monitoring app usage to protect your child"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("KidShield Active")
            .setContentText("Monitoring app usage to keep your child safe")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
