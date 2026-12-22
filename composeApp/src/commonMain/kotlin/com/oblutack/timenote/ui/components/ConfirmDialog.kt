package com.oblutack.timenote.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.oblutack.timenote.ui.theme.TnTheme

/** Asks before something that cannot be taken back. */
@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TnTheme.colors.surface,
        title = { Text(title, color = TnTheme.colors.onBackground) },
        text = { Text(text, color = TnTheme.colors.onBackgroundMuted) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = TnTheme.colors.danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TnTheme.colors.onBackgroundMuted) } }
    )
}
