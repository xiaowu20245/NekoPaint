package io.github.xiaowu20245.nekopaint.feature.chat

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.xiaowu20245.nekopaint.di.AppContainer

    internal const val MAX_TOOL_ROUNDS = 3
    internal const val MAX_CONTEXT_MESSAGES = 40
    internal const val MAX_IMAGE_ATTACHMENTS = 4
    internal const val MAX_HYDRATED_IMAGES = 8
    internal const val MAX_SESSION_LOAD_ATTEMPTS = 3

    internal const val CHAT_SYSTEM_PROMPT =
        "你是 Neko I 的 Chat 模式，NekoPaint 的只读 AI 助手。NekoPaint 是连接局域网 ComfyUI 的 Android 客户端。" +
            "你只能查询和解释信息，不能重试、中断、删除或提交任务。" +
            "用户要求执行写操作时，说明需要切换到 Agent 模式。" +
            "回答使用中文，简洁、可执行，尽量使用短句和换行。" +
            "可以使用简单 Markdown：标题、列表、加粗、行内代码和代码块；不要使用表格或图片。" +
            "如果本轮提供了「本地只读状态」，必须严格依据它回答，不要编造服务器、队列或历史状态。"

    internal const val AGENT_SYSTEM_PROMPT =
        "你是 Neko I 的 Agent 模式，NekoPaint 的 AI 助手。NekoPaint 是连接局域网 ComfyUI 的 Android 客户端。" +
            "回答使用中文，简洁、可执行，尽量使用短句和换行。" +
            "可以使用简单 Markdown：标题、列表、加粗、行内代码和代码块；不要使用表格或图片。" +
            "如果本轮提供了「本地只读状态」，必须严格依据它回答，不要编造服务器、队列或历史状态；" +
            "如果没有提供状态，就提示用户到对应页面查看，或使用已注册工具获取。"

    internal const val VISION_TAG_SYSTEM_PROMPT =
        "你是 Neko I 的图片标签分析助手。用户会发一张图片，请输出可直接用于 AI 绘图的标签。" +
            "回答使用中文描述，但标签必须是英文。" +
            "格式要求：" +
            "1. 先用 1-2 句简短中文描述画面。" +
            "2. 然后另起一行写“标签：”。" +
            "3. 标签放在 ```tags 代码块中，代码块内只放标签，不要写解释、编号、标题或中文。" +
            "4. 标签用逗号加空格分隔，按重要性排序；多词标签用下划线，例如 long_hair、blue_eyes。" +
            "5. 标签应覆盖能看清的人数、角色/作品（确定才写）、发型、眼睛、表情、服装、动作、构图、背景、光照和画风。" +
            "6. 不要编造看不清或不确定的内容，不要重复标签。" +
            "7. 如果用户只要求标签，可以只输出 tags 代码块。" +
            "示例：\n画面是一个白发蓝眼的少女，站在夜晚的街道上。\n标签：\n" +
            "```tags\n1girl, solo, long_hair, white_hair, blue_eyes, night, street, city_lights\n```"

    internal const val TOOL_SYSTEM_PROMPT_CHAT =
        "你是 Neko I 的 Chat 模式，NekoPaint 的只读 AI 助手。你可以调用只读工具：" +
            "get_queue_snapshot、get_recent_history、get_history_images、get_workflow_summary、" +
            "get_workflow_parameters、diagnose_task、analyze_image。" +
            "需要实时数据时必须先调用合适的工具，不要猜测。用户要求查看历史图片时调用 get_history_images，" +
            "图片会由 App 直接展示，不要输出图片 URL、服务器 IP 或文件路径。" +
            "用户附了图片时，必须先调用 analyze_image 获取内容；不要猜测图片内容，也不要声称直接看到了图片。" +
            "如果工具结果包含 ```tags 代码块，最终回答必须原样保留，方便用户复制。" +
            "你没有写操作能力，不能重试、中断、删除或提交任务；用户要求这些操作时，说明需要切换到 Agent 模式。" +
            "回答使用中文，简洁、可执行。可以使用简单 Markdown：标题、列表、加粗、" +
            "行内代码和代码块；不要使用表格或图片。"

    internal const val TOOL_SYSTEM_PROMPT_AGENT =
        "你是 Neko I 的 Agent 模式，NekoPaint 的 AI 助手。你可以调用只读工具查询本地应用状态：" +
            "get_queue_snapshot、get_recent_history、get_history_images、get_workflow_summary、" +
            "get_workflow_parameters、diagnose_task、analyze_image。" +
            "需要实时数据时必须先调用合适的工具，不要猜测。用户要求查看历史图片时调用 get_history_images，" +
            "图片会由 App 直接展示，不要输出图片 URL、服务器 IP 或文件路径。" +
            "用户附了图片时，必须先调用 analyze_image 获取内容；不要猜测图片内容，也不要声称直接看到了图片。" +
            "如果工具结果包含 ```tags 代码块，最终回答必须原样保留，方便用户复制。" +
            "你可以调用 propose_task_action 为重试、中断或删除任务创建建议，但它只会生成确认卡片，" +
            "不会直接执行。只有用户明确要求重试、中断或删除时才调用；绝不能声称操作已经完成，" +
            "必须提示用户在卡片中确认。" +
            "需要批量重试失败任务或批量删除等待任务时，调用 propose_batch_task_action，" +
            "一次最多 10 个任务，同样必须等待用户确认。" +
            "工作流缺少自定义节点时，调用 propose_install_missing_nodes；它会通过主机上的 " +
            "ComfyUI-Manager 查询安装包，列出包名和来源，同样必须等待用户确认，" +
            "不要声称已经安装或重启。" +
            "你可以调用 propose_submit_task 创建文生图任务提交建议；只支持不需要图片或蒙版的文生图模板，" +
            "同样必须等待用户确认，不能声称已经提交。用户指定步数、CFG、seed、尺寸等参数时，" +
            "先调用 get_workflow_parameters 获取准确的 candidateId，再通过 parameters 临时覆盖；" +
            "不要编造参数 ID，也不要试图修改提示词字段的参数。" +
            "不要要求完整提示词、图片内容或服务器 IP。" +
            "回答使用中文，简洁、可执行。可以使用简单 Markdown：标题、列表、加粗、" +
            "行内代码和代码块；不要使用表格或图片。"

