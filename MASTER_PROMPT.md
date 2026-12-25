# Master Prompt — Edge Volume Slider (Android)

Copy everything below the line into any AI coding assistant.

---

You are a senior Android engineer. Build a complete, production-ready Android app called
**"Edge Volume Slider"** in **Kotlin**, as an Android Studio project (Gradle Kotlin DSL).

## Goal
Put an invisible (or faintly visible) vertical touch strip on the **left edge** of the screen that
works **on top of every app**, including the home screen. When the user puts a finger on the strip:
- **Slide UP → volume goes UP**
- **Slide DOWN → volume goes DOWN**
Volume changes in steps as the finger travels (e.g. one step every 24 dp), starting from the
volume level at the moment the finger touched down. Clamp to the stream's min/max.

## Technical requirements
1. **minSdk 26, targetSdk/compileSdk 35.** No third-party libraries — Android framework only.
2. **Overlay:** a `View` added via `WindowManager` with `TYPE_APPLICATION_OVERLAY`,
   flags `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_LAYOUT_IN_SCREEN`,
   gravity `LEFT|CENTER_VERTICAL` (or RIGHT), width = configurable dp, height = configurable % of
   screen height so it doesn't collide with the status bar / navigation bar.
3. **Permission:** `SYSTEM_ALERT_WINDOW`. Check with `Settings.canDrawOverlays()` and send the user to
   `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` for this package when missing.
4. **Background:** a **foreground service** (`foregroundServiceType="specialUse"` with the
   `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` property, `FOREGROUND_SERVICE_SPECIAL_USE` permission)
   owns the overlay. Persistent low-importance notification with a **Stop** action.
   Call `startForeground` with `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` on API 34+.
   Request `POST_NOTIFICATIONS` on API 33+.
5. **Gesture logic** in an `OnTouchListener`:
   - `ACTION_DOWN`: remember `rawY` and current `AudioManager.getStreamVolume(stream)`; highlight strip.
   - `ACTION_MOVE`: `steps = ((downY - rawY) / stepPx).toInt()`; `target = (startVol + steps)`
     clamped to `getStreamMinVolume` (API 28+, else 0) .. `getStreamMaxVolume`; if changed, call
     `setStreamVolume(stream, target, FLAG_SHOW_UI or 0)` and fire `HapticFeedbackConstants.CLOCK_TICK`.
   - `ACTION_UP/CANCEL`: remove highlight. Always return `true`.
   - Catch `SecurityException` (ring volume while Do Not Disturb is on).
6. **Auto-start:** `BroadcastReceiver` for `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` that restarts
   the service if the user had it enabled and the overlay permission is still granted.
7. **Rotation:** rebuild the overlay in the service's `onConfigurationChanged`.
8. **Settings screen** (`MainActivity`, simple XML layout, values in `SharedPreferences`):
   - Permission status + "Grant permission" button
   - Master on/off switch
   - Edge: Left / Right
   - Stream: Media (default) / Ringtone / Alarm / Call
   - Strip width (6–48 dp), strip height (20–100 % of screen), sensitivity (8–80 dp per step)
   - Show faint handle, show system volume panel, vibrate on each step
   - Changes apply live (send a RELOAD intent to the service).
9. Adaptive launcher icon (speaker vector), monochrome notification icon.

## Deliverables
- Every file, in full: `settings.gradle.kts`, root and app `build.gradle.kts`, `gradle.properties`,
  `gradle-wrapper.properties`, `AndroidManifest.xml`, `MainActivity.kt`, `EdgeSliderService.kt`,
  `BootReceiver.kt`, `Prefs.kt`, layouts, strings, themes, drawables.
- A README with build steps in Android Studio, how to install the APK, and a note about
  battery-optimisation exemptions on Xiaomi / Samsung / Oppo / Vivo phones.
- Clean, commented, idiomatic Kotlin. No placeholders or "TODO" stubs — it must compile and run.
