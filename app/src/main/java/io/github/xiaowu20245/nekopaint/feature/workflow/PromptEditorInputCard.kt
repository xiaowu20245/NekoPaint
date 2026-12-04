package io.github.xiaowu20245.nekopaint.feature.workflow

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

/** 将整理后的提示词写入系统剪贴板。 */
internal fun copyPromptTextToClipboard(
    context: Context,
    text: String,
): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return false
    clipboard.setPrimaryClip(ClipData.newPlainText("prompt", text))
    return true
}

/**
 * 提示词编辑器顶部输入区：包含等宽输入框与底部「复制 / 清空 / token 估算」操作栏。
 */
@Composable
internal fun PromptEditorInputCard(
    textFieldValue: TextFieldValue,
    tokenCount: Int,
    copied: Boolean,
    onTextFieldValueChange: (TextFieldValue) -> Unit,
    onCopyClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    val hasContent = textFieldValue.text.isNotBlank()
    Surface(
        shape = RoundedCornerShape(NekoRadius.mdPlus),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            BasicTextField(
                value = textFieldValue,
                onValueChange = onTextFieldValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .heightIn(min = 52.dp),
                textStyle = NekoMonoSmall.copy(
                    fontSize = NekoFontSize.label,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                maxLines = 6,
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.TopStart) {
                        if (!hasContent) {
                            Text(
                                text = stringResource(R.string.prompt_editor_empty),
                                style = NekoMonoSmall.copy(fontSize = NekoFontSize.label),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PromptFooterActionPill(
                    label = stringResource(
                        if (copied) R.string.prompt_editor_copied else R.string.prompt_editor_copy,
                    ),
                    icon = NekoIcons.ContentCopy,
                    containerColor = if (copied) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (copied) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    enabled = hasContent,
                    onClick = onCopyClick,
                )
                PromptFooterActionPill(
                    label = stringResource(R.string.prompt_editor_clear),
                    icon = Icons.Outlined.Delete,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.error,
                    enabled = hasContent,
                    onClick = onClearClick,
                )
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(NekoRadius.xs),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(end = 2.dp),
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.prompt_editor_token_count,
                            tokenCount,
                            tokenCount,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.padding(
                            horizontal = 6.dp,
                            vertical = 2.dp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PromptFooterActionPill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.4f
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(NekoRadius.sm))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(NekoRadius.sm),
            color = containerColor.copy(alpha = alpha),
            contentColor = contentColor.copy(alpha = alpha),
        ) {
            Row(
                modifier = Modifier
                    .height(28.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PromptEditorInputCardPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        Box(modifier = Modifier.padding(12.dp)) {
            PromptEditorInputCard(
                textFieldValue = TextFieldValue("masterpiece, best quality, 1girl, fox ears"),
                tokenCount = 10,
                copied = false,
                onTextFieldValueChange = {},
                onCopyClick = {},
                onClearClick = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PromptEditorInputCardCopiedPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        Box(modifier = Modifier.padding(12.dp)) {
            PromptEditorInputCard(
                textFieldValue = TextFieldValue("masterpiece, best quality, 1girl, fox ears"),
                tokenCount = 10,
                copied = true,
                onTextFieldValueChange = {},
                onCopyClick = {},
                onClearClick = {},
            )
        }
    }
}
