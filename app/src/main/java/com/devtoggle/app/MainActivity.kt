package com.devtoggle.app

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
    private lateinit var fx: WaveFx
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
        fx = findViewById(R.id.fx)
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

        if (savedInstanceState == null) quickIfAsked(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        quickIfAsked(intent)
    }

    /** The tile's request counts once: a rebuilt screen must not ask for the fingerprint again. */
    private fun quickIfAsked(intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_QUICK, false)) return
        intent.removeExtra(EXTRA_QUICK)
        quickEnable()
    }

    /** Something outside this screen (auto-off, tile, phone Settings) changed a value: show it. */
    private val outsideChange = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            val shown = togglesPanel.visibility == View.VISIBLE
            val stale = shown != (unlocked && DevSettings.hasPermission(this@MainActivity)) || shown && (
                swUsb.isChecked != DevSettings.isOn(this@MainActivity, DevSettings.USB_DEBUG) ||
                    swWifi.isChecked != DevSettings.isOn(this@MainActivity, DevSettings.WIFI_DEBUG))
            if (stale) render()
        }
    }

    override fun onResume() {
        super.onResume()
        // UsbWatchService does the work; the screen only shows it.
        UsbWatchService.onUnplugged = {
            fx.play(WaveFx.Motif.UNPLUG, true, "Cable unplugged", "Developer options OFF", null, bright = false)
            render()
            status.text = "Cable unplugged: Developer options turned OFF. Use your fingerprint to turn them on again."
        }
        listOf(DevSettings.DEV_OPTIONS, DevSettings.USB_DEBUG, DevSettings.WIFI_DEBUG).forEach {
            contentResolver.registerContentObserver(Settings.Global.getUriFor(it), false, outsideChange)
        }
        render()
    }

    override fun onPause() {
        contentResolver.unregisterContentObserver(outsideChange)
        UsbWatchService.onUnplugged = null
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
            if (ok) AutoOff.restart(this)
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
        // Before render(), so the rows fly in as the colour leaves.
        if (devOn) fx.play(WaveFx.Motif.DEV, true, "Developer options", "ON", unlockButton, fromEnd = false)
        render()
        status.text = if (devOn) "Developer options ON. Pick the extras below."
        else "Phone refused to turn on Developer options"
    }

    private fun onOff(on: Boolean) = if (on) "ON" else "OFF"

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
                    val byUser = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    if (!byUser) { // e.g. too many wrong tries: say why nothing happened
                        status.text = errString
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_LONG).show()
                    }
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
        AutoOff.ensure(this)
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
            fx.play(WaveFx.Motif.TIMER, on, "Auto-off", if (on) "after ${AutoOff.minutes(this)} min" else "OFF", swAutoOff)
        }
        swAutoOff.text = "Auto-off debugging after ${AutoOff.minutes(this)} min"
        autoOffTime.text = "Change auto-off time (${AutoOff.minutes(this)} min)"
        swUsbWatch.setOnCheckedChangeListener(null)
        swUsbWatch.isChecked = UsbWatchService.isEnabled(this)
        swUsbWatch.setOnCheckedChangeListener { _, on ->
            UsbWatchService.setEnabled(this, on)
            fx.play(WaveFx.Motif.UNPLUG, on, "Off when unplugged", onOff(on), swUsbWatch)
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
                bindSwitches()
                fx.play(WaveFx.Motif.TIMER, true, "Auto-off", "after ${options[i]} min", autoOffTime, fromEnd = false)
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
                .setStartDelay((if (fx.playing) 1150L else 250L) + i * 70L).setDuration(380)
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
            if (actual == wanted) fx.play(WaveFx.Motif.AWAKE, actual, "Stay awake", onOff(actual), sw)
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
            // Turning debugging on starts the full time; other changes keep what is left.
            if (actual && key != DevSettings.DEV_OPTIONS) AutoOff.restart(this) else AutoOff.ensure(this)
            if (actual == wanted) when (key) {
                DevSettings.DEV_OPTIONS -> fx.play(WaveFx.Motif.DEV, actual, "Developer options", onOff(actual), sw)
                DevSettings.USB_DEBUG -> fx.play(WaveFx.Motif.USB, actual, "USB debugging", onOff(actual), sw)
                DevSettings.WIFI_DEBUG -> fx.play(WaveFx.Motif.WIFI, actual, "Wireless debugging", onOff(actual), sw)
            }
            // Re-read everything: one change can move another. Developer options off = locked again.
            if (unlocked) bindSwitches() else render()
        }
    }
}
