package com.devtoggle.app

/**
 * Tells a pulled USB cable from other power and USB events.
 * Taking the phone off a wall or wireless charger is not an unplug: there was no
 * USB data connection. A short USB drop (the phone resets USB when debugging is
 * switched) is checked again before it counts.
 */
class UnplugDetector {
    enum class Verdict { NONE, CHECK_AGAIN, UNPLUGGED }

    private var connected = false
    private var checking = false

    fun onUsbState(nowConnected: Boolean): Verdict {
        val dropped = connected && !nowConnected
        connected = nowConnected
        if (nowConnected) checking = false
        if (dropped) checking = true
        return if (dropped) Verdict.CHECK_AGAIN else Verdict.NONE
    }

    fun onPowerLost(): Verdict = unpluggedIf(connected || checking)

    /** Call a moment after CHECK_AGAIN. */
    fun onCheckAgain(): Verdict = unpluggedIf(checking)

    private fun unpluggedIf(yes: Boolean): Verdict {
        if (!yes) return Verdict.NONE
        connected = false
        checking = false
        return Verdict.UNPLUGGED
    }
}
