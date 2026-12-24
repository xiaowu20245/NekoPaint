package io.github.xiaowu20245.nekopaint.feature.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.xiaowu20245.nekopaint.BuildConfig
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.AppUpdateInfo
import io.github.xiaowu20245.nekopaint.core.ui.format.formatFileSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import io.github.xiaowu20245.nekopaint.data.update.ApkInstallLaunchResult
import io.github.xiaowu20245.nekopaint.data.update.ApkInstaller
import io.github.xiaowu20245.nekopaint.data.update.AppUpdateDownloadState
import kotlin.math.roundToInt

/**
 * 应用内更新提醒与带进度下载安装对话框。
 */
@Composable
fun AppUpdateDialog(
    update: AppUpdateInfo,
    downloadState: AppUpdateDownloadState,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var needsInstallPermission by remember(update.tagName) { mutableStateOf(false) }
    var installLaunchFailed by remember(update.tagName) { mutableStateOf(false) }
    var autoLaunchedFilePath by remember(update.tagName) { mutableStateOf<String?>(null) }

    val triggerInstall: (String) -> Unit = { filePath ->
        when (ApkInstaller.installApk(context, filePath)) {
            ApkInstallLaunchResult.LAUNCHED -> {
                needsInstallPermission = false
                installLaunchFailed = false
            }

            ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                needsInstallPermission = true
                installLaunchFailed = false
            }

            ApkInstallLaunchResult.FAILED -> {
                needsInstallPermission = false
                installLaunchFailed = true
            }
        }
    }

    val openInBrowser: () -> Unit = {
        val target = update.htmlUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: update.apkDownloadUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        if (target != null) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, target.toUri()))
            }
        }
    }

    // 下载完成后自动拉起一次系统安装器，减少多余点击。
    LaunchedEffect(downloadState) {
        if (downloadState is AppUpdateDownloadState.ReadyToInstall &&
            autoLaunchedFilePath != downloadState.filePath
        ) {
            autoLaunchedFilePath = downloadState.filePath
            triggerInstall(downloadState.filePath)
        }
    }

    // 用户前往系统设置开启“安装未知应用”返回后，自动刷新权限提示并尝试拉起安装器。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (needsInstallPermission &&
            downloadState is AppUpdateDownloadState.ReadyToInstall &&
            ApkInstaller.canInstallPackages(context)
        ) {
            triggerInstall(downloadState.filePath)
        }
    }

    AppUpdateDialogContent(
        update = update,
        downloadState = downloadState,
        currentVersionName = currentVersionName,
        needsInstallPermission = needsInstallPermission,
        installLaunchFailed = installLaunchFailed,
        onStartDownload = onStartDownload,
        onCancelDownload = onCancelDownload,
        onInstallNow = {
            if (downloadState is AppUpdateDownloadState.ReadyToInstall) {
                triggerInstall(downloadState.filePath)
            }
        },
        onOpenPermissionSettings = {
            ApkInstaller.openUnknownSourcesSettings(context)
        },
        onOpenBrowser = openInBrowser,
        onIgnoreVersion = onIgnoreVersion,
        onDismiss = onDismiss,
    )
}

