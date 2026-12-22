package com.oblutack.timenote.feature_settings.presentation

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.Palette
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import kotlinx.datetime.isoDayNumber
import androidx.compose.foundation.combinedClickable
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.LocalPlatformTheme
import com.oblutack.timenote.ui.theme.ThemeMode
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import com.oblutack.timenote.core.OPEN_SOURCE_LIBRARIES
import com.oblutack.timenote.core.PRIVACY_POLICY_URL
import com.oblutack.timenote.core.bugReportLink
import com.oblutack.timenote.core.describeLastBackup
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.di.settingsViewModel
import com.oblutack.timenote.di.LocalAppContainer
import androidx.compose.material.icons.filled.Share
import com.oblutack.timenote.backup.BackupStatus
import com.oblutack.timenote.backup.rememberBackupLauncher
import com.oblutack.timenote.drive.DriveDebugPanel
import com.oblutack.timenote.drive.isDebugBuild
import com.oblutack.timenote.sync.FeatureFlags
import com.oblutack.timenote.di.syncSettingsViewModel

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onCustomizeClick: () -> Unit = {},
    viewModel: SettingsViewModel = settingsViewModel()
) {
    val settingsRepository = LocalAppContainer.current.settingsRepository
    val useMonochromeNodes by viewModel.useMonochromeNodes.collectAsState()
    val enableBackgroundBlur by viewModel.enableBackgroundBlur.collectAsState()
    val enableHaptics by viewModel.enableHaptics.collectAsState()
    val customColors by viewModel.customColors.collectAsState()

    var isColorPickerOpen by remember { mutableStateOf(false) }
    var isExportSheetOpen by remember { mutableStateOf(false) }
    var isImportSheetOpen by remember { mutableStateOf(false) }
    var colorToRemove by remember { mutableStateOf<Long?>(null) }
    val pickerStartColor = Palette.Blue
    var tempPickedColor by remember { mutableStateOf(pickerStartColor) }

    val enableBlur by settingsRepository.enableBackgroundBlurFlow.collectAsState(initial = true)

    val backupRunner = LocalAppContainer.current.backupRunner
    val backupStatus by backupRunner.status.collectAsState()
    val backupLauncher = rememberBackupLauncher(backupRunner)

    val uriHandler = LocalUriHandler.current
    val appInfo = LocalAppContainer.current.appInfo
    var isHelpSheetOpen by remember { mutableStateOf(false) }
    var isLicensesOpen by remember { mutableStateOf(false) }

    val blurRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (enableBlur && (isColorPickerOpen || isHelpSheetOpen)) 16.dp else 0.dp, // <-- ADDED isHelpSheetOpen
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "SettingsBlur"
    )

    val haptic = LocalHapticFeedback.current

    val scrollState = androidx.compose.foundation.rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .blur(radius = blurRadius)
            .verticalScroll(scrollState)
            .padding(24.dp)
    ) {
        // --- TOP BAR ---
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Settings", color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
        }

        // --- CUSTOMIZE: what each screen shows ---
        Row(
            modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).clickable(role = Role.Button, onClick = onCustomizeClick).padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Customize", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Show or hide parts of Insights, History, the timer and the session details.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Text("\u203A", color = TextSecondary, fontSize = TnType.Title)
        }
        Spacer(modifier = Modifier.height(32.dp))

        // --- APPEARANCE: theme ---
        val themeMode by viewModel.themeMode.collectAsState()
        val dynamicColors by viewModel.dynamicColors.collectAsState()
        AppearanceSection(
            themeMode = themeMode ?: ThemeMode.Dark,
            onThemeMode = viewModel::setThemeMode,
            dynamicColors = dynamicColors,
            onDynamicColors = viewModel::setDynamicColors,
            dynamicColorsAvailable = LocalPlatformTheme.current.supportsDynamicColors
        )

        // --- PREFERENCES ---
        Text("TIMELINE APPEARANCE", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Monochrome Start/End Nodes", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Forces start/end nodes to be white/gray.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = useMonochromeNodes,
                onCheckedChange = { viewModel.toggleMonochromeNodes(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Dynamic Background Blur", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Smoothly blurs the app background when menus open.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = enableBackgroundBlur,
                onCheckedChange = { viewModel.toggleBackgroundBlur(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Haptic Feedback", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Vibrate on button presses and timer actions.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = enableHaptics,
                onCheckedChange = { viewModel.toggleHaptics(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- SESSION NOTIFICATION ON THE LOCK SCREEN ---
        val showOnLockScreen by viewModel.showSessionOnLockScreen.collectAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Session details on the lock screen", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Off: a locked phone only says a session is running, without its title.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = showOnLockScreen,
                onCheckedChange = { viewModel.setShowSessionOnLockScreen(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- APP LOCK ---
        val appLock by viewModel.appLock.collectAsState()
        val locker = com.oblutack.timenote.core.LocalAppLocker.current
        var lockNotice by remember { mutableStateOf<String?>(null) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text("App lock", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    lockNotice ?: "Opening Timenote asks for your fingerprint, face or screen lock, after the app was out of sight for a minute. A running session keeps running.",
                    color = if (lockNotice != null) TnTheme.colors.danger else TextSecondary,
                    fontSize = TnType.Caption
                )
            }
            Switch(
                checked = appLock,
                onCheckedChange = { want ->
                    lockNotice = null
                    if (want && !locker.isAvailable()) {
                        lockNotice = "Set a screen lock (PIN, pattern, fingerprint or face) on your phone first."
                    } else {
                        // turning it on or off needs the phone's own unlock, so a borrowed open phone cannot change it
                        locker.authenticate(if (want) "Turn on App lock" else "Turn off App lock") { ok -> if (ok) viewModel.setAppLock(want) }
                    }
                },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- BREAK COACH ---
        val breakCoach by viewModel.breakCoach.collectAsState()
        val breakSuggestions by viewModel.breakSuggestions.collectAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Break coach", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("On a break: a countdown (5, 10 or 15 minutes, by how long you worked), then a soft buzz and a note that it is over.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = breakCoach,
                onCheckedChange = { viewModel.setBreakCoach(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }
        if (breakCoach) {
            Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Suggestions during breaks", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("One short line, like Stand up and stretch.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = breakSuggestions,
                onCheckedChange = { viewModel.setBreakSuggestions(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val askEnergy by viewModel.askEnergy.collectAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TnShape.Card)
                .background(SurfaceDark)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Ask about my energy", color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Before a session: one tap, 1 to 5, how energetic you feel. Insights then show when you start with the most energy.", color = TextSecondary, fontSize = TnType.Caption)
            }
            Switch(
                checked = askEnergy,
                onCheckedChange = { viewModel.setAskEnergy(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        StreakRulesCard(
            rules = viewModel.streakRules.collectAsState().value,
            onMinMinutes = viewModel::setStreakMinMinutes,
            onToggleRestDay = viewModel::toggleStreakRestDay
        )

        Spacer(modifier = Modifier.height(32.dp))

        // --- REMINDERS ---
        Text("REMINDERS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))
        RemindersCard(settings = viewModel.reminders.collectAsState().value, onChange = viewModel::updateReminders)

        Spacer(modifier = Modifier.height(32.dp))

        // --- TIMER (only where the phone has Do Not Disturb to control) ---
        LocalAppContainer.current.doNotDisturb?.let { dnd ->
            val silence by viewModel.silenceDuringSessions.collectAsState()
            TimerSettingsSection(dnd = dnd, enabled = silence, onEnabled = viewModel::setSilenceDuringSessions)
            Spacer(modifier = Modifier.height(32.dp))
        }

        // --- CUSTOM COLOR PALETTE ---
        Text("CUSTOM COLOR PALETTE", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
        if (customColors.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Press and hold a colour to remove it.", color = TextSecondary.copy(alpha = 0.7f), fontSize = TnType.Caption)
        }
        Spacer(modifier = Modifier.height(16.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The "Add" Button
            item {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SurfaceDark)
                        .border(1.dp, TextSecondary.copy(alpha = 0.5f), CircleShape)
                        .clickable(role = Role.Button) { isColorPickerOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Color", tint = TextSecondary)
                }
            }

            // The Saved Colors
            items(customColors) { colorLong ->
                val color = Color(colorLong.toULong())
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(color)
                        .combinedClickable(onClick = {}, onLongClick = { colorToRemove = colorLong }),
                    contentAlignment = Alignment.Center
                ) {}
            }
        }

            Spacer(modifier = Modifier.height(32.dp))

            // --- SYNC WITH GOOGLE DRIVE (hidden in release builds until the release that ships sync) ---
            val syncViewModel = syncSettingsViewModel()
            val syncDrive = LocalAppContainer.current.driveSession
            if (syncViewModel != null && syncDrive != null && (isDebugBuild() || FeatureFlags.SYNC_UI_IN_RELEASE)) {
                SyncSettingsSection(syncViewModel, syncDrive)
                Spacer(modifier = Modifier.height(32.dp))
            }

            // --- BACKUP ---
            Text("BACKUP", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
            val lastBackupAt by settingsRepository.lastBackupAtFlow.collectAsState(initial = null)
            Spacer(modifier = Modifier.height(4.dp))
            Text(describeLastBackup(getCurrentTimeMillis(), lastBackupAt), color = TextSecondary.copy(alpha = 0.7f), fontSize = TnType.Caption)
            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TnShape.Card)
                    .background(SurfaceDark)
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { backupLauncher.export() }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = TextPrimary)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Export backup", color = TextPrimary, fontSize = TnType.BodyLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Save all timenotes, folders, tags and voice memos to one file. Keep it safe, for example in Google Drive.", color = TextSecondary, fontSize = TnType.Caption)
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BackgroundDark))

                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { isExportSheetOpen = true }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = TextPrimary)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Export sessions", color = TextPrimary, fontSize = TnType.BodyLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("A spreadsheet (CSV) or a Markdown document of all sessions, a folder or a tag. To read or analyse them elsewhere; for safekeeping use the backup.", color = TextSecondary, fontSize = TnType.Caption)
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BackgroundDark))

                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { isImportSheetOpen = true }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = TextPrimary)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Import sessions", color = TextPrimary, fontSize = TnType.BodyLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Bring in sessions from Toggl, Clockify or a Timenote export (CSV). They are added to what you have; nothing is changed.", color = TextSecondary, fontSize = TnType.Caption)
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BackgroundDark))

                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { backupLauncher.import() }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = TextPrimary)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Import backup", color = TextPrimary, fontSize = TnType.BodyLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Add everything from a backup file. Nothing on this device is deleted.", color = TextSecondary, fontSize = TnType.Caption)
                    }
                }
            }

            // --- DEVELOPER ONLY (debug builds) ---
            val driveSession = LocalAppContainer.current.driveSession
            if (driveSession != null && isDebugBuild()) {
                Spacer(modifier = Modifier.height(32.dp))
                DriveDebugPanel(driveSession)
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text("SUPPORT & FEEDBACK", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))

            // THE FIX: Wrap it all in a LazyColumn (or Column with weight) so it doesn't get squished!
            Column(modifier = Modifier.fillMaxWidth()) {

                // The Support Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TnShape.Card)
                        .background(SurfaceDark)
                        .padding(8.dp)
                ) {
                    // 1. Help & Tutorials
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { isHelpSheetOpen = true }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Info, contentDescription = "Help", tint = TextPrimary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Text("Help & Tutorials", color = TextPrimary, fontSize = TnType.BodyLarge)
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BackgroundDark))

                    // 2. Report a Bug
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) {
                            // the email already says which app and system version it is about
                            uriHandler.openUri(bugReportLink(appInfo))
                        }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Build, contentDescription = "Bug", tint = TextPrimary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Text("Report a Bug", color = TextPrimary, fontSize = TnType.BodyLarge)
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // --- ABOUT ---
                Text("ABOUT", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TnShape.Card)
                        .background(SurfaceDark)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Version", color = TextPrimary, fontSize = TnType.BodyLarge)
                        Text(appInfo.versionName.ifBlank { "unknown" }, color = TextSecondary, fontSize = TnType.BodyLarge)
                    }
                    if (PRIVACY_POLICY_URL.isNotBlank()) {
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BackgroundDark))
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { uriHandler.openUri(PRIVACY_POLICY_URL) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Privacy policy", color = TextPrimary, fontSize = TnType.BodyLarge)
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BackgroundDark))
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { isLicensesOpen = true }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Open-source libraries", color = TextPrimary, fontSize = TnType.BodyLarge)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // 3. Monetization Button
                Button(
                    onClick = { uriHandler.openUri("https://ko-fi.com/oblutack") },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = TnShape.Card,
                    colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = "Heart", modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buy me a coffee", fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(24.dp)) // Extra padding at the very bottom
            }

        // Fixed: Replaced weight with a standard height spacer!
        // Spacer(modifier = Modifier.height(48.dp))
    }

    colorToRemove?.let { colorLong ->
        AlertDialog(
            onDismissRequest = { colorToRemove = null },
            containerColor = SurfaceDark,
            title = { Text("Remove this colour?", color = TextPrimary) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(Color(colorLong.toULong())))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("It is removed from your palette. Things already using it keep it.", color = TextSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteCustomColor(colorLong); colorToRemove = null }) {
                    Text("Remove", color = TnTheme.colors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { colorToRemove = null }) { Text("Cancel", color = TextSecondary) } }
        )
    }

    if (isExportSheetOpen) ExportSheet(onDismiss = { isExportSheetOpen = false })
    if (isImportSheetOpen) ImportSheet(onDismiss = { isImportSheetOpen = false })

    // --- THE COLOR WHEEL BOTTOM SHEET ---
    if (isColorPickerOpen) {

        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { isColorPickerOpen = false },
            sheetState = sheetState,
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Create Custom Color", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Drag to pick a shade. Saturation fades toward the center.", color = TextSecondary, fontSize = TnType.Caption)

                Spacer(modifier = Modifier.height(32.dp))

                // We need a state variable to track the last color we buzzed for
                var lastHapticColorValue by remember { mutableStateOf(0UL) }

                // The Magic Math Canvas
                PremiumColorWheel(
                    modifier = Modifier.fillMaxWidth(0.85f),
                    onColorChanged = { newColor ->
                        tempPickedColor = newColor

                        // THROTTLE LOGIC: Only buzz if the color value changes by a decent chunk
                        // This prevents the motor from exploding while dragging 60fps!
                        if (enableHaptics) {
                            val diff = kotlin.math.abs(newColor.value.toLong() - lastHapticColorValue.toLong())
                            if (diff > 5000000L) { // A math threshold for "significant color change"
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                lastHapticColorValue = newColor.value
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(48.dp))

                Button(
                    onClick = {
                        if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.addPickedColor(tempPickedColor)
                        isColorPickerOpen = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = TnShape.Medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tempPickedColor, // The button matches the wheel!
                        contentColor = Color.White
                    )
                ) {
                    Text("Save to Palette", fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }
    }

    // --- BACKUP PROGRESS / RESULT ---
    when (val status = backupStatus) {
        BackupStatus.Idle -> Unit
        is BackupStatus.Working -> AlertDialog(
            onDismissRequest = {},
            containerColor = SurfaceDark,
            title = { Text(status.label, color = TextPrimary) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = DefaultAccentColor, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Text("Please keep the app open.", color = TextSecondary)
                }
            },
            confirmButton = {}
        )
        is BackupStatus.Finished -> AlertDialog(
            onDismissRequest = { backupRunner.dismiss() },
            containerColor = SurfaceDark,
            title = { Text(status.title, color = TextPrimary) },
            text = { Text(status.message, color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { backupRunner.dismiss() }) { Text("OK", color = DefaultAccentColor) }
            }
        )
    }

    if (isLicensesOpen) {
        AlertDialog(
            onDismissRequest = { isLicensesOpen = false },
            containerColor = SurfaceDark,
            title = { Text("Open-source libraries", color = TextPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Timenote is built with the work of many people. Thank you.", color = TextSecondary, fontSize = TnType.Body)
                    OPEN_SOURCE_LIBRARIES.forEach { (name, licence) ->
                        Column {
                            Text(name, color = TextPrimary, fontSize = TnType.Body)
                            Text(licence, color = TextSecondary, fontSize = TnType.Caption)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { isLicensesOpen = false }) { Text("Close", color = DefaultAccentColor) } }
        )
    }

    // --- THE HELP / TUTORIAL BOTTOM SHEET ---
    // The scope lives outside the sheet: closing the sheet must not cancel what its buttons just started
    val helpSettings = com.oblutack.timenote.di.LocalAppContainer.current.settingsRepository
    val helpScope = androidx.compose.runtime.rememberCoroutineScope()
    if (isHelpSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scrollState = androidx.compose.foundation.rememberScrollState() // <-- NEW: Allows scrolling

        ModalBottomSheet(
            onDismissRequest = { isHelpSheetOpen = false },
            sheetState = sheetState,
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .fillMaxHeight(0.9f)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("How to use Timenote", color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                // Scrollable Manual
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Record a session", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("Press Start, take breaks with Pause, tap Interrupted when something pulls you away, and End when you are done. A session can run while you use other apps; its notification has Pause and End too.", color = TextSecondary)

                    Text("Notes and voice memos", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("Add a note or record a voice memo at any moment. Notes can hold checklists, links and @ mentions of other sessions (type @ in the note editor). Voice memos lower your music while they play.", color = TextSecondary)

                    Text("Share into a session", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("From any app, use Share and pick Timenote. While a session runs, the text or link opens as a note for you to save. With nothing running, you can start a session with it.", color = TextSecondary)

                    Text("Branches and the graph", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("On a session's timeline, tap the + beside a note to start a new session that grows out of it. The graph in History shows how your sessions connect.", color = TextSecondary)

                    Text("Find things in History", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("One search field, with chips for day, folder, tags and what a session contains. Swipe a session right to pin it, left to delete it, press and hold to select several. The heatmap shows your busiest days.", color = TextSecondary)

                    Text("Quiet while you work", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("Settings > Timer can turn on Do Not Disturb while a session runs and off again when it ends. Calls from starred contacts and alarms still come through.", color = TextSecondary)

                    Text("Welcome and tips", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.OutlinedButton(onClick = {
                            isHelpSheetOpen = false
                            helpScope.launch { helpSettings.setWelcomeSeen(false) }
                        }) { Text("Replay welcome", color = TextPrimary) }
                        androidx.compose.material3.OutlinedButton(onClick = {
                            helpScope.launch { helpSettings.resetTips() }
                        }) { Text("Show tips again", color = TextPrimary) }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                Button(
                    onClick = { isHelpSheetOpen = false },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.surfaceRaised)
                ) {
                    Text("Got it", color = TextPrimary)
                }
            }
        }
    }
}


private val STREAK_MINUTE_CHOICES = listOf(0 to "Any session", 15 to "15 min", 30 to "30 min", 60 to "1 hour")
private val WEEKDAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** How a streak is counted: the least work per day, and the days off that do not break it. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StreakRulesCard(rules: com.oblutack.timenote.core.StreakRules, onMinMinutes: (Int) -> Unit, onToggleRestDay: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) {
        Text("Streaks", color = TextPrimary, fontSize = TnType.BodyLarge)
        Spacer(modifier = Modifier.height(4.dp))
        Text("A day counts when you worked at least this much:", color = TextSecondary, fontSize = TnType.Caption)
        Spacer(modifier = Modifier.height(8.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            STREAK_MINUTE_CHOICES.forEach { (minutes, label) ->
                StreakChip(label, selected = rules.minMinutes == minutes) { onMinMinutes(minutes) }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Days off that do not break a streak:", color = TextSecondary, fontSize = TnType.Caption)
        Spacer(modifier = Modifier.height(8.dp))
        // seven chips side by side cannot grow with the font: the names stop growing at 1.15 times
        com.oblutack.timenote.ui.components.LimitFontScale(max = 1.15f) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WEEKDAY_NAMES.forEachIndexed { index, name ->
                val iso = index + 1
                StreakChip(name, selected = rules.restDays.any { it.isoDayNumber == iso }, modifier = Modifier.weight(1f)) { onToggleRestDay(iso) }
            }
        }
        }
    }
}

@Composable
private fun StreakChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(TnShape.Pill)
            .semantics { this.selected = selected }
            .background(if (selected) DefaultAccentColor else TnTheme.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) TnTheme.colors.onAccent else TextPrimary, fontSize = TnType.Caption, maxLines = 1, softWrap = false)
    }
}
