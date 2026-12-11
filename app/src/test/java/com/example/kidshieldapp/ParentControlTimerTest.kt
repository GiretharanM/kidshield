package com.example.kidshieldapp

import com.example.kidshieldapp.ml.ParentControlTimer
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for [ParentControlTimer] using a fake/injectable [Clock]
 * so we can advance time without real delays.
 *
 * Same testing pattern as the existing LivenessDetector tests.
 *
 * Note: We use a secondary constructor-style approach — we create the
 * timer with a custom [onTimeLimitReached] callback that sets a flag,
 * so we never need a real Android [Context] (the callback replaces the
 * default "go home" behavior).
 */
class ParentControlTimerTest {

    /** Fake clock whose time can be advanced programmatically. */
    private class FakeClock(var now: Long = 0L) : ParentControlTimer.Clock {
        override fun currentTimeMillis(): Long = now
        fun advance(ms: Long) { now += ms }
    }

    private val fakeClock = FakeClock(now = 1_000_000L)
    private var callbackFired = false

    /**
     * Creates a testable timer that doesn't touch Android APIs.
     * The [onTimeLimitReached] lambda replaces the default "go home" Intent.
     */
    private fun createTimer(): ParentControlTimer {
        callbackFired = false
        return ParentControlTimer.createForTest(
            clock = fakeClock,
            onTimeLimitReached = { callbackFired = true }
        )
    }

    // ── Basic start / tick / expiry ─────────────────────────────────

    @Test
    fun `start initializes timer correctly`() {
        val timer = createTimer()
        timer.start(10) // 10 minutes
        assertTrue(timer.isRunning)
        assertFalse(timer.isExpired)
        assertEquals(0L, timer.elapsedMs)
    }

    @Test
    fun `tick before time limit does not expire`() {
        val timer = createTimer()
        timer.start(5) // 5 minutes = 300_000 ms
        fakeClock.advance(299_999)
        val expired = timer.tick()
        assertFalse(expired)
        assertFalse(timer.isExpired)
        assertTrue(timer.isRunning)
        assertFalse(callbackFired)
    }

    @Test
    fun `tick at exact time limit expires and fires callback`() {
        val timer = createTimer()
        timer.start(5) // 300_000 ms
        fakeClock.advance(300_000)
        val expired = timer.tick()
        assertTrue(expired)
        assertTrue(timer.isExpired)
        assertFalse(timer.isRunning)
        assertTrue(callbackFired)
    }

    @Test
    fun `tick past time limit also expires`() {
        val timer = createTimer()
        timer.start(1) // 60_000 ms
        fakeClock.advance(120_000) // 2 minutes
        val expired = timer.tick()
        assertTrue(expired)
        assertTrue(timer.isExpired)
        assertTrue(callbackFired)
    }

    @Test
    fun `tick after expiry returns false`() {
        val timer = createTimer()
        timer.start(1)
        fakeClock.advance(60_000)
        timer.tick() // expires
        callbackFired = false

        fakeClock.advance(10_000)
        val again = timer.tick()
        assertFalse(again) // already expired, should not fire again
        assertFalse(callbackFired) // callback should not fire again
    }

    // ── Stop ────────────────────────────────────────────────────────

    @Test
    fun `stop pauses the timer`() {
        val timer = createTimer()
        timer.start(5)
        fakeClock.advance(100_000)
        timer.stop()
        assertFalse(timer.isRunning)
        assertEquals(100_000L, timer.elapsedMs)
    }

    @Test
    fun `tick after stop does not expire`() {
        val timer = createTimer()
        timer.start(1) // 60_000 ms
        fakeClock.advance(30_000)
        timer.stop()
        fakeClock.advance(60_000) // well past the limit
        assertFalse(timer.tick())
        assertFalse(timer.isExpired)
    }

    // ── Lifecycle pause/resume ──────────────────────────────────────

    @Test
    fun `onPause accumulates foreground time and stops running`() {
        val timer = createTimer()
        timer.start(5)
        fakeClock.advance(50_000)
        timer.onPause(FakeLifecycleOwner)
        assertFalse(timer.isRunning)
        assertEquals(50_000L, timer.elapsedMs)
    }

    @Test
    fun `onResume resumes tracking from where we left off`() {
        val timer = createTimer()
        timer.start(5) // 300_000 ms
        fakeClock.advance(100_000)
        timer.onPause(FakeLifecycleOwner)
        assertEquals(100_000L, timer.elapsedMs)

        fakeClock.advance(50_000) // time passes in background, not counted

        timer.onResume(FakeLifecycleOwner)
        assertTrue(timer.isRunning)

        fakeClock.advance(199_999)
        assertFalse(timer.tick()) // 100k + 199_999 = 299_999 < 300_000

        fakeClock.advance(1)
        assertTrue(timer.tick()) // 100k + 200_000 = 300_000 → expired
        assertTrue(callbackFired)
    }

    @Test
    fun `background time is not counted`() {
        val timer = createTimer()
        timer.start(1) // 60_000 ms
        fakeClock.advance(30_000)
        timer.onPause(FakeLifecycleOwner)

        // Simulate 10 minutes in background
        fakeClock.advance(600_000)

        timer.onResume(FakeLifecycleOwner)
        // Only 30_000 ms accumulated, need 30_000 more
        fakeClock.advance(29_999)
        assertFalse(timer.tick())

        fakeClock.advance(1)
        assertTrue(timer.tick()) // 30k + 30k = 60k → expired
    }

    // ── Edge cases ──────────────────────────────────────────────────

    @Test(expected = IllegalArgumentException::class)
    fun `start with zero duration throws`() {
        val timer = createTimer()
        timer.start(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `start with negative duration throws`() {
        val timer = createTimer()
        timer.start(-5)
    }

    @Test
    fun `restart resets accumulated time`() {
        val timer = createTimer()
        timer.start(1)
        fakeClock.advance(30_000)
        timer.start(2) // restart with 2 minutes
        assertEquals(0L, timer.elapsedMs)
        assertFalse(timer.isExpired)
    }

    // ── Fake LifecycleOwner for tests ───────────────────────────────

    private object FakeLifecycleOwner : androidx.lifecycle.LifecycleOwner {
        private val fakeLifecycle = object : androidx.lifecycle.Lifecycle() {
            override val currentState: State = State.RESUMED
            override fun addObserver(observer: androidx.lifecycle.LifecycleObserver) {}
            override fun removeObserver(observer: androidx.lifecycle.LifecycleObserver) {}
        }
        override val lifecycle: androidx.lifecycle.Lifecycle = fakeLifecycle
    }
}
