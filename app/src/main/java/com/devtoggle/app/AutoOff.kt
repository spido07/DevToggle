package com.devtoggle.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast

/** Turns debugging off after a delay. Inexact alarm: no exact-alarm permission needed. */
object AutoOff {
    private const val PREFS = "devtoggle"
    private const val KEY_ENABLED = "auto_off_enabled"
    private const val KEY_MINUTES = "auto_off_minutes"
    val DEFAULT_MINUTES = BuildConfig.AUTO_OFF_MINUTES
    val CHOICES = listOf(1, 5, 10, 15, 30, 60)

    fun setMinutes(ctx: Context, min: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_MINUTES, min).apply()
    }

    fun isEnabled(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply()
        if (!on) cancel(ctx)
    }

    fun minutes(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_MINUTES, DEFAULT_MINUTES)

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, AutoOffReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Call after debugging was turned on. Does nothing if auto-off is disabled. */
    fun schedule(ctx: Context) {
        if (!isEnabled(ctx)) return
        val am = ctx.getSystemService(AlarmManager::class.java)
        // setWindow: fires within 5 min of the target (plain set() let Android
        // delay it by 20+ min), and still needs no exact-alarm permission.
        am.setWindow(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + minutes(ctx) * 60_000L,
            minOf(5, minutes(ctx)) * 60_000L,
            pending(ctx)
        )
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))
    }
}

class AutoOffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!DevSettings.hasPermission(context)) return
        android.util.Log.i(DevSettings.TAG, "auto-off fired")
        DevSettings.disableDebugging(context)
        Toast.makeText(context, "DevToggle: debugging turned off (auto-off)", Toast.LENGTH_LONG).show()
    }
}
