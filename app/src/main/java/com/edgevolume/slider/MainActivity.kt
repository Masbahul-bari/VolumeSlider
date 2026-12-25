package com.edgevolume.slider

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var enableSwitch: Switch
    private lateinit var permissionStatus: TextView
    private lateinit var grantButton: Button
    private lateinit var restrictedHelp: TextView
    private lateinit var appInfoButton: Button
    private lateinit var batteryButton: Button
    private lateinit var lockStatus: TextView
    private lateinit var accessibilityButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        enableSwitch = findViewById(R.id.switch_enable)
        permissionStatus = findViewById(R.id.text_permission)
        grantButton = findViewById(R.id.button_grant)

        restrictedHelp = findViewById(R.id.text_restricted_help)
        appInfoButton = findViewById(R.id.button_app_info)

        grantButton.setOnClickListener { openOverlaySettings() }
        batteryButton = findViewById(R.id.button_battery)
        batteryButton.setOnClickListener { requestBatteryExemption() }
        appInfoButton.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        }

        enableSwitch.isChecked = prefs.enabled
        enableSwitch.setOnCheckedChangeListener { button, checked ->
            if (checked && !Settings.canDrawOverlays(this)) {
                button.isChecked = false
                openOverlaySettings()
                return@setOnCheckedChangeListener
            }
            prefs.enabled = checked
            if (checked) EdgeSliderService.start(this) else EdgeSliderService.stop(this)
        }

        // Side
        val sideGroup = findViewById<RadioGroup>(R.id.group_side)
        sideGroup.check(if (prefs.leftSide) R.id.radio_left else R.id.radio_right)
        sideGroup.setOnCheckedChangeListener { _, id ->
            prefs.leftSide = id == R.id.radio_left
            reload()
        }

        // Stream
        val streamGroup = findViewById<RadioGroup>(R.id.group_stream)
        streamGroup.check(
            when (prefs.stream) {
                AudioManager.STREAM_RING -> R.id.radio_ring
                AudioManager.STREAM_ALARM -> R.id.radio_alarm
                AudioManager.STREAM_VOICE_CALL -> R.id.radio_call
                else -> R.id.radio_media
            }
        )
        streamGroup.setOnCheckedChangeListener { _, id ->
            prefs.stream = when (id) {
                R.id.radio_ring -> AudioManager.STREAM_RING
                R.id.radio_alarm -> AudioManager.STREAM_ALARM
                R.id.radio_call -> AudioManager.STREAM_VOICE_CALL
                else -> AudioManager.STREAM_MUSIC
            }
        }

        // Sliders
        bindSeek(R.id.seek_width, R.id.label_width, R.string.label_width,
            prefs.stripWidthDp) { prefs.stripWidthDp = it; reload() }
        bindSeek(R.id.seek_height, R.id.label_height, R.string.label_height,
            prefs.stripHeightPct) { prefs.stripHeightPct = it; reload() }
        bindSeek(R.id.seek_step, R.id.label_step, R.string.label_step,
            prefs.stepDp) { prefs.stepDp = it }

        // Checkboxes
        bindCheck(R.id.check_handle, prefs.showHandle) { prefs.showHandle = it; reload() }
        bindCheck(R.id.check_indicator, prefs.showIndicator) { prefs.showIndicator = it; reload() }
        bindCheck(R.id.check_system_ui, prefs.showSystemUi) { prefs.showSystemUi = it }
        bindCheck(R.id.check_haptics, prefs.haptics) { prefs.haptics = it }
        bindCheck(R.id.check_double_tap_lock, prefs.lockBubble) { prefs.lockBubble = it; reload() }

        val wakeCheck = findViewById<CheckBox>(R.id.check_tap_to_wake)
        if (TapWakeDetector.findTapSensor(this) == null) {
            wakeCheck.isEnabled = false
            wakeCheck.isChecked = false
            findViewById<TextView>(R.id.text_wake_help).setText(R.string.wake_unsupported)
        } else {
            bindCheck(R.id.check_tap_to_wake, prefs.tapToWake) { prefs.tapToWake = it; reload() }
        }

        lockStatus = findViewById(R.id.text_lock_status)
        accessibilityButton = findViewById(R.id.button_accessibility)
        accessibilityButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        val granted = Settings.canDrawOverlays(this)
        permissionStatus.setText(
            if (granted) R.string.permission_ok else R.string.permission_missing
        )
        grantButton.isEnabled = !granted
        // Sideloaded apps hit Android's "restricted settings" block; show how to lift it.
        val helpVisibility = if (granted) View.GONE else View.VISIBLE
        restrictedHelp.visibility = helpVisibility
        appInfoButton.visibility = helpVisibility

        val exempt = getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(packageName)
        batteryButton.isEnabled = !exempt
        batteryButton.setText(if (exempt) R.string.battery_ok else R.string.battery_allow)
        val lockOn = LockService.isEnabled(this)
        lockStatus.setText(if (lockOn) R.string.lock_ok else R.string.lock_missing)
        accessibilityButton.visibility = if (lockOn) View.GONE else View.VISIBLE

        // The notification "Stop" action may have turned it off while we were away.
        enableSwitch.isChecked = prefs.enabled && granted
    }

    private fun reload() {
        if (prefs.enabled && Settings.canDrawOverlays(this)) {
            EdgeSliderService.start(this, EdgeSliderService.ACTION_RELOAD)
        }
    }

    @android.annotation.SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun openOverlaySettings() {
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun bindSeek(
        seekId: Int, labelId: Int, labelRes: Int, initial: Int, onChange: (Int) -> Unit
    ) {
        val seek = findViewById<SeekBar>(seekId)
        val label = findViewById<TextView>(labelId)
        seek.progress = initial
        label.text = getString(labelRes, initial)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, value: Int, fromUser: Boolean) {
                label.text = getString(labelRes, value)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) = onChange(s.progress)
        })
    }

    private fun bindCheck(id: Int, initial: Boolean, onChange: (Boolean) -> Unit) {
        val box = findViewById<CheckBox>(id)
        box.isChecked = initial
        box.setOnCheckedChangeListener { _: CompoundButton, checked -> onChange(checked) }
    }
}
