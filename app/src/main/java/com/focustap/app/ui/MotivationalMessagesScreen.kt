package com.focustap.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MotivationalMessagesScreen(
    customMessages: List<String>,
    useDefaultMessages: Boolean,
    onMessagesChanged: (List<String>) -> Unit,
    onUseDefaultChanged: (Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenDrawer: () -> Unit = {}
) {
    var localMessages by remember { mutableStateOf(customMessages) }
    var localUseDefault by remember { mutableStateOf(useDefaultMessages) }
    var newMessage by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    // Update local state when props change
    LaunchedEffect(customMessages) {
        localMessages = customMessages
    }
    LaunchedEffect(useDefaultMessages) {
        localUseDefault = useDefaultMessages
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .systemBarsPadding()
            ) {
                // Add top padding to account for menu button
                Spacer(modifier = Modifier.height(48.dp))
                Row(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "💬",
                        fontSize = 32.sp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Motivational\nMessages",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 36.sp
                    )
                }

                Text(
                    text = "Add custom messages to show on the block screen when you try to open blocked apps.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                // Use Default Messages checkbox
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = localUseDefault,
                        onCheckedChange = {
                            if (localMessages.isNotEmpty()) {
                                localUseDefault = it
                                onUseDefaultChanged(it)
                            }
                        },
                        enabled = localMessages.isNotEmpty()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Use Default Messages Too?",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    }
                }

                // Add message button
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Custom Message")
                }

                Text(
                    text = "Your Messages (${localMessages.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // List of custom messages
                if (localMessages.isEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text(
                            text = "No custom messages yet. Add some to personalize your blocking experience!",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(localMessages) { index, message ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = message,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    IconButton(
                                        onClick = {
                                            val updated = localMessages.toMutableList()
                                            updated.removeAt(index)
                                            localMessages = updated
                                            onMessagesChanged(updated)
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Home")
                }
            }

            // Menu button in top-left (rendered on top)
            IconButton(
                onClick = onOpenDrawer,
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
        }
    }

    // Add message dialog
    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                newMessage = ""
            },
            title = { Text("Add Motivational Message") },
            text = {
                OutlinedTextField(
                    value = newMessage,
                    onValueChange = { newMessage = it },
                    placeholder = { Text("Enter your message...") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newMessage.isNotBlank()) {
                            val updated = localMessages.toMutableList()
                            updated.add(newMessage.trim())
                            localMessages = updated
                            onMessagesChanged(updated)
                            newMessage = ""
                            showAddDialog = false
                        }
                    },
                    enabled = newMessage.isNotBlank()
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddDialog = false
                        newMessage = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
