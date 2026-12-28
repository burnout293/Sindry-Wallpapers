package io.github.burnout293.wallpapers.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.Backups
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Backup
import io.github.burnout293.wallpapers.link.AppLink
import io.github.burnout293.wallpapers.link.AppLink.Companion.text
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The settings in a file the user keeps where they want. */
@Composable
fun BackupTopic(backups: Backups, say: (String) -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    // Read and valid: waits for a yes before it replaces anything.
    var read by remember { mutableStateOf<Backup?>(null) }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { file ->
        if (file != null) scope.launch { say(resources.getString(if (context.write(file, backups.export())) R.string.backup_exported else R.string.backup_not_exported)) }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { file ->
        if (file != null) scope.launch {
            try {
                read = context.read(file)?.let { withContext(Dispatchers.Default) { Backup.read(it) } }
                if (read == null) say(resources.getString(R.string.backup_wrong))
            } catch (_: IOException) {
                say(resources.getString(R.string.backup_unread))
            }
        }
    }

    TopicPart(null, stringResource(R.string.backup_explanation)) {
        val backup = read
        if (backup == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.backup_export), glyph = R.drawable.ic_backup, main = true) {
                    export.launch(resources.getString(R.string.backup_file_name, LocalDate.now().toString()))
                }
                // Many files have no clear type once they went through a mail or a cloud: the text says what it is.
                PillButton(stringResource(R.string.backup_restore), glyph = R.drawable.ic_folder) { open.launch(arrayOf("*/*")) }
            }
        } else {
            Text(stringResource(R.string.backup_question), Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.small)
            val missing = remember(backup) { backups.missing(backup) }
            if (missing > 0) Explanation(pluralStringResource(R.plurals.backup_missing, missing, missing), Modifier.padding(bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.backup_replace), main = true) {
                    backups.restore(backup)
                    read = null
                    say(resources.getString(R.string.backup_restored))
                }
                PillButton(stringResource(R.string.cancel)) { read = null }
            }
        }
    }
    TopicPart(R.string.backup_inside) {
        Fact(stringResource(R.string.backup_inside_settings))
        Fact(stringResource(R.string.backup_inside_lists))
        Fact(stringResource(R.string.backup_inside_files), yes = false)
        Fact(stringResource(R.string.backup_inside_missing), yes = false)
    }
}

/** Leaving the page must not cut the file in two. */
private suspend fun Context.write(file: Uri, text: String) = withContext(Dispatchers.IO + NonCancellable) {
    try {
        val out = contentResolver.openOutputStream(file, "wt") ?: return@withContext false
        out.use { it.write(text.encodeToByteArray()) }
        true
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

/** Null when it is too long to be a backup. */
private suspend fun Context.read(file: Uri): String? = withContext(Dispatchers.IO) {
    try {
        (contentResolver.openInputStream(file) ?: throw IOException("No file")).use { it.text(AppLink.MOST) }
    } catch (e: SecurityException) {
        throw IOException(e)
    }
}
