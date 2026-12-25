package com.edgevolume.slider

import android.content.Context
import android.media.AudioManager

/** Thin wrapper around SharedPreferences holding all user settings. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("edge_volume_prefs", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** true = left edge, false = right edge */
    var leftSide: Boolean
        get() = sp.getBoolean("left_side", true)
        set(v) = sp.edit().putBoolean("left_side", v).apply()

    /** Touch strip width in dp */
    var stripWidthDp: Int
        get() = sp.getInt("strip_width", 32)
        set(v) = sp.edit().putInt("strip_width", v).apply()

    /** Percent of screen height the strip covers (centered vertically) */
    var stripHeightPct: Int
        get() = sp.getInt("strip_height", 75)
        set(v) = sp.edit().putInt("strip_height", v).apply()

    /** Finger travel (dp) needed for one volume step — lower = more sensitive */
    var stepDp: Int
        get() = sp.getInt("step_dp", 24)
        set(v) = sp.edit().putInt("step_dp", v).apply()

    var showHandle: Boolean
        get() = sp.getBoolean("show_handle", true)
        set(v) = sp.edit().putBoolean("show_handle", v).apply()

    var showSystemUi: Boolean
        get() = sp.getBoolean("show_system_ui", true)
        set(v) = sp.edit().putBoolean("show_system_ui", v).apply()

    var showIndicator: Boolean
        get() = sp.getBoolean("show_indicator", false)
        set(v) = sp.edit().putBoolean("show_indicator", v).apply()

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) = sp.edit().putBoolean("haptics", v).apply()

    /** Floating bubble you double-tap to lock the screen */
    var lockBubble: Boolean
        get() = sp.getBoolean("lock_bubble", true)
        set(v) = sp.edit().putBoolean("lock_bubble", v).apply()

    /** Double-tap the screen while it is off to wake it (needs a tap sensor) */
    var tapToWake: Boolean
        get() = sp.getBoolean("tap_to_wake", true)
        set(v) = sp.edit().putBoolean("tap_to_wake", v).apply()

    /** Bubble position in px from the top-left; -1 = not placed yet */
    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(v) = sp.edit().putInt("bubble_x", v).apply()

    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(v) = sp.edit().putInt("bubble_y", v).apply()

    var stream: Int
        get() = sp.getInt("stream", AudioManager.STREAM_MUSIC)
        set(v) = sp.edit().putInt("stream", v).apply()
}
