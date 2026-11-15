# VolumeTrackSkip (No Accessibility Service)

Skip music tracks on Android by long-pressing Volume Up (Next) and Volume Down (Previous) using `SET_VOLUME_KEY_LONG_PRESS_LISTENER` via ADB/Shizuku — **zero Accessibility Services required**.

## How to Get the Compiled `.apk` Without Installing Android Studio (GitHub Cloud Build)
1. Create a new repository on [GitHub](https://github.com/new).
2. Upload the contents of this ZIP folder to your repository.
3. Click the **Actions** tab in your GitHub repository.
4. Select **Build Android APK** -> **Run workflow**.
5. In ~2 minutes, download **`VolumeTrackSkip-debug-apk`** from the workflow run's **Artifacts** section!

## How to Activate After Installing the APK
Run this command once via ADB on a PC or locally on your phone using **Shizuku + aShell**:
```bash
adb shell pm grant com.example.volumetrackskip android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER
```
Then open **Volume Skip** and tap **Start Volume Skip Service**.