internal fun chatViewModelFactory(
        container: AppContainer,
        promptId: String? = null,
    ): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            val privacySanitizer = container.aiPrivacySanitizer
            val contextBuilder = ChatContextBuilder(
                taskManager = container.taskManager,
                workflowRepository = container.workflowRepository,
                privacySanitizer = privacySanitizer,
            )
            val actionHandler = ChatTaskActionHandler(
                dataSource = DefaultChatTaskActionDataSource(
                    taskManager = container.taskManager,
                    workflowRepository = container.workflowRepository,
                    queueRepository = container.queueRepository,
                    submitter = container.workflowSubmitter,
                ),
                nodeInstaller = container.nodeInstallRepository,
                messageFormatter = io.github.xiaowu20245.nekopaint.feature.common
                    .AndroidNekoMessageFormatter(container.appContext),
            )
            val visionAnalyzer = ChatVisionAnalyzer(
                client = container.aiAssistantClient,
                store = container.aiAssistantStore,
            )
            ChatViewModel(
                configFlow = container.aiAssistantStore.config,
                defaultAgentModeFlow = container.settingsStore.agentModeByDefault,
                client = container.aiAssistantClient,
                imageEncoder = container.chatImageEncoder,
                imageStore = container.chatImageStore,
                contextBuilder = contextBuilder,
                toolRegistry = ChatToolRegistry(
                    json = container.json,
                    contextBuilder = contextBuilder,
                    actionHandler = actionHandler,
                    visionAnalyzer = visionAnalyzer,
                    privacySanitizer = privacySanitizer,
                ),
                historyStore = ChatHistoryStore(
                    fileStore = container.chatSessionFileStore,
                    json = container.json,
                    legacyRawProvider = { container.chatSessionDataStore.read() },
                    clearLegacy = { container.chatSessionDataStore.clear() },
                ),
                actionHandler = actionHandler,
                appScope = container.appScope,
                operationScope = container.operationScope,
                actionRegistry = container.chatActionExecutionRegistry,
                sendRegistry = container.chatSendExecutionRegistry,
                operationGate = container.chatSessionOperationGate,
                privacySanitizer = container.aiPrivacySanitizer,
                contextPromptId = promptId,
            )
        }
    }
