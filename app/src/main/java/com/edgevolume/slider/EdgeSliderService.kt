package com.edgevolume.slider

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Foreground service that places a thin touch strip on the screen edge.
 * Swipe up on the strip -> volume up, swipe down -> volume down.
 */
class EdgeSliderService : Service() {

    companion object {
        const val ACTION_START = "com.edgevolume.slider.START"
        const val ACTION_RELOAD = "com.edgevolume.slider.RELOAD"
        const val ACTION_STOP = "com.edgevolume.slider.STOP"
        private const val CHANNEL_ID = "edge_slider"
        private const val NOTIFICATION_ID = 1
        private const val BUBBLE_SIZE_DP = 44
        private const val BUBBLE_IDLE_ALPHA = 0.6f

        fun start(context: Context, action: String = ACTION_START) {
            val i = Intent(context, EdgeSliderService::class.java).setAction(action)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, EdgeSliderService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var audio: AudioManager
    private lateinit var prefs: Prefs
    private var edgeView: View? = null
    private var indicator: VolumeIndicatorView? = null
    private var bubble: View? = null
    private var tapWake: TapWakeDetector? = null
    private val hideIndicator = Runnable {
        indicator?.animate()?.alpha(0f)?.setDuration(250)?.start()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        prefs = Prefs(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()

        if (intent?.action == ACTION_STOP) {
            prefs.enabled = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        attachEdge()
        updateTapWake()
        return START_STICKY
    }

    private fun updateTapWake() {
        if (prefs.tapToWake && tapWake == null) {
            tapWake = TapWakeDetector(this).also { it.start() }
        } else if (!prefs.tapToWake) {
            tapWake?.stop()
            tapWake = null
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Screen rotated / resized: rebuild the strip with the new height.
        if (edgeView != null) attachEdge()
    }

    /** User swiped the app away from Recents: come back right away if still enabled. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        scheduleRestart()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        removeEdge()
        tapWake?.stop()
        tapWake = null
        // Killed by the system (not via our Stop button)? Restart shortly.
        if (prefs.enabled) scheduleRestart()
        super.onDestroy()
    }

    private fun scheduleRestart() {
        if (!prefs.enabled) return
        val restart = PendingIntent.getForegroundService(
            this, 2,
            Intent(this, EdgeSliderService::class.java).setAction(ACTION_START),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        getSystemService(AlarmManager::class.java).set(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + 1_000,
            restart
        )
    }

    // ---------------------------------------------------------------- overlay

    @SuppressLint("ClickableViewAccessibility")
    private fun attachEdge() {
        removeEdge()

        val metrics = resources.displayMetrics
        val width = dp(prefs.stripWidthDp)
        val height = (metrics.heightPixels * prefs.stripHeightPct / 100f).roundToInt()

        val view = View(this).apply {
            background = handleDrawable(active = false)
            isHapticFeedbackEnabled = true
            setOnTouchListener(EdgeTouchListener())
        }

        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (prefs.leftSide) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
        }

        windowManager.addView(view, params)
        edgeView = view

        if (prefs.showIndicator) attachIndicator(width)
        if (prefs.lockBubble) attachBubble()
    }

    /** Floating round lock button. Remembers where the user dragged it. */
    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubble() {
        val metrics = resources.displayMetrics
        val size = dp(BUBBLE_SIZE_DP)
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            // First run: right edge, a third of the way down. Keep it on screen after rotation.
            val maxX = metrics.widthPixels - size
            val maxY = metrics.heightPixels - size
            x = (if (prefs.bubbleX < 0) maxX - dp(8) else prefs.bubbleX).coerceIn(0, maxX)
            y = (if (prefs.bubbleY < 0) metrics.heightPixels / 3 else prefs.bubbleY).coerceIn(0, maxY)
        }

        val view = ImageView(this).apply {
            setImageResource(R.drawable.ic_lock)
            val pad = dp(11)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC202124.toInt())
                setStroke(dp(1), 0x553D5AFE)
            }
            alpha = BUBBLE_IDLE_ALPHA
            isHapticFeedbackEnabled = true
            contentDescription = getString(R.string.bubble_description)
            setOnTouchListener(BubbleTouchListener(params))
        }

        windowManager.addView(view, params)
        bubble = view
    }

    /** Non-touchable volume bar that floats beside the strip. */
    private fun attachIndicator(stripWidth: Int) {
        val bar = VolumeIndicatorView(this).apply { alpha = 0f }
        val params = WindowManager.LayoutParams(
            dp(40),
            dp(220),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (prefs.leftSide) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
            x = stripWidth + dp(12)
        }
        windowManager.addView(bar, params)
        indicator = bar
    }

    private fun showIndicator(stream: Int, volume: Int, animate: Boolean) {
        val bar = indicator ?: return
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            audio.getStreamMinVolume(stream) else 0
        val max = audio.getStreamMaxVolume(stream)
        val fraction = if (max > min) (volume - min).toFloat() / (max - min) else 0f
        bar.setLevel(fraction, animate)
        bar.removeCallbacks(hideIndicator)
        bar.animate().alpha(1f).setDuration(150).start()
    }

    private fun removeEdge() {
        edgeView?.let { runCatching { windowManager.removeView(it) } }
        edgeView = null
        indicator?.let {
            it.removeCallbacks(hideIndicator)
            runCatching { windowManager.removeView(it) }
        }
        indicator = null
        bubble?.let { runCatching { windowManager.removeView(it) } }
        bubble = null
    }

    private fun handleDrawable(active: Boolean): GradientDrawable {
        val color = when {
            active -> 0x993D5AFE.toInt()          // highlighted while dragging
            prefs.showHandle -> 0x553D5AFE        // faint visible handle
            else -> 0x00000000                    // fully invisible
        }
        val r = dp(8).toFloat()
        val radii = if (prefs.leftSide)
            floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
        else
            floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        return GradientDrawable().apply {
            setColor(color)
            cornerRadii = radii
        }
    }

    // ---------------------------------------------------------------- gesture

    private inner class EdgeTouchListener : View.OnTouchListener {
        private var downY = 0f
        private var startVolume = 0
        private var lastVolume = 0
        private var appliedSteps = 0

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val stream = prefs.stream
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    appliedSteps = 0
                    startVolume = audio.getStreamVolume(stream)
                    lastVolume = startVolume
                    v.background = handleDrawable(active = true)
                    showIndicator(stream, startVolume, animate = false)
                }

                MotionEvent.ACTION_MOVE -> {
                    // Finger moving UP (smaller y) gives positive steps -> louder.
                    val steps = ((downY - e.rawY) / dp(prefs.stepDp)).toInt()
                    // Apply one ADJUST_RAISE/LOWER per step — the same path as the
                    // hardware volume keys, so OEM volume panels (e.g. Realme/ColorOS,
                    // which use a finer internal scale) stay exactly in sync.
                    while (appliedSteps != steps) {
                        val up = steps > appliedSteps
                        adjustVolume(stream, up)
                        appliedSteps += if (up) 1 else -1
                        if (prefs.haptics) {
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    val now = audio.getStreamVolume(stream)
                    if (now != lastVolume) {
                        lastVolume = now
                        showIndicator(stream, now, animate = true)
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = handleDrawable(active = false)
                    indicator?.postDelayed(hideIndicator, 900)
                    if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                }
            }
            return true
        }
    }

    /** Drag the bubble anywhere; double-tap it to lock the screen. */
    private inner class BubbleTouchListener(
        private val params: WindowManager.LayoutParams
    ) : View.OnTouchListener {
        private val touchSlop = ViewConfiguration.get(this@EdgeSliderService).scaledTouchSlop
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var downTime = 0L
        private var dragging = false
        private var lastTapUpTime = 0L

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX
                    downRawY = e.rawY
                    startX = params.x
                    startY = params.y
                    downTime = e.eventTime
                    dragging = false
                    v.alpha = 1f
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downRawX
                    val dy = e.rawY - downRawY
                    if (!dragging && hypot(dx, dy) > touchSlop) dragging = true
                    if (dragging) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        runCatching { windowManager.updateViewLayout(v, params) }
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = BUBBLE_IDLE_ALPHA
                    if (dragging) {
                        lastTapUpTime = 0L
                        prefs.bubbleX = params.x
                        prefs.bubbleY = params.y
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                        onTap(v, e)
                    }
                }
            }
            return true
        }

        private fun onTap(v: View, e: MotionEvent) {
            if (e.eventTime - downTime > ViewConfiguration.getLongPressTimeout()) {
                lastTapUpTime = 0L
                return
            }
            if (lastTapUpTime != 0L &&
                e.eventTime - lastTapUpTime < ViewConfiguration.getDoubleTapTimeout()
            ) {
                lastTapUpTime = 0L
                if (prefs.haptics) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (!LockService.lock()) {
                    Toast.makeText(
                        this@EdgeSliderService, R.string.lock_needs_service, Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                lastTapUpTime = e.eventTime
            }
        }
    }

    private fun adjustVolume(stream: Int, up: Boolean) {
        val flags = if (prefs.showSystemUi) AudioManager.FLAG_SHOW_UI else 0
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        try {
            audio.adjustStreamVolume(stream, direction, flags)
        } catch (_: SecurityException) {
            // Ring/notification volume can't change while Do Not Disturb is on
            // unless the app has DND access. Ignore silently.
        }
    }

    // ----------------------------------------------------------- notification

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun goForeground() {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, EdgeSliderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_volume)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null as android.graphics.drawable.Icon?, getString(R.string.stop), stopIntent
                ).build()
            )
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).roundToInt()
}
