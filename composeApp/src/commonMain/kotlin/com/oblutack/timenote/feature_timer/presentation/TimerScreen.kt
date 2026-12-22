package com.oblutack.timenote.feature_timer.presentation
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.ui.components.TnDropdownMenu
import com.oblutack.timenote.ui.components.TnMenuDivider
import com.oblutack.timenote.ui.components.TnMenuItem
import com.oblutack.timenote.ui.components.TnMenuTone
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.core.shown

import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Fullscreen
import com.oblutack.timenote.ui.haptics.rememberHaptics
import com.oblutack.timenote.ui.haptics.Beat
import com.oblutack.timenote.feature_timer.domain.canEditWhileRunning
import com.oblutack.timenote.feature_timer.domain.blockFraction
import com.oblutack.timenote.feature_timer.domain.blockLabel
import com.oblutack.timenote.feature_timer.domain.breakCoachLine
import com.oblutack.timenote.feature_timer.domain.canDeleteWhileRunning
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime
import com.oblutack.timenote.getCurrentTimeMillis
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.FlowRow
import com.oblutack.timenote.feature_history.domain.identityColor
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.blur
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.oblutack.timenote.di.timerViewModel
import com.oblutack.timenote.di.LocalAppContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(
    viewModel: TimerViewModel = timerViewModel()
) {
    val settingsRepository = LocalAppContainer.current.settingsRepository
    val state by viewModel.state.collectAsState()

    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current
    val permissions = com.oblutack.timenote.core.LocalPermissionAsker.current

    val useMonochromeNodes by settingsRepository.useMonochromeNodesFlow.collectAsState(initial = true)
    val customColors by settingsRepository.customColorsFlow.collectAsState(initial = emptyList())
    // 1. Get the Setting
    val enableBlur by settingsRepository.enableBackgroundBlurFlow.collectAsState(initial = true)

    // The sheet with the running session's title, folder and tags
    var showSessionSheet by remember { mutableStateOf(false) }
    if (showSessionSheet && !state.isRunning) showSessionSheet = false
    // While a note is being typed with the keyboard up, the ring and the summary give their room to the timeline
    var composerFocused by remember { mutableStateOf(false) }
    if (composerFocused && !state.isRunning) composerFocused = false
    @OptIn(ExperimentalLayoutApi::class)
    val keyboardUp = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    val typingANote = composerFocused && keyboardUp && state.isRunning
    // Desk mode: the clock alone on a dimmed screen. Remembered across the turn to landscape (the activity is recreated).
    var deskMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (deskMode && !state.isRunning && !state.isPaused) deskMode = false
    val screenController = com.oblutack.timenote.core.LocalScreenController.current
    androidx.compose.runtime.LaunchedEffect(deskMode) { screenController.setDeskMode(deskMode) }

    // 2. Check if ANY popup is open
    val isPopupOpen = showSessionSheet || state.isAddNoteDialogOpen || state.summary != null || state.isCreateTagDialogOpen || state.isManageTagsSheetOpen

    // 3. The Premium Physics Animation
    val blurRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (enableBlur && isPopupOpen) 16.dp else 0.dp,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "BlurAnimation"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .blur(radius = blurRadius)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Spacer(modifier = Modifier.height(16.dp))

        val parentTitle = state.parentSessionTitle
        if (parentTitle != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "BRANCHED FROM:",
                    color = TnTheme.colors.branch,
                    fontSize = TnType.Caption,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = parentTitle.uppercase(),
                    color = TextSecondary,
                    fontSize = TnType.Body,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Ready to continue an earlier session: what it will be, and a way to let go of it
        val continuingTitle = state.continuesTitle
        val carriedItems = com.oblutack.timenote.feature_timer.domain.checklistCount(state.carriedDescription)
        val pillText = when {
            continuingTitle != null -> "CONTINUING  ${continuingTitle.uppercase()}"
            carriedItems > 0 -> "STARTS WITH A CHECKLIST OF $carriedItems"
            else -> null
        }
        if (pillText != null && !state.isRunning && !state.isPaused) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(TnShape.Pill).background(SurfaceDark).padding(start = 14.dp, end = 4.dp)
            ) {
                Text(
                    text = pillText,
                    color = TnTheme.colors.accent,
                    fontSize = TnType.Caption,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                androidx.compose.material3.IconButton(onClick = { viewModel.onAction(TimerAction.ClearContinuation) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = if (continuingTitle != null) "Do not continue that session" else "Start without the checklist", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // The three looks of the timer: ready (idle), running, on a break (paused)
        val isIdle = !state.isRunning && !state.isPaused
        val showQuickButtons = shown(ShownItem.TimerQuickButtons) || state.isRecordingVoiceMemo
        val showNoteBar = shown(ShownItem.TimerNoteBar)
        val showTimeline = shown(ShownItem.TimerTimeline)
        val showContinue = shown(ShownItem.TimerContinueChips)
        val showTemplates = shown(ShownItem.TimerTemplates)
        val showFocusBlocks = shown(ShownItem.TimerFocusBlocks)
        val showLastLabel = isIdle && state.timelineEvents.isNotEmpty()

        // Above the ring: "LAST SESSION" and its title while idle, "ON A BREAK" while paused. The space is always kept,
        // only the opacity changes, so nothing jumps when the state does.
        val topLabelAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (showLastLabel || state.isPaused) 1f else 0f,
            label = "topLabelFade"
        )
        val lastSessionAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (showLastLabel) 1f else 0f,
            label = "lastSessionFade"
        )
        Text(
            text = if (state.isPaused) "ON A BREAK" else "LAST SESSION",
            color = if (state.isPaused) TnTheme.colors.pause else TextSecondary,
            fontSize = TnType.Body,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
            modifier = Modifier.alpha(topLabelAlpha)
        )
        // The second line ("last session" and its length) only matters while idle: it gives its room to the timeline when running
        AnimatedVisibility(visible = isIdle) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    // While idle, displayTime holds how long that last session was: shown here, in small type
                    text = "${state.lastSessionTitle.ifEmpty { "Untitled Session" }.uppercase()} · ${state.displayTime}",
                    color = TextSecondary,
                    fontSize = TnType.Body,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.alpha(lastSessionAlpha)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isIdle) 16.dp else 8.dp))

        // The ring: the session's colour while running (grey without a tag), amber on a break, only the track when idle.
        // One lap is one hour.
        val ringColor = if (state.isPaused) TnTheme.colors.pause else state.selectedCategories.identityColor(TnTheme.colors.untagged)
        val ringProgress = when {
            state.isPaused -> ringFraction(state.pauseSeconds)
            state.isRunning && state.targetMinutes != null -> blockFraction(state.targetMinutes!!, state.activeSeconds)
            state.isRunning -> ringFraction(state.elapsedSeconds)
            else -> null
        }
        val pauseAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (state.isPaused) 1f else 0f,
            label = "pauseFadeAnimation"
        )
        // The clock and what belongs under it. Shared by the ring layout and the plain layout used for large text.
        val clockColumn: @Composable (Modifier) -> Unit = { clockModifier ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // An invisible twin of the "SESSION" line below balances it, so the clock stays in the middle of the ring
                if (!isIdle) {
                    Text(
                        text = "SESSION ${state.displayTime}",
                        fontFamily = TnTheme.mono,
                        fontSize = TnType.Caption,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        modifier = Modifier.alpha(0f)
                    )
                }
                if (isIdle) {
                    // Set like the "LAST SESSION" line above the ring: capitals, semibold, spaced out
                    Text(
                        text = "READY",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.5.sp,
                        color = TextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 40.sp),
                        modifier = clockModifier
                    )
                } else {
                    // Running: the session clock. On a break: the break, large. The digits roll as they change.
                    RollingClock(
                        text = if (state.isPaused) state.currentPauseTime else state.displayTime,
                        color = if (state.isPaused) TnTheme.colors.pause else TextPrimary,
                        fontFamily = TnTheme.mono,
                        modifier = clockModifier
                    )
                }
                // On a break the session clock stays visible, smaller (it is frozen while paused).
                // Not while idle: its reserved line would push "Ready" above the middle of the ring.
                if (!isIdle) {
                    Text(
                        text = "SESSION ${state.displayTime}",
                        fontFamily = TnTheme.mono,
                        color = TextSecondary,
                        fontSize = TnType.Caption,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        modifier = Modifier.alpha(pauseAlpha)
                    )
                }
            }
        }
        // With a large system font the ring would push the buttons off the screen, so the clock stands alone then.
        // On a short screen the ring is smaller.
        val density = androidx.compose.ui.platform.LocalDensity.current
        val windowHeight = with(density) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() }
        if (typingANote) {
            Text(
                text = state.displayTime,
                color = if (state.isPaused) TnTheme.colors.pause else TextPrimary,
                fontFamily = TnTheme.mono,
                fontSize = TnType.Title,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else if (density.fontScale > RING_MAX_FONT_SCALE) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                clockColumn(Modifier.fillMaxWidth())
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (state.isRunning || state.isPaused) {
                    androidx.compose.material3.IconButton(
                        onClick = { deskMode = true },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "Desk mode: show only the clock", tint = TextSecondary)
                    }
                }
                // The "Branched from" banner above takes room too, so the ring is smaller then and the timeline keeps a place
                val fullRing = minOf(maxWidth, 260.dp, windowHeight * (if (state.parentSessionTitle != null || (state.continuesTitle != null && isIdle)) 0.17f else 0.21f))
                // While a session runs the ring is smaller, so the timeline below has room to show several entries
                val ringSize by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (state.isRunning) minOf(fullRing, COMPACT_RING_SIZE) else fullRing,
                    animationSpec = androidx.compose.animation.core.tween(250, easing = FastOutSlowInEasing),
                    label = "ringSize"
                )
                TimerRing(progress = ringProgress, color = ringColor, breathing = state.isRunning && !state.isPaused, size = ringSize) {
                    clockColumn(Modifier.width(ringSize * (if (state.isRunning) 0.78f else 0.70f)))
                }
            }
        }

        // Break coach: the countdown of the break, a line of advice, and the question when it is over
        val breakTarget = state.breakTargetMinutes
        if (state.isPaused && breakTarget != null) {
            Text(
                text = breakCoachLine(breakTarget, state.pauseSeconds).uppercase(),
                color = if (state.breakReached) TnTheme.colors.success else TnTheme.colors.pause,
                fontFamily = TnTheme.mono,
                fontSize = TnType.Caption,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
            state.breakSuggestion?.let { advice ->
                Text(advice, color = TextSecondary, fontSize = TnType.Caption, modifier = Modifier.padding(top = 2.dp))
            }
        }

        // A focus block: how much of it is used, then how far past it the session has gone
        val blockTarget = state.targetMinutes
        if (state.isRunning && blockTarget != null) {
            Text(
                text = blockLabel(blockTarget, state.activeSeconds),
                color = if (state.blockReached) TnTheme.colors.success else TextSecondary,
                fontFamily = TnTheme.mono,
                fontSize = TnType.Caption,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // Time goals the work in hand counts for: thin bars with the running session included
        if (shown(ShownItem.TimerGoals) && !typingANote) {
            com.oblutack.timenote.feature_insights.presentation.TimerGoalLines(
                folderId = state.selectedFolder?.id,
                tagIds = state.selectedCategories.map { it.id },
                runningSeconds = if (state.isRunning) state.activeSeconds.toInt() else 0
            )
        }

        Spacer(modifier = Modifier.height(if (state.isRunning) 12.dp else 16.dp))

        // Idle: the title, folder and tags in place. Running: one line (tap to change them), so the timeline has room.
        if (!state.isRunning) {
            SessionControls(state = state, onAction = viewModel::onAction, focusManager = focusManager)
        } else if (!typingANote) {
            SessionSummaryRow(state = state, onClick = { showSessionSheet = true })
        }

        // Idle, if asked for in Settings: how energetic the person feels, one optional tap before Start
        val askEnergy by settingsRepository.askEnergyFlow.collectAsState(initial = false)
        if (isIdle && askEnergy && !typingANote) {
            Spacer(modifier = Modifier.height(12.dp))
            com.oblutack.timenote.ui.components.EnergyPicker(level = state.energy, onPick = { viewModel.onAction(TimerAction.SetEnergy(it)) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!state.isRunning) {
                Button(
                    onClick = {
                        haptics.play(Beat.Start)
                        // The timer notification needs permission on newer Android; asked here, the first time, then it starts
                        permissions.notifications { viewModel.onAction(TimerAction.Start) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DefaultAccentColor,
                        contentColor = TnTheme.colors.onAccent
                    ),
                    shape = TnShape.Large
                    // no End button next to it while idle, so no gap on its side: Start stays centred
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Start")
                    Spacer(Modifier.width(8.dp))
                    Text("Start")
                }
            } else if (!state.isPaused) {
                Button(
                    onClick = {
                        haptics.play(Beat.Pause)
                        viewModel.onAction(TimerAction.Pause)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DefaultAccentColor,
                        contentColor = TnTheme.colors.onAccent
                    ),
                    shape = TnShape.Large,
                    modifier = Modifier.padding(end = 16.dp)
                ) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause")
                    Spacer(Modifier.width(8.dp))
                    Text("Pause")
                }
            } else {
                Button(
                    onClick = { haptics.play(Beat.Tick); viewModel.onAction(TimerAction.Resume) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DefaultAccentColor,
                        contentColor = TnTheme.colors.onAccent
                    ),
                    shape = TnShape.Large,
                    modifier = Modifier.padding(end = 16.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Resume")
                    Spacer(Modifier.width(8.dp))
                    Text("Resume")
                }
            }

            // Only while there is a session to end (while idle it did nothing)
            if (state.isRunning) {
                OutlinedButton(
                    onClick = {
                        haptics.play(Beat.End)
                        viewModel.onAction(TimerAction.End)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TextSecondary,
                        containerColor = SurfaceDark
                    ),
                    border = null,
                    shape = TnShape.Large
                ) {
                    Text("End")
                }
            }
        }

        // Idle: an optional length for the session (a focus block), under Start
        if (isIdle && showFocusBlocks) {
            Spacer(modifier = Modifier.height(12.dp))
            FocusBlockChips(state = state, onAction = viewModel::onAction)
        }

        // Idle: one row that scrolls sideways, so the idle screen is no taller with several chips than with one:
        // templates (a saved way to start), pick up where a recent session left off, and saving the form as a template
        val templateRepository = LocalAppContainer.current.templateRepository
        val templates by templateRepository.templates.collectAsState(emptyList())
        val templateScope = rememberCoroutineScope()
        val container = LocalAppContainer.current
        val inboxRepository = container.inboxRepository
        val inboxItems by inboxRepository.items.collectAsState(emptyList())
        var inboxOpen by remember { mutableStateOf(false) }
        var inboxAddOpen by remember { mutableStateOf(false) }
        val showInbox = shown(ShownItem.TimerInbox)
        val showNextUp = shown(ShownItem.TimerNextUp)
        val todayDay = remember(isIdle) { kotlinx.datetime.Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date.toEpochDays().toInt() }
        val todayPage by container.dayPageRepository.page(todayDay).collectAsState(com.oblutack.timenote.feature_history.domain.DayPage(todayDay))
        val plannedTitle = todayPage.planTitle?.takeIf { showNextUp && state.continuesId == null }
        var editingTemplate by remember { mutableStateOf<com.oblutack.timenote.feature_timer.domain.SessionTemplate?>(null) }
        var savingTemplate by remember { mutableStateOf(false) }
        val formHasContent = state.sessionTitle.isNotBlank() || state.selectedFolder != null || state.selectedCategories.isNotEmpty()
        val canSaveTemplate = formHasContent && templates.size < com.oblutack.timenote.feature_timer.domain.MAX_TEMPLATES
        val templateChips = if (showTemplates && state.continuesId == null) templates else emptyList()
        val continueChips = if (showContinue && state.continuesId == null) state.continueChips else emptyList()
        val saveChip = showTemplates && state.continuesId == null && canSaveTemplate
        val inboxChip = showInbox && inboxItems.isNotEmpty()
        if (isIdle && (templateChips.isNotEmpty() || continueChips.isNotEmpty() || saveChip || inboxChip || plannedTitle != null)) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (plannedTitle != null) {
                    Text(
                        "Next up: $plannedTitle",
                        color = TnTheme.colors.onAccent, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.clip(TnShape.Pill).background(TnTheme.colors.accent).widthIn(max = 260.dp)
                            .clickable(role = Role.Button) {
                                viewModel.onAction(TimerAction.ApplyTemplate(com.oblutack.timenote.feature_timer.domain.SessionTemplate(
                                    id = "next-up", name = plannedTitle, title = plannedTitle, folderId = todayPage.planFolderId,
                                    tagIds = emptyList(), focusMinutes = null, checklist = "", createdAt = 0L
                                )))
                                templateScope.launch { container.dayPageRepository.clearPlan(todayDay) }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                if (inboxChip) {
                    Text(
                        "Inbox \u00B7 ${inboxItems.size}",
                        color = TextPrimary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.clip(TnShape.Pill).background(SurfaceDark).clickable(role = Role.Button) { inboxOpen = true }.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                TemplateChips(templateChips, onApply = { viewModel.onAction(TimerAction.ApplyTemplate(it)) }, onEdit = { editingTemplate = it })
                continueChips.forEach { chip ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(TnShape.Pill)
                            .background(SurfaceDark)
                            .clickable(role = Role.Button) {
                                haptics.play(Beat.Start)
                                permissions.notifications { viewModel.onAction(TimerAction.StartContinuation(chip.id)) }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Continue: ${chip.title}", color = TextPrimary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                    }
                }
                if (saveChip) {
                    Text(
                        "+ Save as template",
                        color = TnTheme.colors.accent, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.clip(TnShape.Pill).clickable(role = Role.Button) { savingTemplate = true }.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (savingTemplate) {
            TemplateDialog(
                existing = null,
                suggestedName = state.sessionTitle.trim(),
                summary = listOfNotNull(
                    state.sessionTitle.trim().takeIf { it.isNotEmpty() },
                    state.selectedFolder?.name,
                    state.selectedCategories.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name },
                    state.targetMinutes?.let { "$it min block" }
                ).joinToString(" \u00B7 "),
                onSave = { name, checklist ->
                    templateScope.launch {
                        templateRepository.save(
                            com.oblutack.timenote.feature_timer.domain.SessionTemplate(
                                id = com.oblutack.timenote.core.newId(), name = name, title = state.sessionTitle.trim(),
                                folderId = state.selectedFolder?.id, tagIds = state.selectedCategories.map { it.id },
                                focusMinutes = state.targetMinutes,
                                checklist = checklist.ifBlank { state.carriedDescription }, createdAt = getCurrentTimeMillis()
                            )
                        )
                    }
                    savingTemplate = false
                },
                onDelete = null,
                onDismiss = { savingTemplate = false }
            )
        }
        if (inboxAddOpen) {
            InboxAddSheet(
                onSave = { text -> templateScope.launch { inboxRepository.add(text) }; inboxAddOpen = false },
                onDismiss = { inboxAddOpen = false }
            )
        }
        if (inboxOpen) {
            val recent = com.oblutack.timenote.feature_timer.domain.attachTargets(container.sessionRepository.timenotes.value)
            InboxSheet(
                items = inboxItems,
                isRunning = state.isRunning,
                recentSessions = recent,
                onUse = { item ->
                    if (state.isRunning) viewModel.onAction(TimerAction.AddNoteText(item.text))
                    else permissions.notifications { viewModel.onAction(TimerAction.StartWithNote(item.text)) }
                    templateScope.launch { inboxRepository.delete(item.id) }
                    inboxOpen = false
                },
                onAttach = { item, session ->
                    container.sessionRepository.updateTimenoteDescription(session.id, com.oblutack.timenote.feature_timer.domain.descriptionWithNote(session.description, item.text))
                    templateScope.launch { inboxRepository.delete(item.id) }
                    inboxOpen = false
                },
                onDelete = { item -> templateScope.launch { inboxRepository.delete(item.id) } },
                onDismiss = { inboxOpen = false }
            )
        }
        editingTemplate?.let { t ->
            TemplateDialog(
                existing = t, suggestedName = t.name,
                summary = listOfNotNull(t.title.takeIf { it.isNotEmpty() }, t.focusMinutes?.let { "$it min block" }).joinToString(" \u00B7 "),
                onSave = { name, checklist -> templateScope.launch { templateRepository.save(t.copy(name = name, checklist = checklist)) }; editingTemplate = null },
                onDelete = { templateScope.launch { templateRepository.delete(t.id) }; editingTemplate = null },
                onDismiss = { editingTemplate = null }
            )
        }

        Spacer(modifier = Modifier.height(if (state.isRunning) 12.dp else 12.dp))

        // The quick-capture buttons. While a session runs they sit in one row with shorter labels; they wrap onto a
        // second line on narrow screens or with large text
        val compactCapture = state.isRunning
        val capturePadding = if (compactCapture) PaddingValues(horizontal = 12.dp, vertical = 8.dp) else ButtonDefaults.ContentPadding
        if (showQuickButtons) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compactCapture) 8.dp else 16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { if (state.isRunning) viewModel.onAction(TimerAction.OpenAddNoteDialog) else inboxAddOpen = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TextSecondary
                    ),
                    border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                    contentPadding = capturePadding
                ) {
                    Text(if (compactCapture) "+ Note" else "+ Add Note", maxLines = 1)
                }

                // Notes waiting in the Inbox can be added to the session that runs now
                if (state.isRunning && showInbox && inboxItems.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { inboxOpen = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                        contentPadding = capturePadding
                    ) { Text("Inbox \u00B7 ${inboxItems.size}", maxLines = 1) }
                }

                // A call, a colleague: noted at this moment, one tap, the clock keeps running
                if (state.isRunning) {
                    OutlinedButton(
                        onClick = { haptics.play(Beat.Tick); viewModel.onAction(TimerAction.LogInterruption) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                        contentPadding = capturePadding
                    ) {
                        Icon(
                            imageVector = Icons.Default.PanTool,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Interrupted", maxLines = 1)
                    }
                }

                if (!state.isRecordingVoiceMemo) {
                    OutlinedButton(
                        // The microphone is asked for here, the first time; a "no" ends in the usual hint below
                        onClick = { permissions.microphone { viewModel.onAction(TimerAction.StartVoiceMemo) } },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = TextSecondary
                        ),
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                        contentPadding = capturePadding
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice Memo",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (compactCapture) "+ Voice" else "+ Voice Memo", maxLines = 1)
                    }
                } else {
                    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition()
                    val pulseAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.3f,
                        targetValue = 1f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(800),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "PulseAlpha"
                    )

                    Button(
                        onClick = { viewModel.onAction(TimerAction.StopVoiceMemo) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TnTheme.colors.danger.copy(alpha = 0.2f),
                            contentColor = TnTheme.colors.danger
                        ),
                        border = BorderStroke(1.dp, TnTheme.colors.danger)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .alpha(pulseAlpha)
                                .background(TnTheme.colors.danger, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Recording...", fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // The note bar: only while a session runs
        if (state.isRunning && showNoteBar) {
            Spacer(modifier = Modifier.height(8.dp))
            NoteComposer(state = state, onAction = viewModel::onAction, onFocusChange = { composerFocused = it })
        }

        if (state.voiceMemoUnavailable) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Voice memos need microphone permission. Allow it in the app's system settings.",
                color = TnTheme.colors.danger,
                fontSize = TnType.Caption,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(16.dp))


        if (showTimeline) {
            Column(
                // --- FIX 1: Add weight(1f) so it perfectly fills the remaining screen and scrolls smoothly! ---
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "TIMELINE",
                    color = TextSecondary,
                    fontSize = TnType.Caption,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // --- FIX 2: Auto-scroll state ---
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                val eventCount = state.timelineEvents.size

                // Whenever the number of events changes, smoothly snap back to the top!
                LaunchedEffect(eventCount) {
                    if (eventCount > 0) {
                        listState.animateScrollToItem(0)
                    }
                }

                // Which entry has its long-press menu open
                var menuFor by remember { mutableStateOf<String?>(null) }

                if (state.timelineEvents.isEmpty()) {
                    // Little room under the ring: one quiet line instead of the full empty-state block
                    Text(
                        text = "Your start, breaks and notes appear here.",
                        color = TextSecondary,
                        fontSize = TnType.Body
                    )
                }

                LazyColumn(
                    state = listState, // <--- Attach the scroll state
                    modifier = Modifier.fillMaxSize() // <--- Let it fill the weight bounds
                ) {
                    itemsIndexed(
                        items = state.timelineEvents,
                        key = { _, event -> "${event.id}_${event.hashCode()}" } // CRUCIAL: Tells Compose this is a unique item!
                    ) { index, event ->
                        Box {
                            TimelineItem(
                                event = event,
                                isLastItem = index == state.timelineEvents.size - 1,
                                useMonochrome = useMonochromeNodes,
                                // notes and voice memos of the running session can be edited or deleted
                                onLongClick = if (state.isRunning && event.canDeleteWhileRunning()) {
                                    {
                                        haptics.play(Beat.Start)
                                        menuFor = event.id
                                    }
                                } else null
                            )
                            TnDropdownMenu(expanded = menuFor == event.id, onDismissRequest = { menuFor = null }) {
                                if (event.canEditWhileRunning()) {
                                    TnMenuItem("Edit", onClick = { menuFor = null; viewModel.onAction(TimerAction.EditNote(event.id)) })
                                    TnMenuDivider()
                                }
                                TnMenuItem("Delete", tone = TnMenuTone.Danger, onClick = { menuFor = null; haptics.play(Beat.Tick); viewModel.onAction(TimerAction.DeleteWaypoint(event.id)) })
                            }
                        }
                    }
                }
            }
        }
    }

    // After deleting an entry: a short message with Undo, instead of a silent loss
    val snackbar = com.oblutack.timenote.LocalSnackbarHost.current
    LaunchedEffect(Unit) {
        viewModel.waypointDeleted.collect { deleted ->
            val result = snackbar.showSnackbar(message = "Waypoint deleted", actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.onAction(TimerAction.RestoreWaypoint(deleted))
        }
    }

    // The break is over (break coach): the same distinct buzz
    LaunchedEffect(Unit) {
        viewModel.breakEnded.collect { haptics.play(Beat.BlockEnd) }
    }

    // A focus block is full: one distinct buzz (the notification chimes by itself)
    LaunchedEffect(Unit) {
        viewModel.blockEnded.collect { haptics.play(Beat.BlockEnd) }
    }

    // After "Interrupted": a short message with Undo, for a tap that was a mistake
    LaunchedEffect(Unit) {
        viewModel.interruptionLogged.collect { id ->
            val result = snackbar.showSnackbar(message = "Interruption noted", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.onAction(TimerAction.UndoInterruption(id))
        }
    }

    val shareScope = rememberCoroutineScope()
    val shareInbox = LocalAppContainer.current.inboxRepository
    state.sharedStart?.let { shared ->
        SharedStartSheet(
            text = shared,
            onStart = { permissions.notifications { viewModel.onAction(TimerAction.StartWithShared) } },
            onInbox = {
                shareScope.launch { shareInbox.add(shared) }
                viewModel.onAction(TimerAction.DismissShared)
            },
            onDismiss = { viewModel.onAction(TimerAction.DismissShared) }
        )
    }

    if (showSessionSheet && state.isRunning) {
        SessionDetailsSheet(state = state, onAction = viewModel::onAction, onDismiss = { showSessionSheet = false })
    }

    if (deskMode) {
        DeskMode(
            state = state,
            onPauseResume = {
                haptics.play(if (state.isPaused) Beat.Tick else Beat.Pause)
                viewModel.onAction(if (state.isPaused) TimerAction.Resume else TimerAction.Pause)
            },
            // typing needs the whole screen: in landscape the keyboard would cover the note, so the note opens in portrait
            onAddNote = { deskMode = false; viewModel.onAction(TimerAction.OpenAddNoteDialog) },
            onClose = { deskMode = false }
        )
    }

    if (state.isAddNoteDialogOpen) {
        AddNoteSheet(state = state, customColors = customColors, onAction = viewModel::onAction)
    }

    state.stillWorking?.let { prompt ->
        StillWorkingSheet(prompt = prompt, onAction = viewModel::onAction)
    }

    state.summary?.let { summary ->
        SessionSummarySheet(state = state, summary = summary, onAction = viewModel::onAction)
    }

    if (state.isCreateTagDialogOpen) {
        CreateTagSheet(state = state, customColors = customColors, onAction = viewModel::onAction)
    }

    if (state.isManageTagsSheetOpen) {
        ManageTagsSheet(state = state, onAction = viewModel::onAction)
    }
}

/**
 * The title, the folder and tags of the session, and the full tag list when it is opened. Shown in place while idle, and in a
 * sheet while a session runs (there the screen shows one summary line instead, to leave room for the timeline).
 */
@Composable
private fun SessionControls(state: TimerState, onAction: (TimerAction) -> Unit, focusManager: androidx.compose.ui.focus.FocusManager) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = state.sessionTitle,
            onValueChange = { onAction(TimerAction.UpdateSessionTitle(it)) },
            placeholder = { Text("Session Title", color = TextSecondary) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }), // Done closes the keyboard
            modifier = Modifier.fillMaxWidth(),
            shape = TnShape.Medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        // What the session is for: optional, asked again on the summary ("Did you?")
        OutlinedTextField(
            value = state.intention,
            onValueChange = { onAction(TimerAction.UpdateIntention(it)) },
            placeholder = { Text("Intention (optional)", color = TextSecondary) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
            shape = TnShape.Medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        // The folder and tags of this session, filled in from the last one
        SessionChips(state = state, onAction = onAction)

        Spacer(modifier = Modifier.height(8.dp))

        // --- WRAPPED IN ANIMATED VISIBILITY ---
        AnimatedVisibility(
            visible = state.isTagsRowVisible
        ) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(TnShape.Pill)
                        .background(SurfaceDark)
                        .border(1.dp, TextSecondary, TnShape.Pill)
                        .clickable(role = Role.Button) { onAction(TimerAction.OpenCreateTagDialog) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "+ New",
                        color = TextSecondary,
                        fontSize = TnType.Caption,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(TnShape.Pill)
                        .background(SurfaceDark)
                        .border(1.dp, TextSecondary, TnShape.Pill)
                        .clickable(role = Role.Button) { onAction(TimerAction.OpenManageTagsSheet) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Manage",
                        color = TextSecondary,
                        fontSize = TnType.Caption,
                        fontWeight = FontWeight.Medium
                    )
                }
                val visibleTags = if (state.isTagMenuExpanded) state.availableTags else state.availableTags.take(4)
                visibleTags.forEach { folder ->
                    val isSelected = state.selectedCategories.any { it.id == folder.id }
                    Box(
                        modifier = Modifier
                            .clip(TnShape.Pill)
                            .background(if (isSelected) folder.color.copy(alpha = 0.2f) else SurfaceDark)
                            .then(
                                if (isSelected) Modifier.border(1.dp, folder.color, TnShape.Pill)
                                else Modifier
                            )
                            .clickable(role = Role.Button) { onAction(TimerAction.ToggleCategory(folder)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(folder.color, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = folder.name,
                                color = TextPrimary,
                                fontSize = TnType.Caption,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                if (state.availableTags.size > 4) {
                    Box(
                        modifier = Modifier
                            .clip(TnShape.Pill)
                            .background(SurfaceDark)
                            .border(1.dp, TextSecondary, TnShape.Pill)
                            .clickable(role = Role.Button) { onAction(TimerAction.ToggleTagMenu) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (!state.isTagMenuExpanded) "+ ${state.availableTags.size - 4}" else "Show Less",
                            color = TextSecondary,
                            fontSize = TnType.Caption,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

    }
}

/** The ring's size while a session runs. */
val COMPACT_RING_SIZE = 176.dp

/** The running session's title, folder and tags, in a sheet opened from the summary line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionDetailsSheet(state: TimerState, onAction: (TimerAction) -> Unit, onDismiss: () -> Unit) {
    val focusManager = LocalFocusManager.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
            Text("Session details", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))
            SessionControls(state = state, onAction = onAction, focusManager = focusManager)
            if (state.isRunning) {
                Text("Focus block", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                FocusBlockChips(state = state, onAction = onAction)
                Spacer(modifier = Modifier.height(16.dp))
            }
            Button(
                onClick = { focusManager.clearFocus(); onDismiss() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
            ) { Text("Done") }
        }
    }
}
