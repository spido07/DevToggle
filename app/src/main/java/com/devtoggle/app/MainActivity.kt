package com.devtoggle.app

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_QUICK = "quick"
    }

    private lateinit var status: TextView
    private lateinit var setupPanel: LinearLayout
    private lateinit var unlockButton: Button
    private lateinit var togglesPanel: LinearLayout
    private lateinit var swDev: SwitchCompat
    private lateinit var swUsb: SwitchCompat
    private lateinit var swWifi: SwitchCompat
    private lateinit var swAutoOff: SwitchCompat
    private lateinit var swStayAwake: SwitchCompat
    private lateinit var swUsbWatch: SwitchCompat
    private lateinit var autoOffTime: Button
    private lateinit var fx: FullScreenFx
    private var pulse: ObjectAnimator? = null

    /** Developer options already on = unlocked; the fingerprint is only asked while they are off. */
    private val unlocked: Boolean
        get() = DevSettings.isOn(this, DevSettings.DEV_OPTIONS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        // The USB-unplug watcher shows a notification while Developer options are on.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)

        status = findViewById(R.id.status)
        fx = FullScreenFx(findViewById(R.id.fx), findViewById(R.id.fx_image), findViewById(R.id.fx_label))
        setupPanel = findViewById(R.id.setup_panel)
        unlockButton = findViewById(R.id.unlock_button)
        togglesPanel = findViewById(R.id.toggles_panel)
        swDev = findViewById(R.id.sw_dev)
        swUsb = findViewById(R.id.sw_usb)
        swWifi = findViewById(R.id.sw_wifi)
        swAutoOff = findViewById(R.id.sw_auto_off)
        swStayAwake = findViewById(R.id.sw_stay_awake)
        swUsbWatch = findViewById(R.id.sw_usb_watch)
        autoOffTime = findViewById(R.id.auto_off_time)
        autoOffTime.setOnClickListener { chooseAutoOffTime() }
        if (!DevSettings.hasWirelessDebugging()) swWifi.visibility = View.GONE
        // Keep the rendered 3D colours: the Material theme would tint them.
        listOf(swDev, swUsb, swWifi, swStayAwake, swUsbWatch, swAutoOff).forEach {
            it.thumbTintList = null
            it.trackTintList = null
        }

        findViewById<TextView>(R.id.grant_command).text = DevSettings.GRANT_COMMAND
        findViewById<Button>(R.id.copy_button).setOnClickListener {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("adb", DevSettings.GRANT_COMMAND))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
        unlockButton.setOnClickListener { authenticate { unlock() } }
        findViewById<Button>(R.id.open_dev_settings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        }


        if (intent.getBooleanExtra(EXTRA_QUICK, false)) quickEnable()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_QUICK, false)) quickEnable()
    }

    /** While the app is open: cable pulled -> Developer options off, back to the fingerprint screen. */
    private val unplugReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            if (isInitialStickyBroadcast) return
            val unplugged = when (intent.action) {
                "android.hardware.usb.action.USB_STATE" -> !intent.getBooleanExtra("connected", true)
                Intent.ACTION_POWER_DISCONNECTED -> true
                else -> false
            }
            if (!unplugged || !DevSettings.hasPermission(context)) return
            // Only when the switches are on screen (the service may already have turned options off).
            if (togglesPanel.visibility != View.VISIBLE) return
            if (!UsbWatchService.isEnabled(context)) return
            // Same work as UsbWatchService; done here too so the screen is right whichever runs first.
            DevSettings.disableAll(context)
            AutoOff.cancel(context)
            fx.play(R.raw.fx_unplug, "Cable unplugged\nDeveloper options OFF")
            render()
            status.text = "Cable unplugged: Developer options turned OFF. Use your fingerprint to turn them on again."
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = android.content.IntentFilter().apply {
            addAction("android.hardware.usb.action.USB_STATE")
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(unplugReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(unplugReceiver, filter)
        }
        render()
    }

    override fun onPause() {
        unregisterReceiver(unplugReceiver)
        super.onPause()
    }

    /** Tile path: fingerprint, then developer options + USB debugging on, then close. */
    private fun quickEnable() {
        if (!DevSettings.hasPermission(this)) {
            Toast.makeText(this, "One-time adb setup needed first", Toast.LENGTH_LONG).show()
            return
        }
        authenticate(onCancel = { finish() }) {
            val ok = DevSettings.enableDebugging(this)
            if (ok) AutoOff.schedule(this)
            UsbWatchService.sync(this)
            Toast.makeText(
                this,
                if (ok) "USB debugging ON" else "Phone refused the change (see app)",
                Toast.LENGTH_LONG
            ).show()
            if (ok) finish() else render()
        }
    }

    /** After the fingerprint: developer options go on at once; the rest stay per-switch. */
    private fun unlock() {
        val devOn = DevSettings.set(this, DevSettings.DEV_OPTIONS, true)
        // Before render(), so the rows fly in after the full-screen clip.
        if (devOn) fx.play(R.raw.fx_unlock, "Developer options ON")
        render()
        status.text = if (devOn) "Developer options ON. Pick the extras below."
        else "Phone refused to turn on Developer options"
    }

    private fun authenticate(onCancel: () -> Unit = {}, onSuccess: () -> Unit) {
        when (BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                status.text = "No fingerprint enrolled. Add one in phone Settings first."
                onCancel(); return
            }
            else -> {
                status.text = "Fingerprint not available on this device."
                onCancel(); return
            }
        }
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onCancel()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("DevToggle")
                .setSubtitle("Fingerprint to change developer settings")
                .setNegativeButtonText("Cancel")
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build()
        )
    }

    private fun render() {
        val granted = DevSettings.hasPermission(this)
        setupPanel.visibility = if (granted) View.GONE else View.VISIBLE
        unlockButton.visibility = if (granted && !unlocked) View.VISIBLE else View.GONE
        val panelWasHidden = togglesPanel.visibility != View.VISIBLE
        togglesPanel.visibility = if (granted && unlocked) View.VISIBLE else View.GONE
        pulseUnlockButton(unlockButton.visibility == View.VISIBLE)
        if (panelWasHidden && togglesPanel.visibility == View.VISIBLE) slideInRows()
        status.text = when {
            !granted -> "Setup needed: run the adb command below once."
            !unlocked -> "Locked. Tap Unlock and use your fingerprint."
            else -> "Developer options are ON. Values below are read back from the system."
        }
        if (granted && unlocked) bindSwitches() else UsbWatchService.sync(this)
    }

    private fun bindSwitches() {
        bind(swDev, DevSettings.DEV_OPTIONS) { on ->
            if (!on) DevSettings.disableDebugging(this)
        }
        bind(swUsb, DevSettings.USB_DEBUG) { on ->
            if (on) DevSettings.set(this, DevSettings.DEV_OPTIONS, true)
        }
        bind(swWifi, DevSettings.WIFI_DEBUG) { on ->
            if (on) DevSettings.set(this, DevSettings.DEV_OPTIONS, true)
        }
        bindExtra(swStayAwake, { DevSettings.isStayAwake(this) }) { DevSettings.setStayAwake(this, it) }
        swAutoOff.setOnCheckedChangeListener(null)
        swAutoOff.isChecked = AutoOff.isEnabled(this)
        swAutoOff.setOnCheckedChangeListener { _, on ->
            AutoOff.setEnabled(this, on)
            if (on) fx.play(R.raw.fx_timer, "Auto-off ON")
        }
        swAutoOff.text = "Auto-off debugging after ${AutoOff.minutes(this)} min"
        autoOffTime.text = "Change auto-off time (${AutoOff.minutes(this)} min)"
        swUsbWatch.setOnCheckedChangeListener(null)
        swUsbWatch.isChecked = UsbWatchService.isEnabled(this)
        swUsbWatch.setOnCheckedChangeListener { _, on ->
            UsbWatchService.setEnabled(this, on)
            if (on) fx.play(R.raw.fx_usb_off, "Unplug watch ON")
        }
        UsbWatchService.sync(this)
    }

    private fun chooseAutoOffTime() {
        val options = AutoOff.CHOICES
        val current = options.indexOf(AutoOff.minutes(this))
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Auto-off after")
            .setSingleChoiceItems(options.map { "$it min" }.toTypedArray(), current) { d, i ->
                AutoOff.setMinutes(this, options[i])
                val anyDebug = DevSettings.isOn(this, DevSettings.USB_DEBUG) ||
                    DevSettings.isOn(this, DevSettings.WIFI_DEBUG)
                if (anyDebug) AutoOff.schedule(this)
                bindSwitches()
                fx.play(R.raw.fx_timer, "Auto-off: ${options[i]} min")
                d.dismiss()
            }
            .show()
    }

    /** Rows fly in one after another when the panel opens. */
    private fun slideInRows() {
        for (i in 0 until togglesPanel.childCount) {
            val row = togglesPanel.getChildAt(i)
            row.alpha = 0f
            row.translationX = 80f * resources.displayMetrics.density
            row.animate().alpha(1f).translationX(0f)
                .setStartDelay((if (fx.playing) 1550L else 250L) + i * 70L).setDuration(380)
                .setInterpolator(OvershootInterpolator(1f))
        }
    }

    /** The unlock button breathes while it is waiting to be tapped. */
    private fun pulseUnlockButton(on: Boolean) {
        if (!on) {
            pulse?.cancel()
            pulse = null
            unlockButton.scaleX = 1f
            unlockButton.scaleY = 1f
            return
        }
        if (pulse != null) return
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            unlockButton,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.04f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.04f)
        ).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    /** Binds an extra (non 0/1) setting: the switch always shows the read-back value. */
    private fun bindExtra(sw: SwitchCompat, read: () -> Boolean, write: (Boolean) -> Boolean) {
        sw.setOnCheckedChangeListener(null)
        sw.isChecked = read()
        sw.setOnCheckedChangeListener { _, wanted ->
            val actual = write(wanted)
            if (actual) fx.play(R.raw.fx_battery, "Stay awake ON")
            status.text = "Last change: ${sw.text} -> ${if (actual) "ON" else "OFF"}" +
                if (actual != wanted) " (refused by phone)" else ""
            bindSwitches()
        }
    }

    /** Binds a switch to a setting; `before` runs dependencies before the write. */
    private fun bind(sw: SwitchCompat, key: String, before: (Boolean) -> Unit) {
        sw.setOnCheckedChangeListener(null)
        sw.isChecked = DevSettings.isOn(this, key)
        sw.setOnCheckedChangeListener { _, wanted ->
            android.util.Log.i(DevSettings.TAG, "switch $key tapped -> $wanted")
            before(wanted)
            val actual = DevSettings.set(this, key, wanted)
            status.text = "Last change: ${sw.text} -> ${if (actual) "ON" else "OFF"}" +
                if (actual != wanted) " (refused by phone)" else ""
            if (actual != wanted) {
                Toast.makeText(
                    this,
                    if (key == DevSettings.WIFI_DEBUG)
                        "Phone refused: wireless debugging needs a connected Wi-Fi network"
                    else "Phone refused this change",
                    Toast.LENGTH_LONG
                ).show()
            }
            val anyDebug = DevSettings.isOn(this, DevSettings.USB_DEBUG) ||
                DevSettings.isOn(this, DevSettings.WIFI_DEBUG)
            if (anyDebug) AutoOff.schedule(this) else AutoOff.cancel(this)
            if (actual == wanted) when (key) {
                DevSettings.DEV_OPTIONS ->
                    if (actual) fx.play(R.raw.fx_unlock, "Developer options ON")
                    else fx.play(R.raw.fx_lock, "Developer options OFF")
                DevSettings.USB_DEBUG ->
                    if (actual) fx.play(R.raw.fx_usb, "USB debugging ON")
                    else fx.play(R.raw.fx_usb_off, "USB debugging OFF")
                DevSettings.WIFI_DEBUG -> if (actual) fx.play(R.raw.fx_wifi, "Wireless debugging ON")
            }
            // Re-read everything: one change can move another. Developer options off = locked again.
            if (unlocked) bindSwitches() else render()
        }
    }
}
