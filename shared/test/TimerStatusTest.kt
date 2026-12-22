package com.pomodoro

import com.pomodoro.domain.Phase
import com.pomodoro.domain.SessionState
import com.pomodoro.domain.SessionStatus
import com.pomodoro.presentation.timerWindowTitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimerStatusTest {
    @Test fun windowTitleStatesRunningAndPausedWithoutOpeningTheApp() {
        val base = SessionState()
        assertEquals("Aggressive Pomodoro", timerWindowTitle(base, 25 * 60_000L))
        assertEquals("24:12 · FOCUS RUNNING — Aggressive Pomodoro",
            timerWindowTitle(base.copy(status = SessionStatus.RUNNING), 24 * 60_000L + 12_000L))
        assertEquals("04:03 · SHORT BREAK PAUSED — Aggressive Pomodoro",
            timerWindowTitle(base.copy(status = SessionStatus.PAUSED, phase = Phase.SHORT_BREAK), 4 * 60_000L + 3_000L))
        assertTrue(timerWindowTitle(base.copy(status = SessionStatus.WAITING), 0).startsWith("FOCUS DONE"))
    }
}
