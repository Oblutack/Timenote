package com.oblutack.timenote.backup

import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.Clock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberBackupLauncher(runner: BackupRunner): BackupLauncher {
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runner.exportTo(uri.toString())
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runner.importFrom(uri.toString())
    }
    return remember(exportPicker, importPicker) {
        object : BackupLauncher {
            override fun export() = exportPicker.launch("timenote-backup-${today()}.zip")

            // Some file apps label zip files with a generic type, so accept those too
            override fun import() = importPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }
    }
}

/** Today as 2026-12-22 (java.time only exists from Android 8 on). */
private fun today(): String = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
