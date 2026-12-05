package com.pomodoro.presentation

import com.pomodoro.data.AppStore
import com.pomodoro.data.SnapshotStore
import com.pomodoro.domain.Phase
import com.pomodoro.domain.CloseBehavior
import com.pomodoro.domain.Completion
import com.pomodoro.domain.ProductState
import com.pomodoro.domain.SessionCommand
import com.pomodoro.domain.SessionStatus
import com.pomodoro.domain.TimeMark
import com.pomodoro.domain.TimerSettings
import com.pomodoro.domain.TaskCommand
import com.pomodoro.domain.newSession
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import java.util.concurrent.atomic.AtomicBoolean

class DesktopSessionControllerTest {
    @Test fun directTrayExitPreservesClosePreferenceTasksHistoryAndPendingCompletion() = runBlocking {
        val directory = Files.createTempDirectory("pomodoro-direct-tray-exit-test")
        try {
            for (behavior in CloseBehavior.entries) {
                val store = AppStore(directory.resolve("session.properties"))
                val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, closeBehavior = behavior,
                    automaticTransitions = false), store = store)
                val controller = fixture.controller
                try {
                    controller.dispatchTask(TaskCommand.Add("Preserve work through tray exit", 2))
                    controller.dispatchSession(SessionCommand.Start)
                    fixture.tick(60_000)
                    val before = controller.product
                    assertTrue(before.session.pending.isNotEmpty())
                    assertEquals(DesktopCloseAction.EXIT,
                        windowCloseAction(behavior, trayAvailable = true, explicitTrayExit = true))
                    controller.close()
                    assertEquals(before.copy(session = before.session.copy(deadlineMonotonicMs = null, lastMark = null)), store.load())
                    assertEquals(behavior, store.load().session.settings.closeBehavior)
                } finally { controller.close() }
            }
        } finally {
            check(directory.toAbsolutePath().normalize().startsWith(java.nio.file.Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize()))
            directory.toFile().deleteRecursively()
        }
    }

    @Test fun rememberedCloseChoiceIsInFinalSaveAndCanReturnToAskAfterRelaunch() = runBlocking {
        val directory = Files.createTempDirectory("pomodoro-close-choice-test")
        try {
            val store = AppStore(directory.resolve("session.properties"))
            for (behavior in listOf(CloseBehavior.BACKGROUND, CloseBehavior.EXIT)) {
                val fixture = Fixture(store = store)
                val controller = fixture.controller
                try {
                    controller.dispatchTask(TaskCommand.Add("Preserve this focus", 2))
                    controller.dispatchSession(SessionCommand.Start)
                    fixture.at(20_000)
                    controller.dispatchSession(SessionCommand.Pause)
                    val before = controller.product
                    controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(closeBehavior = behavior)))
                    assertEquals(before.session.remainingMs, controller.state.remainingMs)
                    assertEquals(before.activeTaskId, controller.product.activeTaskId)
                    assertEquals(before.board, controller.product.board)
                    assertEquals(before.history, controller.product.history)
                    assertEquals(before.session.settings.copy(closeBehavior = behavior), controller.state.settings)
                    controller.close()
                    val saved = store.load()
                    assertEquals(controller.product, saved)
                    val reopened = Fixture(saved = saved, store = store).controller
                    try {
                        assertEquals(behavior, reopened.state.settings.closeBehavior)
                        reopened.dispatchSession(SessionCommand.ChangeSettings(reopened.state.settings.copy(closeBehavior = CloseBehavior.ASK)))
                    } finally { reopened.close() }
                    assertEquals(CloseBehavior.ASK, store.load().session.settings.closeBehavior)
                    assertEquals(saved.session.remainingMs, store.load().session.remainingMs)
                } finally { controller.close() }
            }
        } finally { directory.toFile().deleteRecursively() }
    }

    @Test fun trayPauseAtDeadlineAndStaleCommandsPreserveSuccessorAndCredit() = runBlocking {
        val fixture = Fixture()
        val controller = fixture.controller
        try {
            controller.dispatchTask(TaskCommand.Add("Tray focus", 2))
            controller.dispatchSession(desktopTrayState(controller.product, controller.state.remainingMs,
                "2026-09-28", UpdateStatus.IDLE).primaryCommand!!)
            val captured = controller.product.activeTaskId
            fixture.tick(59_000)
            val pause = desktopTrayState(controller.product, controller.state.remainingAt(controller.now),
                "2026-09-28", UpdateStatus.IDLE).primaryCommand!!
            fixture.at(60_000)
            controller.dispatchSession(pause)
            assertEquals(Phase.SHORT_BREAK, controller.state.phase)
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            assertEquals(1, controller.product.board.tasks.single { it.id == captured }.completed)
            assertEquals(1, controller.product.history.on("2026-09-28").sessions)
            controller.dispatchSession(pause)
            controller.dispatchSession(SessionCommand.ResetPhase(1))
            controller.dispatchSession(SessionCommand.SkipPhase(1))
            assertEquals(Phase.SHORT_BREAK, controller.state.phase)
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            assertTrue(controller.state.pending.isEmpty())
            assertEquals(1, controller.state.completedFocus)
        } finally { controller.close() }
    }

    @Test fun trayPauseResumeAndSavedTogglesRetainProgressOwnershipAndPendingEvents() = runBlocking {
        val store = MemoryStore()
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, automaticTransitions = false), store = store)
        val controller = fixture.controller
        try {
            controller.dispatchTask(TaskCommand.Add("Stay with this task", 1))
            controller.dispatchSession(SessionCommand.StartPhase(controller.state.phaseId))
            val captured = controller.product.activeTaskId
            fixture.at(20_000)
            controller.dispatchSession(desktopTrayState(controller.product, 40_000,
                "2026-09-28", UpdateStatus.IDLE).primaryCommand!!)
            fixture.at(30_000)
            controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(soundEnabled = false)))
            controller.dispatchSession(desktopTrayState(controller.product, controller.state.remainingMs,
                "2026-09-28", UpdateStatus.IDLE).primaryCommand!!)
            assertEquals(captured, controller.product.activeTaskId)
            assertEquals(40_000L, controller.state.remainingAt(controller.now))
            fixture.tick(70_000)
            val before = controller.product
            controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(aggressiveAlertsEnabled = false)))
            assertEquals(before.session.pending, controller.state.pending)
            assertEquals(before.history, controller.product.history)
            assertEquals(before.board, controller.product.board)
            assertEquals(before.session.remainingMs, controller.state.remainingMs)
            assertEquals(before.session.settings.copy(aggressiveAlertsEnabled = false), controller.state.settings)
            controller.close()
            val saved = store.snapshots.last()
            assertEquals(controller.product, saved)
            assertEquals(false, saved.session.settings.soundEnabled)
            assertEquals(false, saved.session.settings.aggressiveAlertsEnabled)
            assertEquals(1, saved.session.pending.size)
        } finally { controller.close() }
    }

    private class MemoryStore : SnapshotStore {
        val snapshots = mutableListOf<ProductState>()
        override fun load() = ProductState()
        @Synchronized override fun save(snapshot: ProductState) { snapshots += snapshot }
    }

    private class Fixture(
        settings: TimerSettings = TimerSettings(focusMinutes = 1, shortBreakMinutes = 1, longBreakMinutes = 1),
        saved: ProductState = ProductState(session = newSession(settings)),
        val store: SnapshotStore = MemoryStore(),
        callback: ((Completion, Boolean) -> Unit)? = null,
        initialDesktopAvailable: Boolean = true,
    ) {
        var monotonic = 0L
        var wall = 0L
        val alerts = mutableListOf<Pair<Completion, Boolean>>()
        val controller = DesktopSessionController(store, saved, { TimeMark(monotonic, wall) },
            { "2026-09-28" }, { event, sound -> alerts += event to sound; callback?.invoke(event, sound) },
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), initialDesktopAvailable)
        fun at(time: Long) { monotonic = time; wall = time }
        fun tick(time: Long) { at(time); controller.tick() }
    }

    @Test fun lockedCompletionsKeepBoundedProgressAndCreditThenReturnOnceWithoutReminderBurst() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, shortBreakMinutes = 1,
            pauseWhenLocked = false))
        val controller = fixture.controller
        try {
            controller.dispatchTask(TaskCommand.Add("Locked session", 2))
            controller.dispatchSession(SessionCommand.Start)
            fixture.at(59_000)
            assertEquals(false, controller.updateDesktopAvailability(false))
            fixture.tick(60_000)
            fixture.tick(70_000)
            fixture.tick(120_000)
            fixture.tick(600_000)
            assertTrue(fixture.alerts.isEmpty())
            assertEquals(2, controller.state.pending.size)
            assertEquals(SessionStatus.WAITING, controller.state.status)
            assertEquals(1, controller.product.history.on("2026-09-28").sessions)
            assertEquals(1, controller.product.board.tasks.single().completed)
            assertTrue(controller.updateDesktopAvailability(true))
            assertEquals(listOf(controller.state.pending.first()), fixture.alerts.map { it.first })
            assertEquals(false, controller.updateDesktopAvailability(true))
            fixture.tick(609_999)
            assertEquals(1, fixture.alerts.size)
            fixture.tick(610_000)
            assertEquals(2, fixture.alerts.size)
            assertEquals(2, controller.state.pending.size)
        } finally { controller.close() }
        assertEquals(2, (fixture.store as MemoryStore).snapshots.last().session.pending.size)
    }

    @Test fun returnReconcilesSleepingDeadlineWhileSilentAndCreditsOnlyOneExpiredPhase() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, shortBreakMinutes = 1,
            pauseWhenLocked = false))
        val controller = fixture.controller
        try {
            controller.dispatchSession(SessionCommand.Start)
            controller.updateDesktopAvailability(false)
            fixture.at(600_000) // no ticks during sleep
            assertTrue(controller.updateDesktopAvailability(true))
            assertEquals(1, fixture.alerts.size)
            assertTrue(controller.state.pending.isEmpty())
            assertEquals(Phase.SHORT_BREAK, controller.state.phase)
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            assertEquals(660_000L, controller.state.deadlineMonotonicMs)
            controller.tick()
            assertEquals(1, fixture.alerts.size)
        } finally { controller.close() }
    }

    @Test fun returnRespectsMutedSoundAndDisabledRemindersInConfirmationMode() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, soundEnabled = false,
            aggressiveAlertsEnabled = false, automaticTransitions = false, pauseWhenLocked = false))
        val controller = fixture.controller
        try {
            controller.dispatchSession(SessionCommand.Start)
            controller.updateDesktopAvailability(false)
            fixture.tick(60_000)
            fixture.at(90_000)
            assertTrue(controller.updateDesktopAvailability(true))
            assertEquals(listOf(false), fixture.alerts.map { it.second })
            assertEquals(SessionStatus.WAITING, controller.state.status)
            fixture.tick(120_000)
            assertEquals(1, fixture.alerts.size)
            assertEquals(false, controller.state.settings.soundEnabled)
            assertEquals(false, controller.state.settings.aggressiveAlertsEnabled)
        } finally { controller.close() }
    }

    @Test fun continueModeLockAndReturnWithoutCompletionPreservesRunningAndPausedTime() = runBlocking {
        for (paused in listOf(false, true)) {
            val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, pauseWhenLocked = false))
            val controller = fixture.controller
            try {
                controller.dispatchSession(SessionCommand.Start)
                fixture.at(5_000)
                if (paused) controller.dispatchSession(SessionCommand.Pause)
                controller.updateDesktopAvailability(false)
                fixture.at(20_000)
                assertEquals(false, controller.updateDesktopAvailability(true))
                assertEquals(if (paused) 55_000L else 40_000L, controller.state.remainingAt(controller.now))
                assertEquals(if (paused) SessionStatus.PAUSED else SessionStatus.RUNNING, controller.state.status)
                assertTrue(fixture.alerts.isEmpty())
            } finally { controller.close() }
        }
    }

    @Test fun defaultLockPauseExcludesLockedTimeAndResumesWithSameCapturedTask() = runBlocking {
        val fixture = Fixture()
        val controller = fixture.controller
        try {
            assertTrue(controller.state.settings.pauseWhenLocked)
            controller.dispatchTask(TaskCommand.Add("Original focus", 2))
            controller.dispatchSession(SessionCommand.Start)
            val capturedTask = controller.product.activeTaskId
            fixture.at(20_000)
            controller.updateDesktopAvailability(false)
            assertEquals(SessionStatus.PAUSED, controller.state.status)
            assertTrue(controller.state.pausedForLock)
            assertEquals(40_000L, controller.state.remainingMs)
            fixture.tick(600_000)
            controller.dispatchTask(TaskCommand.Add("Next focus", 1))
            assertEquals(capturedTask, controller.product.activeTaskId)
            assertEquals(40_000L, controller.state.remainingMs)
            assertTrue(fixture.alerts.isEmpty())
            assertEquals(0, controller.product.history.on("2026-09-28").sessions)
            assertEquals(false, controller.updateDesktopAvailability(true))
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            assertEquals(false, controller.state.pausedForLock)
            assertEquals(640_000L, controller.state.deadlineMonotonicMs)
            controller.updateDesktopAvailability(true)
            fixture.tick(639_999)
            assertTrue(fixture.alerts.isEmpty())
            fixture.tick(640_000)
            assertEquals(1, fixture.alerts.size)
            assertEquals(1, controller.product.board.tasks.first().completed)
            assertEquals(0, controller.product.board.tasks.last().completed)
        } finally { controller.close() }
    }

    @Test fun unlockDoesNotStartManualPausedIdleWaitingOrClockSafetyPausedTimers() = runBlocking {
        val manual = newSession(TimerSettings(focusMinutes = 1)).copy(status = SessionStatus.PAUSED,
            remainingMs = 30_000)
        val waiting = manual.copy(phase = Phase.SHORT_BREAK, phaseId = 2, status = SessionStatus.WAITING,
            durationMs = 300_000, remainingMs = 300_000, pending = listOf(Completion(1, Phase.FOCUS)))
        for (saved in listOf(newSession(), manual, manual.copy(message = "The system clock changed."), waiting)) {
            val fixture = Fixture(saved = ProductState(session = saved))
            try {
                fixture.controller.updateDesktopAvailability(false)
                fixture.at(600_000)
                fixture.controller.updateDesktopAvailability(true)
                assertEquals(saved.status, fixture.controller.state.status)
                assertEquals(saved.remainingMs, fixture.controller.state.remainingMs)
                assertEquals(false, fixture.controller.state.pausedForLock)
            } finally { fixture.controller.close() }
        }
    }

    @Test fun lockAtDeadlineCreditsCompletionOnceAndPausesAutomaticSuccessor() = runBlocking {
        for (automatic in listOf(true, false)) {
            val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, shortBreakMinutes = 1,
                automaticTransitions = automatic))
            val controller = fixture.controller
            try {
                controller.dispatchSession(SessionCommand.Start)
                fixture.at(60_000)
                controller.updateDesktopAvailability(false)
                assertEquals(Phase.SHORT_BREAK, controller.state.phase)
                assertEquals(if (automatic) SessionStatus.PAUSED else SessionStatus.WAITING, controller.state.status)
                assertEquals(automatic, controller.state.pausedForLock)
                fixture.tick(600_000)
                assertEquals(1, controller.state.pending.size)
                assertTrue(fixture.alerts.isEmpty())
                assertTrue(controller.updateDesktopAvailability(true))
                assertEquals(if (automatic) SessionStatus.RUNNING else SessionStatus.WAITING, controller.state.status)
                assertEquals(1, fixture.alerts.size)
                assertEquals(1, controller.product.history.on("2026-09-28").sessions)
            } finally { controller.close() }
        }
    }

    @Test fun savingLockPreferenceWhileUnavailableAppliesToOnlyAutomaticPauses() = runBlocking {
        val fixture = Fixture()
        val controller = fixture.controller
        try {
            controller.dispatchSession(SessionCommand.Start)
            fixture.at(10_000)
            controller.updateDesktopAvailability(false)
            fixture.at(100_000)
            controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(pauseWhenLocked = false)))
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            assertEquals(150_000L, controller.state.deadlineMonotonicMs)
            fixture.at(110_000)
            controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(pauseWhenLocked = true)))
            assertTrue(controller.state.pausedForLock)
            assertEquals(40_000L, controller.state.remainingMs)
            controller.dispatchSession(SessionCommand.Pause)
            assertEquals(false, controller.state.pausedForLock)
            controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(pauseWhenLocked = false)))
            controller.updateDesktopAvailability(true)
            assertEquals(SessionStatus.PAUSED, controller.state.status)
            assertTrue(fixture.alerts.isEmpty())
        } finally { controller.close() }
    }

    @Test fun resetAndSkipWhileAutomaticallyPausedCannotResumeReplacementPhaseOnUnlock() = runBlocking {
        for (command in listOf(SessionCommand.Reset, SessionCommand.Skip)) {
            val fixture = Fixture()
            try {
                fixture.controller.dispatchSession(SessionCommand.Start)
                fixture.at(20_000)
                fixture.controller.updateDesktopAvailability(false)
                fixture.controller.dispatchSession(command)
                fixture.at(600_000)
                fixture.controller.updateDesktopAvailability(true)
                assertEquals(SessionStatus.IDLE, fixture.controller.state.status)
                assertEquals(false, fixture.controller.state.pausedForLock)
                assertEquals(0, fixture.controller.state.completedFocus)
                assertTrue(fixture.alerts.isEmpty())
            } finally { fixture.controller.close() }
        }
    }

    @Test fun savedAutomaticPauseWaitsForConfirmedDesktopAfterRestartAndPreservesTaskCredit() = runBlocking {
        val directory = Files.createTempDirectory("pomodoro-lock-pause-test")
        try {
            val store = AppStore(directory.resolve("session.properties"))
            val first = Fixture(store = store)
            first.controller.dispatchTask(TaskCommand.Add("Keep this task", 2))
            first.controller.dispatchSession(SessionCommand.Start)
            first.at(20_000)
            first.controller.updateDesktopAvailability(false)
            first.controller.close()
            val saved = store.load()
            assertTrue(saved.session.pausedForLock)
            val reopened = Fixture(saved = saved, store = store, initialDesktopAvailable = false)
            try {
                reopened.tick(600_000)
                assertEquals(SessionStatus.PAUSED, reopened.controller.state.status)
                assertEquals(40_000L, reopened.controller.state.remainingMs)
                assertTrue(reopened.alerts.isEmpty())
                reopened.controller.updateDesktopAvailability(true)
                assertEquals(saved.activeTaskId, reopened.controller.product.activeTaskId)
                assertEquals(640_000L, reopened.controller.state.deadlineMonotonicMs)
                reopened.tick(640_000)
                assertEquals(1, reopened.controller.product.board.tasks.single().completed)
                assertEquals(1, reopened.alerts.size)
            } finally { reopened.controller.close() }
        } finally { directory.toFile().deleteRecursively() }
    }

    @Test fun restoredPendingStaysSilentUntilFirstConfirmedAvailableDesktop() = runBlocking {
        val event = Completion(1, Phase.FOCUS)
        val saved = ProductState(session = newSession().copy(phase = Phase.SHORT_BREAK, phaseId = 2,
            status = SessionStatus.WAITING, pending = listOf(event)))
        val fixture = Fixture(saved = saved, initialDesktopAvailable = false)
        try {
            assertTrue(fixture.alerts.isEmpty())
            fixture.tick(50_000)
            assertTrue(fixture.alerts.isEmpty())
            assertTrue(fixture.controller.updateDesktopAvailability(true))
            assertEquals(listOf(event), fixture.alerts.map { it.first })
        } finally { fixture.controller.close() }
    }

    @Test fun acknowledgedPendingIsNotResurrectedOnReturnAndClosedControllerIgnoresReturn() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, automaticTransitions = false))
        val controller = fixture.controller
        try {
            controller.dispatchSession(SessionCommand.Start)
            fixture.tick(60_000)
            controller.updateDesktopAvailability(false)
            controller.dispatchSession(SessionCommand.Acknowledge)
            assertEquals(false, controller.updateDesktopAvailability(true))
            assertEquals(1, fixture.alerts.size)
            controller.updateDesktopAvailability(false)
        } finally { controller.close() }
        assertEquals(false, controller.updateDesktopAvailability(true))
        assertEquals(false, controller.desktopAvailable)
    }

    @Test fun savedRulesAndResetSurviveRealStorageAndRelaunch() = runBlocking {
        val directory = Files.createTempDirectory("pomodoro-rules-test")
        try {
            val store = AppStore(directory.resolve("session.properties"))
            val fixture = Fixture(store = store)
            val controller = fixture.controller
            controller.dispatchTask(TaskCommand.Add("Keep this task", 2))
            controller.dispatchSession(SessionCommand.Start)
            fixture.at(20_000)
            controller.dispatchSession(SessionCommand.Pause)
            val changed = controller.state.settings.copy(focusMinutes = 10, shortBreakMinutes = 3,
                longBreakMinutes = 7, longBreakEvery = 2, automaticTransitions = false,
                soundEnabled = false, clickSoundEnabled = false, aggressiveAlertsEnabled = false, reduceMotion = true)
            controller.dispatchSession(SessionCommand.ChangeSettings(changed))
            controller.close()
            val paused = store.load()
            assertEquals(changed, paused.session.settings)
            assertEquals(40_000L, paused.session.remainingMs)
            assertEquals(60_000L, paused.session.durationMs)
            val reopened = Fixture(saved = paused, store = store).controller
            try {
                reopened.dispatchSession(SessionCommand.ResetPhase(reopened.state.phaseId))
                assertEquals(600_000L, reopened.state.remainingMs)
                assertEquals(null, reopened.product.activeTaskId)
                assertEquals(paused.board, reopened.product.board)
                assertEquals(paused.history, reopened.product.history)
            } finally {
                reopened.close()
            }
            val idle = store.load()
            assertEquals(SessionStatus.IDLE, idle.session.status)
            assertEquals(600_000L, idle.session.durationMs)
            val third = Fixture(saved = idle, store = store).controller
            try {
                assertEquals(changed, third.state.settings)
                third.dispatchSession(SessionCommand.StartPhase(third.state.phaseId))
                assertEquals(600_000L, third.state.deadlineMonotonicMs)
            } finally {
                third.close()
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test fun legacyIdleRuleMismatchIsRepairedAndPersistedOnLaunch() = runBlocking {
        val directory = Files.createTempDirectory("pomodoro-legacy-rules-test")
        try {
            val store = AppStore(directory.resolve("session.properties"))
            val legacy = ProductState(session = newSession(TimerSettings(focusMinutes = 1))
                .copy(settings = TimerSettings(focusMinutes = 10)))
            store.save(legacy)
            val fixture = Fixture(saved = store.load(), store = store)
            try {
                assertEquals(600_000L, fixture.controller.state.remainingMs)
                assertEquals(legacy.board, fixture.controller.product.board)
                assertEquals(legacy.history, fixture.controller.product.history)
            } finally {
                fixture.controller.close()
            }
            assertEquals(600_000L, store.load().session.durationMs)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test fun remindersRepeatAtTenSecondsWithoutChangingCompletionCredit() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, automaticTransitions = false))
        val controller = fixture.controller
        controller.dispatchSession(SessionCommand.Start)
        fixture.tick(60_000)
        val firstCompletion = controller.state.pending.single()
        fixture.tick(69_999)
        assertEquals(1, fixture.alerts.size)
        fixture.tick(70_000)
        fixture.tick(70_000)
        assertEquals(listOf(firstCompletion, firstCompletion), fixture.alerts.map { it.first })
        assertEquals(listOf(firstCompletion), controller.state.pending)
        assertEquals(1, controller.product.history.on("2026-09-28").sessions)
        controller.close()
    }

    @Test fun delayedWaitingChecksSendOneReminderAndNewCompletionsTakePriority() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, shortBreakMinutes = 1, pauseWhenLocked = false))
        fixture.controller.dispatchSession(SessionCommand.Start)
        fixture.controller.updateDesktopAvailability(false)
        fixture.tick(60_000)
        fixture.tick(120_000)
        fixture.controller.updateDesktopAvailability(true)
        fixture.tick(600_000)
        fixture.tick(600_001)
        assertEquals(listOf(Phase.FOCUS, Phase.FOCUS), fixture.alerts.map { it.first.phase })
        assertEquals(2, fixture.controller.state.pending.size)
        assertEquals(1, fixture.controller.product.history.on("2026-09-28").sessions)
        fixture.controller.close()
    }

    @Test fun acknowledgementResetsRemainingQueueIntervalAndStopsWhenEmpty() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, shortBreakMinutes = 1, pauseWhenLocked = false))
        val controller = fixture.controller
        controller.dispatchSession(SessionCommand.Start)
        controller.updateDesktopAvailability(false)
        fixture.tick(60_000)
        fixture.tick(120_000)
        controller.updateDesktopAvailability(true)
        fixture.at(129_000)
        controller.dispatchSession(SessionCommand.Acknowledge)
        fixture.tick(138_999)
        assertEquals(1, fixture.alerts.size)
        fixture.tick(139_000)
        assertEquals(Phase.SHORT_BREAK, fixture.alerts.last().first.phase)
        controller.dispatchSession(SessionCommand.Acknowledge)
        controller.dispatchSession(SessionCommand.Pause)
        fixture.tick(160_000)
        assertEquals(2, fixture.alerts.size)
        assertTrue(controller.state.pending.isEmpty())
        controller.close()
    }

    @Test fun mutedRemindersRemainVisualAndReminderSettingIsIndependent() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, soundEnabled = false,
            automaticTransitions = false))
        val controller = fixture.controller
        controller.dispatchSession(SessionCommand.Start)
        fixture.tick(60_000)
        fixture.tick(70_000)
        assertEquals(listOf(false, false), fixture.alerts.map { it.second })
        controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(aggressiveAlertsEnabled = false)))
        fixture.tick(100_000)
        assertEquals(2, fixture.alerts.size)
        controller.dispatchSession(SessionCommand.ChangeSettings(controller.state.settings.copy(aggressiveAlertsEnabled = true)))
        fixture.tick(109_999)
        assertEquals(2, fixture.alerts.size)
        fixture.tick(110_000)
        assertEquals(3, fixture.alerts.size)
        controller.close()
    }

    @Test fun disabledRemindersStillDeliverTheInitialCompletion() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, aggressiveAlertsEnabled = false))
        fixture.controller.dispatchSession(SessionCommand.Start)
        fixture.tick(60_000)
        fixture.tick(90_000)
        assertEquals(1, fixture.alerts.size)
        fixture.controller.close()
    }

    @Test fun restoredPendingEventIsDeliveredOnceThenUsesMonotonicTime() = runBlocking {
        val event = Completion(1, Phase.FOCUS)
        val saved = ProductState(session = newSession().copy(phase = Phase.SHORT_BREAK, phaseId = 2,
            status = SessionStatus.WAITING, pending = listOf(event)))
        val fixture = Fixture(saved = saved)
        assertEquals(listOf(event), fixture.alerts.map { it.first })
        fixture.monotonic = 9_999
        fixture.wall = 3_600_000
        fixture.controller.tick()
        assertEquals(1, fixture.alerts.size)
        fixture.monotonic = 10_000
        fixture.wall = -3_600_000
        fixture.controller.tick()
        assertEquals(2, fixture.alerts.size)
        fixture.controller.close()
    }

    @Test fun throwingEffectsDoNotLoseCompletionOrPersistence() = runBlocking {
        val fixture = Fixture(settings = TimerSettings(focusMinutes = 1, automaticTransitions = false),
            callback = { _, _ -> error("audio failed") })
        fixture.controller.dispatchSession(SessionCommand.Start)
        fixture.tick(60_000)
        fixture.tick(70_000)
        fixture.controller.close()
        val persisted = (fixture.store as MemoryStore).snapshots.last()
        assertEquals(1, persisted.session.pending.size)
        assertEquals(1, persisted.history.on("2026-09-28").sessions)
        assertEquals(2, fixture.alerts.size)
    }

    @Test fun commandsUseFreshTimeWithoutWaitingForATick() = runBlocking {
        val fixture = Fixture()
        fixture.at(5_000)
        fixture.controller.dispatchSession(SessionCommand.Start)
        assertEquals(65_000L, fixture.controller.state.deadlineMonotonicMs)
        fixture.at(20_000)
        fixture.controller.dispatchSession(SessionCommand.Pause)
        assertEquals(45_000L, fixture.controller.state.remainingMs)
        fixture.at(30_000)
        fixture.controller.dispatchSession(SessionCommand.Resume)
        assertEquals(75_000L, fixture.controller.state.deadlineMonotonicMs)
        fixture.at(75_000)
        fixture.controller.dispatchSession(SessionCommand.Reset)
        assertEquals(Phase.SHORT_BREAK, fixture.controller.state.phase)
        assertEquals(1, fixture.alerts.size)
        fixture.controller.close()
    }

    @Test fun failedCloseLeavesWriterAvailableForFurtherChangesAndRetry() = runBlocking {
        val failing = AtomicBoolean(true)
        val savedAfterFailure = CountDownLatch(1)
        val snapshots = mutableListOf<ProductState>()
        val store = object : SnapshotStore {
            override fun load() = ProductState()
            override fun save(snapshot: ProductState) {
                check(!failing.get()) { "Disk unavailable" }
                snapshots += snapshot
                savedAfterFailure.countDown()
            }
        }
        val fixture = Fixture(store = store)
        fixture.controller.dispatchSession(SessionCommand.Start)
        assertFailsWith<IllegalStateException> { fixture.controller.close() }
        failing.set(false)
        fixture.at(5_000)
        fixture.controller.dispatchSession(SessionCommand.Pause)
        assertTrue(savedAfterFailure.await(2, TimeUnit.SECONDS))
        fixture.controller.close()
        assertEquals(SessionStatus.PAUSED, snapshots.last().session.status)
        assertEquals(55_000L, snapshots.last().session.remainingMs)
    }

    @Test fun failedInstallerPreparationKeepsTheSavedSessionAndWriterUsable() = runBlocking {
        val fixture = Fixture()
        val controller = fixture.controller
        controller.dispatchSession(SessionCommand.Start)
        assertFailsWith<IllegalStateException> {
            controller.close(beforeClose = {
                assertEquals(SessionStatus.RUNNING, (fixture.store as MemoryStore).snapshots.last().session.status)
                error("Installer launch failed")
            })
        }
        fixture.at(5_000)
        controller.dispatchSession(SessionCommand.Pause)
        controller.close()
        assertEquals(SessionStatus.PAUSED, (fixture.store as MemoryStore).snapshots.last().session.status)
        assertEquals(55_000L, controller.state.remainingMs)
    }

    @Test fun slowStorageConflatesQueuedChangesAndCloseSavesTheLatestSnapshot() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val first = AtomicBoolean(true)
        val snapshots = mutableListOf<ProductState>()
        val store = object : SnapshotStore {
            override fun load() = ProductState()
            override fun save(snapshot: ProductState) {
                if (first.compareAndSet(true, false)) {
                    entered.countDown()
                    check(release.await(3, TimeUnit.SECONDS))
                }
                snapshots += snapshot
            }
        }
        val fixture = Fixture(store = store)
        val controller = fixture.controller
        try {
            controller.dispatchSession(SessionCommand.Start)
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            repeat(20) { controller.dispatchTask(TaskCommand.Add("Task $it", 1)) }
            val closing = async(start = CoroutineStart.UNDISPATCHED) { controller.close() }
            controller.dispatchSession(SessionCommand.Pause)
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            release.countDown()
            closing.await()
            assertEquals(2, snapshots.size)
            assertEquals(20, snapshots.last().board.tasks.size)
        } finally {
            release.countDown()
            controller.close()
        }
    }

    @Test fun automaticModeAlertsOnceAndKeepsCyclingWithoutReview() = runBlocking {
        val fixture = Fixture()
        val controller = fixture.controller
        try {
            controller.dispatchSession(SessionCommand.Start)
            fixture.tick(60_000)
            assertTrue(controller.state.pending.isEmpty())
            assertEquals(Phase.SHORT_BREAK, controller.state.phase)
            fixture.tick(70_000)
            assertEquals(1, fixture.alerts.size)
            fixture.tick(120_000)
            assertEquals(listOf(Phase.FOCUS, Phase.SHORT_BREAK), fixture.alerts.map { it.first.phase })
            assertEquals(Phase.FOCUS, controller.state.phase)
            assertEquals(SessionStatus.RUNNING, controller.state.status)
            assertTrue(controller.state.pending.isEmpty())
        } finally { controller.close() }
        assertTrue((fixture.store as MemoryStore).snapshots.last().session.pending.isEmpty())
    }

    @Test fun completionEffectsAreEmittedOnceAndPersisted() = runBlocking {
        val directory = Files.createTempDirectory("pomodoro-controller-test")
        try {
            val store = AppStore(directory.resolve("session.properties"))
            val initial = ProductState(session = newSession(TimerSettings(
                focusMinutes = 1, automaticTransitions = false)))
            var time = 0L
            val alerts = mutableListOf<Phase>()
            val controller = DesktopSessionController(store, initial, { TimeMark(time, time) },
                { "2026-09-28" }, { event, _ -> alerts += event.phase },
                CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
            controller.dispatchSession(SessionCommand.Start)
            time = 60_000
            controller.tick()
            controller.tick()
            assertEquals(listOf(Phase.FOCUS), alerts)
            assertEquals(SessionStatus.WAITING, controller.state.status)
            controller.close()
            assertEquals(1, store.load().session.pending.size)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test fun blockedStorageDoesNotBlockControls() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val initial = ProductState()
        val store = object : SnapshotStore {
            override fun load() = initial
            override fun save(snapshot: ProductState) {
                entered.countDown()
                release.await(3, TimeUnit.SECONDS)
            }
        }
        val controller = DesktopSessionController(store, initial, { TimeMark(0, 0) },
            { "2026-09-28" }, { _, _ -> }, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        try {
            controller.dispatchSession(SessionCommand.Start)
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            controller.dispatchSession(SessionCommand.Pause)
            assertEquals(SessionStatus.PAUSED, controller.state.status)
        } finally {
            release.countDown()
            controller.close()
        }
    }
}
