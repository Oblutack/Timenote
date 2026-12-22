package com.oblutack.timenote.feature_insights.presentation
import com.oblutack.timenote.ui.components.SymbolText
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.core.shown

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.core.StreakRules
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.MIN_RATED_FOR_TRENDS
import com.oblutack.timenote.feature_insights.domain.RatingBucket
import com.oblutack.timenote.feature_insights.domain.milestones
import com.oblutack.timenote.feature_insights.domain.onThisDay
import com.oblutack.timenote.feature_insights.domain.energyTrends
import com.oblutack.timenote.feature_insights.domain.ratingTrends
import com.oblutack.timenote.feature_insights.domain.starredMoments
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** The Trends tab of Insights: what happened on this day before, what has been reached, and what goes with good sessions. */
@Composable
fun TrendsContent(sessions: List<Timenote>, folders: List<ProjectFolder>, today: LocalDate, zone: TimeZone, rules: StreakRules, onTimenoteClick: (String) -> Unit) {
    val memories = remember(sessions, today) { onThisDay(sessions, today, zone) }
    val reached = remember(sessions, folders, today, rules) { milestones(sessions, folders, today, zone, rules) }
    val trends = remember(sessions) { ratingTrends(sessions, zone) }
    val energy = remember(sessions) { energyTrends(sessions, zone) }
    val starred = remember(sessions) { starredMoments(sessions, 15) }

    if (starred.isNotEmpty() && shown(ShownItem.InsightsStarred)) {
        StarredCard("Key moments", starred, onTimenoteClick)
        Spacer(modifier = Modifier.height(12.dp))
    }

    if (memories.isNotEmpty() && shown(ShownItem.InsightsOnThisDay)) {
        TrendCard("On this day") {
            memories.forEachIndexed { index, item ->
                if (index > 0) Spacer(modifier = Modifier.height(12.dp))
                Column(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onTimenoteClick(item.session.id) }) {
                    Text(if (item.yearsAgo == 1) "One year ago" else "${item.yearsAgo} years ago", color = TextSecondary, fontSize = TnType.Caption)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.session.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.Body, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(humanDuration(item.session.activeSeconds), color = TextSecondary, fontSize = TnType.Body)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }

    if (shown(ShownItem.InsightsMilestones)) {
    TrendCard("Milestones") {
        if (reached.isEmpty()) {
            Text("Your first milestones show up as you work.", color = TextSecondary, fontSize = TnType.Body)
        }
        reached.forEachIndexed { index, m ->
            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
            Text(m.title, color = TextPrimary, fontSize = TnType.Body, fontWeight = FontWeight.SemiBold)
            m.detail?.let { Text(it, color = TextSecondary, fontSize = TnType.Caption, maxLines = 1) }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    }

    // Only for people who note their energy: nothing to show (and no hint) before there are enough sessions with it
    if (energy != null && shown(ShownItem.InsightsEnergy)) {
        TrendCard("Energy") {
            Text("From ${energy.count} sessions where you noted your energy. Average energy at the start, 1 to 5.", color = TextSecondary, fontSize = TnType.Caption)
            BucketList("Time of day", energy.byTimeOfDay, unit = "of 5")
            if (energy.ratingByEnergy.size >= 2) BucketList("How the session was rated", energy.ratingByEnergy)
        }
        Spacer(modifier = Modifier.height(12.dp))
    }

    if (shown(ShownItem.InsightsRatingTrends)) TrendCard("What goes with good sessions") {
        if (trends == null) {
            Text(
                "Rate at least $MIN_RATED_FOR_TRENDS sessions when you finish them, and this shows which times, lengths and tags give your best ones.",
                color = TextSecondary, fontSize = TnType.Body
            )
        } else {
            Text("From ${trends.ratedCount} rated sessions, best average first.", color = TextSecondary, fontSize = TnType.Caption)
            BucketList("Time of day", trends.byTimeOfDay)
            BucketList("Length", trends.byLength)
            BucketList("Tags", trends.byTag)
        }
    }
}

@Composable
private fun BucketList(title: String, buckets: List<RatingBucket>, unit: String = "\u2605") {
    if (buckets.isEmpty()) return
    Spacer(modifier = Modifier.height(16.dp))
    Text(title, color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    buckets.forEachIndexed { index, b ->
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(b.label, color = if (index == 0) DefaultAccentColor else TextPrimary, fontSize = TnType.Body, fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f), maxLines = 1)
            val avg = (b.average * 10).toInt().let { "${it / 10}.${it % 10}" }
            SymbolText("$avg $unit \u00B7 ${b.count}", color = TextSecondary, fontSize = TnType.Body)
        }
    }
}

@Composable
private fun TrendCard(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) {
        Text(title.uppercase(), color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}
