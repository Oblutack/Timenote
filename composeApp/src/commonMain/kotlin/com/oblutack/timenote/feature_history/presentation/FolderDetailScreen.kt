package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Folder
import com.oblutack.timenote.ui.components.EmptyState
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.projectStats
import com.oblutack.timenote.getCurrentTimeMillis
import androidx.compose.ui.unit.Dp
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Composable
fun FolderDetailScreen(
    folderId: String,
    onBackClick: () -> Unit,
    onTimenoteClick: (String) -> Unit,
    onStartSessionClick: () -> Unit
) {
    val sessionRepository = LocalAppContainer.current.sessionRepository
    val allTimenotes by sessionRepository.timenotes.collectAsState()
    val folderTimenotes = allTimenotes.filter { it.folderId == folderId }
    val unassignedTimenotes = allTimenotes.filter { it.folderId == null }
    val allFolders by sessionRepository.folders.collectAsState()
    val folder = allFolders.find { it.id == folderId }

    var isAddSessionDialogOpen by remember { mutableStateOf(false) }
    var isProjectSheetOpen by remember { mutableStateOf(false) }

    val zone = TimeZone.currentSystemDefault()
    val today = Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(zone).date
    val stats = remember(folder, allTimenotes, today) { folder?.let { projectStats(it, allTimenotes, today, zone) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(top = 16.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextSecondary
                )
            }
            Text(
                text = "Folder Details",
                color = TextSecondary,
                fontSize = TnType.BodyLarge
            )
        }

        if (folder != null) {
            // Header
            val headerContent: @Composable (Dp) -> Unit = { horizontal -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontal, vertical = 16.dp)
            ) {
                Text(
                    text = folder.name,
                    color = folder.color,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                val folderDescription = folder.description
                if (!folderDescription.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = folderDescription,
                        color = TextSecondary,
                        fontSize = TnType.Body,
                        lineHeight = 20.sp
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onStartSessionClick,
                        shape = TnShape.Large,
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Start Session",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Session")
                    }

                    OutlinedButton(
                        onClick = { isAddSessionDialogOpen = true },
                        shape = TnShape.Large,
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Text("+ Add Sessions")
                    }
                }
                if (stats != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    ProjectHeader(folder, stats, today, zone) { isProjectSheetOpen = true }
                }
            } }

            // List or Empty State
            if (folderTimenotes.isEmpty()) {
                headerContent(24.dp)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Default.Folder,
                        title = "Nothing in this folder yet",
                        hint = "Sessions you start here, or add from the list, appear in it.",
                        actionLabel = "Start a session",
                        onAction = onStartSessionClick
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        // --- THE FIX: Fading Edges ---
                        .graphicsLayer { alpha = 0.99f }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.05f to Color.Black,
                                    0.95f to Color.Black,
                                    1f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    // -----------------------------
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "project-header") { headerContent(0.dp) }
                    items(folderTimenotes, key = { it.id }) { session ->
                        SessionCard(
                            session = session,
                            allSessions = allTimenotes,
                            onClick = { onTimenoteClick(session.id) }
                        )
                    }
                }
            }
        } else {
            // Handle folder not found gracefully if it was deleted
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Folder not found.",
                    color = TextSecondary,
                    fontSize = TnType.BodyLarge
                )
            }
        }
    }

    if (isProjectSheetOpen && folder != null) {
        ProjectSettingsSheet(
            folder = folder,
            today = today,
            onSave = { budget, deadline ->
                sessionRepository.saveFolder(folder.copy(budgetHours = budget, deadlineDay = deadline))
                isProjectSheetOpen = false
            },
            onToggleArchived = {
                sessionRepository.saveFolder(folder.copy(isArchived = !folder.isArchived))
                isProjectSheetOpen = false
            },
            onDismiss = { isProjectSheetOpen = false }
        )
    }

    if (isAddSessionDialogOpen && folder != null) {
        Dialog(onDismissRequest = { isAddSessionDialogOpen = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, TnShape.Card)
                    .padding(24.dp)
            ) {
                Text(
                    text = "Select Sessions",
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (unassignedTimenotes.isEmpty()) {
                    Text(
                        text = "No unassigned sessions available.",
                        color = TextSecondary,
                        fontSize = TnType.BodyLarge
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp) // <--- Spacing between items
                    ) {
                        items(unassignedTimenotes, key = { it.id }) { session ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(TnShape.Medium)
                                    // Premium ghost border
                                    .border(1.dp, TextSecondary.copy(alpha = 0.3f), TnShape.Medium)
                                    .clickable(role = Role.Button) {
                                        sessionRepository.assignFolderToTimenote(session.id, folder.id)
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        color = TextPrimary,
                                        fontSize = TnType.BodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = session.duration,
                                        color = TextSecondary,
                                        fontFamily = TnTheme.mono,
                                        fontSize = TnType.Body
                                    )
                                }

                                // Sleek "+" icon using the Folder's custom color!
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(folder.color.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add",
                                        tint = folder.color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { isAddSessionDialogOpen = false }) {
                        Text("Close", color = TextSecondary)
                    }
                }
            }
        }
    }
}
