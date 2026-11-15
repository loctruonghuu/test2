# VolumeTrackSkip v2.0 (Pocket & Face-Down Fix)

Skip music tracks on Android by long-pressing Volume Up (Next) and Volume Down (Previous) using `SET_VOLUME_KEY_LONG_PRESS_LISTENER` via ADB/Shizuku — **zero Accessibility Services required**.

### What's New in v2.0:
- **Music-Active WakeLock:** Automatically holds a lightweight `PARTIAL_WAKE_LOCK` only while music is actively playing so the CPU never enters deep sleep when your phone is face-down or in your pocket.
- **Hardware Repeat & Elapsed-Time Fallback:** Triggers track skip using hardware key-repeat counts and `SystemClock.uptimeMillis()` even if `Handler` timers are throttled by OEM Pocket Mode.
- **1-Tap Battery Unrestricted Button:** Added a button directly inside the app to exempt it from Android Doze.
