package com.focustap.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focustap.app.data.NfcCard

@Composable
fun NfcCardsScreen(
    registeredCards: List<NfcCard>,
    onAddCard: (String) -> Unit,
    onRemoveCard: (String) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    hasActiveSession: Boolean = false
) {
    var localCards by remember { mutableStateOf(registeredCards) }
    var showRegisterDialog by remember { mutableStateOf(false) }
    var cardName by remember { mutableStateOf("") }
    var isWaitingForNfc by remember { mutableStateOf(false) }
    var previousCardCount by remember { mutableStateOf(registeredCards.size) }

    // Update local state when props change
    LaunchedEffect(registeredCards) {
        // If card count increased while waiting for NFC, close dialog
        if (isWaitingForNfc && registeredCards.size > previousCardCount) {
            showRegisterDialog = false
            isWaitingForNfc = false
            cardName = ""
        }
        localCards = registeredCards
        previousCardCount = registeredCards.size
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
                Text(
                    text = "📱 NFC Cards",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

            Text(
                text = "Manage your registered NFC cards. All registered cards can start and end sessions.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Active session warning
            if (hasActiveSession) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⚠️",
                            fontSize = 20.sp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = if (localCards.isEmpty()) {
                                "You can register one card during this session"
                            } else {
                                "Cannot add or delete cards during active session"
                            },
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Add card button
            Button(
                onClick = { showRegisterDialog = true },
                enabled = !hasActiveSession || localCards.isEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Register New Card")
            }

            Text(
                text = "Registered Cards (${localCards.size})",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // List of registered cards
            if (localCards.isEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = "No cards registered yet. Tap the button above to register your first NFC card!",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(localCards) { index, card ->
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
                                Icon(
                                    Icons.Default.Nfc,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = card.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "ID: ${card.tagId}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onRemoveCard(card.tagId)
                                    },
                                    enabled = !hasActiveSession
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = if (hasActiveSession)
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                                        else
                                            MaterialTheme.colorScheme.error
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

    // Register card dialog
    if (showRegisterDialog) {
        if (!isWaitingForNfc) {
            // Step 1: Name input dialog
            AlertDialog(
                onDismissRequest = {
                    showRegisterDialog = false
                    cardName = ""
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
                                onAddCard(cardName)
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
                            cardName = ""
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        } else {
            // Step 2: NFC tap waiting dialog (matching MainActivity style)
            AlertDialog(
                onDismissRequest = {
                    showRegisterDialog = false
                    isWaitingForNfc = false
                    cardName = ""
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
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Card will be saved as: \"$cardName\"",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = FontWeight.Medium
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = {
                            showRegisterDialog = false
                            isWaitingForNfc = false
                            cardName = ""
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
