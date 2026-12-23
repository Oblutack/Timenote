package com.oblutack.timenote.feature_insights.presentation

import androidx.compose.ui.text.style.TextOverflow
import com.oblutack.timenote.core.clockText
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.core.dayDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.oblutack.timenote.ui.components.TnDropdownMenu
import com.oblutack.timenote.ui.components.TnMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.CalendarFilter
import com.oblutack.timenote.feature_insights.domain.DayPaint
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.HeatmapColorMode
import com.oblutack.timenote.feature_insights.domain.dailyGoalResults
import com.oblutack.timenote.feature_insights.domain.dayColorParts
import com.oblutack.timenote.feature_insights.domain.dayFolderColorParts
import com.oblutack.timenote.feature_insights.domain.dayPaint
import com.oblutack.timenote.feature_insights.domain.dayTotals
import com.oblutack.timenote.feature_insights.domain.intensityLimits
import com.oblutack.timenote.feature_insights.domain.matching
import com.oblutack.timenote.feature_insights.domain.monthGrid
import com.oblutack.timenote.feature_insights.domain.monthName
import com.oblutack.timenote.feature_insights.domain.monthSummary
import com.oblutack.timenote.feature_insights.domain.sessionsOnDay
import com.oblutack.timenote.feature_insights.domain.shiftMonth
import com.oblutack.timenote.feature_insights.domain.shortHours
import com.oblutack.timenote.feature_insights.domain.wholeHours
import com.oblutack.timenote.feature_insights.domain.weekColumns
import com.oblutack.timenote.feature_insights.domain.sessionDay
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

private val CELL = 18.dp
private val GAP = 4.dp
private val LEVEL_ALPHA = listOf(0.28f, 0.5f, 0.75f, 1f)

@Composable
private fun dayColor(level: Int) = paintColor(DayPaint(level))

/** The colour of a painted day: the empty colour, the accent, the colour of what took most of the day, or the neutral grey. */
@Composable
private fun paintColor(paint: DayPaint, strength: Float = 1f): Color = when {
    paint.level == 0 -> TnTheme.colors.surfaceRaised
    paint.neutral -> TnTheme.colors.untagged.copy(alpha = LEVEL_ALPHA[paint.level - 1] * strength)
    paint.hue != null -> paint.hue.copy(alpha = LEVEL_ALPHA[paint.level - 1] * strength)
    else -> DefaultAccentColor.copy(alpha = LEVEL_ALPHA[paint.level - 1] * strength)
}

/** The Year and Month views of Insights: one filter and one picked day are shared by both. */
@Composable
fun CalendarContent(
    sessions: List<Timenote>,
    folders: List<ProjectFolder>,
    today: LocalDate,
    zone: TimeZone,
    yearView: Boolean,
    monthYear: Int,
    monthNumber: Int,
    onMonthChange: (Int, Int) -> Unit,
    onOpenMonth: (Int, Int) -> Unit,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate?) -> Unit,
    filter: CalendarFilter,
    onFilterChange: (CalendarFilter) -> Unit,
    goals: List<Goal>,
    colorMode: HeatmapColorMode,
    onColorModeChange: (HeatmapColorMode) -> Unit,
    onTimenoteClick: (String) -> Unit
) {
    val filtered = remember(sessions, filter) { sessions.matching(filter) }
    val totals = remember(filtered, zone) { dayTotals(filtered, zone) }
    val tagParts = remember(filtered, zone) { dayColorParts(filtered, zone) }
    val folderParts = remember(filtered, folders, zone) { dayFolderColorParts(filtered, folders, zone) }
    val limits = remember(totals) { intensityLimits(totals.values) }
    val hasDailyGoal = remember(goals) { goals.any { it.period == com.oblutack.timenote.feature_insights.domain.GoalPeriod.DAILY } }
    val goalResults = remember(colorMode, goals, sessions, totals, zone) {
        if (colorMode == HeatmapColorMode.GOAL) dailyGoalResults(goals, sessions, totals.keys, zone) else emptyMap()
    }
    // the small bar in a month cell follows the mode too: folders by folder colour, otherwise tags
    val parts = if (colorMode == HeatmapColorMode.FOLDER) folderParts else tagParts
    val paints = remember(colorMode, totals, limits, parts, goalResults) {
        totals.mapValues { (day, seconds) -> dayPaint(colorMode, seconds, limits, parts[day].orEmpty(), if (goalResults.isEmpty()) null else goalResults[day]) }
    }

    FilterRow(sessions, folders, filter, onFilterChange, colorMode, onColorModeChange)
    Spacer(modifier = Modifier.height(12.dp))
    if (yearView) {
        val oldest = remember(sessions) { sessions.filter { !it.isDeleted }.minOfOrNull { sessionDay(it, zone) } }
        YearGrid(totals, paints, colorMode, hasDailyGoal, today, oldest, selectedDay, onSelectDay, onOpenMonth)
    } else {
        MonthGrid(totals, parts, paints, colorMode, hasDailyGoal, today, monthYear, monthNumber, onMonthChange, selectedDay, onSelectDay)
    }
    Spacer(modifier = Modifier.height(12.dp))
    DayDetails(filtered, selectedDay, zone, onTimenoteClick)
}

