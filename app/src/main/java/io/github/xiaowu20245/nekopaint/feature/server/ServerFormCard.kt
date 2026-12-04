package io.github.xiaowu20245.nekopaint.feature.server

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.ConnectionSnapshot
import io.github.xiaowu20245.nekopaint.core.model.ServerConfig
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize

@Composable
internal fun ServerFormCard(
    form: ServerForm,
    isEdit: Boolean,
    isTesting: Boolean,
    isSaving: Boolean,
    snapshot: ConnectionSnapshot?,
    error: ServerError?,
    onNameChange: (String) -> Unit,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onSchemeChange: (String) -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit,
) {
    val busy = isTesting || isSaving
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 720.dp)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(
                if (isEdit) R.string.server_edit_title else R.string.server_add,
            ),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = NekoFontSize.headline,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Text(
            text = stringResource(R.string.server_setup_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NekoRadius.md))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.md),
        ) {
            ServerAvatar(
                avatarUri = form.avatarUri,
                name = form.name.ifBlank { ServerConfig.DEFAULT_NAME },
                onClick = onPickAvatar,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.server_choose_icon),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Text(
                    text = stringResource(R.string.server_avatar_support_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onPickAvatar,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.server_avatar_pick_crop))
            }
        }
        if (form.avatarUri != null) {
            TextButton(
                onClick = onClearAvatar,
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(stringResource(R.string.server_remove_icon))
            }
        }

        OutlinedTextField(
            value = form.name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.server_name)) },
            singleLine = true,
            enabled = !busy,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
        ) {
            OutlinedTextField(
                value = form.host,
                onValueChange = onHostChange,
                modifier = Modifier.weight(2f),
                label = { Text(stringResource(R.string.server_host)) },
                placeholder = { Text(stringResource(R.string.server_host_hint)) },
                singleLine = true,
                isError = form.hostError != null,
                supportingText = form.hostError?.let { hostError ->
                    { Text(stringResource(hostError.messageRes)) }
                },
                enabled = !busy,
            )
            OutlinedTextField(
                value = form.port,
                onValueChange = onPortChange,
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.server_port)) },
                singleLine = true,
                isError = form.portError != null,
                supportingText = form.portError?.let { portError ->
                    { Text(stringResource(portError.messageRes)) }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = !busy,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.server_scheme),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm)) {
                FilterChip(
                    selected = form.scheme == "http",
                    onClick = { onSchemeChange("http") },
                    label = { Text(stringResource(R.string.server_http)) },
                    enabled = !busy,
                )
                FilterChip(
                    selected = form.scheme == "https",
                    onClick = { onSchemeChange("https") },
                    label = { Text(stringResource(R.string.server_https)) },
                    enabled = !busy,
                )
            }
        }

        snapshot?.let { successful ->
            ConnectionTestSuccessBanner(successful)
        }
        if (snapshot == null) {
            error?.let { failure ->
                ConnectionTestFailureBanner(failure)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = NekoSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel, enabled = !busy) {
                Text(stringResource(R.string.server_cancel))
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(
                onClick = onTest,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(NekoSpacing.xs))
                }
                Text(stringResource(R.string.server_test))
            }
            Spacer(Modifier.width(NekoSpacing.sm))
            Button(
                onClick = onSave,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(NekoSpacing.xs))
                }
                Text(stringResource(R.string.server_save_connect))
            }
        }
    }
}

/**
 * 服务器地址变更确认弹窗：区分“同一主机 IP 变动”与“换了另一台主机”，
 * 避免局域网 DHCP 变动把同一台电脑拆成多个只读归档主机。
 */
@Composable
internal fun ServerEndpointChangeDialog(
    serverName: String,
    newAddress: String,
    onUpdateInPlace: () -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_endpoint_change_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(
                        R.string.server_endpoint_change_message,
                        serverName,
                        newAddress,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    onClick = onUpdateInPlace,
                    shape = RoundedCornerShape(NekoRadius.md),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.server_endpoint_update_same_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.server_endpoint_update_same_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
                Surface(
                    onClick = onCreateNew,
                    shape = RoundedCornerShape(NekoRadius.md),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.server_endpoint_create_new_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.server_endpoint_create_new_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