@Composable
private fun AppUpdateDialogContent(
    update: AppUpdateInfo,
    downloadState: AppUpdateDownloadState,
    currentVersionName: String,
    needsInstallPermission: Boolean,
    installLaunchFailed: Boolean,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenBrowser: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDownloading = downloadState is AppUpdateDownloadState.Downloading
    val versionLine = buildString {
        append(stringResource(R.string.app_update_dialog_version_transition, currentVersionName, update.versionName))
        if (update.apkSizeBytes > 0L) {
            append(" · ")
            append(formatFileSize(update.apkSizeBytes))
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.app_update_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (update.isPreRelease) {
                        Surface(
                            shape = NekoShape.pill,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.app_update_beta_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = versionLine,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(NekoSpacing.md),
            ) {
                Surface(
                    shape = RoundedCornerShape(NekoRadius.md),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = update.releaseNotes.ifBlank {
                            stringResource(R.string.app_update_dialog_no_notes)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(NekoSpacing.md),
                    )
                }

                when (downloadState) {
                    AppUpdateDownloadState.Idle -> Unit

                    is AppUpdateDownloadState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val progress = downloadState.progress
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.app_update_downloading_progress,
                                        formatFileSize(downloadState.downloadedBytes),
                                        formatFileSize(downloadState.totalBytes),
                                        (progress * 100f).roundToInt(),
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = stringResource(
                                        R.string.app_update_downloading_unknown,
                                        formatFileSize(downloadState.downloadedBytes),
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is AppUpdateDownloadState.ReadyToInstall -> {
                        if (needsInstallPermission) {
                            Surface(
                                shape = RoundedCornerShape(NekoRadius.md),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(NekoSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                                ) {
                                    Text(
                                        text = stringResource(R.string.app_update_permission_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    FilledTonalButton(onClick = onOpenPermissionSettings) {
                                        Text(stringResource(R.string.app_update_open_permission_settings))
                                    }
                                }
                            }
                        } else if (installLaunchFailed) {
                            Surface(
                                shape = RoundedCornerShape(NekoRadius.md),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.app_update_install_failed),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(NekoSpacing.md),
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.app_update_ready_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    is AppUpdateDownloadState.Failed -> {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.md),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.app_update_download_failed,
                                    downloadState.reason,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(NekoSpacing.md),
                            )
                        }
                    }
                }

                if (downloadState is AppUpdateDownloadState.Idle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onIgnoreVersion) {
                            Text(
                                text = stringResource(R.string.app_update_action_ignore),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            when (downloadState) {
                is AppUpdateDownloadState.Downloading -> {
                    TextButton(onClick = onCancelDownload) {
                        Text(stringResource(R.string.app_update_action_cancel_download))
                    }
                }

                is AppUpdateDownloadState.Failed -> {
                    TextButton(onClick = onOpenBrowser) {
                        Text(stringResource(R.string.app_update_action_browser))
                    }
                }

                else -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.app_update_action_later))
                    }
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                AppUpdateDownloadState.Idle -> {
                    if (update.apkDownloadUrl != null) {
                        Button(onClick = onStartDownload) {
                            Text(stringResource(R.string.app_update_action_now))
                        }
                    } else {
                        Button(onClick = onOpenBrowser) {
                            Text(stringResource(R.string.app_update_action_browser))
                        }
                    }
                }

                is AppUpdateDownloadState.Downloading -> Unit

                is AppUpdateDownloadState.ReadyToInstall -> {
                    Button(onClick = onInstallNow) {
                        Text(stringResource(R.string.app_update_action_install))
                    }
                }

                is AppUpdateDownloadState.Failed -> {
                    Button(onClick = onStartDownload) {
                        Text(stringResource(R.string.app_update_action_retry))
                    }
                }
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun AppUpdateDialogPreview() {
    NekoPaintTheme {
        AppUpdateDialogContent(
            update = AppUpdateInfo(
                versionName = "0.1.2-beta",
                tagName = "v0.1.2-beta",
                title = "NekoPaint v0.1.2-beta",
                releaseNotes = "- 全屏沉浸式画板对齐 MD3 Floating Toolbar\n- 新增工作流置顶与最近使用排序\n- 支持应用内检查与下载更新",
                htmlUrl = "https://github.com/xiaowu20245/NekoPaint/releases/tag/v0.1.2-beta",
                apkDownloadUrl = "https://github.com/xiaowu20245/NekoPaint/releases/download/v0.1.2-beta/NekoPaint.apk",
                apkFileName = "NekoPaint-v0.1.2-beta.apk",
                apkSizeBytes = 3_960_000L,
                isPreRelease = true,
                publishedAt = "2026-12-23T12:00:00Z",
            ),
            downloadState = AppUpdateDownloadState.Downloading(
                downloadedBytes = 1_850_000L,
                totalBytes = 3_960_000L,
            ),
            currentVersionName = "0.1.1-beta",
            needsInstallPermission = false,
            installLaunchFailed = false,
            onStartDownload = {},
            onCancelDownload = {},
            onInstallNow = {},
            onOpenPermissionSettings = {},
            onOpenBrowser = {},
            onIgnoreVersion = {},
            onDismiss = {},
        )
    }
}