@Composable
private fun FilterRow(
    sessions: List<Timenote>, folders: List<ProjectFolder>, filter: CalendarFilter, onChange: (CalendarFilter) -> Unit,
    colorMode: HeatmapColorMode, onColorModeChange: (HeatmapColorMode) -> Unit
) {
    val tags = remember(sessions) { sessions.filter { !it.isDeleted }.flatMap { it.tags }.distinctBy { it.id }.sortedBy { it.name.lowercase() } }
    val liveFolders = remember(folders) { folders.filter { !it.isDeleted }.sortedBy { it.name.lowercase() } }
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            label = liveFolders.firstOrNull { it.id == filter.folderId }?.name ?: "All folders",
            active = filter.folderId != null,
            options = listOf<Pair<String?, String>>(null to "All folders") + liveFolders.map { it.id to it.name },
            onPick = { onChange(filter.copy(folderId = it)) }
        )
        FilterChip(
            label = tags.firstOrNull { it.id == filter.tagId }?.name ?: "All tags",
            active = filter.tagId != null,
            options = listOf<Pair<String?, String>>(null to "All tags") + tags.map { it.id to it.name },
            onPick = { onChange(filter.copy(tagId = it)) }
        )
        FilterChip(
            label = colorMode.label,
            active = colorMode != HeatmapColorMode.TIME,
            options = HeatmapColorMode.entries.map { it.name to it.label },
            onPick = { id -> onColorModeChange(HeatmapColorMode.entries.firstOrNull { it.name == id } ?: HeatmapColorMode.TIME) }
        )
    }
}

@Composable
private fun FilterChip(label: String, active: Boolean, options: List<Pair<String?, String>>, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(TnShape.Pill)
                .background(SurfaceDark)
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = if (active) DefaultAccentColor else TextPrimary, fontSize = TnType.Body, maxLines = 1)
            Icon(Icons.Default.ExpandMore, contentDescription = null, tint = TextSecondary, modifier = Modifier.padding(start = 4.dp).size(16.dp))
        }
        TnDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, name) ->
                TnMenuItem(name, onClick = { open = false; onPick(id) })
            }
        }
    }
}

