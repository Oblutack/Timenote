package com.oblutack.timenote.feature_history.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.DayPage
import com.oblutack.timenote.feature_history.domain.MAX_DAY_NOTE
import com.oblutack.timenote.feature_history.domain.MAX_PLAN_TITLE
import com.oblutack.timenote.feature_history.domain.clockText
import com.oblutack.timenote.feature_history.domain.dayNumberLabel
import com.oblutack.timenote.feature_history.domain.daySummary
import com.oblutack.timenote.feature_history.domain.forPicking
import com.oblutack.timenote.feature_history.domain.openItems
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * One day: its sessions and totals, a free note, and the evening review (what is still open, tomorrow's first session, and a
 * mark that the day is done). [startDay] is days since 1970; null opens today.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayScreen(startDay: Int?, onBackClick: () -> Unit, onTimenoteClick: (String) -> Unit) {
    val container = LocalAppContainer.current
    val repository = container.sessionRepository
    val pages = container.dayPageRepository
    val zone = TimeZone.currentSystemDefault()
    val scope = rememberCoroutineScope()
    val todayDay = remember { Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(zone).date.toEpochDays().toInt() }
    var day by rememberSaveable { mutableIntStateOf(startDay ?: todayDay) }

    val sessions by repository.timenotes.collectAsState()
    val folders by repository.folders.collectAsState()
    val page by remember(day) { pages.page(day) }.collectAsState(DayPage(day))
    val nextPage by remember(day) { pages.page(day + 1) }.collectAsState(DayPage(day + 1))
    val date = kotlinx.datetime.LocalDate.fromEpochDays(day)
    val summary = remember(sessions, day) { daySummary(sessions, date, zone) }
    val open = remember(summary) { openItems(summary.sessions) }

    // The note being typed is kept here and written to the phone as it changes, so leaving the page loses nothing
    var note by remember(day) { mutableStateOf("") }
    var noteLoaded by remember(day) { mutableStateOf(false) }
    LaunchedEffect(page.note) { if (!noteLoaded) { note = page.note; noteLoaded = true } }
    var plan by remember(day) { mutableStateOf("") }
    var planLoaded by remember(day) { mutableStateOf(false) }
    LaunchedEffect(nextPage.planTitle) { if (!planLoaded) { plan = nextPage.planTitle.orEmpty(); planLoaded = true } }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = TnTheme.colors.surfaceRaised, unfocusedContainerColor = TnTheme.colors.surfaceRaised,
        focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
    )

    Column(modifier = Modifier.fillMaxSize().background(TnTheme.colors.background)) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary) }
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (day == todayDay) "Today" else dayNumberLabel(day), color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { day -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day", tint = TextSecondary) }
            IconButton(onClick = { if (day < todayDay) day += 1 }, enabled = day < todayDay) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day", tint = if (day < todayDay) TextSecondary else TextSecondary.copy(alpha = 0.3f))
            }
        }

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            // Totals
            Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) {
                if (day != todayDay) Text(dayNumberLabel(day), color = TextSecondary, fontSize = TnType.Caption)
                Text(
                    if (summary.sessions.isEmpty()) "No sessions" else humanDuration(summary.workSeconds),
                    color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold
                )
                if (summary.sessions.isNotEmpty()) {
                    Text(
                        "${summary.sessions.size} ${if (summary.sessions.size == 1) "session" else "sessions"} \u00B7 breaks ${humanDuration(summary.breakSeconds)}",
                        color = TextSecondary, fontSize = TnType.Body
                    )
                }
                page.shutdownAt?.let {
                    val t = Instant.fromEpochMilliseconds(it).toLocalDateTime(zone)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Day finished at ${clockText(t.hour * 60 + t.minute)}", color = TnTheme.colors.accent, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
                }
            }

            if (summary.sessions.isNotEmpty()) {
                DayLabel("SESSIONS")
                summary.sessions.forEach { s ->
                    val end = Instant.fromEpochMilliseconds(s.createdAt).toLocalDateTime(zone)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(TnShape.Medium).background(SurfaceDark)
                            .clickable(role = Role.Button) { onTimenoteClick(s.id) }.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(s.title.ifBlank { "Untitled Session" }, color = TextPrimary, fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${humanDuration(s.activeSeconds)} \u00B7 until ${clockText(end.hour * 60 + end.minute)}", color = TextSecondary, fontSize = TnType.Caption, maxLines = 1)
                    }
                }
            }

            DayLabel("NOTE FOR THE DAY")
            OutlinedTextField(
                value = note,
                onValueChange = { v -> note = v.take(MAX_DAY_NOTE); scope.launch { pages.saveNote(day, note) } },
                placeholder = { Text("What happened, what you learned, how it felt...", color = TextSecondary) },
                minLines = 3, maxLines = 10, shape = TnShape.Medium, colors = colors,
                modifier = Modifier.fillMaxWidth()
            )

            DayLabel("STILL OPEN")
            if (open.isEmpty()) {
                Text(if (summary.sessions.isEmpty()) "Nothing recorded this day." else "Nothing is left open.", color = TextSecondary, fontSize = TnType.Body)
            } else {
                open.forEach { item ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(TnShape.Medium).background(SurfaceDark)
                            .clickable(role = Role.Button) { onTimenoteClick(item.sessionId) }.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(item.text, color = TextPrimary, fontSize = TnType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(item.sessionTitle, color = TextSecondary, fontSize = TnType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            DayLabel("TOMORROW'S FIRST SESSION")
            OutlinedTextField(
                value = plan,
                onValueChange = { v -> plan = v.take(MAX_PLAN_TITLE); scope.launch { pages.savePlan(day + 1, plan, nextPage.planFolderId) } },
                placeholder = { Text("e.g. Chapter 3 draft", color = TextSecondary) },
                singleLine = true, shape = TnShape.Medium, colors = colors,
                modifier = Modifier.fillMaxWidth()
            )
            val pickable = folders.forPicking(nextPage.planFolderId).take(8)
            if (plan.isNotBlank() && pickable.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pickable.forEach { f ->
                        val chosen = nextPage.planFolderId == f.id
                        Text(
                            f.name, maxLines = 1, fontSize = TnType.Caption, fontWeight = FontWeight.Medium,
                            color = if (chosen) TnTheme.colors.onAccent else TextPrimary,
                            modifier = Modifier.clip(TnShape.Pill)
                                .background(if (chosen) TnTheme.colors.accent else SurfaceDark)
                                .clickable(role = Role.Button) { scope.launch { pages.savePlan(day + 1, plan, if (chosen) null else f.id) } }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("It appears as \"Next up\" on the Timer tomorrow.", color = TextSecondary, fontSize = TnType.Caption)

            Spacer(modifier = Modifier.height(24.dp))
            if (page.shutdownAt == null) {
                Button(
                    onClick = { scope.launch { pages.markShutdown(day, getCurrentTimeMillis()) } },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
                ) { Text("Finish the day") }
            } else {
                TextButton(onClick = { scope.launch { pages.markShutdown(day, null) } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Reopen the day", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun DayLabel(text: String) {
    Spacer(modifier = Modifier.height(20.dp))
    Text(text, color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
    Spacer(modifier = Modifier.height(8.dp))
}
