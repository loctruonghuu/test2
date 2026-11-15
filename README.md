# VolumeTrackSkip v5.0 (True AOSP Instant Long-Press Fix)

Skip music tracks on Android by long-pressing Volume Up (Next) and Volume Down (Previous) with the screen off or locked — **zero Accessibility Services required**.

## Setup Commands (ADB / Shizuku)
```bash
adb shell pm grant com.example.volumetrackskip android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER
adb shell pm grant com.example.volumetrackskip android.permission.MEDIA_CONTENT_CONTROL
```
