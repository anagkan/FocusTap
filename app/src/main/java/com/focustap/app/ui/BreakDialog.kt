package com.focustap.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.focustap.app.data.BlockSession

@Composable
fun BreakDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Use your emergency break?") },
        text = {
            Text(
                "All apps will be unblocked for ${BlockSession.BREAK_MINUTES} minutes, then blocking " +
                    "resumes. You only get one break per session, and it can't be paused."
            )
        },
        confirmButton = { Button(onClick = onConfirm) { Text("Start Break") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
