package com.example.kidshieldapp.service

import android.content.Context
import android.util.Log

/**
 * Tracks which monitored apps have been authorized in the current
 * session to avoid re-triggering the face-auth flow on every
 * UsageStats poll cycle.
 *
 * ## Session rules
 * - An app is considered "authorized" once the face-auth pipeline
 *   returns [PolicyResult.Allow] or [PolicyResult.AllowWithTimer].
 * - Authorization expires when:
 *   1. The app has been out of the foreground for more than
 *      [SESSION_EXPIRY_MS] (default 30 seconds).
 *   2. [clearSession] is called (e.g. on service restart).
 *   3. A different monitored app is opened (each app gets its own session).
 */
object SessionManager {

    private const val TAG = "KidShield-Session"

    /**
     * How long an app can be out of the foreground before its
     * authorized session expires (30 seconds).
     */
    private const val SESSION_EXPIRY_MS = 30_000L

    /** Package name → timestamp of last time it was seen in foreground. */
    private val authorizedApps = mutableMapOf<String, Long>()

    /** Package name → timestamp of last foreground detection. */
    private val lastSeenForeground = mutableMapOf<String, Long>()

    /**
     * Records that [packageName] has been authorized by the face-auth
     * pipeline and should not trigger re-authentication.
     */
    fun authorizeApp(packageName: String) {
        val now = System.currentTimeMillis()
        authorizedApps[packageName] = now
        lastSeenForeground[packageName] = now
        Log.d(TAG, "Authorized session for $packageName")
    }

    /**
     * Updates the "last seen in foreground" timestamp for [packageName].
     * Call this on every poll tick when the app is still in the foreground.
     */
    fun markForeground(packageName: String) {
        lastSeenForeground[packageName] = System.currentTimeMillis()
    }

    /**
     * Returns `true` if [packageName] has a valid authorized session
     * (i.e., was recently authorized and hasn't been backgrounded
     * longer than [SESSION_EXPIRY_MS]).
     */
    fun isAuthorized(packageName: String): Boolean {
        val authTime = authorizedApps[packageName] ?: return false
        val lastSeen = lastSeenForeground[packageName] ?: return false
        val now = System.currentTimeMillis()

        // If the app has been out of the foreground for too long, expire
        if (now - lastSeen > SESSION_EXPIRY_MS) {
            Log.d(TAG, "Session expired for $packageName (backgrounded ${now - lastSeen}ms)")
            revokeApp(packageName)
            return false
        }

        return true
    }

    /**
     * Revokes the authorized session for [packageName].
     */
    fun revokeApp(packageName: String) {
        authorizedApps.remove(packageName)
        lastSeenForeground.remove(packageName)
        Log.d(TAG, "Revoked session for $packageName")
    }

    /**
     * Clears all authorized sessions (e.g. on service restart).
     */
    fun clearAll() {
        authorizedApps.clear()
        lastSeenForeground.clear()
        Log.d(TAG, "All sessions cleared")
    }

    /**
     * Returns `true` if [packageName] is currently being intercepted
     * (auth flow in progress) to avoid launching multiple auth activities.
     */
    private val interceptingApps = mutableSetOf<String>()

    fun markIntercepting(packageName: String) {
        interceptingApps.add(packageName)
    }

    fun clearIntercepting(packageName: String) {
        interceptingApps.remove(packageName)
    }

    fun isIntercepting(packageName: String): Boolean {
        return packageName in interceptingApps
    }

    fun isAnyIntercepting(): Boolean {
        return interceptingApps.isNotEmpty()
    }
}
