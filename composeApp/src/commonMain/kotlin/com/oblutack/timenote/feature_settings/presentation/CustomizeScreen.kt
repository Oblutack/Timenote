package com.oblutack.timenote.feature_settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.ShownGroup
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/** Settings > Customize: a switch for each part of Insights, History, the timer and the session details. */
@Composable
fun CustomizeScreen(onBackClick: () -> Unit) {
    val settings = LocalAppContainer.current.settingsRepository
    val scope = rememberCoroutineScope()
    val hidden by settings.hiddenItemsFlow.collectAsState(emptySet())

    Column(modifier = Modifier.fillMaxSize().background(TnTheme.colors.background).verticalScroll(rememberScrollState()).padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary) }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Customize", color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
        }
        Text("Choose what each screen shows. Hiding something only hides it; your sessions and notes stay as they are.", color = TextSecondary, fontSize = TnType.Body)
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = { scope.launch { settings.showAllItems() } }, enabled = hidden.isNotEmpty()) {
            Text("Show everything again", color = if (hidden.isNotEmpty()) DefaultAccentColor else TextSecondary)
        }

        ShownGroup.entries.forEach { group ->
            Spacer(modifier = Modifier.height(24.dp))
            Text(group.title.uppercase(), color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(horizontal = 16.dp, vertical = 4.dp)) {
                ShownItem.entries.filter { it.group == group }.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(item.label, color = TextPrimary, fontSize = TnType.Body)
                            item.hint?.let { Text(it, color = TextSecondary, fontSize = TnType.Caption) }
                        }
                        Switch(
                            checked = item !in hidden,
                            onCheckedChange = { shown -> scope.launch { settings.setItemShown(item, shown) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
