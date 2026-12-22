package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.PlatformThemeHost
import com.oblutack.timenote.di.AppContainer
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.forPicking
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.PlatformTheme
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.delay

/**
 * The card shown when a Project widget is placed: the folders to pick from, in the app's look. Archived folders are left out. A phone
 * that has just started the app has not read its folders yet, so "No folders yet" is only said after a short wait.
 */
@Composable
fun WidgetFolderPickerScreen(container: AppContainer, platformTheme: PlatformTheme, onPick: (ProjectFolder) -> Unit, onCancel: () -> Unit) {
    PlatformThemeHost(container, platformTheme) {
        val all by container.sessionRepository.folders.collectAsState()
        var waited by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(1_500L); waited = true }
        val folders = all.filter { !it.isDeleted }.forPicking().sortedBy { it.name.lowercase() }
        if (folders.isNotEmpty()) WidgetFolderPickerCard(folders, onPick, onCancel)
        else if (waited) WidgetNoFoldersCard(onCancel)
        else Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
    }
}

/** A card centred over a dimmed screen; a tap outside it closes it, like a dialog. */
@Composable
private fun WidgetCardFrame(onCancel: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel)
            .statusBarsPadding().padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(SurfaceDark, TnShape.Card)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(20.dp)
        ) { content() }
    }
}

@Composable
fun WidgetFolderPickerCard(folders: List<ProjectFolder>, onPick: (ProjectFolder) -> Unit, onCancel: () -> Unit) {
    WidgetCardFrame(onCancel) {
        Text("Which folder?", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text("The widget shows this folder's time in total and this week.", color = TextSecondary, fontSize = TnType.Caption)
        Spacer(modifier = Modifier.height(14.dp))
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            folders.forEach { folder ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(TnShape.Medium).background(BackgroundDark)
                        .clickable(role = Role.Button) { onPick(folder) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(folder.color))
                    Spacer(modifier = Modifier.padding(start = 12.dp))
                    Text(folder.name, color = TextPrimary, fontSize = TnType.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancel", color = TextSecondary) }
        }
    }
}

@Composable
fun WidgetNoFoldersCard(onClose: () -> Unit) {
    WidgetCardFrame(onClose) {
        Text("No folders yet", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Make a folder in the app first (History, Folders), then add this widget again. Archived folders are not offered.",
            color = TextSecondary, fontSize = TnType.Caption
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("OK") }
        }
    }
}
