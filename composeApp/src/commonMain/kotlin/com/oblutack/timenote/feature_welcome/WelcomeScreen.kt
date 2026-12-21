package com.oblutack.timenote.feature_welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.ui.components.BackPress
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.launch

/** One page of the welcome: what it is about, in one title and one short line. */
data class WelcomePage(val icon: ImageVector, val title: String, val line: String)

/** The three pages: record, add notes, look back. */
val WelcomePages = listOf(
    WelcomePage(
        Icons.Default.PlayArrow,
        "Record",
        "Press Start when you begin. Take a break with Pause, and tap Interrupted when something pulls you away: the clock keeps the honest time."
    ),
    WelcomePage(
        Icons.Default.Edit,
        "Add notes",
        "Jot a note, record a voice memo, or share a link from any app into the session. Everything lands on one timeline."
    ),
    WelcomePage(
        Icons.Default.DateRange,
        "Look back",
        "Find any session in History by words, day, tag or folder. Branch a session from a waypoint to see how your work connects."
    )
)

/**
 * The first thing a new installation shows: three short pages, swiped or stepped through. Skip is always there until the
 * last page; Back goes one page back, and from the first page it skips.
 */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val pager = rememberPagerState(pageCount = { WelcomePages.size })
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == WelcomePages.lastIndex
    BackPress(enabled = true) {
        if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onDone()
    }
    Box(modifier = Modifier.fillMaxSize().background(TnTheme.colors.background).safeDrawingPadding()) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (!last) TextButton(onClick = onDone) { Text("Skip", color = TnTheme.colors.onBackgroundMuted) }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
                val page = WelcomePages[index]
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.size(96.dp).clip(CircleShape).background(TnTheme.colors.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(page.icon, contentDescription = null, tint = TnTheme.colors.accent, modifier = Modifier.size(44.dp))
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                    Text(page.title, color = TnTheme.colors.onBackground, fontSize = TnType.Headline, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(page.line, color = TnTheme.colors.onBackgroundMuted, fontSize = TnType.BodyLarge, textAlign = TextAlign.Center)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                repeat(WelcomePages.size) { i ->
                    Box(
                        modifier = Modifier.size(8.dp).clip(CircleShape).background(
                            if (i == pager.currentPage) TnTheme.colors.accent else TnTheme.colors.onBackgroundMuted.copy(alpha = 0.3f)
                        )
                    )
                }
            }
            Button(
                onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                shape = TnShape.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).padding(bottom = 32.dp)
            ) { Text(if (last) "Get started" else "Next") }
        }
    }
}
