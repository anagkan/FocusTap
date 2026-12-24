package com.focustap.app.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.*
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.focustap.app.data.BlockedApp
import com.focustap.app.utils.ProtectedApps

@Composable
fun AppSelectionScreen(
    selectedApps: Set<String>,
    onSelectionChanged: (Set<String>) -> Unit,
    onConfirm: () -> Unit,
    activeSessionApps: Set<String> = emptySet()
) {
    val context = LocalContext.current
    val packageManager = context.packageManager

    var installedApps by remember { mutableStateOf<List<BlockedApp>>(emptyList()) }
    var appUsageMap by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }

    // Load apps asynchronously
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // Get usage stats for the last 7 days
            val usageStatsManager = context.getSystemService(android.content.Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val endTime = System.currentTimeMillis()
            val startTime = endTime - (7L * 24 * 60 * 60 * 1000) // 7 days ago

            val usageStats = try {
                usageStatsManager.queryUsageStats(
                    android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                    startTime,
                    endTime
                )
            } catch (e: Exception) {
                emptyList()
            }

            // Calculate average daily usage for each app
            val usageMap = usageStats.groupBy { it.packageName }
                .mapValues { (_, stats) ->
                    val totalTime = stats.sumOf { it.totalTimeInForeground }
                    totalTime / 7 // Average daily usage
                }

            val protectedApps = ProtectedApps.getPackages(context)
            val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { it.packageName !in protectedApps }
                .filter { appInfo ->
                    // Only show apps that have a launcher icon (user-facing apps)
                    val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)
                    launchIntent != null
                }
                .map { appInfo ->
                    BlockedApp(
                        packageName = appInfo.packageName,
                        appName = appInfo.loadLabel(packageManager).toString(),
                        icon = try {
                            appInfo.loadIcon(packageManager)
                        } catch (e: Exception) {
                            null
                        }
                    )
                }
                .sortedBy { it.appName.lowercase() }

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                installedApps = apps
                appUsageMap = usageMap
                isLoading = false
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AppCategory?>(null) }

    val filteredApps = remember(searchQuery, installedApps, selectedCategory, appUsageMap) {
        var filtered = installedApps

        // Filter by category
        if (selectedCategory != null) {
            if (selectedCategory == AppCategory.SCREEN_TIME) {
                // Sort by screen time (highest first), only show apps with usage data
                filtered = filtered
                    .filter { appUsageMap[it.packageName] != null && appUsageMap[it.packageName]!! > 0 }
                    .sortedByDescending { appUsageMap[it.packageName] ?: 0 }
            } else {
                filtered = filtered.filter { app ->
                    categorizeApp(app.packageName) == selectedCategory
                }
            }
        }

        // Filter by search query
        if (searchQuery.isNotBlank()) {
            filtered = filtered.filter { app ->
                app.appName.contains(searchQuery, ignoreCase = true)
            }
        }

        filtered
    }

    val hasActiveSession = activeSessionApps.isNotEmpty()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(16.dp)
        ) {
            Text(
                text = "Select Apps to Block",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            Text(
                text = "Phone, Settings, emergency and home screen apps can't be blocked.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (hasActiveSession) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = "⚠️ Session active: You can add apps but cannot remove them",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Text(
                    text = "Selected: ${selectedApps.size}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                placeholder = { Text("Search apps...") },
                singleLine = true,
                enabled = !isLoading,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )

            // Category filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // "All" chip
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") },
                    enabled = !isLoading
                )

                // Category chips
                AppCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            selectedCategory = if (selectedCategory == category) null else category
                        },
                        label = { Text("${category.emoji} ${category.displayName}") },
                        enabled = !isLoading
                    )
                }
            }

            if (isLoading) {
                // Loading indicator
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Loading apps...",
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(filteredApps) { app ->
                    val isLocked = activeSessionApps.contains(app.packageName)
                    AppListItem(
                        app = app,
                        isSelected = selectedApps.contains(app.packageName),
                        isLocked = isLocked,
                        onToggle = {
                            // Prevent removing apps that are in active session
                            if (isLocked && selectedApps.contains(app.packageName)) {
                                // Cannot deselect locked apps
                                return@AppListItem
                            }

                            val newSelection = if (selectedApps.contains(app.packageName)) {
                                selectedApps - app.packageName
                            } else {
                                selectedApps + app.packageName
                            }
                            onSelectionChanged(newSelection)
                        }
                    )
                }
            }
            }

            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(56.dp),
                enabled = selectedApps.isNotEmpty() && !isLoading
            ) {
                Text(
                    text = "Continue",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun AppListItem(
    app: BlockedApp,
    isSelected: Boolean,
    isLocked: Boolean = false,
    onToggle: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(
                enabled = !isLocked || !isSelected,
                onClick = onToggle
            ),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isLocked && isSelected -> MaterialTheme.colorScheme.errorContainer
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 4.dp else 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            app.icon?.let { icon ->
                Card(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Image(
                        bitmap = icon.toBitmap(width = 48, height = 48).asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    fontSize = 16.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        isLocked && isSelected -> MaterialTheme.colorScheme.onErrorContainer
                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (isLocked && isSelected) {
                    Text(
                        text = "🔒 Locked (active session)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Icon(
                imageVector = if (isSelected) {
                    Icons.Default.CheckBox
                } else {
                    Icons.Default.CheckBoxOutlineBlank
                },
                contentDescription = if (isSelected) "Selected" else "Not selected",
                modifier = Modifier.size(28.dp),
                tint = when {
                    isLocked && isSelected -> MaterialTheme.colorScheme.error
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                }
            )
        }
    }
}

// App categories for filtering
enum class AppCategory(val displayName: String, val emoji: String) {
    SCREEN_TIME("By Screen Time", "⏰"),
    SOCIAL_MEDIA("Social Media", "💬"),
    ENTERTAINMENT("Entertainment", "🎬"),
    GAMES("Games", "🎮"),
    SHOPPING("Shopping", "🛒"),
    NEWS("News", "📰"),
    PRODUCTIVITY("Productivity", "💼")
}

// Categorize apps based on package name
fun categorizeApp(packageName: String): AppCategory? {
    return when {
        // Social Media
        packageName.contains("facebook", ignoreCase = true) ||
        packageName.contains("instagram", ignoreCase = true) ||
        packageName.contains("twitter", ignoreCase = true) ||
        packageName.contains("snapchat", ignoreCase = true) ||
        packageName.contains("tiktok", ignoreCase = true) ||
        packageName.contains("whatsapp", ignoreCase = true) ||
        packageName.contains("telegram", ignoreCase = true) ||
        packageName.contains("messenger", ignoreCase = true) ||
        packageName.contains("discord", ignoreCase = true) ||
        packageName.contains("reddit", ignoreCase = true) ||
        packageName.contains("linkedin", ignoreCase = true) -> AppCategory.SOCIAL_MEDIA

        // Entertainment (Streaming, Music, Video)
        packageName.contains("youtube", ignoreCase = true) ||
        packageName.contains("netflix", ignoreCase = true) ||
        packageName.contains("spotify", ignoreCase = true) ||
        packageName.contains("hulu", ignoreCase = true) ||
        packageName.contains("twitch", ignoreCase = true) ||
        packageName.contains("disney", ignoreCase = true) ||
        packageName.contains("hbomax", ignoreCase = true) ||
        packageName.contains("prime", ignoreCase = true) ||
        packageName.contains("music", ignoreCase = true) ||
        packageName.contains("video", ignoreCase = true) -> AppCategory.ENTERTAINMENT

        // Games
        packageName.contains("game", ignoreCase = true) ||
        packageName.contains("play.games", ignoreCase = true) ||
        packageName.contains("supercell", ignoreCase = true) ||
        packageName.contains("minecraft", ignoreCase = true) ||
        packageName.contains("roblox", ignoreCase = true) ||
        packageName.contains("pokemon", ignoreCase = true) ||
        packageName.contains("chess", ignoreCase = true) -> AppCategory.GAMES

        // Shopping
        packageName.contains("amazon", ignoreCase = true) ||
        packageName.contains("ebay", ignoreCase = true) ||
        packageName.contains("shop", ignoreCase = true) ||
        packageName.contains("store", ignoreCase = true) ||
        packageName.contains("aliexpress", ignoreCase = true) ||
        packageName.contains("walmart", ignoreCase = true) ||
        packageName.contains("target", ignoreCase = true) -> AppCategory.SHOPPING

        // News
        packageName.contains("news", ignoreCase = true) ||
        packageName.contains("cnn", ignoreCase = true) ||
        packageName.contains("bbc", ignoreCase = true) ||
        packageName.contains("nytimes", ignoreCase = true) ||
        packageName.contains("medium", ignoreCase = true) -> AppCategory.NEWS

        // Productivity
        packageName.contains("docs", ignoreCase = true) ||
        packageName.contains("sheets", ignoreCase = true) ||
        packageName.contains("slides", ignoreCase = true) ||
        packageName.contains("office", ignoreCase = true) ||
        packageName.contains("notion", ignoreCase = true) ||
        packageName.contains("evernote", ignoreCase = true) ||
        packageName.contains("trello", ignoreCase = true) ||
        packageName.contains("slack", ignoreCase = true) ||
        packageName.contains("zoom", ignoreCase = true) ||
        packageName.contains("teams", ignoreCase = true) -> AppCategory.PRODUCTIVITY

        else -> null
    }
}
