package com.oblutack.timenote.feature_insights.presentation
import com.oblutack.timenote.ui.components.SymbolText
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.launch
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.core.shown

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.oblutack.timenote.feature_insights.domain.CalendarFilter
import com.oblutack.timenote.feature_insights.domain.HeatmapColorMode
import kotlinx.datetime.LocalDate
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.core.StreakRules
import com.oblutack.timenote.core.streaksWithRules
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_insights.domain.ShareRow
import com.oblutack.timenote.feature_insights.domain.StarredMoment
import com.oblutack.timenote.feature_insights.domain.WeeklyReview
import com.oblutack.timenote.feature_insights.domain.comparedToBefore
import com.oblutack.timenote.feature_insights.domain.hourRange
import com.oblutack.timenote.feature_insights.domain.sessionDay
import com.oblutack.timenote.feature_insights.domain.weekLabel
import com.oblutack.timenote.feature_insights.domain.weekStartOf
import com.oblutack.timenote.feature_insights.domain.weeklyReview
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

private const val SWIPE_DISTANCE = 120f
private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

/** Everything that looks back, starting with the weekly review: swipe or use the arrows to go to earlier weeks. */
@Composable
fun InsightsScreen(onBackClick: () -> Unit, onTimenoteClick: (String) -> Unit) {
    val repository = LocalAppContainer.current.sessionRepository
    val sessions by repository.timenotes.collectAsState()
    val folders by repository.folders.collectAsState()
    val tags by repository.tags.collectAsState()
    val goalRepository = LocalAppContainer.current.goalRepository
    val goals by goalRepository.goals.collectAsState(emptyList())
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val zone = TimeZone.currentSystemDefault()
    val today = com.oblutack.timenote.ui.components.rememberToday()
    val thisWeek = weekStartOf(today)
    var weeksBack by rememberSaveable { mutableIntStateOf(0) }
    // 0 week review, 1 year, 2 month, 3 trends; the month shown (as year * 12 + month - 1), the picked day (epoch day) and the filter
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var monthIndex by rememberSaveable { mutableIntStateOf(today.year * 12 + today.monthNumber - 1) }
    var pickedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var filterFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var filterTag by rememberSaveable { mutableStateOf<String?>(null) }
    // what colours the days of the Year and Month heatmaps
    var colorMode by rememberSaveable { mutableStateOf(HeatmapColorMode.TIME.name) }
    val weekStart = thisWeek.minus(DatePeriod(days = 7 * weeksBack))

    val review = remember(sessions, folders, weekStart) { weeklyReview(sessions, folders, weekStart, zone) }
    val oldestWeek = remember(sessions) {
        sessions.filter { !it.isDeleted }.minOfOrNull { sessionDay(it, zone) }?.let { weekStartOf(it) }
    }
    val canGoEarlier = oldestWeek != null && oldestWeek < weekStart
    val rules by LocalAppContainer.current.settingsRepository.streakRulesFlow.collectAsState(StreakRules())
    val streaks = remember(sessions, rules) {
        val perDay = sessions.filter { !it.isDeleted }.groupBy { sessionDay(it, zone) }.mapValues { (_, list) -> list.sumOf { it.activeSeconds } }
        streaksWithRules(perDay, rules, today)
    }

    Column(modifier = Modifier.fillMaxSize().background(TnTheme.colors.background)) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Insights", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
        }

        Row(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(TnShape.Pill).background(SurfaceDark).padding(4.dp)
        ) {
            listOf("Week", "Year", "Month", "Trends").forEachIndexed { index, label ->
                val selected = tab == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(TnShape.Pill)
                        .background(if (selected) TnTheme.colors.surfaceRaised else Color.Transparent)
                        .clickable(role = Role.Button) { tab = index }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (selected) TextPrimary else TextSecondary, fontSize = TnType.Body, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (tab == 3) {
            Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                TrendsContent(sessions, folders, today, zone, rules, onTimenoteClick)
                Spacer(modifier = Modifier.height(32.dp))
            }
            return@Column
        }

        if (tab != 0) {
            Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                CalendarContent(
                    sessions = sessions,
                    folders = folders,
                    today = today,
                    zone = zone,
                    yearView = tab == 1,
                    monthYear = monthIndex.floorDiv(12),
                    monthNumber = monthIndex.mod(12) + 1,
                    onMonthChange = { y, m -> monthIndex = y * 12 + m - 1 },
                    onOpenMonth = { y, m -> monthIndex = y * 12 + m - 1; tab = 2 },
                    selectedDay = pickedDay?.let { LocalDate.fromEpochDays(it.toInt()) },
                    onSelectDay = { pickedDay = it?.toEpochDays()?.toLong() },
                    filter = CalendarFilter(filterFolder, filterTag),
                    onFilterChange = { filterFolder = it.folderId; filterTag = it.tagId },
                    goals = goals,
                    colorMode = HeatmapColorMode.entries.firstOrNull { it.name == colorMode } ?: HeatmapColorMode.TIME,
                    onColorModeChange = { colorMode = it.name },
                    onTimenoteClick = onTimenoteClick
                )
                Spacer(modifier = Modifier.height(32.dp))
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(weeksBack, canGoEarlier) {
                    var travelled = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { travelled = 0f },
                        onDragEnd = {
                            if (travelled > SWIPE_DISTANCE && canGoEarlier) weeksBack++
                            else if (travelled < -SWIPE_DISTANCE && weeksBack > 0) weeksBack--
                        },
                        onDragCancel = {},
                        onHorizontalDrag = { _, delta -> travelled += delta }
                    )
                }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            WeekHeader(
                title = weekLabel(weekStart, thisWeek),
                canGoEarlier = canGoEarlier,
                canGoLater = weeksBack > 0,
                onEarlier = { weeksBack++ },
                onLater = { weeksBack-- }
            )
            Spacer(modifier = Modifier.height(12.dp))
            // goals are about today and this week, so they are not shown over an earlier week
            if (weeksBack == 0 && shown(ShownItem.InsightsGoals)) {
                GoalsCard(
                    goals = goals, sessions = sessions, folders = folders, tags = tags, today = today, zone = zone,
                    onSave = { goal -> scope.launch { goalRepository.save(goal) } },
                    onDelete = { id -> scope.launch { goalRepository.delete(id) } }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            if (review.isEmpty) {
                EmptyWeek()
            } else {
                if (shown(ShownItem.InsightsTotals)) {
                    TotalsCard(review)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (review.byFolder.isNotEmpty() && shown(ShownItem.InsightsByFolder)) {
                    SharesCard("By folder", review.byFolder)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (review.byTag.isNotEmpty() && shown(ShownItem.InsightsByTag)) {
                    SharesCard("By tag", review.byTag)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (shown(ShownItem.InsightsHours)) {
                    HoursCard(review)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (shown(ShownItem.InsightsHighlights)) HighlightsCard(review, streaks, onTimenoteClick)
                if (review.starred.isNotEmpty() && shown(ShownItem.InsightsStarred)) {
                    Spacer(modifier = Modifier.height(12.dp))
                    StarredCard("Key moments", review.starred, onTimenoteClick)
                }
                if (review.markedNotes.isNotEmpty() && shown(ShownItem.InsightsMarked)) {
                    Spacer(modifier = Modifier.height(12.dp))
                    MarkedNotesCard(review, onTimenoteClick)
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun WeekHeader(title: String, canGoEarlier: Boolean, canGoLater: Boolean, onEarlier: () -> Unit, onLater: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = onEarlier, enabled = canGoEarlier) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Earlier week",
                tint = if (canGoEarlier) TextPrimary else TextSecondary.copy(alpha = 0.3f)
            )
        }
        Text(title, color = TextPrimary, fontSize = TnType.Subtitle, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = onLater, enabled = canGoLater) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Later week",
                tint = if (canGoLater) TextPrimary else TextSecondary.copy(alpha = 0.3f)
            )
        }
    }
}

@Composable
private fun EmptyWeek() {
    Card {
        Text("No sessions this week.", color = TextPrimary, fontSize = TnType.BodyLarge)
        Spacer(modifier = Modifier.height(4.dp))
        Text("Swipe to look at another week.", color = TextSecondary, fontSize = TnType.Body)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) { content() }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    Spacer(modifier = Modifier.height(12.dp))
}

@Composable
private fun TotalsCard(review: WeeklyReview) {
    Card {
        SectionLabel("Time worked")
        Text(humanDuration(review.activeSeconds), color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold, fontFamily = TnTheme.mono)
        comparedToBefore(review.activeSeconds, review.previousActiveSeconds)?.let {
            Spacer(modifier = Modifier.height(2.dp))
            Text(it, color = TextSecondary, fontSize = TnType.Body)
        }
        Spacer(modifier = Modifier.height(8.dp))
        val sessionsText = if (review.sessionCount == 1) "1 session" else "${review.sessionCount} sessions"
        val daysText = if (review.daysWorked == 1) "1 day" else "${review.daysWorked} days"
        val focus = review.focusPercent?.let { " · $it% of the time was work, the rest breaks" } ?: ""
        Text("$sessionsText on $daysText$focus", color = TextSecondary, fontSize = TnType.Body)
        Spacer(modifier = Modifier.height(16.dp))
        val maxDay = (review.perDay.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(modifier = Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            review.perDay.forEachIndexed { index, seconds ->
                Column(modifier = Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    val fraction = seconds.toFloat() / maxDay
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((64 * fraction).coerceAtLeast(if (seconds > 0) 4f else 2f).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (seconds > 0) DefaultAccentColor else TnTheme.colors.surfaceRaised)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(DAY_LETTERS[index], color = TextSecondary, fontSize = TnType.Micro)
                }
            }
        }
    }
}

@Composable
private fun SharesCard(title: String, rows: List<ShareRow>) {
    val maxSeconds = (rows.maxOfOrNull { it.seconds } ?: 0).coerceAtLeast(1)
    Card {
        SectionLabel(title)
        rows.take(6).forEachIndexed { index, row ->
            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
            val color = row.color ?: TnTheme.colors.untagged
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                Spacer(modifier = Modifier.width(8.dp))
                Text(row.label, color = TextPrimary, fontSize = TnType.Body, modifier = Modifier.weight(1f), maxLines = 1)
                Text(humanDuration(row.seconds), color = TextSecondary, fontSize = TnType.Body, fontFamily = TnTheme.mono)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(TnTheme.colors.surfaceRaised)) {
                Box(modifier = Modifier.fillMaxWidth(row.seconds.toFloat() / maxSeconds).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(color))
            }
        }
    }
}

@Composable
private fun HoursCard(review: WeeklyReview) {
    Card {
        SectionLabel("Best hours")
        val maxHour = (review.perHour.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(modifier = Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            review.perHour.forEach { seconds ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((64 * seconds.toFloat() / maxHour).coerceAtLeast(2f).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (seconds > 0) DefaultAccentColor else TnTheme.colors.surfaceRaised)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", "6", "12", "18", "24").forEach { Text(it, color = TextSecondary, fontSize = TnType.Micro) }
        }
        review.busiestHour?.let {
            Spacer(modifier = Modifier.height(12.dp))
            Text("You worked most between ${hourRange(it)}.", color = TextSecondary, fontSize = TnType.Body)
        }
    }
}

@Composable
private fun HighlightsCard(review: WeeklyReview, streaks: Pair<Int, Int>, onTimenoteClick: (String) -> Unit) {
    Card {
        SectionLabel("Highlights")
        review.longest?.let { longest ->
            Row(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onTimenoteClick(longest.id) }, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Longest session", color = TextSecondary, fontSize = TnType.Caption)
                    Text(longest.title, color = TextPrimary, fontSize = TnType.Body, maxLines = 1)
                }
                Text(humanDuration(longest.seconds), color = TextPrimary, fontSize = TnType.Body, fontFamily = TnTheme.mono)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Streak", color = TextSecondary, fontSize = TnType.Body, modifier = Modifier.weight(1f))
            Text("${streaks.first} ${if (streaks.first == 1) "day" else "days"} · best ${streaks.second}", color = TextPrimary, fontSize = TnType.Body)
        }
        if (review.rated > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Rated 4 or 5", color = TextSecondary, fontSize = TnType.Body, modifier = Modifier.weight(1f))
                Text("${review.highlyRated} of ${review.rated} rated", color = TextPrimary, fontSize = TnType.Body)
            }
        }
    }
}

@Composable
internal fun StarredCard(title: String, moments: List<StarredMoment>, onTimenoteClick: (String) -> Unit) {
    Card {
        SectionLabel(title)
        moments.forEachIndexed { index, moment ->
            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onTimenoteClick(moment.sessionId) }) {
                SymbolText("\u2605 ${moment.sessionTitle} \u00B7 ${moment.timestamp}", color = TextSecondary, fontSize = TnType.Caption, maxLines = 1)
                Text(moment.text, color = TextPrimary, fontSize = TnType.Body, maxLines = 3)
            }
        }
    }
}

@Composable
private fun MarkedNotesCard(review: WeeklyReview, onTimenoteClick: (String) -> Unit) {
    Card {
        SectionLabel("Ideas and blockers")
        review.markedNotes.forEachIndexed { index, note ->
            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onTimenoteClick(note.sessionId) }) {
                Text("${note.label.displayName} · ${note.sessionTitle}", color = TextSecondary, fontSize = TnType.Caption, maxLines = 1)
                Text(note.text, color = TextPrimary, fontSize = TnType.Body, maxLines = 3)
            }
        }
    }
}
