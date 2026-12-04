package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowPreset
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme

@Preview(showBackground = true, widthDp = 412, heightDp = 1000)
@Composable
private fun WorkflowDetailControlsPreview() {
    val template = previewDetailTemplate()
    NekoPaintTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CompactOverviewStrip(
                template = template,
                expanded = false,
                checkingNodes = false,
                onToggleExpanded = {},
                onShowRawJson = {},
                onInstallMissingNodes = {},
            )
            ParameterGroupSection(
                group = ParameterGroup.PROMPT,
                candidates = template.candidates.filter { it.group == ParameterGroup.PROMPT },
                fieldErrors = emptyMap(),
                showCheckbox = false,
                maskNodeIds = emptySet(),
                uploadingCandidateId = null,
                promptTagGroups = template.promptTagGroups,
                onOpenPromptEditor = {},
                onToggleCandidate = {},
                onValueChange = { _, _ -> },
                onPickImage = {},
                onDrawMask = {},
            )
            ModeControlRow(
                selectedCount = template.selectedCount,
                totalCount = template.candidates.size,
                advanced = false,
                editing = false,
                onSelectMode = {},
                onStartEditing = {},
                onFinishEditing = {},
            )
            ParameterGroupSection(
                group = ParameterGroup.SAMPLING,
                candidates = template.candidates.filter { it.group == ParameterGroup.SAMPLING },
                fieldErrors = emptyMap(),
                showCheckbox = false,
                maskNodeIds = emptySet(),
                uploadingCandidateId = null,
                promptTagGroups = emptyList(),
                onOpenPromptEditor = {},
                onToggleCandidate = {},
                onValueChange = { _, _ -> },
                onPickImage = {},
                onDrawMask = {},
            )
            Spacer(Modifier.weight(1f))
            StickyBatchBottomBar(
                template = template,
                dirty = true,
                saving = false,
                submitting = false,
                batchCount = 2,
                seedStrategy = SeedStrategy.RANDOM,
                onSave = {},
                onCycleSeedStrategy = {},
                onStepBatch = {},
                onSubmit = {},
            )
        }
    }
}

private fun previewDetailTemplate(): WorkflowTemplate {
    val candidates = listOf(
        ParameterCandidate(
            id = "6:text",
            nodeId = "6",
            inputName = "text",
            label = "正向提示词",
            type = ParameterType.MULTILINE_TEXT,
            group = ParameterGroup.PROMPT,
            defaultValue = "cute fox girl",
            value = "1girl, #起手画质组, silver hair, soft lighting, detailed eyes",
            selected = true,
            classType = "CLIPTextEncode",
        ),
        ParameterCandidate(
            id = "3:steps",
            nodeId = "3",
            inputName = "steps",
            label = "采样步数",
            type = ParameterType.INT,
            group = ParameterGroup.SAMPLING,
            defaultValue = "20",
            value = "28",
            selected = true,
            classType = "KSampler",
        ),
        ParameterCandidate(
            id = "3:cfg",
            nodeId = "3",
            inputName = "cfg",
            label = "引导系数",
            type = ParameterType.FLOAT,
            group = ParameterGroup.SAMPLING,
            defaultValue = "7.0",
            value = "6.5",
            selected = true,
            classType = "KSampler",
        ),
        ParameterCandidate(
            id = "3:seed",
            nodeId = "3",
            inputName = "seed",
            label = "随机种子",
            type = ParameterType.INT,
            group = ParameterGroup.SAMPLING,
            defaultValue = "1",
            value = "123456789",
            selected = true,
            classType = "KSampler",
        ),
    )
    return WorkflowTemplate(
        id = "preview",
        name = "局部蒙版重绘 Inpaint",
        sourceFileName = "inpaint_sdxl_api.json",
        sourceHash = "preview",
        importedAt = 1_760_000_000_000L,
        nodeCount = 12,
        reachableNodeCount = 12,
        outputNodeIds = listOf("9"),
        candidates = candidates,
        compatibility = WorkflowCompatibility(
            mode = WorkflowMode.MASK_INPAINT,
            catalogChecked = true,
            analyzerVersion = 1,
        ),
        presets = listOf(
            WorkflowPreset(id = "preset-preview", name = "白发少女光影"),
        ),
        activePresetId = "preset-preview",
        promptTagGroups = listOf(
            PromptTagGroup(
                id = "group-preview",
                name = "起手画质组",
                tags = listOf("masterpiece", "best quality", "very aesthetic"),
            ),
        ),
    )
}
