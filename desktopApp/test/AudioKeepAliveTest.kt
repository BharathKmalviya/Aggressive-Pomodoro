package com.pomodoro.platform

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioKeepAliveTest {
    private class FakeLine : KeepAliveLine {
        val written = CountDownLatch(3)
        val closed = CountDownLatch(1)
        @Volatile var stopped = false
        override fun write(bytes: ByteArray) {
            assertEquals(882 * 2, bytes.size)
            written.countDown()
            Thread.sleep(2)
        }
        override fun close() { stopped = true; closed.countDown() }
    }

    @Test fun silentStreamHasInaudibleNonZeroSamples() {
        val block = quietBlock()
        assertEquals(882 * 2, block.size)
        val samples = (0 until 882).map { (block[it * 2].toInt() and 0xFF) or (block[it * 2 + 1].toInt() shl 8) }
        assertTrue(samples.all { it == 1 || it == -1 })
        assertEquals(setOf(1, -1), samples.toSet())
    }

    @Test fun clicksStayWarmOnlyAfterRecentInputAndAlarmsWhenDue() {
        assertTrue(shouldKeepAudioWarm(clicksWanted = true, alarmDue = false, sinceInputMs = 0))
        assertTrue(shouldKeepAudioWarm(true, false, WARM_AFTER_INPUT_MS - 1))
        assertFalse(shouldKeepAudioWarm(true, false, WARM_AFTER_INPUT_MS))
        assertFalse(shouldKeepAudioWarm(clicksWanted = false, alarmDue = false, sinceInputMs = 0))
        assertTrue(shouldKeepAudioWarm(clicksWanted = false, alarmDue = true, sinceInputMs = Long.MAX_VALUE))
    }

    @Test fun holdOpensOneLineStreamsAndReleasesWhenNoLongerNeeded() {
        val opens = AtomicInteger()
        val line = FakeLine()
        val keepAlive = AudioKeepAlive(openLine = { opens.incrementAndGet(); line })
        try {
            repeat(5) { keepAlive.hold(true) }
            assertTrue(line.written.await(2, TimeUnit.SECONDS))
            assertEquals(1, opens.get())
            keepAlive.hold(false)
            assertTrue(line.closed.await(2, TimeUnit.SECONDS))
            assertTrue(line.stopped)
        } finally { keepAlive.close() }
    }

    @Test fun closeReleasesTheDeviceAndRefusesToReopen() {
        val opens = AtomicInteger()
        val line = FakeLine()
        val keepAlive = AudioKeepAlive(openLine = { opens.incrementAndGet(); line })
        keepAlive.hold(true)
        assertTrue(line.written.await(2, TimeUnit.SECONDS))
        keepAlive.close()
        assertTrue(line.closed.await(2, TimeUnit.SECONDS))
        keepAlive.hold(true)
        Thread.sleep(50)
        assertEquals(1, opens.get())
    }

    @Test fun failedOpenBacksOffThenRetries() {
        var now = 0L
        val attempts = AtomicInteger()
        val attempted = CountDownLatch(1)
        val keepAlive = AudioKeepAlive(openLine = {
            attempts.incrementAndGet(); attempted.countDown(); error("no device")
        }, nanoTime = { now })
        try {
            keepAlive.hold(true)
            assertTrue(attempted.await(2, TimeUnit.SECONDS))
            Thread.sleep(100)
            keepAlive.hold(true)
            Thread.sleep(50)
            assertEquals(1, attempts.get())
            now = 5_000_000_001L
            keepAlive.hold(true)
            val deadline = System.nanoTime() + 2_000_000_000L
            while (attempts.get() < 2 && System.nanoTime() < deadline) Thread.sleep(5)
            assertEquals(2, attempts.get())
        } finally { keepAlive.close() }
    }
}
