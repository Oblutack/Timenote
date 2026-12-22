package com.oblutack.timenote.feature_history.presentation
import com.oblutack.timenote.ui.components.SymbolText
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.ui.components.TnDropdownMenu
import com.oblutack.timenote.ui.components.TnMenuDivider
import com.oblutack.timenote.ui.components.TnMenuItem
import com.oblutack.timenote.ui.components.TnMenuTone
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.core.shown

import com.oblutack.timenote.ui.components.sharedAcrossScreens
import com.oblutack.timenote.ui.components.sessionTitleKey
import com.oblutack.timenote.feature_history.domain.findBacklinks
import androidx.compose.material.icons.filled.MoreVert
import com.oblutack.timenote.feature_history.domain.buildSessionCard
import androidx.compose.ui.graphics.toArgb
import com.oblutack.timenote.feature_history.domain.sessionAsMarkdown
import com.oblutack.timenote.feature_history.domain.sessionAsText
import com.oblutack.timenote.core.formatDuration
import com.oblutack.timenote.core.sessionHeader
import com.oblutack.timenote.feature_history.domain.identityColor
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.IntentionOutcome
import com.oblutack.timenote.feature_history.domain.reviewLines
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.feature_timer.domain.EventType
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip
import com.oblutack.timenote.feature_timer.domain.stripMarkers
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.di.historyViewModel
import com.oblutack.timenote.di.LocalAppContainer

