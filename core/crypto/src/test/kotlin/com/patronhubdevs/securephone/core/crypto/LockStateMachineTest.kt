package com.patronhubdevs.securephone.core.crypto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockStateMachineTest {
    @Test fun startsLockedWhenRequested() = assertTrue(LockStateMachine(AutoLockTimeout.MINUTE_1, true).isLocked)
    @Test fun immediateLocksOnBackground() {
        val m = LockStateMachine(AutoLockTimeout.IMMEDIATELY, false); m.unlock(0)
        m.onBackground(10); assertTrue(m.isLocked)
    }
    @Test fun briefBackgroundDoesNotLockWithinTimeout() {
        val m = LockStateMachine(AutoLockTimeout.MINUTE_1, true); m.unlock(0)
        m.onBackground(1_000); assertFalse(m.onForeground(30_000))
    }
    @Test fun longBackgroundLocks() {
        val m = LockStateMachine(AutoLockTimeout.MINUTE_1, true); m.unlock(0)
        m.onBackground(1_000); assertTrue(m.onForeground(61_000))
    }
    @Test fun screenOffAlwaysLocks() {
        val m = LockStateMachine(AutoLockTimeout.MINUTES_15, true); m.unlock(0)
        m.onScreenOff(); assertTrue(m.isLocked)
    }
    @Test fun inactivityLocksInForegroundButInteractionResetsTimer() {
        val m = LockStateMachine(AutoLockTimeout.SECONDS_30, true); m.unlock(0)
        m.onInteraction(20_000); assertFalse(m.tick(40_000))
        assertTrue(m.tick(50_001))
    }
    @Test fun immediateDoesNotInactivityLockWhileForeground() {
        val m = LockStateMachine(AutoLockTimeout.IMMEDIATELY, true); m.unlock(0)
        assertFalse(m.tick(10_000_000))
    }
    @Test fun lockedStateIgnoresInteractionAndStaysLockedUntilUnlock() {
        val m = LockStateMachine(AutoLockTimeout.MINUTE_1, true)
        m.onInteraction(5); assertTrue(m.isLocked)
        m.unlock(6); assertFalse(m.isLocked)
    }
    @Test fun unknownTimeoutNameFallsBackToDefault() = assertTrue(AutoLockTimeout.fromName("garbage") == AutoLockTimeout.MINUTE_1)
}
