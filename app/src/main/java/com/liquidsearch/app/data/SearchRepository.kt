package com.liquidsearch.app.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.liquidsearch.app.model.AppItem
import com.liquidsearch.app.model.ContactItem
import com.liquidsearch.app.model.DeviceFileItem
import com.liquidsearch.app.model.WebEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SearchRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("liquid_search_prefs", Context.MODE_PRIVATE)

    val defaultWebEngines: List<WebEngine> = listOf(
        WebEngine("google", "Google", "https://www.google.com/search?q=%s", "G"),
        WebEngine("youtube", "YouTube", "https://www.youtube.com/results?search_query=%s", "YT"),
        WebEngine("play", "Play Store", "https://play.google.com/store/search?q=%s&c=apps", "PS"),
        WebEngine("wiki", "Wikipedia", "https://en.wikipedia.org/w/index.php?search=%s", "W"),
        WebEngine("maps", "Maps", "https://www.google.com/maps/search/?api=1&query=%s", "M"),
        WebEngine("ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "DDG")
    )

    suspend fun loadInstalledApps(): List<AppItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        activities
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { resolveInfo ->
                AppItem(
                    label = resolveInfo.loadLabel(pm).toString(),
                    packageName = resolveInfo.activityInfo.packageName,
                    icon = resolveInfo.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    suspend fun searchContacts(query: String): List<ContactItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        if (!hasContactsPermission()) return@withContext emptyList()

        val results = mutableListOf<ContactItem>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
            "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        val args = arrayOf("%$query%", "%$query%")

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            args,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val seen = HashSet<String>()

            while (cursor.moveToNext() && results.size < 12) {
                val id = cursor.getString(idIdx)
                val name = cursor.getString(nameIdx) ?: continue
                val number = cursor.getString(numIdx) ?: continue
                val dedupeKey = "$id|$number"
                if (seen.add(dedupeKey)) {
                    results.add(ContactItem(id = id, name = name, phoneNumber = number))
                }
            }
        }
        results
    }

    suspend fun searchFiles(query: String): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        if (query.length < 2) return@withContext emptyList()
        if (!hasMediaPermission()) return@withContext emptyList()

        val results = mutableListOf<DeviceFileItem>()
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE
        )
        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$query%")

        try {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                args,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)

                while (cursor.moveToNext() && results.size < 12) {
                    val id = cursor.getLong(idIdx)
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: "*/*"
                    val size = cursor.getLong(sizeIdx)
                    val itemUri = ContentUris.withAppendedId(uri, id)
                    results.add(
                        DeviceFileItem(
                            id = id,
                            name = name,
                            mimeType = mime,
                            sizeBytes = size,
                            uri = itemUri
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        results
    }

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun recordRecentPackage(packageName: String) {
        val current = getRecentPackages().toMutableList()
        current.remove(packageName)
        current.add(0, packageName)
        val trimmed = current.take(10)
        prefs.edit().putString("recent_packages", trimmed.joinToString(",")).apply()
    }

    fun getRecentPackages(): List<String> {
        val raw = prefs.getString("recent_packages", "") ?: ""
        return raw.split(",").filter { it.isNotBlank() }
    }

    fun saveSearchQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        val current = getRecentQueries().toMutableList()
        current.removeAll { it.equals(cleaned, ignoreCase = true) }
        current.add(0, cleaned)
        prefs.edit().putString("recent_queries", current.take(8).joinToString("||")).apply()
    }

    fun getRecentQueries(): List<String> {
        val raw = prefs.getString("recent_queries", "") ?: ""
        return raw.split("||").filter { it.isNotBlank() }
    }

    fun clearRecentQueries() {
        prefs.edit().remove("recent_queries").apply()
    }

    fun saveThemeName(name: String) {
        prefs.edit().putString("glass_theme", name).apply()
    }

    fun getSavedThemeName(): String {
        return prefs.getString("glass_theme", "AURORA_LIQUID") ?: "AURORA_LIQUID"
    }

    fun saveBottomBarEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("bottom_bar", enabled).apply()
    }

    fun isBottomBarEnabled(): Boolean {
        return prefs.getBoolean("bottom_bar", false)
    }

    fun saveGlassIntensity(intensity: Float) {
        prefs.edit().putFloat("glass_intensity", intensity).apply()
    }

    fun getGlassIntensity(): Float {
        return prefs.getFloat("glass_intensity", 0.72f)
    }
}
