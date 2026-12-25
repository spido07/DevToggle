package com.devtoggle.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast

/**
 * While Developer options are on, watches for the USB cable being pulled and
 * then turns wireless debugging, USB debugging and Developer options OFF.
 * It never turns anything on.
 *
 * Since Android 8 an app cannot receive "cable unplugged" from the manifest, so
 * the receiver lives in this foreground service, which runs only while
 * Developer options are on and stops itself afterwards.
 */
class UsbWatchService : Service() {

    companion object {
        private const val CHANNEL = "usb_watch"
        private const val NOTIF_ID = 1
        private const val PREFS = "devtoggle"
        private const val KEY_ENABLED = "usb_unplug_off"
        // Hidden but long-standing system broadcast; "connected" extra = cable state.
        private const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        private const val CHECK_AGAIN_MS = 1500L

        /** Set by the app's screen while it is open, to show the unplug itself. */
        var onUnplugged: (() -> Unit)? = null

        fun isEnabled(ctx: Context) =
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

        fun setEnabled(ctx: Context, on: Boolean) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply()
            sync(ctx)
        }

        /** Runs the watcher only while it is enabled AND Developer options are on. */
        fun sync(ctx: Context) {
            val want = isEnabled(ctx) && DevSettings.isOn(ctx, DevSettings.DEV_OPTIONS)
            val intent = Intent(ctx, UsbWatchService::class.java)
            if (want) {
                try {
                    if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent) else ctx.startService(intent)
                } catch (e: Exception) {
                    // Background start refused (Android 12+): it starts next time the app is opened.
                    Log.w(DevSettings.TAG, "usb watch start refused: ${e.message}")
                }
            } else {
                ctx.stopService(intent)
            }
        }
    }

    private val detector = UnplugDetector()
    private val handler = Handler(Looper.getMainLooper())
    private val checkAgain = Runnable { act(detector.onCheckAgain(), "USB still gone") }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // USB_STATE is sticky: its first delivery tells whether a computer is connected now.
            val verdict = when (intent.action) {
                ACTION_USB_STATE -> detector.onUsbState(intent.getBooleanExtra("connected", false))
                Intent.ACTION_POWER_DISCONNECTED -> detector.onPowerLost()
                else -> return
            }
            act(verdict, intent.action)
        }
    }

    private fun act(verdict: UnplugDetector.Verdict, why: String?) {
        when (verdict) {
            UnplugDetector.Verdict.NONE -> return
            UnplugDetector.Verdict.CHECK_AGAIN -> {
                handler.removeCallbacks(checkAgain)
                handler.postDelayed(checkAgain, CHECK_AGAIN_MS)
            }
            UnplugDetector.Verdict.UNPLUGGED -> {
                handler.removeCallbacks(checkAgain)
                Log.i(DevSettings.TAG, "cable unplugged ($why) -> turning developer options off")
                DevSettings.disableAll(this)
                AutoOff.cancel(this)
                val screen = onUnplugged
                if (screen != null) screen()
                else Toast.makeText(this, "DevToggle: cable unplugged, Developer options OFF", Toast.LENGTH_LONG).show()
                stopSelf()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "USB unplug watch", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif: Notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Developer options are ON")
            .setContentText("They turn off when the USB cable is unplugged")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_STATE)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        Log.i(DevSettings.TAG, "usb watch started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Developer options may have been turned off elsewhere meanwhile.
        if (!DevSettings.isOn(this, DevSettings.DEV_OPTIONS)) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(checkAgain)
        unregisterReceiver(receiver)
        Log.i(DevSettings.TAG, "usb watch stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
