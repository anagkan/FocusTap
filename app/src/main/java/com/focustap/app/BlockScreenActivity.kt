package com.focustap.app

import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.focustap.app.data.BlockSession
import com.focustap.app.data.PreferencesManager
import com.focustap.app.ui.BreakDialog
import com.focustap.app.ui.theme.FocusTapTheme
import com.focustap.app.utils.UsageStatsHelper
import kotlin.random.Random

class BlockScreenActivity : ComponentActivity() {

    private lateinit var prefsManager: PreferencesManager
    private lateinit var usageStatsHelper: UsageStatsHelper
    private val handler = Handler(Looper.getMainLooper())
    private var sessionCheckRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefsManager = PreferencesManager(this)
        usageStatsHelper = UsageStatsHelper(this)

        val blockedPackage = intent.getStringExtra("blocked_package") ?: ""

        // Monitor session state and close if session ends
        sessionCheckRunnable = object : Runnable {
            override fun run() {
                val session = prefsManager.getBlockSession()
                if (session == null || !session.isActive || System.currentTimeMillis() > session.endTime ||
                    session.isOnBreak(System.currentTimeMillis())) {
                    finish()
                } else {
                    // Check again in 500ms
                    handler.postDelayed(this, 500)
                }
            }
        }
        handler.post(sessionCheckRunnable!!)

        // Handle back button press
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Go to home screen instead of back to blocked app
                val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                intent.addCategory(android.content.Intent.CATEGORY_HOME)
                intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                startActivity(intent)
            }
        })

        setContent {
            FocusTapTheme {
                BlockScreen(
                    packageName = blockedPackage,
                    onBack = {
                        // Go to home screen
                        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                        intent.addCategory(android.content.Intent.CATEGORY_HOME)
                        intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        startActivity(intent)
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        sessionCheckRunnable?.let { handler.removeCallbacks(it) }
    }

    @Composable
    fun BlockScreen(packageName: String, onBack: () -> Unit) {
        val appName = remember {
            try {
                val appInfo = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(appInfo).toString()
            } catch (e: PackageManager.NameNotFoundException) {
                "App"
            }
        }

        val appIcon = remember {
            try {
                val appInfo = packageManager.getApplicationInfo(packageName, 0)
                appInfo.loadIcon(packageManager)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }

        val usageStats = remember {
            usageStatsHelper.getTodayUsageStats(packageName)
        }

        val motivationalMessage = remember {
            val messages = prefsManager.getMotivationalMessages()
            messages[Random.nextInt(messages.size)]
        }

        // Update timer every second
        var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }

        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                currentTime = System.currentTimeMillis()
            }
        }

        val session = prefsManager.getBlockSession()
        val isHardMode = if (session != null) {
            val remaining = session.endTime - currentTime
            remaining > 24L * 60 * 60 * 1000 // More than 24 hours = Hard Mode
        } else {
            false
        }

        val timeRemaining = if (session != null) {
            if (isHardMode) {
                "∞ Hard Mode"
            } else {
                val remaining = session.endTime - currentTime
                if (remaining > 0) {
                    usageStatsHelper.formatTime(remaining)
                } else {
                    "0m"
                }
            }
        } else {
            "0m"
        }

        var showBreakDialog by remember { mutableStateOf(false) }
        if (showBreakDialog) {
            BreakDialog(
                onConfirm = {
                    showBreakDialog = false
                    if (prefsManager.startBreak()) {
                        WidgetUpdateService.updateWidgets(this@BlockScreenActivity)
                        finish()
                    }
                },
                onDismiss = { showBreakDialog = false }
            )
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Police lights + App icon + Police lights
                Row(
                    modifier = Modifier.padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🚨",
                        fontSize = 72.sp
                    )

                    Spacer(modifier = Modifier.width(16.dp))

                    appIcon?.let { icon ->
                        Image(
                            bitmap = icon.toBitmap(width = 96, height = 96).asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.size(96.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Text(
                        text = "🚨",
                        fontSize = 72.sp
                    )
                }

                Text(
                    text = "$appName is Blocked",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 32.dp)
                )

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
                            text = "Today's Stats",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                        StatRow(
                            label = "Times opened today:",
                            value = "${usageStats.timesOpened}"
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        StatRow(
                            label = "Total screen time:",
                            value = usageStatsHelper.formatTime(usageStats.totalScreenTime)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        StatRow(
                            label = "$appName screen time:",
                            value = usageStatsHelper.formatTime(usageStats.appScreenTime)
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = motivationalMessage,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHardMode) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isHardMode) "🔥 HARD MODE ACTIVE" else "Time Remaining",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isHardMode) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Text(
                            text = timeRemaining,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isHardMode) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        if (isHardMode) {
                            Text(
                                text = "Tap NFC card to unlock",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Go Back")
                }

                if (session != null && !session.isBreakUsed) {
                    TextButton(
                        onClick = { showBreakDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Emergency Break (${BlockSession.BREAK_MINUTES} min, once per session)")
                    }
                }
            }
        }
    }

    @Composable
    fun StatRow(label: String, value: String) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 16.sp
            )
            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

}
