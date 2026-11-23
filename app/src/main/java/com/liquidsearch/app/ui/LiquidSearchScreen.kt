package com.liquidsearch.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.liquidsearch.app.model.AppItem
import com.liquidsearch.app.model.ContactItem
import com.liquidsearch.app.model.DeviceFileItem
import com.liquidsearch.app.model.GlassThemePreset
import com.liquidsearch.app.model.SearchFilter
import com.liquidsearch.app.model.WebEngine
import com.liquidsearch.app.ui.theme.LiquidGlassBackdrop
import com.liquidsearch.app.ui.theme.LiquidGlassChip
import com.liquidsearch.app.ui.theme.LiquidGlassSurface
import com.liquidsearch.app.ui.theme.LiquidPalette
import com.liquidsearch.app.ui.theme.paletteForPreset
import java.net.URLEncoder

@Composable
fun LiquidSearchScreen(
    viewModel: SearchViewModel,
    onRequestContactsPermission: () -> Unit,
    onRequestMediaPermission: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val palette = remember(state.themePreset, state.glassIntensity) {
        paletteForPreset(state.themePreset, state.glassIntensity)
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidGlassBackdrop(
            preset = state.themePreset,
            palette = palette
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            if (!state.bottomSearchBar) {
                Spacer(modifier = Modifier.height(10.dp))
                SearchHeaderBar(
                    query = state.query,
                    palette = palette,
                    focusRequester = focusRequester,
                    onQueryChange = viewModel::onQueryChanged,
                    onClear = { viewModel.onQueryChanged("") },
                    onSubmit = {
                        if (state.filteredApps.isNotEmpty()) {
                            val topApp = state.filteredApps.first()
                            viewModel.onAppLaunched(topApp)
                            launchApp(context, topApp.packageName)
                        } else if (state.query.isNotBlank()) {
                            viewModel.recordQuery(state.query)
                            openWebSearch(context, state.webEngines.first(), state.query)
                        }
                    },
                    onOpenSettings = { viewModel.toggleSettings(true) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                FilterBar(
                    activeFilter = state.activeFilter,
                    palette = palette,
                    onFilterSelected = viewModel::onFilterSelected
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Main scrollable results area
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Instant Calculator Card
                if (state.mathResult != null) {
                    item(key = "math_card") {
                        CalculatorGlassCard(
                            expression = state.query,
                            result = state.mathResult!!,
                            palette = palette,
                            onCopy = {
                                copyToClipboard(context, state.mathResult!!)
                            }
                        )
                    }
                }

                // Empty Query Home State (Pinned/Recent Apps + Recent Queries + Permissions)
                if (state.query.isBlank()) {
                    item(key = "recent_apps") {
                        AppGridGlassCard(
                            title = "Frequent & Recent Apps",
                            apps = state.recentApps,
                            palette = palette,
                            onAppClick = { app ->
                                viewModel.onAppLaunched(app)
                                launchApp(context, app.packageName)
                            },
                            onAppLongClick = { app ->
                                openAppInfo(context, app.packageName)
                            }
                        )
                    }

                    if (state.recentQueries.isNotEmpty()) {
                        item(key = "recent_queries") {
                            RecentQueriesCard(
                                queries = state.recentQueries,
                                palette = palette,
                                onSelect = viewModel::onQueryChanged,
                                onClear = viewModel::clearHistory
                            )
                        }
                    }

                    if (!state.hasContactsPermission || !state.hasMediaPermission) {
                        item(key = "permissions_card") {
                            PermissionsGlassCard(
                                hasContacts = state.hasContactsPermission,
                                hasMedia = state.hasMediaPermission,
                                palette = palette,
                                onGrantContacts = onRequestContactsPermission,
                                onGrantMedia = onRequestMediaPermission
                            )
                        }
                    }
                } else {
                    // Apps Results
                    val showApps = state.activeFilter == SearchFilter.ALL || state.activeFilter == SearchFilter.APPS
                    if (showApps && state.filteredApps.isNotEmpty()) {
                        item(key = "apps_results") {
                            AppGridGlassCard(
                                title = "Apps (${state.filteredApps.size})",
                                apps = state.filteredApps,
                                palette = palette,
                                onAppClick = { app ->
                                    viewModel.onAppLaunched(app)
                                    launchApp(context, app.packageName)
                                },
                                onAppLongClick = { app ->
                                    openAppInfo(context, app.packageName)
                                }
                            )
                        }
                    }

                    // Contacts Results
                    val showContacts = state.activeFilter == SearchFilter.ALL || state.activeFilter == SearchFilter.CONTACTS
                    if (showContacts && state.contacts.isNotEmpty()) {
                        item(key = "contacts_results") {
                            ContactsGlassCard(
                                contacts = state.contacts,
                                palette = palette,
                                onCall = { dialNumber(context, it.phoneNumber) },
                                onSms = { sendSms(context, it.phoneNumber) }
                            )
                        }
                    }

                    // Device Files Results
                    val showFiles = state.activeFilter == SearchFilter.ALL || state.activeFilter == SearchFilter.FILES
                    if (showFiles && state.files.isNotEmpty()) {
                        item(key = "files_results") {
                            FilesGlassCard(
                                files = state.files,
                                palette = palette,
                                onFileClick = { openFile(context, it) }
                            )
                        }
                    }

                    // Web Shortcuts Results
                    val showWeb = state.activeFilter == SearchFilter.ALL || state.activeFilter == SearchFilter.WEB
                    if (showWeb) {
                        item(key = "web_shortcuts") {
                            WebShortcutsGlassCard(
                                query = state.query,
                                engines = state.webEngines,
                                palette = palette,
                                onEngineClick = { engine ->
                                    viewModel.recordQuery(state.query)
                                    openWebSearch(context, engine, state.query)
                                }
                            )
                        }
                    }
                }
            }

            if (state.bottomSearchBar) {
                Spacer(modifier = Modifier.height(8.dp))
                FilterBar(
                    activeFilter = state.activeFilter,
                    palette = palette,
                    onFilterSelected = viewModel::onFilterSelected
                )
                Spacer(modifier = Modifier.height(10.dp))
                SearchHeaderBar(
                    query = state.query,
                    palette = palette,
                    focusRequester = focusRequester,
                    onQueryChange = viewModel::onQueryChanged,
                    onClear = { viewModel.onQueryChanged("") },
                    onSubmit = {
                        if (state.filteredApps.isNotEmpty()) {
                            val topApp = state.filteredApps.first()
                            viewModel.onAppLaunched(topApp)
                            launchApp(context, topApp.packageName)
                        } else if (state.query.isNotBlank()) {
                            viewModel.recordQuery(state.query)
                            openWebSearch(context, state.webEngines.first(), state.query)
                        }
                    },
                    onOpenSettings = { viewModel.toggleSettings(true) }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        // Liquid Glass Theme & Layout Settings Overlay
        AnimatedVisibility(
            visible = state.showSettingsSheet,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            SettingsOverlay(
                state = state,
                palette = palette,
                onDismiss = { viewModel.toggleSettings(false) },
                onSelectTheme = viewModel::selectTheme,
                onToggleBottomBar = viewModel::setBottomSearchBar,
                onChangeIntensity = viewModel::setGlassIntensity
            )
        }
    }
}

@Composable
private fun SearchHeaderBar(
    query: String,
    palette: LiquidPalette,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    onOpenSettings: () -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 32.dp,
        borderWidth = 1.3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = palette.accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search apps, contacts, files, web…",
                        color = palette.textSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(palette.accent),
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Theme Settings",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FilterBar(
    activeFilter: SearchFilter,
    palette: LiquidPalette,
    onFilterSelected: (SearchFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SearchFilter.entries.forEach { filter ->
            LiquidGlassChip(
                palette = palette,
                selected = filter == activeFilter,
                onClick = { onFilterSelected(filter) }
            ) {
                Text(
                    text = filter.label,
                    color = if (filter == activeFilter) palette.textPrimary else palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (filter == activeFilter) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun CalculatorGlassCard(
    expression: String,
    result: String,
    palette: LiquidPalette,
    onCopy: () -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 24.dp,
        onClick = onCopy,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Calculate,
                    contentDescription = null,
                    tint = palette.accent
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expression.trim(),
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
                Text(
                    text = "= $result",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy",
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridGlassCard(
    title: String,
    apps: List<AppItem>,
    palette: LiquidPalette,
    onAppClick: (AppItem) -> Unit,
    onAppLongClick: (AppItem) -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 26.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            val rows = apps.chunked(4)
            rows.forEachIndexed { rowIndex, rowApps ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    rowApps.forEach { app ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = { onAppClick(app) },
                                    onLongClick = { onAppLongClick(app) }
                                )
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AppIconImage(drawable = app.icon, contentDescription = app.label)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = app.label,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    repeat(4 - rowApps.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                if (rowIndex < rows.lastIndex) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun AppIconImage(drawable: Drawable, contentDescription: String) {
    val bitmap = remember(drawable) {
        drawable.toBitmap(width = 112, height = 112).asImageBitmap()
    }
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
    )
}

@Composable
private fun ContactsGlassCard(
    contacts: List<ContactItem>,
    palette: LiquidPalette,
    onCall: (ContactItem) -> Unit,
    onSms: (ContactItem) -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 26.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Contacts",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            contacts.forEach { contact ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = contact.name,
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = contact.phoneNumber,
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = { onSms(contact) }) {
                        Icon(
                            imageVector = Icons.Rounded.Message,
                            contentDescription = "Message",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { onCall(contact) }) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Call",
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesGlassCard(
    files: List<DeviceFileItem>,
    palette: LiquidPalette,
    onFileClick: (DeviceFileItem) -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 26.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Files & Media",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            files.forEach { file ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onFileClick(file) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        Text(
                            text = file.name,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatBytes(file.sizeBytes),
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    LiquidGlassChip(
                        palette = palette,
                        selected = false,
                        onClick = { onFileClick(file) }
                    ) {
                        Text(
                            text = "Open",
                            color = palette.textPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebShortcutsGlassCard(
    query: String,
    engines: List<WebEngine>,
    palette: LiquidPalette,
    onEngineClick: (WebEngine) -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 26.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Search "$query" on the web",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(engines, key = { it.id }) { engine ->
                    LiquidGlassChip(
                        palette = palette,
                        selected = false,
                        onClick = { onEngineClick(engine) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = engine.badge,
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = engine.name,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentQueriesCard(
    queries: List<String>,
    palette: LiquidPalette,
    onSelect: (String) -> Unit,
    onClear: () -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 26.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Searches",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LiquidGlassChip(
                    palette = palette,
                    selected = false,
                    onClick = onClear
                ) {
                    Text("Clear", color = palette.textSecondary, fontSize = 11.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(queries) { q ->
                    LiquidGlassChip(
                        palette = palette,
                        selected = false,
                        onClick = { onSelect(q) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(q, color = palette.textPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsGlassCard(
    hasContacts: Boolean,
    hasMedia: Boolean,
    palette: LiquidPalette,
    onGrantContacts: () -> Unit,
    onGrantMedia: () -> Unit
) {
    LiquidGlassSurface(
        palette = palette,
        cornerRadius = 24.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Unlock Universal Search",
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Grant optional permissions to search contacts and device files locally.",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!hasContacts) {
                    LiquidGlassChip(
                        palette = palette,
                        selected = true,
                        onClick = onGrantContacts
                    ) {
                        Text("Enable Contacts", color = palette.textPrimary, fontSize = 12.sp)
                    }
                }
                if (!hasMedia) {
                    LiquidGlassChip(
                        palette = palette,
                        selected = true,
                        onClick = onGrantMedia
                    ) {
                        Text("Enable Files", color = palette.textPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOverlay(
    state: SearchUiState,
    palette: LiquidPalette,
    onDismiss: () -> Unit,
    onSelectTheme: (GlassThemePreset) -> Unit,
    onToggleBottomBar: (Boolean) -> Unit,
    onChangeIntensity: (Float) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            palette = palette,
            cornerRadius = 30.dp,
            borderWidth = 1.4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Liquid Glass Studio",
                        color = palette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = palette.textPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Glass Surface Style",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassThemePreset.entries.forEach { preset ->
                    val isSelected = preset == state.themePreset
                    LiquidGlassSurface(
                        palette = palette,
                        cornerRadius = 18.dp,
                        borderWidth = if (isSelected) 1.8.dp else 0.8.dp,
                        onClick = { onSelectTheme(preset) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = preset.displayName,
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = preset.subtitle,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            if (isSelected) {
                                Text(
                                    text = "Active",
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Frost Density (${(state.glassIntensity * 100).toInt()}%)",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = state.glassIntensity,
                    onValueChange = onChangeIntensity,
                    valueRange = 0.4f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bottom Search Bar",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Easier one-handed thumb reach",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = state.bottomSearchBar,
                        onCheckedChange = onToggleBottomBar,
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.accent)
                    )
                }
            }
        }
    }
}

private fun launchApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "Unable to launch app", Toast.LENGTH_SHORT).show()
    }
}

private fun openAppInfo(context: Context, packageName: String) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:$packageName")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun dialNumber(context: Context, number: String) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun sendSms(context: Context, number: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun openFile(context: Context, file: DeviceFileItem) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(file.uri, file.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "No app available to open ${file.name}", Toast.LENGTH_SHORT).show()
    }
}

private fun openWebSearch(context: Context, engine: WebEngine, query: String) {
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    val url = engine.urlTemplate.replace("%s", encoded)
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun copyToClipboard(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Calculation", value))
    Toast.makeText(context, "Copied $value", Toast.LENGTH_SHORT).show()
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.1f MB", mb)
}
