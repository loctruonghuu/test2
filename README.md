# Liquid Search — Universal Android Search with Liquid Glass Theme

An Android universal search app inspired by Pixel Search, redesigned with a **Liquid Glass** aesthetic (frosted translucency, diagonal specular rim highlights, live Android 12+ wallpaper blur, and animated fluid caustics).

## Features
- **Universal App Search**: Instant fuzzy search across all installed apps, with recent/frequent app suggestions and long-press for App Info.
- **Contacts Search**: Search contacts by name or number with one-tap Call and SMS actions.
- **Local Files & Media Search**: Search device files via MediaStore and open directly.
- **Instant Calculator**: Type expressions like `(240 + 60) * 1.15` for real-time evaluation and one-tap copy.
- **Web Search Shortcuts**: Quick handoff to Google, YouTube, Play Store, Wikipedia, Maps, and DuckDuckGo.
- **Liquid Glass Studio**:
  - 4 Presets: **Wallpaper Liquid** (live blurred wallpaper on Android 12+), **Aurora Glass**, **Obsidian Frost**, and **Crystal Ice**.
  - Adjustable frost density slider.
  - Toggleable top or bottom search bar for one-handed use.
- **Home Screen Search Widget**: Translucent Liquid Glass search pill widget.

## How to Build the APK

### Option 1: Android Studio (Local)
1. Unzip `LiquidSearch-Android-Project.zip`.
2. Open Android Studio (Ladybug or newer) and click **Open**, selecting the `LiquidSearch` folder.
3. Wait for Gradle Sync to finish.
4. Click **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Your installable APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Option 2: No PC / Cloud Build via GitHub Actions
1. Create a new repository on GitHub and upload all unzipped files from `LiquidSearch/`.
2. Open the **Actions** tab in your repository and click **Build Liquid Search APK > Run workflow**.
3. Once finished (~2 minutes), download **LiquidSearch-APK** from the Artifacts section and install it on your Android phone.
