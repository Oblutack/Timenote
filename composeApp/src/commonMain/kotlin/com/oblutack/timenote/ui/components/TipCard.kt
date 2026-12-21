package com.oblutack.timenote.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.launch

/**
 * A short tip, shown once the first time its feature is on screen. "Got it" (or using the feature) hides it for good; Settings >
 * Help can bring the tips back. Nothing is shown until the stored state is known, so a tip never flashes up and vanishes.
 */
@Composable
fun TipCard(tipId: String, title: String, text: String, modifier: Modifier = Modifier) {
    val settings = LocalAppContainer.current.settingsRepository
    val seen by settings.seenTipsFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    AnimatedVisibility(visible = seen != null && tipId !in seen.orEmpty()) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(TnTheme.colors.accent.copy(alpha = 0.12f))
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)
        ) {
            Text(title, color = TnTheme.colors.onBackground, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Medium)
            Text(text, color = TnTheme.colors.onBackgroundMuted, fontSize = TnType.Body, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
            TextButton(onClick = { scope.launch { settings.markTipSeen(tipId) } }) { Text("Got it", color = TnTheme.colors.accent) }
        }
    }
}
