package com.devtoggle.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.widget.Toast

/**
 * Turns debugging off after a delay. Inexact alarm: no exact-alarm permission needed.
 * The deadline is stored, because Android drops alarms on a reboot.
 */
object AutoOff {
    private const val PREFS = "devtoggle"
    private const val KEY_ENABLED = "auto_off_enabled"
    private const val KEY_MINUTES = "auto_off_minutes"
    private const val KEY_DEADLINE = "auto_off_deadline"
    private const val MINUTE = 60_000L
    val DEFAULT_MINUTES = BuildConfig.AUTO_OFF_MINUTES
    val CHOICES = listOf(1, 5, 10, 15, 30, 60)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context) = prefs(ctx).getBoolean(KEY_ENABLED, true)

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, on).apply()
        restart(ctx)
    }

    fun minutes(ctx: Context) = prefs(ctx).getInt(KEY_MINUTES, DEFAULT_MINUTES)

    fun setMinutes(ctx: Context, min: Int) {
        prefs(ctx).edit().putInt(KEY_MINUTES, min).apply()
        restart(ctx)
    }

    /** Starts the full time again. Call after debugging was turned on. */
    fun restart(ctx: Context) {
        prefs(ctx).edit().remove(KEY_DEADLINE).apply()
        ensure(ctx)
    }

    /**
     * Makes the timer match what is really on: starts one if debugging is on without
     * a timer, sets a running one again with the time it has left, else cancels it.
     */
    fun ensure(ctx: Context) {
        val debugOn = DevSettings.hasPermission(ctx) && DevSettings.isDebuggingOn(ctx)
        val now = System.currentTimeMillis()
        val delay = delayToArm(
            isEnabled(ctx), debugOn, prefs(ctx).getLong(KEY_DEADLINE, 0), now, minutes(ctx) * MINUTE
        )
        if (delay == null) {
            cancel(ctx)
            return
        }
        prefs(ctx).edit().putLong(KEY_DEADLINE, now + delay).apply()
        val am = ctx.getSystemService(AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + delay
        // Android 12+ stretches any setWindow() window to at least 10 minutes. For short
        // delays the default window (75% of the delay) is tighter, for long ones it is not.
        if (delay * 3 / 4 < 10 * MINUTE) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending(ctx))
        } else {
            am.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, 10 * MINUTE, pending(ctx))
        }
        Log.i(DevSettings.TAG, "auto-off in ${delay / 1000} s")
    }

    /** Milliseconds until auto-off, or null when no timer should run. deadline 0 = none yet. */
    fun delayToArm(enabled: Boolean, debugOn: Boolean, deadline: Long, now: Long, full: Long): Long? = when {
        !enabled || !debugOn -> null
        deadline == 0L -> full
        else -> (deadline - now).coerceIn(0, full)
    }

    fun cancel(ctx: Context) {
        prefs(ctx).edit().remove(KEY_DEADLINE).apply()
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))
    }

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, AutoOffReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}

class AutoOffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AutoOff.cancel(context)
        if (!DevSettings.hasPermission(context) || !DevSettings.isDebuggingOn(context)) return
        Log.i(DevSettings.TAG, "auto-off fired")
        DevSettings.disableDebugging(context)
        Toast.makeText(context, "DevToggle: debugging turned off (auto-off)", Toast.LENGTH_LONG).show()
    }
}

/** A reboot or an app update drops the timer and the unplug watch: bring both back. */
class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        if (!DevSettings.hasPermission(context)) return
        Log.i(DevSettings.TAG, "restore after ${intent.action}")
        AutoOff.ensure(context)
        UsbWatchService.sync(context)
    }
}
