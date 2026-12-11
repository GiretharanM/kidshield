package com.example.kidshieldapp.ml

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Lifecycle-aware timer that tracks how long a child spends in a
 * video-streaming app and triggers a "go home" action when the
 * parent-configured time limit is reached.
 *
 * ## Design notes
 * - **Lifecycle-aware**: pauses elapsed tracking when the app goes to
 *   background and resumes when it returns to foreground.
 * - **Injectable clock**: accepts a [Clock] interface so unit tests
 *   can advance time without real delays.
 * - **Storage**: the parent-configured duration (minutes) is persisted
 *   in [SharedPreferences] under key [PREF_TIMER_DURATION_MINUTES].
 */
class ParentControlTimer(
    private val context: Context?,
    private val clock: Clock = SystemClock,
    private val onTimeLimitReached: () -> Unit = { context?.let { goToHomeScreen(it) } }
) : DefaultLifecycleObserver {

    // ── Clock abstraction ────────────────────────────────────────────

    /** Injectable clock for testability. */
    interface Clock {
        fun currentTimeMillis(): Long
    }

    /** Production clock backed by [System.currentTimeMillis]. */
    object SystemClock : Clock {
        override fun currentTimeMillis(): Long = System.currentTimeMillis()
    }

    // ── State ────────────────────────────────────────────────────────

    /** Total accumulated foreground time in milliseconds. */
    var elapsedMs: Long = 0L
        private set

    /** Whether the timer is currently running (app in foreground). */
    var isRunning: Boolean = false
        private set

    /** Whether the time limit has been reached. */
    var isExpired: Boolean = false
        private set

    private var foregroundStartMs: Long = 0L
    private var timeLimitMs: Long = 0L

    // ── Public API ───────────────────────────────────────────────────

    /**
     * Starts (or restarts) the timer with the given [durationMinutes].
     * Resets all accumulated time.
     */
    fun start(durationMinutes: Int) {
        require(durationMinutes > 0) { "Duration must be positive" }
        timeLimitMs = durationMinutes * 60_000L
        elapsedMs = 0L
        isExpired = false
        isRunning = true
        foregroundStartMs = clock.currentTimeMillis()
    }

    /**
     * Manually stops the timer without triggering the callback.
     */
    fun stop() {
        if (isRunning) {
            accumulateForegroundTime()
        }
        isRunning = false
    }

    /**
     * Call this periodically (e.g. every frame or every second) while
     * the timer is running to check whether the limit has been reached.
     *
     * @return `true` if the time limit was just reached on this tick.
     */
    fun tick(): Boolean {
        if (!isRunning || isExpired) return false

        val now = clock.currentTimeMillis()
        val currentElapsed = elapsedMs + (now - foregroundStartMs)

        if (currentElapsed >= timeLimitMs) {
            elapsedMs = currentElapsed
            isExpired = true
            isRunning = false
            onTimeLimitReached()
            return true
        }
        return false
    }

    // ── Lifecycle callbacks ──────────────────────────────────────────

    override fun onResume(owner: LifecycleOwner) {
        if (isExpired) return
        if (timeLimitMs > 0L) {
            isRunning = true
            foregroundStartMs = clock.currentTimeMillis()
        }
    }

    override fun onPause(owner: LifecycleOwner) {
        if (isRunning) {
            accumulateForegroundTime()
            isRunning = false
        }
    }

    // ── Internals ────────────────────────────────────────────────────

    private fun accumulateForegroundTime() {
        val now = clock.currentTimeMillis()
        elapsedMs += (now - foregroundStartMs)
        foregroundStartMs = now
    }

    companion object {

        const val PREFS_NAME = "kidshield_parent_timer"
        const val PREF_TIMER_DURATION_MINUTES = "timer_duration_minutes"
        const val DEFAULT_DURATION_MINUTES = 30

        /** Reads the parent-configured duration from SharedPreferences. */
        fun getSavedDuration(context: Context): Int {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getInt(PREF_TIMER_DURATION_MINUTES, DEFAULT_DURATION_MINUTES)
        }

        /** Saves the parent-configured duration to SharedPreferences. */
        fun saveDuration(context: Context, minutes: Int) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt(PREF_TIMER_DURATION_MINUTES, minutes).apply()
        }

        /** Sends the user to the Android home screen. */
        private fun goToHomeScreen(context: Context) {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }

        /**
         * Factory for JVM unit tests — creates a timer that never
         * touches Android APIs (no Context, custom callback).
         */
        @JvmStatic
        fun createForTest(
            clock: Clock,
            onTimeLimitReached: () -> Unit
        ): ParentControlTimer {
            return ParentControlTimer(
                context = null,
                clock = clock,
                onTimeLimitReached = onTimeLimitReached
            )
        }
    }
}
