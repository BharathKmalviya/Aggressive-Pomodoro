package com.pomodoro.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSessionMonitorTest {
    private fun probe(connected: Boolean?, locked: Boolean?, input: Boolean?) =
        WindowsSessionProbe(object : WindowsSessionApi {
            override fun isSessionActive() = connected
            override fun isSessionLocked() = locked
            override fun isInputDesktop() = input
        })

    @Test fun onlyConnectedUnlockedInputDesktopAllowsAlerts() {
        val values = listOf(true, false, null)
        for (connected in values) for (locked in values) for (input in values) {
            val expected = when {
                connected == false || locked == true || input == false -> DesktopAvailability.UNAVAILABLE
                connected == true && locked == false && input == true -> DesktopAvailability.AVAILABLE
                else -> DesktopAvailability.UNKNOWN
            }
            assertEquals(expected, probe(connected, locked, input).query(),
                "connected=$connected, locked=$locked, input=$input")
        }
    }

    // Measured on Windows 11: LockApp regains the input desktop under a second after Win+L.
    @Test fun lockScreenOnTheInputDesktopStaysUnavailable() {
        assertEquals(DesktopAvailability.UNAVAILABLE,
            probe(connected = true, locked = true, input = true).query())
    }

    @Test fun sessionProbeFailureSilencesAlertsAndRecoversOnNextSample() {
        var fail = true
        val monitor = DesktopSessionMonitor(probe = {
            if (fail) error("Windows query unavailable") else DesktopAvailability.AVAILABLE
        }, initial = DesktopAvailability.UNKNOWN)
        assertFalse(monitor.canPlay())
        assertEquals(DesktopAvailability.UNKNOWN, monitor.refresh())
        assertFalse(monitor.canPlay())
        fail = false
        assertEquals(DesktopAvailability.AVAILABLE, monitor.refresh())
        assertTrue(monitor.canPlay())
    }

    @Test fun nativeLibraryFailureIsRecoverableAndDoesNotEscapeIntoTimerLoop() {
        val monitor = DesktopSessionMonitor(probe = { throw UnsatisfiedLinkError("missing DLL") },
            initial = DesktopAvailability.AVAILABLE)
        assertFalse(monitor.canPlay())
        assertEquals(DesktopAvailability.UNKNOWN, monitor.refresh())
    }

    @Test fun audioRechecksLockAfterPollAndDoesNotResumeBeforeNextAvailableSample() {
        var state = DesktopAvailability.AVAILABLE
        val monitor = DesktopSessionMonitor(probe = { state }, initial = DesktopAvailability.UNKNOWN)
        assertEquals(DesktopAvailability.AVAILABLE, monitor.refresh())
        assertTrue(monitor.canPlay())
        state = DesktopAvailability.UNAVAILABLE
        assertFalse(monitor.canPlay()) // lock after the UI's last sample
        monitor.refresh()
        state = DesktopAvailability.AVAILABLE
        assertFalse(monitor.canPlay()) // UI has yet to reconcile the return
        monitor.refresh()
        assertTrue(monitor.canPlay())
    }
}