@Composable
private fun YearGrid(
    totals: Map<LocalDate, Int>,
    paints: Map<LocalDate, DayPaint>,
    colorMode: HeatmapColorMode,
    hasDailyGoal: Boolean,
    today: LocalDate,
    oldest: LocalDate?,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate?) -> Unit,
    onOpenMonth: (Int, Int) -> Unit
) {
    val firstDay = remember(oldest, today) {
        val yearAgo = today.minus(DatePeriod(days = 7 * 52))
        if (oldest != null && oldest < yearAgo) oldest else yearAgo
    }
    val weeks = remember(firstDay, today) { weekColumns(firstDay, today) }
    val monthTotals = remember(totals) {
        val map = mutableMapOf<Pair<Int, Int>, Int>()
        totals.forEach { (d, s) -> map.merge(d.year to d.monthNumber, s, Int::plus) }
        map
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = weeks.size)

    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(12.dp)) {
        Row {
            Column(modifier = Modifier.padding(top = 34.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
                listOf("M", "", "W", "", "F", "", "").forEach {
                    Text(it, color = TextSecondary.copy(alpha = 0.6f), fontSize = TnType.Micro, modifier = Modifier.height(CELL))
                }
            }
            LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(GAP), state = listState, contentPadding = PaddingValues(end = 4.dp)) {
                items(weeks.size) { index ->
                    val week = weeks[index]
                    val label = week.firstOrNull { it.dayOfMonth == 1 } ?: week.first().takeIf { index == 0 }
                    val weekTotal = week.sumOf { totals[it] ?: 0 }
                    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                        Box(modifier = Modifier.width(CELL).height(30.dp)) {
                            if (label != null) {
                                Text(
                                    monthName(label.monthNumber).take(3) + (monthTotals[label.year to label.monthNumber]?.takeIf { it > 0 }?.let { "\n" + shortHours(it) } ?: ""),
                                    color = TextPrimary, fontSize = TnType.Micro, fontWeight = FontWeight.Medium, softWrap = false, maxLines = 2, lineHeight = 12.sp,
                                    modifier = Modifier
                                        .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                        .clickable(role = Role.Button) { onOpenMonth(label.year, label.monthNumber) }
                                )
                            }
                        }
                        week.forEach { day ->
                            if (day > today) {
                                Box(modifier = Modifier.size(CELL))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(CELL)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(paintColor(paints[day] ?: DayPaint.None))
                                        .then(if (day == selectedDay) Modifier.border(1.dp, TnTheme.colors.onBackground, RoundedCornerShape(4.dp)) else Modifier)
                                        .semantics { contentDescription = dayDescription(day, totals[day] ?: 0); this.selected = day == selectedDay }
                                        .clickable(role = Role.Button) { onSelectDay(if (day == selectedDay) null else day) }
                                )
                            }
                        }
                        Box(modifier = Modifier.width(CELL).height(14.dp)) {
                            if (weekTotal > 0) {
                                Text(
                                    wholeHours(weekTotal), color = TextSecondary, fontSize = TnType.Micro, softWrap = false, lineHeight = 12.sp,
                                    modifier = Modifier.wrapContentSize(align = Alignment.TopCenter, unbounded = true)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Legend(colorMode, hasDailyGoal)
    }
}

@Composable
private fun Legend(mode: HeatmapColorMode, hasDailyGoal: Boolean) {
    val goalMode = mode == HeatmapColorMode.GOAL && hasDailyGoal
    val colourMode = mode == HeatmapColorMode.TAG || mode == HeatmapColorMode.FOLDER
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (goalMode) {
                Text("No work", color = TextSecondary, fontSize = TnType.Micro)
                listOf(0, 2, 4).forEach {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(dayColor(it)))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(if (it == 0) "" else if (it == 2) "Part of the goal" else "Goal met", color = TextSecondary, fontSize = TnType.Micro)
                }
            } else {
                Text("Less", color = TextSecondary, fontSize = TnType.Micro)
                (0..4).forEach {
                    Spacer(modifier = Modifier.width(4.dp))
                    // by tag or folder the colour says what, so the ramp only shows how long: neutral grey
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(paintColor(DayPaint(it, neutral = colourMode))))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("More", color = TextSecondary, fontSize = TnType.Micro)
            }
        }
        val note = when {
            colourMode -> "The colour is the " + (if (mode == HeatmapColorMode.TAG) "tag" else "folder") + " with the most time that day; the shade is how long."
            mode == HeatmapColorMode.GOAL && !hasDailyGoal -> "Add a daily goal (Week tab, Goals) to colour days by goal. Showing time for now."
            else -> null
        }
        if (note != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(note, color = TextSecondary, fontSize = TnType.Micro, lineHeight = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

@Composable
private fun MonthGrid(
    totals: Map<LocalDate, Int>,
    parts: Map<LocalDate, List<com.oblutack.timenote.feature_insights.domain.ColorPart>>,
    paints: Map<LocalDate, DayPaint>,
    colorMode: HeatmapColorMode,
    hasDailyGoal: Boolean,
    today: LocalDate,
    year: Int,
    month: Int,
    onMonthChange: (Int, Int) -> Unit,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate?) -> Unit
) {
    val rows = remember(year, month) { monthGrid(year, month) }
    val summary = remember(totals, year, month, today) { monthSummary(totals, year, month, today) }
    val isCurrent = year == today.year && month == today.monthNumber
    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { shiftMonth(year, month, -1).let { onMonthChange(it.first, it.second) } }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Earlier month", tint = TextPrimary)
            }
            Text("${monthName(month)} $year", color = TextPrimary, fontSize = TnType.Subtitle, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { shiftMonth(year, month, 1).let { onMonthChange(it.first, it.second) } }, enabled = !isCurrent) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Later month",
                    tint = if (isCurrent) TextSecondary.copy(alpha = 0.3f) else TextPrimary
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, color = TextSecondary, fontSize = TnType.Micro, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { day ->
                    Box(modifier = Modifier.weight(1f).height(56.dp)) {
                        if (day != null) MonthCell(day, day > today, day == today, day == selectedDay, totals[day] ?: 0, parts[day].orEmpty(), paints[day] ?: DayPaint.None) {
                            onSelectDay(if (day == selectedDay) null else day)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Legend(colorMode, hasDailyGoal)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Month total", color = TextSecondary, fontSize = TnType.Caption)
                Text(humanDuration(summary.totalSeconds), color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Daily average", color = TextSecondary, fontSize = TnType.Caption)
                Text(humanDuration(summary.averageSeconds), color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MonthCell(
    day: LocalDate, future: Boolean, isToday: Boolean, selected: Boolean, seconds: Int,
    parts: List<com.oblutack.timenote.feature_insights.domain.ColorPart>, paint: DayPaint, onClick: () -> Unit
) = com.oblutack.timenote.ui.components.LimitFontScale {
    MonthCellContent(day, future, isToday, selected, seconds, parts, paint, onClick)
}

@Composable
private fun MonthCellContent(
    day: LocalDate, future: Boolean, isToday: Boolean, selected: Boolean, seconds: Int,
    parts: List<com.oblutack.timenote.feature_insights.domain.ColorPart>, paint: DayPaint, onClick: () -> Unit
) {
    val shape = TnShape.Small
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(shape)
            .background(if (paint.level == 0) TnTheme.colors.surfaceRaised.copy(alpha = if (future) 0.35f else 0.7f) else paintColor(paint, 0.35f))
            .then(if (selected) Modifier.border(1.dp, TnTheme.colors.onBackground, shape) else Modifier)
            .semantics { contentDescription = dayDescription(day, seconds); this.selected = selected }
            .then(if (future) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "${day.dayOfMonth}",
            color = if (isToday) DefaultAccentColor else if (future) TextSecondary.copy(alpha = 0.4f) else TextPrimary,
            fontSize = TnType.Caption,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
        )
        if (seconds > 0) {
            Text(shortHours(seconds), color = TextPrimary, fontSize = TnType.Micro, maxLines = 1, softWrap = false)
            Row(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))) {
                parts.forEach { part ->
                    Box(modifier = Modifier.weight(part.seconds.toFloat()).fillMaxHeight().background(part.color ?: TnTheme.colors.untagged))
                }
            }
        }
    }
}

@Composable
private fun DayDetails(sessions: List<Timenote>, day: LocalDate?, zone: TimeZone, onTimenoteClick: (String) -> Unit) {
    if (day == null) {
        Text("Tap a day to see its sessions.", color = TextSecondary, fontSize = TnType.Body, modifier = Modifier.padding(4.dp))
        return
    }
    val list = remember(sessions, day) { sessionsOnDay(sessions, day, zone) }
    val total = list.sumOf { it.activeSeconds }
    val weekday = day.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) {
        Text(
            "$weekday ${day.dayOfMonth} ${monthName(day.monthNumber).take(3)}" + if (total > 0) " \u00B7 ${humanDuration(total)}" else "",
            color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.SemiBold
        )
        if (list.isEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("No sessions this day.", color = TextSecondary, fontSize = TnType.Body)
        }
        list.forEach { s ->
            Spacer(modifier = Modifier.height(12.dp))
            val saved = Instant.fromEpochMilliseconds(s.createdAt).toLocalDateTime(zone)
            Row(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onTimenoteClick(s.id) }, verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(s.tags.firstOrNull()?.color ?: TnTheme.colors.untagged))
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "until ${clockText(saved.hour * 60 + saved.minute)}",
                        color = TextSecondary, fontSize = TnType.Caption
                    )
                }
                Text(humanDuration(s.activeSeconds), color = TextSecondary, fontSize = TnType.Body)
            }
        }
    }
}
