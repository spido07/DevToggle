package com.devtoggle.app

import org.junit.Assert.assertEquals
import org.junit.Test
import com.devtoggle.app.UnplugDetector.Verdict.*

class UnplugDetectorTest {
    private val d = UnplugDetector()

    @Test fun wallChargerRemovedIsNotAnUnplug() {
        d.onUsbState(false)
        assertEquals(NONE, d.onPowerLost())
    }

    @Test fun usbCablePulledByPowerSignal() {
        d.onUsbState(true)
        assertEquals(UNPLUGGED, d.onPowerLost())
    }

    @Test fun usbDropIsCheckedAgainThenCounts() {
        d.onUsbState(true)
        assertEquals(CHECK_AGAIN, d.onUsbState(false))
        assertEquals(UNPLUGGED, d.onCheckAgain())
    }

    @Test fun shortUsbResetIsIgnored() {
        d.onUsbState(true)
        d.onUsbState(false)
        d.onUsbState(true)
        assertEquals(NONE, d.onCheckAgain())
    }

    @Test fun powerLossDuringTheCheckCountsAtOnce() {
        d.onUsbState(true)
        d.onUsbState(false)
        assertEquals(UNPLUGGED, d.onPowerLost())
        assertEquals(NONE, d.onCheckAgain())
    }
}
