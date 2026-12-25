package com.devtoggle.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log

/**
 * Reads and writes the developer settings in Settings.Global.
 * Writing needs WRITE_SECURE_SETTINGS, granted once over adb:
 *   adb shell pm grant com.devtoggle.app android.permission.WRITE_SECURE_SETTINGS
 * Every write is read back: the system (or the phone maker's build) may refuse
 * or revert a value, and the UI must show what is really set.
 */
object DevSettings {
    const val TAG = "DevToggle"
    const val DEV_OPTIONS = Settings.Global.DEVELOPMENT_SETTINGS_ENABLED // "development_settings_enabled"
    const val USB_DEBUG = Settings.Global.ADB_ENABLED                    // "adb_enabled"
    const val WIFI_DEBUG = "adb_wifi_enabled"                            // hidden constant, Android 11+

    const val GRANT_COMMAND =
        "adb shell pm grant com.devtoggle.app android.permission.WRITE_SECURE_SETTINGS"

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    /** Wireless debugging exists from Android 11 (API 30). */
    fun hasWirelessDebugging(): Boolean = android.os.Build.VERSION.SDK_INT >= 30

    fun isOn(ctx: Context, key: String): Boolean =
        Settings.Global.getInt(ctx.contentResolver, key, 0) == 1

    /** Writes the value and returns what is actually stored afterwards. */
    fun set(ctx: Context, key: String, on: Boolean): Boolean {
        val wrote = try {
            Settings.Global.putInt(ctx.contentResolver, key, if (on) 1 else 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "set $key=$on refused: ${e.message}")
            false
        }
        val actual = isOn(ctx, key)
        Log.i(TAG, "set $key wanted=$on putInt=$wrote readBack=$actual")
        return actual
    }

    /** USB or wireless debugging is on. */
    fun isDebuggingOn(ctx: Context): Boolean =
        isOn(ctx, USB_DEBUG) || (hasWirelessDebugging() && isOn(ctx, WIFI_DEBUG))

    // --- Extras ---------------------------------------------------------

    /** Stay awake while charging (AC | USB | wireless = 7). */
    fun isStayAwake(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) != 0

    fun setStayAwake(ctx: Context, on: Boolean): Boolean {
        try {
            Settings.Global.putInt(ctx.contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, if (on) 7 else 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "stay awake refused: ${e.message}")
        }
        val actual = isStayAwake(ctx)
        Log.i(TAG, "set stay_awake wanted=$on readBack=$actual")
        return actual
    }

    /** Turns developer options + USB debugging on. Returns true if both stuck. */
    fun enableDebugging(ctx: Context): Boolean {
        val dev = set(ctx, DEV_OPTIONS, true)
        val usb = dev && set(ctx, USB_DEBUG, true)
        return dev && usb
    }

    /** Everything off: wireless + USB debugging, then Developer options. Never turns anything on. */
    fun disableAll(ctx: Context) {
        disableDebugging(ctx)
        set(ctx, DEV_OPTIONS, false)
    }

    /** Turns USB and wireless debugging off (developer options stay as they are). */
    fun disableDebugging(ctx: Context) {
        if (hasWirelessDebugging()) set(ctx, WIFI_DEBUG, false)
        set(ctx, USB_DEBUG, false)
    }
}
