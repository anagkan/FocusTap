package com.focustap.app

import android.app.AppOpsManager
import android.app.PendingIntent
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import com.focustap.app.data.BlockSession
import com.focustap.app.data.NfcCard
import com.focustap.app.data.PreferencesManager
import com.focustap.app.ui.AppSelectionScreen
import com.focustap.app.ui.IntroductionScreen
import com.focustap.app.ui.MotivationalMessagesScreen
import com.focustap.app.ui.NfcCardsScreen
import com.focustap.app.ui.SettingsScreen
import com.focustap.app.ui.TipsScreen
import com.focustap.app.ui.theme.FocusTapTheme

class MainActivity : ComponentActivity() {

    private lateinit var prefsManager: PreferencesManager
    private var nfcAdapter: NfcAdapter? = null
    private var pendingIntent: PendingIntent? = null
    private var isWaitingForNfcRegistration = false
    private var pendingCardName: String? = null
    private var lastProcessedIntent: Intent? = null
    private val uiRefreshTrigger = mutableStateOf(0)
    private val showDurationDialogState = mutableStateOf(false)
    private val showRegisterDialogState = mutableStateOf(false)
    private val showDuplicateCardDialogState = mutableStateOf(false)
    private var duplicateCardName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        android.util.Log.d("MainActivity", "========== onCreate called ==========")
        android.util.Log.d("MainActivity", "isTaskRoot: $isTaskRoot")
        android.util.Log.d("MainActivity", "Intent: ${intent?.action}")

