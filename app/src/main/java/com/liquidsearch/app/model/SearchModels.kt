package com.liquidsearch.app.model

import android.graphics.drawable.Drawable
import android.net.Uri

data class AppItem(
    val label: String,
    val packageName: String,
    val icon: Drawable
)

data class ContactItem(
    val id: String,
    val name: String,
    val phoneNumber: String
)

data class DeviceFileItem(
    val id: Long,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val uri: Uri
)

data class WebEngine(
    val id: String,
    val name: String,
    val urlTemplate: String,
    val badge: String
)

enum class GlassThemePreset(
    val displayName: String,
    val subtitle: String,
    val useWallpaperBackdrop: Boolean
) {
    WALLPAPER_GLASS("Wallpaper Liquid", "Live OS wallpaper frosted blur", true),
    AURORA_LIQUID("Aurora Glass", "Animated iridescent liquid mesh", false),
    OBSIDIAN_FROST("Obsidian Frost", "Deep smoked monochrome glass", false),
    CRYSTAL_DAYLIGHT("Crystal Ice", "Bright translucent frost", false)
}

enum class SearchFilter(val label: String) {
    ALL("All"),
    APPS("Apps"),
    CONTACTS("Contacts"),
    FILES("Files"),
    WEB("Web")
}
