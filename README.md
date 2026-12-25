# Edge Volume Slider

A lightweight Android app that turns the edge of your screen into a volume slider: an invisible
touch strip that floats over every app, so you can change the volume without reaching for the
hardware buttons.

<p align="center">
  <img src="docs/preview.gif" alt="Edge Volume Slider preview: sliding a finger along the screen edge raises and lowers the volume" width="320">
</p>

Swipe **up** on the left edge of your Android screen to raise the volume, swipe **down** to lower it.
Works over every app. Kotlin, no third-party libraries, Android 8.0+ (API 26).

## Features
- Works on top of any app, including the home screen
- Left or right edge, with adjustable strip width, height and sensitivity
- Controls Media, Ringtone, Alarm or Call volume
- Optional haptic feedback, visible handle and system volume panel
- Starts automatically after a reboot

## Build & install
1. Install **Android Studio** (it bundles the JDK and Android SDK).
2. *File → Open…* and pick the `\VolumeSlider` folder. Let Gradle sync. If it asks to create the
   Gradle wrapper, accept.
3. Plug in your phone with **USB debugging** turned on (Settings → About phone → tap *Build number*
   7×, then Developer options → USB debugging).
4. Press **Run ▶**. To get an APK file instead: *Build → Build App Bundle(s)/APK(s) → Build APK(s)*
   → the file is in `app/build/outputs/apk/debug/app-debug.apk`.

## First run
1. Tap **Grant permission** → turn on *Allow display over other apps*.
2. Come back, turn on **Enable edge slider**.
3. Put your thumb on the left edge (faint blue strip) and slide up/down.

## Settings
| Setting | What it does |
|---|---|
| Screen edge | Left or right |
| Volume to control | Media (default), Ringtone, Alarm, Call |
| Strip width | How wide the touch zone is (thinner = fewer accidental touches) |
| Strip height | % of screen height, centered, so it stays clear of status/nav bars |
| Swipe distance per step | Lower = more sensitive |
| Show handle / system panel / vibrate | Visual and haptic feedback |

## Tips
- **Gesture navigation:** a horizontal swipe from the edge still triggers *Back*; vertical slides go
  to the slider. If they conflict, lower the back-gesture sensitivity in system settings or move the
  strip to the right edge.
- **Xiaomi / Samsung / Oppo / Vivo / Realme:** set the app's battery usage to *Unrestricted* /
  enable *Autostart*, otherwise the system may kill the service.
- Ringtone volume can't be changed while *Do Not Disturb* is on (Android restriction).

## Project layout
```
app/src/main/java/com/edgevolume/slider/
  MainActivity.kt       settings screen
  EdgeSliderService.kt  foreground service: overlay strip + swipe → volume logic
  BootReceiver.kt       restarts the service after reboot/update
  Prefs.kt              SharedPreferences wrapper
```