        // Enable edge-to-edge display
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)

        // Hide navigation bar and make it immersive
        val windowInsetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        prefsManager = PreferencesManager(this)

        // Debug: Check what's in prefs on startup
        try {
            android.util.Log.e("MainActivity", "========== APP STARTUP ==========")
            android.util.Log.e("MainActivity", "First launch: ${prefsManager.isFirstLaunch()}")
            val startupSession = prefsManager.getBlockSession()
            android.util.Log.e("MainActivity", "Session exists: ${startupSession != null}")
            if (startupSession != null) {
                android.util.Log.e("MainActivity", "Session active: ${startupSession.isActive}")
                android.util.Log.e("MainActivity", "Session end time: ${startupSession.endTime}")
                android.util.Log.e("MainActivity", "Current time: ${System.currentTimeMillis()}")
                android.util.Log.e("MainActivity", "Is expired: ${System.currentTimeMillis() > startupSession.endTime}")
            }
            android.util.Log.e("MainActivity", "Registered cards: ${prefsManager.getRegisteredCards().size}")
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Error in startup logging", e)
        }

        // Clear any expired or orphaned sessions on startup
        val session = prefsManager.getBlockSession()
        val hasCards = prefsManager.isTagRegistered()

        // If no cards registered but there's any data (session, messages, etc), clear everything
        if (!hasCards) {
            if (session != null) {
                android.util.Log.d("MainActivity", "Clearing orphaned session (no cards registered)")
                prefsManager.clearBlockSession()
                WidgetUpdateService.updateWidgets(this)
            }
        } else if (session != null) {
            // Has cards, check if session is expired or service is not running
            val remainingMs = session.endTime - System.currentTimeMillis()
            val remainingMinutes = remainingMs / 1000 / 60
            val isServiceEnabled = isAccessibilityServiceEnabled()

            if (System.currentTimeMillis() > session.endTime) {
                android.util.Log.d("MainActivity", "Clearing expired session on startup")
                prefsManager.clearBlockSession()
                WidgetUpdateService.updateWidgets(this)
            } else if (session.isActive && !isServiceEnabled) {
                // Active session but accessibility service is not running (force-stopped or disabled)
                android.util.Log.d("MainActivity", "Clearing session - accessibility service not running (app may have been force-stopped)")
                prefsManager.clearBlockSession()
                WidgetUpdateService.updateWidgets(this)
                Toast.makeText(
                    this,
                    "⚠️ Session cleared: Accessibility service was disabled",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                android.util.Log.d("MainActivity", "Session still active - remaining: $remainingMinutes minutes")
            }
        }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        // Setup NFC foreground dispatch
        val intent = Intent(this, javaClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Handle NFC intent if app was launched by NFC tag
        handleNfcIntentIfPresent(getIntent())

        setContent {
            FocusTapTheme {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Enable foreground dispatch to receive NFC intents while app is open
        nfcAdapter?.enableForegroundDispatch(
            this,
            pendingIntent,
            null,
            null
        )
        android.util.Log.d("MainActivity", "========== onResume: NFC foreground dispatch enabled ==========")
        android.util.Log.d("MainActivity", "Current intent action: ${intent?.action}")

        // Trigger UI refresh to update permission states
        uiRefreshTrigger.value++
    }

    override fun onPause() {
        super.onPause()
        // Disable foreground dispatch when app goes to background
        nfcAdapter?.disableForegroundDispatch(this)
        android.util.Log.d("MainActivity", "NFC foreground dispatch disabled")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        android.util.Log.d("MainActivity", "onNewIntent called with action: ${intent.action}")
        handleNfcIntentIfPresent(intent)
    }

    private fun handleNfcIntentIfPresent(intent: Intent) {
        // Prevent processing the same intent multiple times
        if (intent == lastProcessedIntent) {
            android.util.Log.d("MainActivity", "Skipping duplicate intent")
            return
        }

        if (NfcAdapter.ACTION_NDEF_DISCOVERED == intent.action ||
            NfcAdapter.ACTION_TAG_DISCOVERED == intent.action ||
            NfcAdapter.ACTION_TECH_DISCOVERED == intent.action ||
            intent.hasExtra(NfcAdapter.EXTRA_TAG)) {
            lastProcessedIntent = intent
            handleNfcIntent(intent)
        }
    }

    private fun getTagId(intent: Intent): String? {
        val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG)
        }
        return tag?.id?.joinToString(":") { String.format("%02X", it) }
    }

    private fun handleNfcIntent(nfcIntent: Intent = intent) {
        android.util.Log.d("MainActivity", "========== NFC Intent received! ==========")
        android.util.Log.d("MainActivity", "Intent action: ${nfcIntent.action}")

        val tagId = getTagId(nfcIntent)
        android.util.Log.d("MainActivity", "Tag ID: $tagId")

        if (tagId == null) {
            Toast.makeText(this, "Unable to read NFC tag", Toast.LENGTH_SHORT).show()
            return
        }

        // Check if we're waiting for NFC card registration
        if (isWaitingForNfcRegistration) {
            android.util.Log.d("MainActivity", "Registering new tag")

            // Check if this card is already registered
            val existingCard = prefsManager.getRegisteredCards().find { it.tagId == tagId }
            if (existingCard != null) {
                isWaitingForNfcRegistration = false
                pendingCardName = null
                showRegisterDialogState.value = false
                duplicateCardName = existingCard.name
                showDuplicateCardDialogState.value = true
                return
            }

            val cardName = pendingCardName ?: "Card ${prefsManager.getRegisteredCards().size + 1}"
            prefsManager.addRegisteredCard(NfcCard(tagId, cardName))
            isWaitingForNfcRegistration = false
            pendingCardName = null
            showRegisterDialogState.value = false
            Toast.makeText(this, "✓ NFC card '$cardName' registered successfully!", Toast.LENGTH_LONG).show()
            uiRefreshTrigger.value++
            return
        }

        // If no tags are registered and we're not waiting for registration, ignore the tap
        if (!prefsManager.isTagRegistered()) {
            android.util.Log.d("MainActivity", "No tags registered, ignoring tap")
            return
        }

        // Verify this is one of the registered tags
        if (!prefsManager.isTagIdRegistered(tagId)) {
            android.util.Log.d("MainActivity", "Tag ID not registered: $tagId")
            Toast.makeText(this, "This NFC card is not registered!", Toast.LENGTH_LONG).show()
            return
        }

        android.util.Log.d("MainActivity", "Tag verified, proceeding...")

        android.util.Log.d("MainActivity", "Tag verified, checking for active session...")

        // Check if there's already an active session
        val existingSession = prefsManager.getBlockSession()
        if (existingSession != null && existingSession.isActive && System.currentTimeMillis() < existingSession.endTime) {
            // Check if it's Hard Mode (more than 24 hours remaining)
            val remaining = existingSession.endTime - System.currentTimeMillis()
            val isHardMode = remaining > 24L * 60 * 60 * 1000

            if (isHardMode) {
                // Hard Mode: Allow ending via NFC
                android.util.Log.d("MainActivity", "Ending Hard Mode session via NFC tap")
                prefsManager.clearBlockSession()

                // Verify session was cleared
                val verifyCleared = prefsManager.getBlockSession()
                android.util.Log.d("MainActivity", "Session after clear: ${verifyCleared}")

                Toast.makeText(
                    this,
                    "🔥 Hard Mode ended! Apps unlocked.",
                    Toast.LENGTH_LONG
                ).show()

                // Force UI refresh
                runOnUiThread {
                    uiRefreshTrigger.value++
                    android.util.Log.d("MainActivity", "UI refresh triggered, new value: ${uiRefreshTrigger.value}")
                }

                // Update widget
                WidgetUpdateService.updateWidgets(this)

                // Bring MainActivity to front if it's not already
                if (!isTaskRoot) {
                    android.util.Log.d("MainActivity", "Not task root, finishing this instance")
                    finish()
                }
                return
            } else {
                // Regular timed session: Don't allow early ending
                android.util.Log.d("MainActivity", "Timed session active, cannot end early")
                Toast.makeText(
                    this,
                    "⏱️ Timed session active! Wait for it to expire.\nTime remaining: ${formatRemainingTime(remaining)}",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        // No active session, proceed to start a new one
        android.util.Log.d("MainActivity", "No active session, checking permissions...")
        if (!hasUsageStatsPermission()) {
            Toast.makeText(this, "Please grant Usage Access permission first", Toast.LENGTH_LONG).show()
            requestUsageStatsPermission()
            return
        }

        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, "Please enable Accessibility Service first", Toast.LENGTH_LONG).show()
            openAccessibilitySettings()
            return
        }

        val blockedApps = prefsManager.getBlockedApps()
        if (blockedApps.isEmpty()) {
            Toast.makeText(this, "Please select apps to block first", Toast.LENGTH_LONG).show()
            return
        }

        // Show duration selection dialog
        showDurationDialogState.value = true
    }

    private fun startBlockSession(durationMillis: Long) {
        val blockedApps = prefsManager.getBlockedApps()
        val endTime = System.currentTimeMillis() + durationMillis

        android.util.Log.d("MainActivity", "========== STARTING BLOCK SESSION ==========")
        android.util.Log.d("MainActivity", "Blocked apps: ${blockedApps.joinToString(", ")}")
        android.util.Log.d("MainActivity", "Duration: ${durationMillis / 1000 / 60} minutes")
        android.util.Log.d("MainActivity", "End time: $endTime")
        android.util.Log.d("MainActivity", "Current time: ${System.currentTimeMillis()}")

        val session = BlockSession(
            blockedApps = blockedApps,
            endTime = endTime,
            isActive = true
        )

        prefsManager.saveBlockSession(session)

        // Verify it was saved
        val savedSession = prefsManager.getBlockSession()
        android.util.Log.d("MainActivity", "Session saved: ${savedSession != null}")
        if (savedSession != null) {
            android.util.Log.d("MainActivity", "Saved session - Active: ${savedSession.isActive}, Apps: ${savedSession.blockedApps.size}, EndTime: ${savedSession.endTime}")
            android.util.Log.d("MainActivity", "Blocked app list: ${savedSession.blockedApps.joinToString(", ")}")
        } else {
            android.util.Log.e("MainActivity", "ERROR: Session was NOT saved!")
        }

        Toast.makeText(
            this,
            "Block session started! ${blockedApps.size} apps blocked.\nCheck logcat for details.",
            Toast.LENGTH_LONG
        ).show()

        // Trigger UI refresh to show active session
        uiRefreshTrigger.value++

        // Update widget
        WidgetUpdateService.updateWidgets(this)
    }

    @Composable
    fun MainScreen() {
        var showIntroduction by remember { mutableStateOf(prefsManager.isFirstLaunch()) }
        var showAppSelection by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }
        var showMotivationalMessages by remember { mutableStateOf(false) }
        var showNfcCards by remember { mutableStateOf(false) }
        var showHelp by remember { mutableStateOf(false) }
        var showTips by remember { mutableStateOf(false) }
        var selectedApps by remember { mutableStateOf(prefsManager.getBlockedApps()) }
        var showDebugDialog by remember { mutableStateOf(false) }
        var showRegisterDialog by showRegisterDialogState
        var showUnregisterDialog by remember { mutableStateOf(false) }
        var showDurationDialog by showDurationDialogState
        var showDuplicateCardDialog by showDuplicateCardDialogState
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val scope = rememberCoroutineScope()

        // Show introduction screen on first launch or when Help is selected
        if (showIntroduction || showHelp) {
            // Force recomposition when permissions change (using uiRefreshTrigger from onResume)
            val refreshTrigger by uiRefreshTrigger
            val permissionsState = remember(refreshTrigger) {
                Pair(hasUsageStatsPermission(), isAccessibilityServiceEnabled())
            }

            IntroductionScreen(
                onRegisterCard = {
                    showRegisterDialog = true
                    pendingCardName = null
                    isWaitingForNfcRegistration = true
                },
                onFinish = {
                    if (showIntroduction) {
                        prefsManager.setFirstLaunchComplete()
                        showIntroduction = false
                    }
                    if (showHelp) {
                        showHelp = false
                    }
                },
                hasUsageStatsPermission = permissionsState.first,
                isAccessibilityEnabled = permissionsState.second,
                onRequestUsageStats = {
                    requestUsageStatsPermission()
                },
                onOpenAccessibilitySettings = {
                    openAccessibilitySettings()
                }
            )

            // Show registration dialog on top of introduction screen
            if (showRegisterDialog) {
                var cardName by remember { mutableStateOf("") }
                var isWaitingForNfc by remember { mutableStateOf(false) }

                if (!isWaitingForNfc) {
                    // Step 1: Name input dialog
                    AlertDialog(
                        onDismissRequest = {
                            showRegisterDialog = false
                            isWaitingForNfcRegistration = false
                        },
                        title = { Text("Register NFC Card") },
                        text = {
                            Column {
                                OutlinedTextField(
                                    value = cardName,
                                    onValueChange = { cardName = it },
                                    placeholder = { Text("Enter card name (e.g., 'Home Card')") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Enter a name for this card, then tap 'Next' and scan your NFC card.",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    if (cardName.isNotBlank()) {
                                        isWaitingForNfc = true
                                        pendingCardName = cardName
                                        isWaitingForNfcRegistration = true
                                    }
                                },
                                enabled = cardName.isNotBlank()
                            ) {
                                Text("Next")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showRegisterDialog = false
                                    isWaitingForNfcRegistration = false
                                }
                            ) {
                                Text("Cancel")
                            }
                        }
                    )
                } else {
                    // Step 2: NFC tap waiting dialog
                    AlertDialog(
                        onDismissRequest = {
                            showRegisterDialog = false
                            isWaitingForNfcRegistration = false
                            pendingCardName = null
                        },
                        icon = {
                            Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(64.dp))
                        },
                        title = {
                            Text(
                                "Tap Your NFC Card",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "📱",
                                    fontSize = 48.sp,
                                    modifier = Modifier.padding(vertical = 16.dp)
                                )
                                Text(
                                    text = "Hold your NFC card to the back of your phone to register it",
                                    fontSize = 16.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Card will be saved as: \"$cardName\"",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showRegisterDialog = false
                                    isWaitingForNfcRegistration = false
                                    pendingCardName = null
                                }
                            ) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }

            return
        }

        // Handle back button
        androidx.activity.compose.BackHandler(
            enabled = showAppSelection || showSettings || showMotivationalMessages || showNfcCards
        ) {
            when {
                showAppSelection -> showAppSelection = false
                showSettings -> showSettings = false
                showMotivationalMessages -> showMotivationalMessages = false
                showNfcCards -> showNfcCards = false
            }
        }

        // Recompose when session state changes (using class-level state)
        val refreshTrigger by uiRefreshTrigger
        val currentSession = remember(refreshTrigger) {
            prefsManager.getBlockSession()
        }
        val isTagRegistered = remember(refreshTrigger) {
            prefsManager.isTagRegistered()
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "✋ FocusTap",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Home, contentDescription = null) },
                            label = { Text("Home") },
                            selected = !showSettings && !showMotivationalMessages && !showAppSelection && !showNfcCards && !showTips && !showHelp,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showSettings = false
                                showMotivationalMessages = false
                                showAppSelection = false
                                showNfcCards = false
                                showTips = false
                                showHelp = false
                            },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        NavigationDrawerItem(
                            icon = {
                                @Suppress("DEPRECATION")
                                Icon(Icons.Default.Message, contentDescription = null)
                            },
                            label = { Text("Motivational Messages") },
                            selected = showMotivationalMessages,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showMotivationalMessages = true
                                showSettings = false
                                showAppSelection = false
                                showNfcCards = false
                            },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Nfc, contentDescription = null) },
                            label = { Text("NFC Cards") },
                            selected = showNfcCards,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showNfcCards = true
                                showSettings = false
                                showMotivationalMessages = false
                                showAppSelection = false
                            },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text("Settings") },
                            selected = showSettings,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showSettings = true
                                showMotivationalMessages = false
                                showAppSelection = false
                                showNfcCards = false
                                showHelp = false
                            },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Info, contentDescription = null) },
                            label = { Text("Help") },
                            selected = showHelp,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showHelp = true
                                showSettings = false
                                showMotivationalMessages = false
                                showAppSelection = false
                                showNfcCards = false
                            },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }
            }
        ) {
            if (showNfcCards) {
                NfcCardsScreen(
                    registeredCards = prefsManager.getRegisteredCards(),
                    onAddCard = { cardName ->
                        pendingCardName = cardName
                        isWaitingForNfcRegistration = true
                    },
                    onRemoveCard = { tagId ->
                        prefsManager.removeRegisteredCard(tagId)
                        uiRefreshTrigger.value++
                    },
                    onNavigateBack = { showNfcCards = false },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    hasActiveSession = currentSession != null && currentSession.isActive && System.currentTimeMillis() < currentSession.endTime
                )
            } else if (showMotivationalMessages) {
                MotivationalMessagesScreen(
                    customMessages = prefsManager.getCustomMessages(),
                    useDefaultMessages = prefsManager.getUseDefaultMessages(),
                    onMessagesChanged = { messages ->
                        prefsManager.saveCustomMessages(messages)
                    },
                    onUseDefaultChanged = { use ->
                        prefsManager.setUseDefaultMessages(use)
                    },
                    onNavigateBack = { showMotivationalMessages = false },
                    onOpenDrawer = { scope.launch { drawerState.open() } }
                )
            } else if (showTips) {
                var showWidgetInfoDialog by remember { mutableStateOf(false) }

                TipsScreen(
                    onNavigateToWidgetInfo = { showWidgetInfoDialog = true },
                    onNavigateToNfcCards = {
                        showTips = false
                        showNfcCards = true
                    },
                    onNavigateToMessages = {
                        showTips = false
                        showMotivationalMessages = true
                    },
                    onNavigateBack = { showTips = false },
                    onOpenDrawer = { scope.launch { drawerState.open() } }
                )

                // Widget info dialog
                if (showWidgetInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showWidgetInfoDialog = false },
                        title = { Text("📱 Add Home Screen Widget") },
                        text = {
                            Column {
                                Text(
                                    text = "To add the FocusTap widget to your home screen:",
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text("1. Long-press on your home screen")
                                Text("2. Tap 'Widgets'")
                                Text("3. Find 'FocusTap' in the list")
                                Text("4. Drag the widget to your home screen")
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "The widget shows your active session status and countdown timer!",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        confirmButton = {
                            Button(onClick = { showWidgetInfoDialog = false }) {
                                Text("Got it!")
                            }
                        }
                    )
                }
            } else if (showSettings) {
                // Force recomposition when settings screen is visible by using refreshTrigger
                val permissionsState = remember(refreshTrigger) {
                    Pair(hasUsageStatsPermission(), isAccessibilityServiceEnabled())
                }

                SettingsScreen(
                    hasUsageStatsPermission = permissionsState.first,
                    isAccessibilityEnabled = permissionsState.second,
                    onRequestUsageStats = {
                        requestUsageStatsPermission()
                    },
                    onOpenAccessibilitySettings = {
                        openAccessibilitySettings()
                    },
                    onNavigateBack = { showSettings = false },
                    onOpenDrawer = { scope.launch { drawerState.open() } }
                )
            } else if (showAppSelection) {
            AppSelectionScreen(
                selectedApps = selectedApps,
                onSelectionChanged = { newSelection ->
                    selectedApps = newSelection
                },
                onConfirm = {
                    prefsManager.saveBlockedApps(selectedApps)

                    // If there's an active session, update it to include newly added apps
                    if (currentSession != null && currentSession.isActive && System.currentTimeMillis() < currentSession.endTime) {
                        val updatedSession = currentSession.copy(blockedApps = selectedApps)
                        prefsManager.saveBlockSession(updatedSession)
                        android.util.Log.d("MainActivity", "Updated session with ${selectedApps.size} apps: ${selectedApps.joinToString(", ")}")

                        // Verify it was saved
                        val verifySession = prefsManager.getBlockSession()
                        android.util.Log.d("MainActivity", "Verified session has ${verifySession?.blockedApps?.size} apps")
                    }

                    showAppSelection = false
                },
                activeSessionApps = currentSession?.blockedApps ?: emptySet()
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Menu button in top-left
                    IconButton(
                        onClick = { scope.launch { drawerState.open() } },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(16.dp)
                            .systemBarsPadding()
                    ) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = "Menu",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    // Tips button in top-right
                    IconButton(
                        onClick = { showTips = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .systemBarsPadding()
                    ) {
                        Text(
                            text = "💡",
                            fontSize = 24.sp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .systemBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "✋",
                            fontSize = 72.sp,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                    Text(
                        text = "FocusTap",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Text(
                        text = "NFC-Powered Focus Sessions",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    // Show permissions warning if not granted
                    val hasUsageStats = remember(refreshTrigger) { hasUsageStatsPermission() }
                    val hasAccessibility = remember(refreshTrigger) { isAccessibilityServiceEnabled() }

                    if (!hasUsageStats || !hasAccessibility) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "⚠️ Permissions Required",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    if (!hasUsageStats) {
                                        Text(
                                            text = "• Usage Access not granted",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                    if (!hasAccessibility) {
                                        Text(
                                            text = "• Accessibility Service not enabled",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                                Button(
                                    onClick = { showSettings = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("Go to Settings")
                                }
                            }
                        }
                    }

                    // Show NFC tag status only when no cards are registered
                    if (!isTagRegistered) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "⚠ No NFC Card Registered",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Button(
                                    onClick = { showRegisterDialog = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("Register NFC Card")
                                }
                            }
                        }
                    }

                    if (currentSession != null && currentSession.isActive &&
                        System.currentTimeMillis() < currentSession.endTime) {
                        val packageManager = this@MainActivity.packageManager
                        val blockedAppsInfo = remember(currentSession.blockedApps) {
                            currentSession.blockedApps.mapNotNull { packageName ->
                                try {
                                    val appInfo = packageManager.getApplicationInfo(packageName, 0)
                                    Triple(
                                        packageName,
                                        packageManager.getApplicationLabel(appInfo).toString(),
                                        appInfo.loadIcon(packageManager)
                                    )
                                } catch (e: Exception) {
                                    null
                                }
                            }
                        }

                        // Check if accessibility service is running (with refresh trigger)
                        val isServiceRunning = remember(refreshTrigger) {
                            isAccessibilityServiceEnabled()
                        }

                        // Live countdown timer
                        var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                kotlinx.coroutines.delay(1000)
                                currentTime = System.currentTimeMillis()
                            }
                        }

                        val remaining = currentSession.endTime - currentTime
                        val isHardMode = remaining > 24L * 60 * 60 * 1000

                        // Warning if accessibility service is not running
                        if (!isServiceRunning) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "⚠️ Blocking Not Active",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    Text(
                                        text = "Accessibility service is disabled. Apps are not being blocked!",
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                    Button(
                                        onClick = { openAccessibilitySettings() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error
                                        )
                                    ) {
                                        Text("Enable Accessibility Service")
                                    }
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isHardMode) "🔥 Hard Mode Active 🔥" else "Active Session",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text(
                                    text = if (isHardMode) {
                                        "Until NFC Tap"
                                    } else {
                                        formatRemainingTime(remaining)
                                    },
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isHardMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text(
                                    text = "${currentSession.blockedApps.size} apps blocked",
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(bottom = 16.dp)
                                )

                                // List of blocked apps
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    blockedAppsInfo.forEach { (packageName, appName, icon) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            androidx.compose.foundation.Image(
                                                bitmap = icon.toBitmap(width = 128, height = 128).asImageBitmap(),
                                                contentDescription = null,
                                                modifier = Modifier.size(32.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = appName,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                        Button(
                            onClick = { showAppSelection = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Select Apps to Block (${selectedApps.size})")
                        }

                        // Manual session start button - only show when no session is active
                        if (currentSession == null || !currentSession.isActive || System.currentTimeMillis() >= currentSession.endTime) {
                            OutlinedButton(
                                onClick = {
                                    if (selectedApps.isEmpty()) {
                                        Toast.makeText(this@MainActivity, "Please select apps to block first", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showDurationDialog = true
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 24.dp)
                            ) {
                                Text("Start Session Manually (No NFC)")
                            }
                        }

                    // Only show NFC instruction card when no session is active
                    if (currentSession == null || !currentSession.isActive || System.currentTimeMillis() >= currentSession.endTime) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.Nfc,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .padding(bottom = 12.dp)
                                )
                                Text(
                                    text = if (isTagRegistered) {
                                        "Tap your registered NFC card to start blocking apps"
                                    } else {
                                        "Tap any NFC card to register it and get started"
                                    },
                                    fontSize = 16.sp,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                }
            }
        }
        }

        // Registration Dialog
        if (showRegisterDialog) {
            var cardName by remember { mutableStateOf("") }
            var isWaitingForNfc by remember { mutableStateOf(false) }

            if (!isWaitingForNfc) {
                // Step 1: Name input dialog
                AlertDialog(
                    onDismissRequest = {
                        showRegisterDialog = false
                        isWaitingForNfcRegistration = false
                    },
                    title = { Text("Register NFC Card") },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = cardName,
                                onValueChange = { cardName = it },
                                placeholder = { Text("Enter card name (e.g., 'Home Card')") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Enter a name for this card, then tap 'Next' and scan your NFC card.",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (cardName.isNotBlank()) {
                                    isWaitingForNfc = true
                                    pendingCardName = cardName
                                    isWaitingForNfcRegistration = true
                                }
                            },
                            enabled = cardName.isNotBlank()
                        ) {
                            Text("Next")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showRegisterDialog = false
                                isWaitingForNfcRegistration = false
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            } else {
                // Step 2: NFC tap waiting dialog
                AlertDialog(
                    onDismissRequest = {
                        showRegisterDialog = false
                        isWaitingForNfcRegistration = false
                        pendingCardName = null
                    },
                    icon = {
                        Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(64.dp))
                    },
                    title = {
                        Text(
                            "Tap Your NFC Card",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "📱",
                                fontSize = 48.sp,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                            Text(
                                text = "Hold your NFC card to the back of your phone to register it",
                                fontSize = 16.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Card will be saved as: \"$cardName\"",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showRegisterDialog = false
                                isWaitingForNfcRegistration = false
                                pendingCardName = null
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }

        // Duplicate Card Dialog
        if (showDuplicateCardDialog) {
            AlertDialog(
                onDismissRequest = {
                    showDuplicateCardDialog = false
                    duplicateCardName = null
                },
                icon = {
                    Icon(
                        Icons.Default.Nfc,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("Card Already Registered") },
                text = {
                    Text(
                        text = "This card is already registered as:\n\"${duplicateCardName ?: "Unknown"}\"",
                        fontSize = 16.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showDuplicateCardDialog = false
                            duplicateCardName = null
                        }
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {}
            )
        }

        // Unregistration Confirmation Dialog
        if (showUnregisterDialog) {
            AlertDialog(
                onDismissRequest = { showUnregisterDialog = false },
                icon = {
                    Icon(
                        Icons.Default.Nfc,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("Unregister NFC Card?") },
                text = {
                    Text(
                        text = "Are you sure you want to unregister your NFC card? You'll need to register a new card to use the app.",
                        fontSize = 16.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            prefsManager.clearRegisteredTag()
                            showUnregisterDialog = false
                            uiRefreshTrigger.value++
                            Toast.makeText(
                                this@MainActivity,
                                "NFC card unregistered.",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Yes, Unregister")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUnregisterDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Time Picker Dialog
        if (showDurationDialog) {
            TimePickerDialog(
                onDurationSelected = { hours, minutes ->
                    val durationMillis = (hours * 60L * 60L * 1000L) + (minutes * 60L * 1000L)
                    if (durationMillis > 0) {
                        startBlockSession(durationMillis)
                        showDurationDialog = false
                    } else {
                        Toast.makeText(this@MainActivity, "Please select a duration greater than 0", Toast.LENGTH_SHORT).show()
                        showDurationDialog = false
                    }
                },
                onDismiss = {
                    showDurationDialog = false
                }
            )
        }

        // Debug Dialog
        if (showDebugDialog) {
            val session = prefsManager.getBlockSession()
            val isServiceEnabled = isAccessibilityServiceEnabled()

            AlertDialog(
                onDismissRequest = { showDebugDialog = false },
                title = { Text("Debug Info") },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DebugInfoRow("Accessibility Service", if (isServiceEnabled) "✓ Enabled" else "✗ Disabled")
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        DebugInfoRow("Session Active", if (session != null) "✓ Yes" else "✗ No")

                        if (session != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            DebugInfoRow("Blocked Apps Count", "${session.blockedApps.size}")

                            val remaining = session.endTime - System.currentTimeMillis()
                            val minutes = remaining / 1000 / 60
                            DebugInfoRow("Time Remaining", "${minutes}m")

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Blocked Apps:",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                text = session.blockedApps.joinToString("\n"),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        DebugInfoRow("Selected Apps", "${selectedApps.size}")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDebugDialog = false }) {
                        Text("Close")
                    }
                }
            )
        }
    }

    @Composable
    fun DebugInfoRow(label: String, value: String) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, fontWeight = FontWeight.Medium)
            Text(text = value, color = MaterialTheme.colorScheme.primary)
        }
    }

    @Composable
    fun TimePickerDialog(
        onDurationSelected: (hours: Int, minutes: Int) -> Unit,
        onDismiss: () -> Unit
    ) {
        var selectedHours by remember { mutableStateOf(1) }
        var selectedMinutes by remember { mutableStateOf(0) }
        var isSelectingHours by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    "Set Block Duration",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Display selected time
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Hours display
                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .background(
                                    if (isSelectingHours) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { isSelectingHours = true }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectedHours.toString().padStart(2, '0'),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelectingHours) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = ":",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        // Minutes display
                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .background(
                                    if (!isSelectingHours) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { isSelectingHours = false }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectedMinutes.toString().padStart(2, '0'),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!isSelectingHours) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (isSelectingHours) "Select hours" else "Select minutes",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    // Clock face
                    ClockFace(
                        isSelectingHours = isSelectingHours,
                        selectedValue = if (isSelectingHours) selectedHours else selectedMinutes,
                        onValueSelected = { value ->
                            if (isSelectingHours) {
                                selectedHours = value
                            } else {
                                selectedMinutes = value
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons
                    Button(
                        onClick = { onDurationSelected(selectedHours, selectedMinutes) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Start Blocking")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            // Hard Mode: Set duration to max value (basically unlimited)
                            onDurationSelected(999, 59) // 999 hours 59 minutes
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("🔥 Hard Mode (Until NFC Tap)", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {}
        )
    }

    @Composable
    fun ClockFace(
        isSelectingHours: Boolean,
        selectedValue: Int,
        onValueSelected: (Int) -> Unit
    ) {
        val maxValue = if (isSelectingHours) 12 else 59
        val clockSize = 240.dp

        Box(
            modifier = Modifier
                .size(clockSize)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            // Clock circle background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(isSelectingHours) {
                        detectTapGestures { offset ->
                            // Handle tap
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val dx = offset.x - centerX
                            val dy = offset.y - centerY

                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90
                            if (angle < 0) angle += 360

                            val value = if (isSelectingHours) {
                                ((angle / 30).toInt()) % 12
                            } else {
                                ((angle / 6).toInt()) % 60
                            }
                            onValueSelected(value)
                        }
                    }
                    .pointerInput(isSelectingHours) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                // Handle initial touch
                                val centerX = size.width / 2f
                                val centerY = size.height / 2f
                                val dx = offset.x - centerX
                                val dy = offset.y - centerY

                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90
                                if (angle < 0) angle += 360

                                val value = if (isSelectingHours) {
                                    ((angle / 30).toInt()) % 12
                                } else {
                                    ((angle / 6).toInt()) % 60
                                }
                                onValueSelected(value)
                            },
                            onDrag = { change, _ ->
                                // Handle dragging
                                val centerX = size.width / 2f
                                val centerY = size.height / 2f
                                val dx = change.position.x - centerX
                                val dy = change.position.y - centerY

                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90
                                if (angle < 0) angle += 360

                                val value = if (isSelectingHours) {
                                    ((angle / 30).toInt()) % 12
                                } else {
                                    ((angle / 6).toInt()) % 60
                                }
                                onValueSelected(value)
                                change.consume()
                            }
                        )
                    }
            )

            // Draw numbers/indicators
            if (isSelectingHours) {
                // Draw hour numbers (0-12)
                for (hour in 0..11) {
                    val angle = (hour * 30 - 90) * PI / 180
                    val radius = clockSize.value / 2 - 40
                    val x = (radius * cos(angle)).dp
                    val y = (radius * sin(angle)).dp

                    Box(
                        modifier = Modifier
                            .offset(x, y)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (selectedValue == hour) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = hour.toString(),
                            fontSize = 16.sp,
                            fontWeight = if (selectedValue == hour) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedValue == hour) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Draw minute indicators (every 5 minutes as numbers, others as dots)
                for (minute in 0..59) {
                    val angle = (minute * 6 - 90) * PI / 180
                    val radius = clockSize.value / 2 - 40
                    val x = (radius * cos(angle)).dp
                    val y = (radius * sin(angle)).dp

                    if (minute % 5 == 0) {
                        // Show numbers for every 5 minutes
                        Box(
                            modifier = Modifier
                                .offset(x, y)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selectedValue == minute) MaterialTheme.colorScheme.primary
                                    else Color.Transparent
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = minute.toString(),
                                fontSize = 12.sp,
                                fontWeight = if (selectedValue == minute) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedValue == minute) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        // Small dots for other minutes
                        Box(
                            modifier = Modifier
                                .offset(x, y)
                                .size(if (selectedValue == minute) 8.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selectedValue == minute) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                )
                        )
                    }
                }
            }

            // Selection indicator line
            val angle = if (isSelectingHours) {
                (selectedValue * 30 - 90) * PI / 180
            } else {
                (selectedValue * 6 - 90) * PI / 180
            }
            val lineLength = clockSize.value / 2 - 50
            val primaryColor = MaterialTheme.colorScheme.primary

            androidx.compose.foundation.Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
                val endX = (lineLength * cos(angle)).toFloat()
                val endY = (lineLength * sin(angle)).toFloat()

                drawLine(
                    color = primaryColor.copy(alpha = 0.5f),
                    start = center,
                    end = center + Offset(endX, endY),
                    strokeWidth = 4.dp.toPx()
                )
            }

            // Center dot
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOpsManager = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            appOpsManager.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOpsManager.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun requestUsageStatsPermission() {
        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expectedComponentName = "$packageName/${AppBlockerService::class.java.canonicalName}"
        val enabledServicesSetting = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServicesSetting.contains(expectedComponentName)
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun formatRemainingTime(millis: Long): String {
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}