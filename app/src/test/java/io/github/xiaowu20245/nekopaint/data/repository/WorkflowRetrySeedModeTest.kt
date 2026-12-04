package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkflowRetrySeedModeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun followTemplateFixedKeepsSnapshotSeed() = runTest {
        val submitted = runResubmit(
            templateStrategy = SeedStrategy.FIXED,
            seedMode = ResubmitSeedMode.FOLLOW_TEMPLATE,
            snapshotSeed = "12345",
        )
        assertEquals("12345", submitted.first { it.id == "3:seed" }.value)
    }

    @Test
    fun followTemplateIncrementAdvancesSeedByOne() = runTest {
        val submitted = runResubmit(
            templateStrategy = SeedStrategy.INCREMENT,
            seedMode = ResubmitSeedMode.FOLLOW_TEMPLATE,
            snapshotSeed = "12345",
        )
        assertEquals("12346", submitted.first { it.id == "3:seed" }.value)
    }

    @Test
    fun followTemplateRandomGeneratesValidSeed() = runTest {
        val submitted = runResubmit(
            templateStrategy = SeedStrategy.RANDOM,
            seedMode = ResubmitSeedMode.FOLLOW_TEMPLATE,
            snapshotSeed = "0",
        )
        val newSeed = submitted.first { it.id == "3:seed" }.value.toLongOrNull()
        assertNotNull(newSeed)
        assertTrue(newSeed!! >= 1L)
    }

    @Test
    fun keepSnapshotIgnoresTemplateIncrementStrategy() = runTest {
        val submitted = runResubmit(
            templateStrategy = SeedStrategy.INCREMENT,
            seedMode = ResubmitSeedMode.KEEP_SNAPSHOT,
            snapshotSeed = "12345",
        )
        assertEquals("12345", submitted.first { it.id == "3:seed" }.value)
    }

    @Test
    fun patchSeedStrategyPersistsOnDisk() = runTest {
        val store = WorkflowTemplateStore(tempFolder.newFolder("tpl-store"), json)
        val template = buildTemplate(SeedStrategy.RANDOM)
        store.saveTemplate(template, """{"3":{"class_type":"KSampler","inputs":{"seed":1}}}""")

        store.patchSeedStrategy(template.id, SeedStrategy.FIXED).getOrThrow()

        assertEquals(SeedStrategy.FIXED, store.getTemplate(template.id)?.seedStrategy)
    }

    private suspend fun runResubmit(
        templateStrategy: SeedStrategy,
        seedMode: ResubmitSeedMode,
        snapshotSeed: String,
    ): List<ParameterCandidate> {
        val root = tempFolder.newFolder("retry-${templateStrategy.name}-${seedMode.name}")
        val store = WorkflowTemplateStore(root, json)
        val template = buildTemplate(templateStrategy)
        store.saveTemplate(template, """{"3":{"class_type":"KSampler","inputs":{"seed":1}}}""")
        val taskStore = TaskStore(tempFolder.newFolder("tasks-${templateStrategy.name}-${seedMode.name}"), json)
        val taskRepo = TaskRecordRepository(taskStore)
        var captured: List<ParameterCandidate> = emptyList()
        val service = WorkflowRetryService(
            templateStore = store,
            taskRecordRepository = taskRepo,
            activeServerIdProvider = { "srv-1" },
            submitSelected = object : WorkflowSubmitSelected {
                override suspend fun submit(
                    template: WorkflowTemplate,
                    selected: List<ParameterCandidate>,
                    context: SubmissionRunContext,
                    existingPromptId: String?,
                    preservedRequestedPromptId: String?,
                ): WorkflowSubmitResult {
                    captured = selected
                    return WorkflowSubmitResult.Success("new-id", 1)
                }
            },
        )

        val result = service.resubmit(
            task = TaskRecord(
                promptId = "prev-1",
                serverId = "srv-1",
                templateId = template.id,
                templateName = template.name,
                clientId = "c1",
                submittedAt = 100L,
                values = mapOf("3:seed" to snapshotSeed),
            ),
            seedMode = seedMode,
        )
        assertTrue(result is WorkflowSubmitResult.Success)
        return captured
    }

    private fun buildTemplate(strategy: SeedStrategy): WorkflowTemplate = WorkflowTemplate(
        id = "tpl-seed",
        name = "Seed Test",
        sourceFileName = "seed.json",
        sourceHash = "hash",
        importedAt = 1L,
        nodeCount = 1,
        reachableNodeCount = 1,
        seedStrategy = strategy,
        candidates = listOf(
            ParameterCandidate(
                id = "3:seed",
                nodeId = "3",
                classType = "KSampler",
                inputName = "seed",
                label = "种子",
                type = ParameterType.INT,
                group = ParameterGroup.SAMPLING,
                defaultValue = "1",
                value = "1",
                selected = true,
            ),
        ),
    )
}
