package com.devtoggle.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoOffPolicyTest {
    private val min = 60_000L

    @Test fun startsATimerWhenDebuggingIsOnWithoutOne() =
        assertEquals(30 * min, AutoOff.delayToArm(true, true, 0, 1_000, 30 * min))

    @Test fun keepsTheRemainingTimeOfARunningTimer() =
        assertEquals(10 * min, AutoOff.delayToArm(true, true, 11 * min, 1 * min, 30 * min))

    @Test fun aDeadlineMissedDuringARebootFiresAtOnce() =
        assertEquals(0L, AutoOff.delayToArm(true, true, 5 * min, 9 * min, 30 * min))

    @Test fun aClockMovedBackCannotStretchTheTimer() =
        assertEquals(30 * min, AutoOff.delayToArm(true, true, 500 * min, 1 * min, 30 * min))

    @Test fun nothingToDoWhenOffOrDisabled() {
        assertEquals(null, AutoOff.delayToArm(false, true, 0, 0, 30 * min))
        assertEquals(null, AutoOff.delayToArm(true, false, 0, 0, 30 * min))
    }
}
