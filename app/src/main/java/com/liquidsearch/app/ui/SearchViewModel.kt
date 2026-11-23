package com.liquidsearch.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liquidsearch.app.data.SearchRepository
import com.liquidsearch.app.model.AppItem
import com.liquidsearch.app.model.ContactItem
import com.liquidsearch.app.model.DeviceFileItem
import com.liquidsearch.app.model.GlassThemePreset
import com.liquidsearch.app.model.SearchFilter
import com.liquidsearch.app.model.WebEngine
import com.liquidsearch.app.util.MathEvaluator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val activeFilter: SearchFilter = SearchFilter.ALL,
    val allApps: List<AppItem> = emptyList(),
    val recentApps: List<AppItem> = emptyList(),
    val filteredApps: List<AppItem> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val files: List<DeviceFileItem> = emptyList(),
    val webEngines: List<WebEngine> = emptyList(),
    val recentQueries: List<String> = emptyList(),
    val mathResult: String? = null,
    val isLoadingApps: Boolean = true,
    val hasContactsPermission: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val themePreset: GlassThemePreset = GlassThemePreset.AURORA_LIQUID,
    val bottomSearchBar: Boolean = false,
    val glassIntensity: Float = 0.72f,
    val showSettingsSheet: Boolean = false
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SearchRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        SearchUiState(
            webEngines = repository.defaultWebEngines,
            recentQueries = repository.getRecentQueries(),
            hasContactsPermission = repository.hasContactsPermission(),
            hasMediaPermission = repository.hasMediaPermission(),
            themePreset = runCatching {
                GlassThemePreset.valueOf(repository.getSavedThemeName())
            }.getOrDefault(GlassThemePreset.AURORA_LIQUID),
            bottomSearchBar = repository.isBottomBarEnabled(),
            glassIntensity = repository.getGlassIntensity()
        )
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        refreshApps()
    }

    fun refreshApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = repository.loadInstalledApps()
            val recentPkgs = repository.getRecentPackages()
            val recentApps = recentPkgs.mapNotNull { pkg -> apps.find { it.packageName == pkg } }
            val fallbackRecent = if (recentApps.isNotEmpty()) recentApps else apps.take(8)
            _uiState.update { state ->
                state.copy(
                    allApps = apps,
                    recentApps = fallbackRecent,
                    filteredApps = filterApps(apps, state.query),
                    isLoadingApps = false
                )
            }
        }
    }

    fun refreshPermissions() {
        val hasContacts = repository.hasContactsPermission()
        val hasMedia = repository.hasMediaPermission()
        _uiState.update {
            it.copy(
                hasContactsPermission = hasContacts,
                hasMediaPermission = hasMedia
            )
        }
        if (_uiState.value.query.isNotBlank()) {
            onQueryChanged(_uiState.value.query)
        }
    }

    fun onQueryChanged(newQuery: String) {
        val math = MathEvaluator.tryEvaluate(newQuery)
        val matchingApps = filterApps(_uiState.value.allApps, newQuery)

        _uiState.update {
            it.copy(
                query = newQuery,
                filteredApps = matchingApps,
                mathResult = math
            )
        }

        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _uiState.update { it.copy(contacts = emptyList(), files = emptyList()) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(110)
            val contacts = repository.searchContacts(newQuery.trim())
            val files = repository.searchFiles(newQuery.trim())
            _uiState.update { it.copy(contacts = contacts, files = files) }
        }
    }

    fun onFilterSelected(filter: SearchFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun onAppLaunched(app: AppItem) {
        repository.recordRecentPackage(app.packageName)
        if (_uiState.value.query.isNotBlank()) {
            repository.saveSearchQuery(_uiState.value.query)
        }
        val apps = _uiState.value.allApps
        val recentApps = repository.getRecentPackages().mapNotNull { pkg ->
            apps.find { it.packageName == pkg }
        }
        _uiState.update {
            it.copy(
                recentApps = recentApps,
                recentQueries = repository.getRecentQueries()
            )
        }
    }

    fun recordQuery(query: String) {
        repository.saveSearchQuery(query)
        _uiState.update { it.copy(recentQueries = repository.getRecentQueries()) }
    }

    fun clearHistory() {
        repository.clearRecentQueries()
        _uiState.update { it.copy(recentQueries = emptyList()) }
    }

    fun toggleSettings(show: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = show) }
    }

    fun selectTheme(preset: GlassThemePreset) {
        repository.saveThemeName(preset.name)
        _uiState.update { it.copy(themePreset = preset) }
    }

    fun setBottomSearchBar(enabled: Boolean) {
        repository.saveBottomBarEnabled(enabled)
        _uiState.update { it.copy(bottomSearchBar = enabled) }
    }

    fun setGlassIntensity(intensity: Float) {
        repository.saveGlassIntensity(intensity)
        _uiState.update { it.copy(glassIntensity = intensity) }
    }

    private fun filterApps(apps: List<AppItem>, query: String): List<AppItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return apps
            .filter {
                it.label.lowercase().contains(q) ||
                    it.packageName.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<AppItem> { it.label.lowercase().startsWith(q) }
                    .thenBy { it.label.lowercase() }
            )
            .take(16)
    }
}