/** A timeline with this many entries or fewer is shown open; a longer one starts folded. */
const val SHORT_TIMELINE_ENTRIES = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimenoteDetailScreen(
    timenoteId: String,
    onBackClick: () -> Unit,
    viewModel: HistoryViewModel = historyViewModel(),
    onBranchClick: (parentId: String, waypointId: String) -> Unit = { _, _ -> },
    onTimenoteClick: (String) -> Unit = {},
    onContinueClick: (String) -> Unit = {},
    onShowOnGraph: (String) -> Unit = {}
) {
    val sessionRepository = LocalAppContainer.current.sessionRepository
    val settingsRepository = LocalAppContainer.current.settingsRepository
    val allTimenotes by sessionRepository.timenotes.collectAsState()
    val timenote = allTimenotes.find { it.id == timenoteId }
    val childTimenotes = allTimenotes.filter { it.parentTimenoteId == timenote?.id }
    val playingAudioPath by viewModel.playingAudioPath.collectAsState()
    val activeAudioPath by viewModel.activeAudioPath.collectAsState()
    val playbackProgress by viewModel.playbackProgress.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val clipLengths by viewModel.clipLengths.collectAsState()
    val playbackState = VoicePlaybackState(activeAudioPath, playbackProgress, playbackSpeed, clipLengths)
    val playbackActions = remember(viewModel) {
        VoicePlaybackActions(
            onSeek = { viewModel.seekAudio(it) },
            onCycleSpeed = { viewModel.cyclePlaybackSpeed() },
            onNeedLength = { viewModel.loadClipLength(it) }
        )
    }
    // the scrubber follows the clip while it plays
    LaunchedEffect(playingAudioPath) {
        while (playingAudioPath != null) {
            viewModel.refreshPlaybackProgress()
            delay(200)
        }
    }
    val recordingTimenoteId by viewModel.recordingTimenoteId.collectAsState()
    val micUnavailable by viewModel.micUnavailable.collectAsState()
    val downloadingAudio by viewModel.downloadingAudio.collectAsState()
    val audioMessage by viewModel.audioMessage.collectAsState()
    val scope = rememberCoroutineScope()
    val permissions = com.oblutack.timenote.core.LocalPermissionAsker.current

    val folders by sessionRepository.folders.collectAsState()
    var isFolderDialogOpen by remember { mutableStateOf(false) }
    var isNotesOnlyView by remember { mutableStateOf(false) }
    var isVoiceNotesExpanded by remember { mutableStateOf(false) }
    var isEditingTitle by remember { mutableStateOf(false) }
    var titleText by remember(timenote?.title) {
        val text = timenote?.title ?: ""
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    val titleFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isEditingTitle) {
        if (isEditingTitle) titleFocusRequester.requestFocus()
    }
    // A short timeline is open from the start; a long one stays folded until asked for
    // Tapping a note's dot on the strip opens the timeline and scrolls to that entry, lit for a moment
    val waypointRequesters = remember(timenoteId) { mutableMapOf<String, BringIntoViewRequester>() }
    var highlightedWaypoint by remember(timenoteId) { mutableStateOf<String?>(null) }
    var isTimelineExpanded by remember(timenoteId) { mutableStateOf((timenote?.timelineEvents?.size ?: 0) <= SHORT_TIMELINE_ENTRIES) }
    val jumpToWaypoint: (String) -> Unit = { id ->
        isNotesOnlyView = false
        isTimelineExpanded = true
        scope.launch {
            delay(350) // the timeline opens first, then there is something to scroll to
            try { waypointRequesters[id]?.bringIntoView() } catch (e: Exception) { /* not on screen yet: the tap simply opens the timeline */ }
            highlightedWaypoint = id
            delay(1_600)
            if (highlightedWaypoint == id) highlightedWaypoint = null
        }
    }
    var isMenuOpen by remember { mutableStateOf(false) }
    var isAdjustOpen by remember { mutableStateOf(false) }
    var isSplitOpen by remember { mutableStateOf(false) }
    val sharer = com.oblutack.timenote.core.LocalTextSharer.current
    val cardSharer = LocalCardSharer.current
    val cardStyle = CardStyle(
        background = TnTheme.colors.background.toArgb(),
        text = TnTheme.colors.onBackground.toArgb(),
        textMuted = TnTheme.colors.onBackgroundMuted.toArgb(),
        work = (timenote?.tags?.identityColor(TnTheme.colors.untagged) ?: TnTheme.colors.untagged).toArgb(),
        pause = TnTheme.colors.pause.toArgb(),
        accent = DefaultAccentColor.toArgb()
    )
    val sessionPendingDelete by viewModel.sessionPendingDelete.collectAsState()
    val descendantCount by viewModel.descendantCount.collectAsState()

    val cleanDescription = timenote?.description?.let { if (it.contains("waypoints recorded")) "" else it } ?: ""
    var optimisticDescription by remember(timenote?.id) { mutableStateOf<String?>(null) }
    val displayDescription = optimisticDescription ?: cleanDescription
    // Once the database value catches up with the optimistic one, go back to showing the database
    // value, so later changes (e.g. checkbox toggles) are not hidden behind a stale local copy.
    androidx.compose.runtime.LaunchedEffect(cleanDescription) {
        if (optimisticDescription == cleanDescription) optimisticDescription = null
    }
    var isEditingDescription by remember { mutableStateOf(false) }
    // The text being edited in place. It follows the saved text only while nothing is being edited, so saving as you type
    // never moves the cursor.
    var descriptionText by remember(timenoteId) { mutableStateOf(TextFieldValue(text = cleanDescription, selection = TextRange(cleanDescription.length))) }
    val editHistory = remember(timenoteId) { com.oblutack.timenote.feature_history.domain.EditHistory(now = { getCurrentTimeMillis() }) }
    var historyTick by remember { mutableStateOf(0) } // changes when undo/redo availability may have changed
    val startEditing = {
        editHistory.reset(com.oblutack.timenote.feature_history.domain.TextEdit(descriptionText.text, descriptionText.selection.end, descriptionText.selection.start))
        historyTick++
        isEditingDescription = true
    }
    LaunchedEffect(cleanDescription, isEditingDescription) {
        if (!isEditingDescription && descriptionText.text != cleanDescription) {
            descriptionText = TextFieldValue(text = cleanDescription, selection = TextRange(cleanDescription.length))
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isEditingDescription) {
        if (isEditingDescription) {
            focusRequester.requestFocus()
        }
    }
    val scrollState = androidx.compose.foundation.rememberScrollState()
    val useMonochromeNodes by settingsRepository.useMonochromeNodesFlow.collectAsState(initial = true)

    if (timenote == null) {
        Box(modifier = Modifier.fillMaxSize().background(BackgroundDark), contentAlignment = Alignment.Center) {
            Text("Timenote not found", color = TextPrimary)
        }
        return
    }

    val currentFolder = folders.find { it.id == timenote.folderId }

    // --- 1. Date & Time Formatting ---
    // Safely parse the timestamp. If it's 0 (from old mock data), fallback to current time
    val validTimestamp = if (timenote.createdAt > 0L) timenote.createdAt else getCurrentTimeMillis()
    val instant = Instant.fromEpochMilliseconds(validTimestamp)
    val dateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())

    // "Wed 25 Nov · 6:40 – 7:28 PM": the session is saved when it ends, so the start is the end minus focus and breaks
    val header = sessionHeader(
        createdAtMillis = validTimestamp,
        activeSeconds = timenote.activeSeconds,
        pauseSeconds = timenote.pauseSeconds,
        zone = TimeZone.currentSystemDefault(),
        currentYear = Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault()).year
    )

    // --- 2. Work vs Pause Breakdown Math ---
    val totalSeconds = timenote.activeSeconds + timenote.pauseSeconds

    // Protect against division by zero
    val workRatio = if (totalSeconds > 0) timenote.activeSeconds.toFloat() / totalSeconds.toFloat() else 1f
    val pauseRatio = if (totalSeconds > 0) timenote.pauseSeconds.toFloat() / totalSeconds.toFloat() else 0f

    // Round the first value mathematically, then subtract from 100 to guarantee a perfect 100% total
    val workPercent = if (totalSeconds > 0) kotlin.math.round(workRatio * 100).toInt() else 100
    val pausePercent = if (totalSeconds > 0) 100 - workPercent else 0

    val allTags by sessionRepository.tags.collectAsState()
    var isEditTagsSheetOpen by remember { mutableStateOf(false) }
    var tempSelectedTags by remember(timenote?.tags) { mutableStateOf(timenote?.tags ?: emptyList()) }

    val enableBlur by settingsRepository.enableBackgroundBlurFlow.collectAsState(initial = true)

    // Check if ANY popup is open on the Details screen
    val isPopupOpen = isFolderDialogOpen || isEditTagsSheetOpen

    val blurRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (enableBlur && isPopupOpen) 16.dp else 0.dp,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "DetailsBlur"
    )

    val enableHaptics by settingsRepository.enableHapticsFlow.collectAsState(initial = true)
    val haptic = LocalHapticFeedback.current


    // What is typed is saved shortly after the last key, and once more when editing ends or the screen is left
    val latestText = androidx.compose.runtime.rememberUpdatedState(descriptionText.text)
    val latestSaved = androidx.compose.runtime.rememberUpdatedState(cleanDescription)
    val saveEdited = {
        val typed = latestText.value
        if (typed != latestSaved.value) {
            sessionRepository.updateTimenoteDescription(timenoteId, typed)
            optimisticDescription = typed
        }
    }
    LaunchedEffect(descriptionText.text, isEditingDescription) {
        if (isEditingDescription && descriptionText.text != cleanDescription) {
            delay(600)
            saveEdited()
        }
    }
    androidx.compose.runtime.DisposableEffect(timenoteId) { onDispose { if (isEditingDescription) saveEdited() } }
    com.oblutack.timenote.ui.components.BackPress(enabled = isEditingDescription) { saveEdited(); isEditingDescription = false }

    // The bottom navigation sits under this screen, so the keyboard's own height would lift the bar too far: lift it by the part of
    // the keyboard that actually covers this screen
    var boxBottomPx by remember { mutableStateOf(0) }
    val imeBottomPx = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    val windowHeightPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val keyboardOverlapPx = if (imeBottomPx == 0) 0 else (boxBottomPx - (windowHeightPx - imeBottomPx)).coerceAtLeast(0)
    Box(modifier = Modifier.fillMaxSize().background(BackgroundDark).onGloballyPositioned { boxBottomPx = (it.positionInWindow().y + it.size.height).toInt() }) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .blur(radius = blurRadius)
            .verticalScroll(scrollState)
            .padding(top = 24.dp, start = 24.dp, end = 24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Timenote Details", color = TextSecondary, fontSize = TnType.Subtitle, modifier = Modifier.weight(1f))
            IconButton(onClick = { viewModel.toggleTimenotePin(timenote.id) }) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = if (timenote.isPinned) "Unpin" else "Pin",
                    tint = if (timenote.isPinned) DefaultAccentColor else TextSecondary
                )
            }
            Box {
                IconButton(onClick = { isMenuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More", tint = TextSecondary)
                }
                TnDropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                    TnMenuItem("Share as text", onClick = {
                        isMenuOpen = false
                        sharer.share(timenote.title, sessionAsText(timenote, currentFolder?.name, header))
                    })
                    TnMenuItem("Share as Markdown", onClick = {
                        isMenuOpen = false
                        sharer.share(timenote.title, sessionAsMarkdown(timenote, currentFolder?.name, header))
                    })
                    TnMenuItem("Share as picture", onClick = {
                        isMenuOpen = false
                        cardSharer.share(timenote.title, buildSessionCard(timenote, currentFolder?.name, header), cardStyle)
                    })
                    TnMenuItem("Duplicate", onClick = {
                        isMenuOpen = false
                        viewModel.duplicateTimenote(timenote.id)?.let(onTimenoteClick)
                    })
                    TnMenuItem("Show on graph", onClick = {
                        isMenuOpen = false
                        onShowOnGraph(timenote.id)
                    })
                    TnMenuItem("Adjust times", onClick = {
                        isMenuOpen = false
                        isAdjustOpen = true
                    })
                    TnMenuItem("Split session", onClick = {
                        isMenuOpen = false
                        isSplitOpen = true
                    })
                    TnMenuDivider()
                    TnMenuItem("Delete", tone = TnMenuTone.Danger, onClick = {
                        isMenuOpen = false
                        viewModel.requestDelete(timenote)
                        // With branches the screen first asks what should happen to them (below); otherwise it is done
                        if (viewModel.sessionPendingDelete.value == null) onBackClick()
                    })
                }
            }
        }

        // Where this session branched off from (F21)
        val parent = timenote.parentTimenoteId?.let { parentId -> allTimenotes.find { it.id == parentId } }
        if (timenote.parentTimenoteId != null) {
            val fromWaypoint = parent?.timelineEvents?.find { it.id == timenote.parentWaypointId }
            SymbolText(
                text = if (parent == null) "Branched from a session that is no longer here" else
                    "\u21b3 Branched from \u201c${parent.title.ifBlank { "Untitled session" }}\u201d" +
                        (fromWaypoint?.let { " at ${it.timestamp}" } ?: ""),
                color = if (parent == null) TextSecondary else TnTheme.colors.branch,
                fontSize = TnType.Body,
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .then(if (parent != null) Modifier.clickable(role = Role.Button) { onTimenoteClick(parent.id) } else Modifier)
            )
        }

        // The session this one continues (F11)
        if (timenote.continuesId != null) {
            val earlier = allTimenotes.find { it.id == timenote.continuesId && !it.isDeleted }
            SymbolText(
                text = if (earlier == null) "Continues a session that is no longer here" else
                    "\u21bb Continues \u201c${earlier.title.ifBlank { "Untitled session" }}\u201d",
                color = if (earlier == null) TextSecondary else TnTheme.colors.accent,
                fontSize = TnType.Body,
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .then(if (earlier != null) Modifier.clickable(role = Role.Button) { onTimenoteClick(earlier.id) } else Modifier)
            )
        }

        AnimatedContent(
            targetState = isEditingTitle,
            label = "TitleEditAnimation"
        ) { isEditing ->
            if (!isEditing) {
                Text(
                    text = timenote.title.ifBlank { "Untitled session" },
                    color = TextPrimary,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().sharedAcrossScreens(sessionTitleKey(timenote.id)).clickable(role = Role.Button) { isEditingTitle = true }
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(titleFocusRequester),
                        textStyle = TextStyle(fontSize = TnType.Headline, fontWeight = FontWeight.Bold, color = TextPrimary),
                        shape = TnShape.Medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceDark, unfocusedContainerColor = SurfaceDark,
                            focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            isEditingTitle = false
                            titleText = TextFieldValue(timenote.title, TextRange(timenote.title.length))
                        }) { Text("Cancel", color = TextSecondary) }

                        TextButton(onClick = {
                            sessionRepository.updateTimenoteTitle(timenote.id, titleText.text)
                            isEditingTitle = false
                        }) { Text("Save", color = DefaultAccentColor) }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Folder Pill
        Box(
            modifier = Modifier
                .clip(TnShape.Pill)
                .clickable(role = Role.Button) { isFolderDialogOpen = true }
                .background(currentFolder?.color?.copy(alpha = 0.2f) ?: SurfaceDark)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (currentFolder == null) "Unassigned" else currentFolder.name,
                color = currentFolder?.color ?: TextSecondary,
                fontSize = TnType.Body,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = header.oneLine,
            color = TextSecondary,
            fontSize = TnType.Body,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(text = timenote.duration, color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.BodyLarge)
        Spacer(modifier = Modifier.height(4.dp))
        if (shown(ShownItem.DetailFocusBreaks)) Text(
            text = "Focus ${formatDuration(timenote.activeSeconds)} · Breaks ${formatDuration(timenote.pauseSeconds)}",
            color = TextSecondary,
            fontFamily = TnTheme.mono,
            fontSize = TnType.Caption
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 1. Work vs Pause Breakdown Bar
        // --- Define the Colors ---
        val workColor = timenote.tags.identityColor(TnTheme.colors.untagged)
        val pauseColor = TnTheme.colors.pause

        // --- 1. The session in time: work, breaks and notes in the order they happened (I5) ---
        val strip = remember(timenote.timelineEvents, timenote.activeSeconds, timenote.pauseSeconds) {
            buildSessionStrip(timenote.timelineEvents, (timenote.activeSeconds + timenote.pauseSeconds).toLong(), roundToMinute = false)
        }
        val markers = remember(timenote.timelineEvents) { stripMarkers(timenote.timelineEvents) }
        if (shown(ShownItem.DetailStrip)) {
            if (strip.segments.isNotEmpty()) {
                SessionStripBar(strip, markers, workColor, pauseColor, onMarkerClick = jumpToWaypoint)
            } else {
                // a session too short to cut: the two totals side by side, as before
                Row(modifier = Modifier.fillMaxWidth().height(8.dp).clip(TnShape.Pill)) {
                    Box(modifier = Modifier.weight(workRatio.coerceAtLeast(0.01f)).fillMaxHeight().background(workColor))
                    Box(modifier = Modifier.weight(pauseRatio.coerceAtLeast(0.01f)).fillMaxHeight().background(pauseColor))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // --- 2. The Legend (Text & Dots) ---
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Work Legend
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(workColor))
                Spacer(modifier = Modifier.width(6.dp))
                Text("$workPercent% Work", color = TextSecondary, fontSize = TnType.Caption)

                Spacer(modifier = Modifier.width(12.dp))

                // Pause Legend
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(pauseColor))
                Spacer(modifier = Modifier.width(6.dp))
                Text("$pausePercent% Pause", color = TextSecondary, fontSize = TnType.Caption)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Start the next piece of the same work: title, folder, tags and the open checklist items come along
        androidx.compose.material3.OutlinedButton(
            onClick = { onContinueClick(timenote.id) },
            border = androidx.compose.foundation.BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Continue this session")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // What the person said about the session: intention and whether it happened, rating, reflection (tap to change)
        var reviewSheetOpen by remember { mutableStateOf(false) }
        val hasReview = timenote.intention != null || timenote.rating != null || timenote.reflection != null || timenote.energy != null
        if (!shown(ShownItem.DetailReview)) {
            // hidden in Customize
        } else if (hasReview) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TnShape.Medium)
                    .background(SurfaceDark)
                    .clickable(role = Role.Button) { reviewSheetOpen = true }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                reviewLines(timenote).forEach { line ->
                    Text(line, color = TextPrimary, fontSize = TnType.Body)
                }
            }
        } else {
            androidx.compose.material3.TextButton(onClick = { reviewSheetOpen = true }) {
                Text("+ Intention, rating, reflection", color = TextSecondary)
            }
        }
        if (reviewSheetOpen) {
            ReviewSheet(timenote = timenote, onDismiss = { reviewSheetOpen = false }, onSave = { intention, outcome, rating, reflection, energy ->
                sessionRepository.updateTimenoteReview(timenote.id, intention, outcome, rating, reflection)
                sessionRepository.updateTimenoteEnergy(timenote.id, energy)
                reviewSheetOpen = false
            })
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- Other versions of the text (only when two devices edited it at the same time) ---
        val textConflicts by viewModel.textConflicts.collectAsState()
        TextConflictBanner(
            conflicts = textConflicts.filter { it.noteId == timenoteId },
            onRestore = { viewModel.restoreTextConflict(timenoteId, it) },
            onDismiss = { viewModel.dismissTextConflict(timenoteId, it) }
        )

        // --- 2. Description Section ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 80.dp)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { if (!isEditingDescription) startEditing() }
                .padding(vertical = 16.dp)
        ) {
            if (isEditingDescription) {
                InlineDescriptionEditor(
                    value = descriptionText,
                    onValueChange = { new ->
                        val old = descriptionText
                        var result = new
                        val cursorNow = new.selection.end
                        val fixed =
                            if (new.selection.collapsed && com.oblutack.timenote.feature_history.domain.isEnterTyped(old.text, new.text, cursorNow))
                                com.oblutack.timenote.feature_history.domain.continueListOnEnter(new.text, cursorNow)
                            else com.oblutack.timenote.feature_history.domain.removeDamagedMention(old.text, new.text, cursorNow)
                        if (fixed != null) result = TextFieldValue(fixed.text, TextRange(fixed.cursor))
                        descriptionText = result
                        editHistory.changed(com.oblutack.timenote.feature_history.domain.TextEdit(result.text, result.selection.end, result.selection.start))
                        historyTick++
                    },
                    accent = timenote.tags.identityColor(DefaultAccentColor),
                    focusRequester = focusRequester
                )
            } else if (displayDescription.isBlank()) {
                Text("Tap to add a description...", color = TextSecondary)
            } else {
                // links, mentions and ticked boxes are pressable, so without a tag they use the accent
                val dynamicAccentColor = timenote?.tags.orEmpty().identityColor(DefaultAccentColor)
                val lines = displayDescription.split("\n")

                // Render line-by-line as Compose Blocks
                Column(modifier = Modifier.fillMaxWidth()) {
                    lines.forEachIndexed { lineIndex, line ->
                        val trimmed = line.trimStart()
                        val isUnchecked = trimmed.startsWith("- [ ]")
                        val isChecked = trimmed.startsWith("- [x]", ignoreCase = true)
                        val isBullet = trimmed.startsWith("- ") && !isUnchecked && !isChecked

                        when {
                            // 1. RENDER NATIVE CHECKBOXES
                            isUnchecked || isChecked -> {
                                val content = line.substringAfter("] ")
                                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 4.dp)) {
                                    Icon(
                                        imageVector = if (isChecked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = "Checkbox",
                                        tint = if (isChecked) dynamicAccentColor else TextSecondary,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clickable(
                                                role = Role.Checkbox,
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                val newLines = lines.toMutableList()
                                                newLines[lineIndex] = if (isChecked) line.replaceFirst(Regex("\\[[xX]\\]"), "[ ]") else line.replaceFirst("[ ]", "[x]")
                                                val toggled = newLines.joinToString("\n")
                                                optimisticDescription = toggled
                                                sessionRepository.updateTimenoteDescription(timenote.id, toggled)
                                            }
                                    )
                                    Spacer(Modifier.width(8.dp))

                                    // Auto-strikethrough if checked!
                                    val textToParse = if (isChecked) "~~$content~~" else content
                                    val annotatedText = com.oblutack.timenote.core.parseMarkdownToAnnotatedString(textToParse, dynamicAccentColor, TextPrimary)

                                    ClickableText(
                                        text = annotatedText,
                                        modifier = Modifier.fillMaxWidth(),
                                        style = TextStyle(color = if (isChecked) TextSecondary else TextPrimary, fontSize = TnType.BodyLarge, lineHeight = 24.sp),
                                        onClick = { offset ->
                                            val annotations = annotatedText.getStringAnnotations(tag = "MENTION", start = offset, end = offset)
                                            if (annotations.isNotEmpty()) onTimenoteClick(annotations.first().item)
                                            else startEditing()
                                        }
                                    )
                                }
                            }

                            // 2. RENDER NATIVE BULLET POINTS
                            isBullet -> {
                                val content = line.substringAfter("- ")
                                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 2.dp)) {
                                    Text("•", color = TextPrimary, fontSize = TnType.Subtitle, modifier = Modifier.padding(end = 8.dp))
                                    val annotatedText = com.oblutack.timenote.core.parseMarkdownToAnnotatedString(content, dynamicAccentColor, TextPrimary)
                                    ClickableText(
                                        text = annotatedText,
                                        modifier = Modifier.fillMaxWidth(),
                                        style = TextStyle(color = TextPrimary, fontSize = TnType.BodyLarge, lineHeight = 24.sp),
                                        onClick = { offset ->
                                            val annotations = annotatedText.getStringAnnotations(tag = "MENTION", start = offset, end = offset)
                                            if (annotations.isNotEmpty()) onTimenoteClick(annotations.first().item)
                                            else startEditing()
                                        }
                                    )
                                }
                            }

                            // 3. RENDER NORMAL TEXT
                            else -> {
                                val annotatedText = com.oblutack.timenote.core.parseMarkdownToAnnotatedString(line, dynamicAccentColor, TextPrimary)
                                ClickableText(
                                    text = annotatedText,
                                    modifier = Modifier.fillMaxWidth(),
                                    style = TextStyle(color = TextPrimary, fontSize = TnType.BodyLarge, lineHeight = 24.sp),
                                    onClick = { offset ->
                                        val annotations = annotatedText.getStringAnnotations(tag = "MENTION", start = offset, end = offset)
                                        if (annotations.isNotEmpty()) onTimenoteClick(annotations.first().item)
                                        else startEditing()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        VoiceNotesSection(
            voiceNotes = timenote.voiceNotes,
            isExpanded = isVoiceNotesExpanded,
            onToggleExpanded = { isVoiceNotesExpanded = !isVoiceNotesExpanded },
            playingAudioPath = playingAudioPath,
            isRecording = recordingTimenoteId == timenote.id,
            enableHaptics = enableHaptics,
            onPlay = { viewModel.playAudio(it) },
            onDelete = { viewModel.deleteVoiceNote(timenote.id, it) },
            // The microphone is asked for here, the first time; a "no" ends in the usual hint below the button
            onStartRecording = { permissions.microphone { viewModel.startRecordingForTimenote(timenote.id) } },
            onStopRecording = { viewModel.stopRecordingForTimenote() },
            micUnavailable = micUnavailable,
            downloadingAudio = downloadingAudio,
            audioMessage = audioMessage,
            onDismissAudioMessage = { viewModel.dismissAudioMessage() },
            playback = playbackState,
            playbackActions = playbackActions
        )

        Spacer(modifier = Modifier.height(24.dp))


        // --- TAGS SECTION ---
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(timenote.tags) { tag ->
                Box(
                    modifier = Modifier
                        .clip(TnShape.Pill)
                        .border(1.dp, tag.color, TnShape.Pill)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(text = tag.name, color = tag.color, fontSize = TnType.Body)
                }
            }
            // The tiny Edit Button at the end of the row!
            item {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceDark)
                        .clickable(role = Role.Button) {
                            tempSelectedTags = timenote.tags // Reset temp state
                            isEditTagsSheetOpen = true
                        }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Tags", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))


        // 3. Collapsible Timeline (Accordion)
        val rotation by animateFloatAsState(targetValue = if (isTimelineExpanded) 180f else 0f)
        val textNotes = timenote.timelineEvents.filter { it.type == EventType.NOTE }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Small)
                .clickable(role = Role.Button) { isTimelineExpanded = !isTimelineExpanded }
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SESSION TIMELINE",
                color = TextSecondary,
                fontSize = TnType.Caption,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${timenote.timelineEvents.size} WAYPOINTS",
                    color = TextSecondary,
                    fontSize = TnType.Caption,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle Timeline",
                    tint = TextSecondary,
                    modifier = Modifier.rotate(if (isTimelineExpanded) 180f else 0f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2. THE EXPANDED CONTENT (Tabs + List)
        AnimatedVisibility(visible = isTimelineExpanded) {
            Column(modifier = Modifier.fillMaxWidth()) {

                // --- MINI TABS (Timeline vs Notes) ---
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                        .clip(TnShape.Pill) // Fully rounded pill
                        .border(1.dp, TextSecondary.copy(alpha = 0.2f), TnShape.Pill) // Ghost border
                        .padding(4.dp), // Padding inside the border so the active tab floats
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val activeBg = SurfaceDark // Or TnTheme.colors.surfaceRaised if you want it slightly lighter

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(TnShape.Pill)
                            .background(if (!isNotesOnlyView) activeBg else Color.Transparent)
                            .clickable(role = Role.Button) {
                                if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                isNotesOnlyView = false
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Timeline",
                            color = if (!isNotesOnlyView) TextPrimary else TextSecondary,
                            fontSize = TnType.Label,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(TnShape.Pill)
                            .background(if (isNotesOnlyView) activeBg else Color.Transparent)
                            .clickable(role = Role.Button) {
                                if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                isNotesOnlyView = true
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Notes Only",
                            color = if (isNotesOnlyView) TextPrimary else TextSecondary,
                            fontSize = TnType.Label,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                // -------------------------------------

                // --- THE ACTUAL LISTS ---
                if (!isNotesOnlyView) {
                    // TIMELINE VIEW
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                        // The + that branches sits beside notes, so the tip waits for a session that has one
                        if (timenote.timelineEvents.any { it.type == com.oblutack.timenote.feature_timer.domain.EventType.NOTE }) {
                            com.oblutack.timenote.ui.components.TipCard(
                                tipId = com.oblutack.timenote.feature_welcome.TipIds.BRANCH,
                                title = "Branch from a note",
                                text = "Tap the + beside a note to start a new session that grows out of it. The two stay linked.",
                                modifier = Modifier.padding(bottom = 16.dp)
                            )
                        }
                        timenote.timelineEvents.forEachIndexed { index, event ->
                            Box(
                                modifier = Modifier
                                    .bringIntoViewRequester(waypointRequesters.getOrPut(event.id) { BringIntoViewRequester() })
                                    .clip(TnShape.Small)
                                    .background(if (event.id == highlightedWaypoint) DefaultAccentColor.copy(alpha = 0.14f) else Color.Transparent)
                            ) {
                            TimenoteTimelineItem(
                                event = event,
                                isLastItem = index == timenote.timelineEvents.size - 1,
                                useMonochrome = useMonochromeNodes,
                                playingAudioPath = playingAudioPath,
                                onPlayAudioClick = { viewModel.playAudio(it) },
                                onToggleHighlight = { sessionRepository.setWaypointHighlighted(timenote.id, event.id, !event.highlighted) },
                                onBranchClick = {
                                    scope.launch { settingsRepository.markTipSeen(com.oblutack.timenote.feature_welcome.TipIds.BRANCH) }
                                    onBranchClick(timenote.id, event.id)
                                },
                                childNotes = childTimenotes,
                                onChildClick = onTimenoteClick,
                                playback = playbackState,
                                playbackActions = playbackActions
                            )
                            }
                        }
                    }
                } else {
                    // NOTES ONLY VIEW
                    if (textNotes.isEmpty()) {
                        Text(
                            text = "No written notes in this session.",
                            color = TextSecondary,
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            val stripeFallback = TnTheme.colors.untagged
                            textNotes.forEach { note ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(color = SurfaceDark, shape = TnShape.Small)
                                        .padding(start = 2.dp) // Space for the solid border
                                        .background(color = SurfaceDark)
                                        .drawBehind {
                                            val strokeWidth = 4.dp.toPx()
                                            drawLine(
                                                color = note.color ?: stripeFallback,
                                                start = Offset(x = 0f, y = 0f),
                                                end = Offset(x = 0f, y = size.height),
                                                strokeWidth = strokeWidth
                                            )
                                        }
                                        .padding(12.dp)
                                ) {
                                    Text(text = note.title, color = TextPrimary, fontSize = TnType.BodyLarge)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = note.timestamp, color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.Caption)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (childTimenotes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            Text("BRANCHES", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            childTimenotes.forEach { child ->
                val fromWaypoint = timenote.timelineEvents.find { it.id == child.parentWaypointId }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(TnShape.Small)
                        .background(SurfaceDark)
                        .clickable(role = Role.Button) { onTimenoteClick(child.id) }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(child.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.BodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (fromWaypoint != null) {
                            Text("from ${fromWaypoint.timestamp}", color = TnTheme.colors.branch, fontSize = TnType.Caption)
                        }
                    }
                    Text(child.duration, color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.Body)
                }
            }
        }

        // The sessions that continue this one
        val continuations = allTimenotes.filter { it.continuesId == timenote.id && !it.isDeleted }.sortedBy { it.createdAt }
        if (continuations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            Text("CONTINUED IN", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            continuations.forEach { next ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(TnShape.Small)
                        .background(SurfaceDark)
                        .clickable(role = Role.Button) { onTimenoteClick(next.id) }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(next.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.BodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Text(next.duration, color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.Body)
                }
            }
        }

        // Which other sessions mention this one: the mentions work both ways
        val backlinks = remember(allTimenotes, timenoteId) {
            findBacklinks(
                targetId = timenoteId,
                sessions = allTimenotes,
                zone = TimeZone.currentSystemDefault(),
                currentYear = Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault()).year
            )
        }
        if (backlinks.isNotEmpty() && shown(ShownItem.DetailMentions)) {
            Spacer(modifier = Modifier.height(24.dp))
            Text("MENTIONED IN", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            backlinks.forEach { link ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(TnShape.Small)
                        .background(SurfaceDark)
                        .clickable(role = Role.Button) { onTimenoteClick(link.sessionId) }
                        .padding(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(link.title, color = TextPrimary, fontSize = TnType.BodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Text(link.dateText, color = TextSecondary, fontSize = TnType.Caption)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(link.snippet, color = TextSecondary, fontSize = TnType.Body, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (isEditingDescription) {
        val apply: (com.oblutack.timenote.feature_history.domain.TextEdit) -> Unit = { e ->
            descriptionText = TextFieldValue(e.text, TextRange(e.anchor, e.cursor))
            editHistory.changed(e, separate = true)
            historyTick++
        }
        val current = com.oblutack.timenote.feature_history.domain.TextEdit(descriptionText.text, descriptionText.selection.end, descriptionText.selection.start)
        // "@" with some letters: the other sessions that match are offered
        val cursor = descriptionText.selection.start.coerceIn(0, descriptionText.text.length)
        val beforeCursor = descriptionText.text.substring(0, cursor)
        val at = beforeCursor.lastIndexOf('@')
        val mentionQuery = if (at != -1) beforeCursor.substring(at + 1).takeIf { !it.contains("\n") && !it.contains("]") && it.length < 30 } else null
        val suggestions = if (mentionQuery == null) emptyList() else allTimenotes.filter { it.id != timenoteId && it.title.contains(mentionQuery, ignoreCase = true) }.take(4)
        @Suppress("UNUSED_EXPRESSION") historyTick
        EditorBar(
            suggestions = suggestions,
            canUndo = editHistory.canUndo,
            canRedo = editHistory.canRedo,
            onBold = { apply(com.oblutack.timenote.feature_history.domain.toggleWrap(current, "**")) },
            onItalic = { apply(com.oblutack.timenote.feature_history.domain.toggleWrap(current, "_")) },
            onHeading = { apply(com.oblutack.timenote.feature_history.domain.toggleLinePrefix(current, "# ")) },
            onChecklist = { apply(com.oblutack.timenote.feature_history.domain.toggleLinePrefix(current, "- [ ] ")) },
            onBullet = { apply(com.oblutack.timenote.feature_history.domain.toggleLinePrefix(current, "- ")) },
            onUndo = { editHistory.undo()?.let { descriptionText = TextFieldValue(it.text, TextRange(it.anchor, it.cursor)); historyTick++ } },
            onRedo = { editHistory.redo()?.let { descriptionText = TextFieldValue(it.text, TextRange(it.anchor, it.cursor)); historyTick++ } },
            onPickSuggestion = { picked ->
                val insert = "@[${picked.title}](${picked.id}) "
                val t = descriptionText.text
                val e = com.oblutack.timenote.feature_history.domain.TextEdit(t.substring(0, at) + insert + t.substring(cursor), at + insert.length)
                apply(e)
            },
            onDone = { saveEdited(); isEditingDescription = false },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = with(androidx.compose.ui.platform.LocalDensity.current) { keyboardOverlapPx.toDp() })
        )
    }
    } // Box

    if (sessionPendingDelete != null) {
        DeleteBranchSheet(
            descendantCount = descendantCount,
            onDeleteAll = { viewModel.confirmDelete(cascade = true); onBackClick() },
            onDeleteOnly = { viewModel.confirmDelete(cascade = false); onBackClick() },
            onCancel = { viewModel.cancelDelete() }
        )
    }

    if (isAdjustOpen) {
        AdjustTimesSheet(
            session = timenote,
            zone = TimeZone.currentSystemDefault(),
            nowMillis = getCurrentTimeMillis(),
            onSave = { start, end ->
                sessionRepository.retimeTimenote(timenote.id, start, end)
                isAdjustOpen = false
            },
            onDismiss = { isAdjustOpen = false }
        )
    }

    if (isSplitOpen) {
        SplitSessionSheet(
            session = timenote,
            onSplit = { at ->
                sessionRepository.splitTimenote(timenote.id, at)
                isSplitOpen = false
            },
            onDismiss = { isSplitOpen = false }
        )
    }

    if (isFolderDialogOpen) {
        FolderPickerSheet(
            folders = folders,
            currentFolderId = timenote.folderId,
            onAssign = {
                sessionRepository.assignFolderToTimenote(timenote.id, it)
                isFolderDialogOpen = false
            },
            onDismiss = { isFolderDialogOpen = false }
        )
    }
    if (isEditTagsSheetOpen) {
        EditTagsSheet(
            allTags = allTags,
            selected = tempSelectedTags,
            onToggle = { tag ->
                tempSelectedTags = if (tempSelectedTags.any { it.id == tag.id }) {
                    tempSelectedTags.filter { it.id != tag.id }
                } else {
                    tempSelectedTags + tag
                }
            },
            onSave = {
                sessionRepository.updateTimenoteTags(timenote.id, tempSelectedTags)
                isEditTagsSheetOpen = false
            },
            onDismiss = { isEditTagsSheetOpen = false }
        )
    }
}

/** Add or change what a saved session says about itself: intention, whether it happened, a rating, a reflection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSheet(
    timenote: Timenote,
    onDismiss: () -> Unit,
    onSave: (String?, IntentionOutcome?, Int?, String?, Int?) -> Unit
) {
    var intention by remember { mutableStateOf(timenote.intention ?: "") }
    var outcome by remember { mutableStateOf(timenote.intentionOutcome) }
    var rating by remember { mutableStateOf(timenote.rating) }
    var reflection by remember { mutableStateOf(timenote.reflection ?: "") }
    var energy by remember { mutableStateOf(timenote.energy) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("How it went", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            ReviewFields(
                intention = intention,
                editableIntention = true,
                onIntentionChange = { intention = it },
                outcome = outcome,
                onOutcome = { outcome = if (outcome == it) null else it },
                rating = rating,
                onRating = { rating = if (rating == it) null else it },
                reflection = reflection,
                onReflection = { reflection = it },
                fieldBackground = BackgroundDark
            )
            // Energy is off until asked for in Settings; a session that has it can still be corrected
            val askEnergy by com.oblutack.timenote.di.LocalAppContainer.current.settingsRepository.askEnergyFlow.collectAsState(initial = false)
            if (askEnergy || timenote.energy != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Energy at the start", color = TextSecondary, fontSize = TnType.Caption)
                Spacer(modifier = Modifier.height(6.dp))
                com.oblutack.timenote.ui.components.EnergyPicker(level = energy, onPick = { energy = if (energy == it) null else it })
            }
            Spacer(modifier = Modifier.height(24.dp))
            androidx.compose.material3.Button(
                onClick = { onSave(intention, outcome, rating, reflection, energy) },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Save") }
        }
    }
}
