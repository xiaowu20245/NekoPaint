package io.github.xiaowu20245.nekopaint.feature.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.BuildConfig
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.data.update.AppUpdateCheckNotice
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun AboutSettingsScreen() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(app.container),
    )
    val updateManager = app.container.appUpdateManager
    val settingsStore = app.container.settingsStore
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    val autoCheckUpdates by settingsStore.autoCheckUpdates.collectAsStateWithLifecycle(initialValue = true)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var exportingDiagnostics by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    val diagnosticsSubject = stringResource(R.string.settings_diagnostics_subject)
    val diagnosticsChooser = stringResource(R.string.settings_diagnostics_chooser)
    val diagnosticsFailed = stringResource(R.string.settings_diagnostics_failed)
    val githubUrl = stringResource(R.string.settings_about_github_url)
    val upToDateMsg = stringResource(R.string.app_update_up_to_date, BuildConfig.VERSION_NAME)

    // 使用稳定的 LaunchedEffect(updateManager) 收集一次性提示，避免清空状态时取消正在展示的 Snackbar。
    LaunchedEffect(updateManager) {
        updateManager.state
            .map { it.manualCheckNotice }
            .filterNotNull()
            .collect { notice ->
                updateManager.consumeManualCheckNotice()
                val message = when (notice) {
                    AppUpdateCheckNotice.UpToDate -> upToDateMsg
                    is AppUpdateCheckNotice.Failed -> resources.getString(R.string.app_update_check_failed, notice.reason)
                }
                snackbarHostState.showSnackbar(message)
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                SettingsSection(title = stringResource(R.string.settings_about_group_app)) {
                    SettingsValueRow(
                        icon = Icons.Outlined.Info,
                        title = stringResource(R.string.settings_about_version),
                        value = BuildConfig.VERSION_NAME,
                    )
                    SettingsRowDivider()
                    SettingsValueRow(
                        icon = NekoIcons.Code,
                        title = stringResource(R.string.settings_about_package),
                        value = BuildConfig.APPLICATION_ID,
                    )
                }
            }

            item {
                val foundUpdate = updateState.availableUpdate
                SettingsSection(title = stringResource(R.string.app_update_section_title)) {
                    SettingsActionRow(
                        icon = NekoIcons.Download,
                        title = stringResource(R.string.app_update_check_title),
                        summary = if (foundUpdate != null) {
                            stringResource(R.string.app_update_check_summary_found, foundUpdate.versionName)
                        } else {
                            stringResource(R.string.app_update_check_summary_idle)
                        },
                        actionLabel = stringResource(
                            if (foundUpdate != null) {
                                R.string.app_update_view_action
                            } else {
                                R.string.app_update_check_action
                            },
                        ),
                        loading = updateState.checking,
                        onAction = {
                            if (foundUpdate != null) {
                                updateManager.openUpdateDialog()
                            } else {
                                updateManager.checkManually()
                            }
                        },
                    )
                    SettingsRowDivider()
                    SettingsSwitchRow(
                        icon = NekoIcons.Stopwatch,
                        title = stringResource(R.string.app_update_auto_check_title),
                        summary = stringResource(R.string.app_update_auto_check_desc),
                        checked = autoCheckUpdates,
                        onCheckedChange = { enabled ->
                            scope.launch { settingsStore.setAutoCheckUpdates(enabled) }
                        },
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.settings_diagnostics_title)) {
                    SettingsActionRow(
                        icon = NekoIcons.Terminal,
                        title = stringResource(R.string.settings_diagnostics_export),
                        summary = stringResource(R.string.settings_diagnostics_desc),
                        actionLabel = stringResource(R.string.settings_diagnostics_export_action),
                        loading = exportingDiagnostics,
                        onAction = {
                            if (!exportingDiagnostics) {
                                exportingDiagnostics = true
                                scope.launch {
                                    val report = runCatching {
                                        viewModel.buildDiagnostics()
                                    }.getOrNull()
                                    exportingDiagnostics = false
                                    if (report == null) {
                                        snackbarHostState.showSnackbar(diagnosticsFailed)
                                    } else {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, diagnosticsSubject)
                                            putExtra(Intent.EXTRA_TEXT, report)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(send, diagnosticsChooser),
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.settings_about_privacy_title)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_about_privacy_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.settings_security_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.settings_about_resources)) {
                    SettingsNavigationRow(
                        icon = NekoIcons.ContentCopy,
                        title = stringResource(R.string.settings_about_licenses_title),
                        summary = stringResource(R.string.settings_about_licenses_desc),
                        onClick = { showLicenses = true },
                    )
                    SettingsRowDivider()
                    SettingsNavigationRow(
                        icon = NekoIcons.Code,
                        title = stringResource(R.string.settings_about_github_title),
                        summary = stringResource(R.string.settings_about_github_desc),
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, githubUrl.toUri()),
                                )
                            }
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(stringResource(R.string.settings_about_licenses_dialog_title)) },
            text = { Text(stringResource(R.string.settings_about_licenses_content)) },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}
