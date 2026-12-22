package com.oblutack.timenote.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/**
 * Shown instead of the app while it is locked. It asks the phone to unlock each time [promptKey] changes (every time
 * the app comes forward), and has a button for when the question was cancelled.
 */
@Composable
fun LockScreen(promptKey: Int, onUnlock: () -> Unit) {
    LaunchedEffect(promptKey) { onUnlock() }
    Column(
        modifier = Modifier.fillMaxSize().background(TnTheme.colors.background).safeDrawingPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Timenote is locked", color = TnTheme.colors.onBackground, fontSize = TnType.Title)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Unlock with your fingerprint, face or screen lock.", color = TnTheme.colors.onBackgroundMuted, fontSize = TnType.Body)
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onUnlock,
            colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
        ) { Text("Unlock") }
    }
}
