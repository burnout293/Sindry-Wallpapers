package io.github.burnout293.wallpapers.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.burnout293.wallpapers.BuildConfig
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.update.UpdateMode
import io.github.burnout293.wallpapers.update.UpdateStep
import io.github.burnout293.wallpapers.update.Updates

/** What to do of a new version, and the one that waits. */
@Composable
fun UpdatesTopic(updates: Updates) {
    val context = LocalContext.current
    val now by updates.state.collectAsStateWithLifecycle()
    // Both can change in Android's settings, while this page waits behind.
    var returns by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        returns++
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { returns++ }
    val canNotify = remember(returns) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    val canInstall = remember(returns) { updates.allowed }
    // Touched "Install" before Android allowed it: goes on by itself afterwards.
    var wanted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(canInstall, wanted) {
        if (canInstall && wanted) {
            wanted = false
            updates.installNow()
        }
    }

    if (now.relayed) {
        TopicPart(null, stringResource(R.string.updates_core)) {
            Explanation(stringResource(R.string.updates_core_kept, stringResource(now.mode.text)), Modifier.padding(bottom = 14.dp))
            OpenCore()
        }
    } else {
        TopicPart(null, stringResource(R.string.updates_explanation)) {
            RadioLines(
                listOf(
                    Choice(UpdateMode.AUTO, stringResource(R.string.updates_auto), stringResource(if (Build.VERSION.SDK_INT >= 31) R.string.updates_auto_hint else R.string.updates_auto_hint_old)),
                    Choice(UpdateMode.TELL, stringResource(R.string.updates_tell), stringResource(R.string.updates_tell_hint)),
                    Choice(UpdateMode.OFF, stringResource(R.string.updates_off), stringResource(R.string.updates_off_hint)),
                ),
                now.mode,
            ) { mode ->
                updates.choose(mode)
                if (mode != UpdateMode.OFF && !canNotify && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (now.mode == UpdateMode.AUTO) SwitchLine(stringResource(R.string.updates_mobile), now.mobile, updates::useMobile)
            if (now.mode == UpdateMode.TELL && !canNotify) {
                Text(stringResource(R.string.updates_silent), Modifier.padding(vertical = 8.dp), style = Type.small)
                PillButton(stringResource(R.string.updates_allow_notices)) {
                    context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
            if (!canInstall && (wanted || now.mode == UpdateMode.AUTO)) {
                Text(stringResource(R.string.updates_agreement), Modifier.padding(vertical = 8.dp), style = Type.small)
                PillButton(stringResource(R.string.updates_agree), glyph = R.drawable.ic_settings) {
                    context.open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
                }
            }
        }
    }

    TopicPart(R.string.updates_installed) {
        val found = now.found
        Text("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}", Modifier.padding(bottom = 6.dp), style = Type.strong)
        if (now.relayed) return@TopicPart
        if (found != null) {
            Text(stringResource(R.string.updates_found, found.version), Modifier.padding(bottom = 6.dp), style = Type.small)
            if (found.notes.isNotEmpty()) Explanation(found.notes, Modifier.padding(bottom = 8.dp))
        }
        when (now.step) {
            UpdateStep.NONE -> now.message
            UpdateStep.CHECKING -> stringResource(R.string.updates_checking)
            UpdateStep.LOADING -> stringResource(R.string.updates_loading, now.percent)
            UpdateStep.INSTALLING -> stringResource(R.string.updates_installing)
        }?.let { Text(it, Modifier.padding(bottom = 8.dp), style = Type.small) }
        if (now.step == UpdateStep.NONE) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (found != null) {
                    PillButton(stringResource(R.string.updates_install, maxOf(1, (found.size + 500_000) / 1_000_000)), main = true) {
                        if (canInstall) updates.installNow() else wanted = true
                    }
                }
                PillButton(stringResource(R.string.updates_check), glyph = R.drawable.ic_refresh, onClick = updates::checkNow)
            }
        }
    }

    val news = BuildConfig.NEWS.lines().map { it.removePrefix("-").trim() }.filter { it.isNotEmpty() }
    if (news.isNotEmpty()) TopicPart(R.string.updates_news) { news.forEach { Fact(it) } }
}

@Composable
private fun SwitchLine(text: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val look = LocalLook.current
    Text(text, Modifier.weight(1f), style = Type.body)
    Switch(
        on, null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = look.onAccent, checkedTrackColor = look.accent, checkedBorderColor = look.accent,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = look.card, uncheckedBorderColor = look.rule,
        ),
    )
}
