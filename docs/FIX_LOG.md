# 修复日志

## 第 1 批：CR-001 / CR-002 / CR-004

> 修复日期：2026-11-15  
> 分支：`fix/security-data-correctness`  
> 基于：`master@354c7b3`  
> 状态：**已实现并完成本地自动验证；等待独立代码审核。尚未提交 Git commit。**

### 1. 范围

本轮只处理：

- CR-001：AI Base URL 非法时崩溃
- CR-002：切换 AI 服务商时保留旧 API Key
- CR-004：AI API Key 通过明文 HTTP 发送

未包含：

- CR-003（AI 第三方数据披露、脱敏、隐私文档、跨设置页保存拆分）
- CR-006、CR-007、CR-014、CR-017、CR-019

### 2. 修改文件

#### 新增生产代码

- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/network/AiEndpointValidator.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/network/AiCredentialPolicy.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/network/AiEndpointPolicy.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/model/ai/AiHttpConsent.kt`

#### 修改生产代码

- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/network/AiAssistantClient.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/model/ai/AiAssistantConfig.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/datastore/AiAssistantStore.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/di/AppContainer.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/feature/settings/AiAssistantSettingsViewModel.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/feature/settings/AiAssistantSettingsScreen.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/feature/settings/AiProviderPreset.kt`
- `app/src/main/res/values/strings.xml`

#### 新增测试

- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiEndpointValidatorTest.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiEndpointPolicyTest.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiEndpointConsistencyTest.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiCredentialPolicyTest.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiAssistantClientUrlTest.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiAssistantClientCredentialTest.kt`

### 3. 实际实现

#### CR-001

- 新增共享 `AiEndpoint`、`AiAddressClass` 和 `AiEndpointValidator`。
- 使用 OkHttp `HttpUrl` 解析 Base URL。
- 拒绝空地址、空白、反斜杠、非法 IPv4、非法端口、query、fragment/userinfo。
- 统一使用 `HttpUrl.Builder` 生成 `/chat/completions`，完整 endpoint 不重复拼接。
- `AiAssistantClient.executeChat()` 将 URL、`Request`、实际请求全部放入异常边界。
- UI 增加 Base URL 错误提示；非法地址无法测试/保存。
- `AiAssistantConfig.isConfigured` 保持“必填字段非空”语义，安全校验由 validator 和客户端执行。

#### CR-002

- `AiAssistantConfig` 增加 `apiKeyOrigin`，`AiAssistantStore` 持久化该字段。
- `AiCredentialPolicy` 统一判断：
  - 无 Key：无需处理；
  - 缺少 origin：fail-closed；
  - origin 相同：允许；
  - origin 不同：要求确认清空；
  - 新地址非法：阻止请求。
- `AiAssistantClient` 在请求前再次校验 `apiKeyOrigin`，旧 Key 不能跨 origin 发送。
- 设置页：
  - 预设切换、手动改 origin 不静默清空 Key；
  - 保存/测试时通过确认对话框处理绑定或清空；
  - 用户取消编辑时保留原 Key；
  - 旧配置缺少 `apiKeyOrigin` 时显示警告并要求显式绑定或重输。
- 删除未使用的 `AiProviderPreset.toConfig(currentKey)`，避免误用旧 Key。

#### CR-004

- 新增 `AiEndpointPolicy`：
  - 公网 HTTP 无论有无 Key、是否信任均阻止；
  - 回环/私网 HTTP 无 Key 允许并显示明文警告；
  - 回环/私网 HTTP + Key 需要 `httpKeyApprovedOrigins` 显式确认；
  - `.local`/单标签域名归为 `LocalDomain`，默认阻止，`httpTrustedOrigins` 显式信任后按私网处理，带 Key 时仍需 Key 确认；
  - 信任按精确 origin 记忆。
- `AiAssistantStore` 新增 `httpConsent`、`trustHttpOrigin()`、`approveHttpKeyOrigin()`；清除 AI 配置时一并清理。
- AI OkHttp 客户端与 `AiAssistantClient` 都关闭自动重定向，3xx 返回受控错误。
- 设置页增加 HTTP 安全提示、确认对话框和错误状态。

### 4. 测试与构建结果

实际执行：

```text
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleDebug
git diff --check
```

结果：

| 项目 | 结果 |
| --- | --- |
| `:app:testDebugUnitTest` | **通过**：61 个测试套件，297 tests，0 failures，0 errors |
| `:app:lintDebug` | **通过**：0 errors / 9 warnings / 3 hints |
| `:app:assembleDebug` | **成功** |
| `git diff --check` | **通过**（仅 LF/CRLF 提示，无空白错误） |

新增测试数：45。

Baseline：审查前的 252 tests / 0 failures；本批后为 297 tests / 0 failures。

### 4.1 第 1 批代码复审修复（B1-01～B1-07）

- **B1-01**：`onApiKeyChange()` 不再在 Base URL 非法时沿用旧 `apiKeyOrigin`；新 Key 只有在当前 endpoint 合法时才绑定当前 origin。
- **B1-02**：抽出纯逻辑 `AiAssistantSettingsPolicy`，并新增 `AiAssistantSettingsPolicyTest`，覆盖非法 URL、旧 Key 缺失 origin、同 origin/跨 origin 预设、公网 HTTP 阻断和旧 Base URL 非法不可绑定。
- **B1-03**：`AiAssistantFormState` 增加 `policyBlocked`；公网 HTTP 等硬阻断时 `canSubmit=false`，测试/保存按钮不可点击。
- **B1-04**：`applyPreset()` 通过 `presetRequiresKeyClear` 判断；同 origin 且旧 Key 缺少 origin 时保留 Key，跨 origin 才提示清空。
- **B1-05**：`originalBaseUrlValid` 记录加载时原始 Base URL 是否合法；旧地址非法时只允许清空/重输，不提供“绑定到新地址”。
- **B1-06**：策略阻断提示仍部分硬编码在 ViewModel，未全部迁移到 `strings.xml`；已在本日志列为未完成项。策略阻断提示颜色已改为 error 语义色。
- **B1-07**：新增 `AiAssistantClientPolicyTest`，验证公网 HTTP、未信任 `.local`、私网 HTTP + 未确认 Key 均不经过 transport；确认后请求可到达 transport。

新增/修改相关文件：

- `app/src/main/java/io/github/xiaowu20245/nekopaint/feature/settings/AiAssistantSettingsPolicy.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/feature/settings/AiAssistantSettingsPolicyTest.kt`
- `app/src/test/java/io/github/xiaowu20245/nekopaint/core/network/AiAssistantClientPolicyTest.kt`
- `AiAssistantSettingsViewModel.kt`
- `AiAssistantSettingsScreen.kt`

### 4.2 第 1 批复审修复（B2-01～B2-05）

- **B2-01**：新增 `originalApiKey` 和 `keyEdited`；`canBindLegacyKey(originalBaseUrlValid, keyEdited)` 区分旧 Key 与用户新输入 Key。新 Key 在原始 Base URL 非法时仍可显式绑定到当前合法地址；旧 Key 仍 fail-closed。
- **B2-02**：抽取 `AiAssistantSettingsStore`、`AiAssistantSettingsClient` 接口；新增 `AiAssistantSettingsViewModelTest`，使用 fake store/client 覆盖绑定、清空、取消、保存持久化、公网阻断和 consent 写入失败流程。
- **B2-03**：`trustHttpOrigin()` / `approveHttpKeyOrigin()` / `currentHttpConsent()` 包在 `runCatching` 中；失败显示错误，不继续请求。
- **B2-04**：文案迁移仍推迟，已明确记录为未完成项。
- **B2-05**：`prepareRequest()` 在 `policyBlocked=true` 时使用策略消息，不再误报 Base URL 格式错误。

新增/修改相关文件：

- `core/datastore/AiAssistantSettingsStore.kt`
- `core/network/AiAssistantSettingsClient.kt`
- `feature/settings/AiAssistantSettingsPolicy.kt`
- `feature/settings/AiAssistantSettingsViewModel.kt`
- `app/src/test/.../feature/settings/AiAssistantSettingsPolicyTest.kt`
- `app/src/test/.../feature/settings/AiAssistantSettingsViewModelTest.kt`

### 5. 手工验收状态

已完成模拟器 UI smoke test（设备 `emulator-5554`，AVD `Medium_Phone_API_37.0`；adb 位于 `C:\Users\xiaowu\AppData\Local\Android\Sdk\platform-tools\adb.exe`，此前只是未加入 PATH）：

1. 非法 Base URL：显示“Base URL 格式无效，请检查地址”，测试/保存按钮不可点击。
2. 旧 Key 缺失 origin：显示绑定提示，测试时出现“确认 AI 配置变更”对话框；取消后不绑定、不保存。
3. 公网 HTTP：显示阻断提示，测试/保存按钮不可点击。
4. 预设切换：缺失 origin 时出现清空确认，取消后保持原配置。
5. Ollama HTTP + Key：显示明文 HTTP 警告，测试时出现 Key 二次确认；取消后不发送、不保存。
6. 真实保存：确认绑定后保存成功，`apiKeyOrigin` 写入 DataStore。
7. 杀进程重开：Base URL、Key 和绑定状态保留。
8. 已备份并还原模拟器 DataStore；未留下测试配置修改。

真实 AI 服务响应仍未连接；MockWebServer 已覆盖请求路径、请求头、重定向和策略阻断。

### 6. 与计划的差异

1. 新增 `AiEndpointConsistencyTest`，用于验证 credential 和 transport policy 使用同一 origin。
2. 设置页错误/警告文案暂用 ViewModel 内的中文提示，未全部迁移到 `strings.xml`；弹窗标题、按钮使用资源字符串。
3. `AiAssistantStore.updateServiceConfig` / `updatePersonaInstruction` 尚未实现，属于 CR-003 第 2 批范围；当前设置页保存仍可能整体写回缓存的人设/预指令，**该已知问题保留到第 2 批修复**。
4. 未实现 CR-003 的首次披露、隐私文档、脱敏和 AI 配置清除 UI。

### 7. 未解决/低优先级事项

- CR-003、CR-006、CR-007、CR-014、CR-017、CR-019 仍未实现，进入后续批次。
- B1-06/B2-04：部分用户可见文案仍硬编码在 ViewModel，未全部迁移到 `strings.xml`。
- B3-02：少量 ViewModel 路径未直接覆盖：`OriginChanged` 确认清空、`NeedsLocalTrust`/`NeedsKeyApproval` 成功路径、`applyPreset` ViewModel 状态、`testConnection` 失败、`store.save` 失败。
- B3-03：`originalApiKey` 使用未 trim 的 UI 值；低优先级整洁性问题。
- 真实 AI 服务/真实 ComfyUI 未连接；只使用了 MockWebServer。

独立复审结论：第 1 批代码与自动验证 **PASS**；模拟器 UI smoke test **PASS**；真实 DataStore 保存/重启/还原 **PASS**；批次验收 **PASS**。

### 8. Git 状态

```text
分支：fix/security-data-correctness
基线：354c7b3
第一批代码：已实现，待提交
文档：CODE_REVIEW.md / FIX_PLAN.md / FIX_REVIEW.md 未跟踪，不纳入本批提交
```

第 1 批提交范围：本日志、AI 相关生产代码和测试；不包含 `docs/CODE_REVIEW.md`、`docs/FIX_PLAN.md`、`docs/FIX_REVIEW.md`。

---

## 第 2 批：CR-003 AI 第三方数据披露、脱敏与隐私文案

> 修复日期：2026-11-15
> 分支：`fix/security-data-correctness`
> 基于：第 1 批提交 `b86fde6`
> 状态：已实现并完成 B5/B6 复审修复与自动验证；独立复审 **APPROVED**（`docs/FIX_REVIEW.md` 第 19 节，审核报告未纳入本批提交）；真实服务未连接。第 2 批 commit 已提交。

### 9. 范围与修改

本轮处理：

- AI 第三方数据披露与 origin 级确认
- 未确认时阻止测试/实际请求
- AI 客户端最终披露校验
- 系统/工具上下文脱敏
- AI 服务字段与 Neko 人设字段拆分保存
- “AI 未启用/本地兜底”状态与清除配置入口
- 关于页、README、PRODUCT、REQUIREMENTS、DECISIONS 隐私说明

新增生产文件：

- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/model/ai/AiDisclosurePolicy.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/network/AiPrivacySanitizer.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/privacy/SensitiveHostProvider.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/data/repository/ServerSensitiveHostProvider.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/datastore/NekoSettingsPreferences.kt`

修改生产文件：

- `core/datastore/AiAssistantStore.kt`
- `core/datastore/AiAssistantSettingsStore.kt`
- `core/datastore/SettingsStore.kt`
- `core/network/AiAssistantClient.kt`
- `di/AppContainer.kt`
- `feature/settings/AiAssistantSettingsViewModel.kt`
- `feature/settings/AiAssistantSettingsScreen.kt`
- `feature/settings/NekoSettingsViewModel.kt`
- `feature/chat/ChatContextBuilder.kt`
- `feature/chat/ChatToolRegistry.kt`
- `feature/chat/ChatViewModel.kt`
- `res/values/strings.xml`
- `REQUIREMENTS.md`
- `PRODUCT.md`
- `README.md`
- `DECISIONS.md`

新增测试：

- `core/model/ai/AiDisclosurePolicyTest.kt`
- `core/network/AiPrivacySanitizerTest.kt`
- `data/repository/ServerSensitiveHostProviderTest.kt`
- `feature/settings/CrossSettingsSaveTest.kt`
- `AiAssistantClientPolicyTest`（补充未确认披露请求数为 0）
- `AiAssistantSettingsViewModelTest`（补充披露确认流程、清除配置）

### 10. 实现说明

- `AiDisclosurePolicy` 使用 `origin + 披露版本` 记录确认；origin 变化或版本升级需要重新确认。
- `AiAssistantStore` 新增 `currentDisclosureAcknowledgements()`、`acknowledgeDisclosure()`；清除 AI 配置时一并清理。
- 设置页增加第三方数据披露卡片和“我已知晓并继续”；未配置时显示本地兜底状态。
- 测试连接在未确认披露时先弹出确认框；保存本地配置仍允许，但实际 AI 请求由客户端最终阻止。
- `AiAssistantClient` 在 URL、凭据、HTTP 策略校验后检查披露状态，未确认时请求数为 0。
- `AiPrivacySanitizer` 脱敏 Windows/UNC/Unix home 路径、URL、IPv4/IPv6 和当前服务器 host；短 host 不参与裸文本替换。
- `SensitiveHostProvider` 第 2 批只提供当前 `servers`；归档主机 provider 扩展留到 CR-006 第 4 批。
- `ChatContextBuilder` 和 `ChatToolRegistry` 的输出统一脱敏；用户主动输入的提示词正文不经过路径规则改写。
- `AiAssistantStore.updateServiceConfig` / `updatePersonaInstruction` 拆分保存；AI 设置页保存不再覆盖 Neko 人设，Neko 设置也不再覆盖 AI 服务字段。
- 设置页增加“清除 AI 配置”，同时清理 Key、origin、HTTP 信任和披露确认。

### 10.1 第 2 批复审修复（B4-01～B4-05）

- **B4-01**：`AiAssistantClient.disclosureProvider` 默认改为 `{ false }`；相关客户端测试显式传入 `{ true }`，新增默认拒绝测试。
- **B4-02**：Windows/UNC 路径规则改为在逗号、中文标点、分号或参数起始处截断；增加路径后跟 `seed/steps/cfg` 的测试。
- **B4-03**：新增裸 IPv6 匹配；Unix 路径规则覆盖 `/data/`、`/storage/`、`/sdcard/`、`/mnt/`；增加测试。
- **B4-04**：新增 `requestClearConfig` 的确认、取消、成功和失败 ViewModel 测试；修正本日志关于清除配置测试覆盖的描述。
- **B4-05**：增加披露写入失败、清除配置失败、路径+参数、裸 IPv6、Android 路径等测试；新增 `AiAssistantClientPrivacyTest`，直接检查实际 MockWebServer 请求体中的系统/工具内容已脱敏。
- **B4-07**：披露确认写入成功后直接更新本地确认集合，不再依赖写后读回；读回失败不会再次弹确认。
- B4-06/B4-08 仍作为低优先级残余项记录。

### 10.2 第 2 批复审修复（B5-01～B5-04）

- **B5-01**：`ServerSensitiveHostProvider` 改为可注入 `Flow<List<ServerProfile>>`，保留 `ServerConfigStore` 便捷构造；新增 `awaitReady()`，在首个 emission 前挂起。`AiPrivacySanitizer.awaitReady()` 转发该等待，`ChatViewModel.send()` 在组装请求前等待，关闭首条请求的空 host 窗口。新增 `ServerSensitiveHostProviderTest`，覆盖首轮 host、多服务器、更新后替换和空配置。
- **B5-02**：抽取 `NekoSettingsPreferences` seam，`NekoSettingsViewModel` 改用 `AiAssistantSettingsStore` / `NekoSettingsPreferences` 接口。新增 `CrossSettingsSaveTest`，用共享 fake store 覆盖两个顺序：先保存人设再保存 AI 服务字段、先保存 AI 服务字段再保存人设；断言互不覆盖。
- **B5-03**：发送历史消息时 `ChatViewModel` 对 `assistant` 内容调用 sanitizer；`AiAssistantClient.outboundContent()` 同时覆盖 `system` / `tool` / `assistant`，用户消息仍保留原文。`AiAssistantClientPrivacyTest` 增加 assistant 历史路径断言。
- **B5-04**：`AiAssistantClient.privacySanitizer` 改为无默认值的显式必传参数；生产 `AppContainer`、`ChatViewModel` 工厂和全部客户端测试显式注入。避免未注入调用方在 host 集合为空时静默不脱敏。
- **B5-05（未解决，低优先级）**：部分 ViewModel 错误/确认文案仍硬编码，沿用 B1-06/B2-04 记录，不阻塞本批。

### 10.3 第 2 批 B6 复审修复（B6-01～B6-09）

- **B6-01**：`ServerSensitiveHostProvider` 的 flow 失败、未发射即完成或超时都会让 `awaitReady()` 返回 `false`，不再永久挂起；失败不再逃逸到 `appScope`。`ChatViewModel.send()` 在等待失败时调用新的 `failUserMessage()`，清除 `sending`、标记用户消息错误并追加受控错误提示。
- **B6-02**：路径正则把双引号纳入边界，避免 JSON 工具参数被整段吞掉；`redactPath()` 在文件扩展名后保留中文诊断文本（如 `<本地路径> 处理失败`），但不保留无扩展名目录中的空格片段。
- **B6-03**：`AiAssistantClient` 的 `tool_calls[].function.arguments` 也经过 sanitizer；实际请求体测试解析嵌套 JSON，断言路径/host 已脱敏且 `cfg` 字段结构保留。
- **B6-04**：明确 `ServerConfigStore` 首次 emission 是完整 DataStore 快照，空列表即“当前无服务器”；新增“首个空快照放行、后续 host 更新”时序测试，避免把正常空配置误判为永久等待。
- **B6-05**：`AiAssistantClient.executeChat()` 在构建请求体前统一等待 `privacySanitizer.awaitReady()`；失败时返回 `Result.failure`，不产生网络请求。新增“等待期间请求数为 0、放行后 host 被脱敏”和“provider 不可用时请求数为 0”两个实际客户端测试，覆盖 `testConnection`、翻译/润色和工具调用的共同入口。
- **B6-06**：`ServerSensitiveHostProviderTest` 增至 7 个测试，覆盖首个 emission 前挂起、flow 抛异常、流结束无 emission、永不发射超时、首个空快照后更新、多服务器和更新替换。`ChatViewModel.send()` 失败收口因依赖具体 Android 类未新增直接单测，由代码路径和 provider 测试共同覆盖。
- **B6-07**：移除 `AiPrivacySanitizer`、`ChatViewModel`、`ChatContextBuilder`、`ChatToolRegistry` 的空 host 默认构造；所有调用方（含测试）显式传入 sanitizer，测试用 `SensitiveHostProvider { emptySet() }` 明确表达“无 host”。
- **B6-08（低，未解决）**：`CrossSettingsSaveTest` 仍使用共享 fake store；真实 `AiAssistantStore` 需要 Android Context/DataStore，本轮未新增真实存储回归，已记录为残余。
- **B6-09**：删除 AI 设置页不再保存的 `onPersonaChange` / `onPreInstructionChange` 和 `AiAssistantFormState` 中的 persona/preInstruction 字段，避免未来复用入口时静默不保存。

### 11. 测试与构建结果

实际执行：

```text
.\gradlew.bat :app:testDebugUnitTest --rerun-tasks
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleDebug
git diff --check
```

结果：

| 项目 | 结果 |
| --- | --- |
| `:app:testDebugUnitTest --rerun-tasks` | **通过**：66 个测试套件，330 tests，0 failures，0 errors |
| `:app:lintDebug --no-daemon` | **通过**：0 errors / 9 warnings / 3 hints |
| `:app:assembleDebug` | **成功** |
| `git diff --check` | **通过**（仅 LF/CRLF 提示，无空白错误） |

新增测试数：33（第 2 批新增；B4 阶段 18，B5 阶段 4，B6 阶段 11）。

### 12. 手工验收状态

已在模拟器 `emulator-5554`（Medium_Phone_API_37.0）打开 AI 服务页：

- 页面显示“第三方 AI 数据披露”卡片和“我已知晓并继续”按钮。
- 点击确认后卡片消失，确认状态写入 DataStore。
- 独立复审已在同一模拟器执行“清除 AI 配置”确认：页面显示本地兜底状态，Base URL/Key 清空，披露卡片重新出现。
- 已备份并还原 `files/datastore/ai_assistant_settings.preferences_pb`，未保留测试确认状态。
- 真实第三方 AI 服务未连接；实际请求体脱敏仍以单元测试为主。
- B6 修复主要涉及等待失败路径和客户端最终防线，未改变页面布局，本轮未重复模拟器 UI smoke test。

### 13. 已知限制与未解决项

- CR-003 的第三方实际数据流尚未通过真实 AI 服务验证；只验证了本地逻辑和模拟器 UI。
- `ServerSensitiveHostProvider` 首个 emission 前的空 host 窗口已由 `awaitReady()` 关闭；`AiAssistantClient.executeChat()` 在所有真实发送路径的统一入口再次等待，失败时不发请求。首个 emission 被视为完整快照，空配置按“当前无服务器”处理。
- 发送历史消息时 `assistant` / `tool` / `system` 内容纳入脱敏，用户消息保留原文；这是有意设计，避免改写用户主动输入。旧会话中未归档的裸短 host 仍受脱敏规则残余限制。
- `AiPrivacySanitizer` 对旧历史中无归档元数据、仅裸短 host 的覆盖仍有残余限制；第 4 批 provider 扩展后继续回归。
- `CrossSettingsSaveTest` 仍基于 fake store，未直接覆盖真实 `AiAssistantStore`/DataStore 写入（B6-08，低优先级）。
- `ChatViewModel.send()` 的 provider 失败收口未新增直接单测；该方法依赖具体 Android 类，本轮由 provider 失败测试 + 代码路径确认（B6-06 残余）。
- 第 2 批新增的文案已进入 `strings.xml`；此前第 1 批剩余的部分错误提示仍在 ViewModel 中硬编码，继续作为低优先级项记录（B5-05）。
- 复审 B7 低优先级残余：`ChatViewModel.send()` 失败无直接单测（B7-01）、tool arguments 中 URL 紧邻 JSON 引号会破坏嵌套 JSON（B7-02）、参数标记后可能保留第二个路径（B7-03）、既有 suspend provider 的 `runCatching` 取消语义（B7-04）、损坏 `servers_json` 退化为空快照（B7-05）。

### 14. 独立复审结论

- 第 2 批 B6 修复后独立复审：**APPROVED**。
- 第 2 批已提交为 `fix: 完成 AI 第三方披露与隐私边界修复`；审核报告 `docs/FIX_REVIEW.md` 保持未跟踪，不纳入提交。
- 独立验证：66 suites / 330 tests / 0 failures / 0 errors；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- 允许提交第 2 批 commit 并进入第 3 批 CR-017。
- 上表 B5-05、B6-08 和 B7-01～B7-05 均为低优先级残余，不阻断本批；复审建议进入第 3 批前优先处理 B7-02。

---

## 第 3 批：CR-017 服务器地址校验与 WebSocket 异常边界

> 修复日期：2026-11-15
> 分支：`fix/security-data-correctness`
> 基于：第 2 批提交 `9c8ad0e`
> 状态：已实现并完成 B8 复审修复与独立复核；**APPROVED**（`docs/FIX_REVIEW.md` 第 22 节）。第 3 批 commit 已提交。

### 15. 范围与修改

本轮处理：

- CR-017：服务器 host 严格校验、IPv6 规范化与端口校验。
- 旧 DataStore 非法配置的 `InvalidConfig` 终止状态。
- WebSocket URL/请求创建异常边界，非法配置不进入无限重连。
- 非法配置下停止 Queue/History/Server 自动远程刷新，保留本地缓存。
- `ComfyApiFactory` 非法 base URL 的受控异常与调用点审计。
- 第 2 批复审建议的 B7-02：URL 正则 JSON 边界与 tool arguments 嵌套 JSON 测试。

新增生产文件：

- `app/src/main/java/io/github/xiaowu20245/nekopaint/core/network/ServerEndpointValidator.kt`
- `app/src/main/java/io/github/xiaowu20245/nekopaint/data/repository/RemoteRefreshPolicy.kt`

修改生产文件：

- `core/model/ServerConfig.kt`
- `core/network/AiPrivacySanitizer.kt`
- `core/network/ComfyApiFactory.kt`
- `core/network/ComfyWebSocketManager.kt`
- `data/repository/NodeInstallRepository.kt`
- `data/repository/QueueRepository.kt`
- `data/repository/TaskManager.kt`
- `feature/chat/ChatContextBuilder.kt`
- `feature/history/HistoryScreen.kt`
- `feature/queue/QueueScreen.kt`
- `feature/server/ServerError.kt`
- `feature/server/ServerScreen.kt`
- `feature/server/ServerUiState.kt`
- `feature/server/ServerViewModel.kt`
- `res/values/strings.xml`

新增测试：

- `core/network/ServerEndpointValidatorTest.kt`
- `core/network/ComfyApiFactoryTest.kt`
- `data/repository/RemoteRefreshPolicyTest.kt`
- `feature/server/ServerFormTest.kt`（补充非法 host 和 IPv6 规范化）
- `core/network/AiPrivacySanitizerTest.kt`（补充 URL JSON 边界）
- `core/network/AiAssistantClientPrivacyTest.kt`（补充 tool arguments 嵌套 URL）

### 16. 实现说明

#### 16.1 地址校验与模型

- 新增 `ServerEndpointValidator`，只接受 `http`/`https`、合法端口 `1..65535`、合法 IPv4/域名/IPv6。
- 拒绝空白、`/`、`\`、`#`、`?`、`@`、userinfo、不完整或重复 IPv6 方括号、单冒号 host、非法 IPv4 octet。
- 裸 IPv6（如 `::1`、`fe80::1`）规范化为方括号形式；已带方括号的地址保持可用。
- `ServerConfig.baseUrl` 保留为显示/兼容字符串，但明确标注可能对旧配置非法；网络代码统一走 `ServerEndpointValidator.require`。
- `ServerForm.toConfigOrNull()` 和 `ServerViewModel.validateForm()` 共用 validator；保存时写入规范化 host。
- 新增 `ServerError.InvalidConfig` 和对应文案；服务器卡片显示可编辑的配置错误。

#### 16.2 WebSocket 与 API 工厂

- `ComfyConnectionState` 增加 `InvalidConfig`。
- `ComfyWebSocketManager.start()` 在进入重连循环前校验配置；非法配置直接进入 `InvalidConfig`，关闭旧 socket，不启动退避重连。
- URL 构造、`Request.Builder`、`newWebSocket` 全部包在异常边界内；`CancellationException` 原样传播；非法 URL 归类为 `InvalidConfig`，其他创建失败进入 `Reconnecting`。
- 修正 OkHttp WebSocket URL 语义：`HttpUrl` 只接受 `http`/`https`，实际请求使用 `http(s)://host:port/ws?clientId=...`，不再把 `ws://` 字符串交给 `Request.Builder`。
- 配置 Flow 变化后重新校验；修正配置可自动恢复连接。
- `ComfyApiFactory.create(config)` / `createManager(config)` 先验证 endpoint，非法时抛 `InvalidServerConfigException`；`create(baseUrl)` 同样校验 scheme/host/port/根路径。
- `NodeInstallRepository` 的 `createManager` / `create` 裸调用补 `runCatching`，返回受控 `Result.failure`。
- `QueueRepository` 的 history image base URL 使用已验证 endpoint。

#### 16.3 自动刷新与 UI

- 新增 `RemoteRefreshPolicy`；`TaskManager.refresh()` 对非法配置只加载本地任务，不调用 `queue()` / `history()`。
- 非法配置下设置受控错误，保留上次队列/历史缓存，不清空本地记录。
- `QueueScreen` / `HistoryScreen` 在 `InvalidConfig` 时停止自动轮询；`ServerScreen` 在活动卡片为 `InvalidConfig` 时停止 5 秒探测。
- `QueueScreen` 无缓存且配置非法时显示配置错误空状态，不再永久转圈。
- `HistoryScreen` 显示配置无效/上次数据提示；`ChatContextBuilder` 连接状态增加“配置无效”。
- 其他 `taskManager.refresh()` 调用点（WorkflowDetail、Settings、ChatTaskAction）统一经过带守卫入口。

#### 16.4 B7-02

- `AiPrivacySanitizer.URL` 正则增加 `"`、`}` 边界，避免 URL 位于 JSON 字符串值末尾时吞掉结束引号；不移除 IPv6 URL 的 `]`。
- 新增 sanitizer 纯函数测试、IPv6 URL JSON 测试和实际客户端 tool arguments 嵌套 JSON 解析测试。

### 17. 测试与构建结果

实际执行：

```text
.\gradlew.bat :app:testDebugUnitTest --rerun-tasks
.\gradlew.bat :app:lintDebug --no-daemon
.\gradlew.bat :app:assembleDebug
git diff --check
```

结果：

| 项目 | 结果 |
| --- | --- |
| `:app:testDebugUnitTest --rerun-tasks` | **通过**：72 个测试套件，362 tests，0 failures，0 errors |
| `:app:lintDebug --no-daemon` | **通过**：0 errors / 9 warnings / 3 hints |
| `:app:assembleDebug` | **成功** |
| `git diff --check` | **通过**（仅 LF/CRLF 提示，无空白错误） |

新增测试数：32（第 3 批新增；第 2 批基线 330）。

### 18. 手工验收

模拟器 `emulator-5554`（Medium_Phone_API_37.0）：

1. 服务器表单输入 `foo#bar`：显示“地址格式无效…”，保存被拦截。
2. 输入 `[::1`：显示同一错误，保存被拦截。
3. 输入裸 `::1` 并保存：卡片地址显示 `http://[::1]:8188/`，连接成功（模拟器可访问本机 ComfyUI）。
4. 通过临时 instrumentation 写入旧非法配置 `foo#bar` 后重启：
   - App 不崩溃；
   - 服务器卡片显示“服务器配置无效，请编辑地址或端口”；
   - 队列页显示“配置无效”和配置错误空状态，不再永久转圈；
   - 历史页保持本地展示并提示远程刷新已暂停；
   - 未出现持续 WebSocket 重连。
5. 将同一配置改为 `127.0.0.1:8188` 并保存：卡片无需手动刷新即自动进入探测，随后恢复在线；Queue/History 自动刷新恢复。
6. 临时 instrumentation 测试文件已删除，测试 APK 已卸载；未纳入提交。

### 19. 已知限制与未解决项

- 真实 ComfyUI 只验证了模拟器可访问的 `127.0.0.1` / `::1`；未覆盖真实局域网 HTTPS、自签名证书和公网反向代理。
- B7-03（参数标记后可能保留第二个路径）、B7-04（既有 suspend provider 的 `runCatching` 取消语义）、B7-05（损坏 `servers_json` 退化为空快照）仍为低优先级残余。
- B5-05（ViewModel 文案硬编码）、B6-08（跨设置页只测 fake store）继续作为低优先级记录。
- B8-03（`ComfyWebSocketManager` 状态机仍缺自动化测试；已补 `ComfyWebSocketUrlTest`）、B8-07（`TaskManager` 的 `activeServerId` 与 `config` 分开读取）仍为低优先级残余。
- `ServerConfig.baseUrl` 仍保留给显示/旧测试；网络入口已迁移到 validator，但未来新增调用方仍需遵守该约束。
- 非法配置的持久化注入使用临时 instrumentation；正式回归建议后续增加可复用的 androidTest 或 debug 诊断入口。

### 20. 独立复审结论

- 初次第 3 批复审：**CONDITIONAL**（`docs/FIX_REVIEW.md` 第 20 节）。核心问题是保存非法配置修正后，ServerScreen 的 `refreshCard()` 可能读取尚未合并的旧 profile，导致 `InvalidConfig` 卡住。
- 已修复 B8-01，并处理 B8-02/B8-04/B8-05/B8-06；B8-03/B8-07 继续作为低优先级残余。
- 修复后：72 suites / 362 tests / 0 failures；lint 0 errors / 9 warnings / 3 hints；assemble 成功；`git diff --check` 通过。
- 等待 B8 修复后的独立复审。

### 21. 第 3 批复审修复（B8-01～B8-08）

- **B8-01**：`ServerViewModel.saveAndConnect()` 保存成功后直接更新卡片状态并调用 `refreshProfile(profile)`，不再依赖 `_uiState.cards` 已合并；`combine` 使用 `mergeServerCard()`，endpoint 变化时清除旧 `InvalidConfig`/snapshot/时间；`ServerScreen` 轮询 effect key 增加 profile id 和 `endpointKey`。新增 `ServerCardMergeTest` 覆盖旧错误清理和同 endpoint 错误保留。模拟器复验：非法配置改为合法地址保存后，卡片自动从“配置无效”进入探测，无需手动刷新；设置 adb reverse 后 5 秒内自动在线。
- **B8-02**：`AiPrivacySanitizer.URL` 不再排除 `]`，IPv6 URL 可完整脱敏；新增 IPv6 URL JSON 测试。
- **B8-04**：`HistoryDetailScreen` 在 `InvalidConfig` 时跳过 10 秒刷新循环。
- **B8-05**：服务器折叠卡片对 `ServerError.InvalidConfig` 显示“配置无效”，不再统一显示“离线”。
- **B8-06**：`validateForm()` 独立校验 host 和 port，host 非法时不因端口也非法而被吞掉。
- **B8-08**：`ServerViewModel` 使用 `ServerProbeTracker` 维护每个 server id 的检测 generation；保存新 endpoint 时旧在途检测结果会被判定为过期并丢弃，不再回写旧 profile/snapshot/error。新增 `ServerProbeTrackerTest` 覆盖新 endpoint 使旧 generation 失效、重复同 endpoint 不重复启动、invalidate 丢弃在途结果和 finish 后允许重试。
- **B8-03/B8-07**：新增 `ComfyWebSocketUrlTest` 覆盖 http/https upgrade URL、clientId 编码和非法 endpoint；`ComfyWebSocketManager` 完整状态机测试仍作为低优先级残余，B8-07 仍低优先级。

### 22. 独立复审结论

- 第 3 批 B8-08 修复后独立复审：**APPROVED**（`docs/FIX_REVIEW.md` 第 22 节）。
- 独立验证：72 suites / 362 tests / 0 failures / 0 errors；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- 允许提交第 3 批 commit 并进入第 4 批 CR-006。
- 低优先级残余（不阻塞）：B9-01（A→B→A 快速回切时旧检测结果短暂写入，5 秒轮询自愈）、B9-02（缺 ViewModel 级检测回写测试）、B8-03（WebSocket 完整状态机测试）、B8-06（host/port 双错无直接 ViewModel 测试）、B8-07（`activeServerId`/`config` 分读）。
- 第 3 批 commit 已提交为 `fix: 完善服务器地址校验与连接异常边界`。

### 23. 原复审 Agent 最终确认

- 出具第 20 节初审的原复审 Agent 对 HEAD `4ecbe9d` 复核：**APPROVED**，第 20 节阻塞项 B8-01/B8-08 已闭合。
- 独立验证：72 suites / 362 tests / 0 failures / 0 errors；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- 确认 B8-01 保存后直接探测新 profile、`mergeServerCard` 清理旧 endpoint 状态、ServerScreen 轮询 key 包含 endpointKey。
- 确认 B8-08 的 `ServerProbeTracker` generation 机制会丢弃旧在途检测结果，且不再回写 profile。
- 低优先级残余（不阻塞）：B9-01、B9-02、B8-03、B8-06、B8-07。
- 允许第 3 批进入第 4 批 CR-006。

### 24. 指定复审会话最终确认

- 用户指定的复审会话对 HEAD `4ecbe9d` 独立复核：**APPROVED**，报告追加于 `docs/FIX_REVIEW.md` 第 24 节。
- 独立验证：72 suites / 362 tests / 0 failures / 0 errors；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- 确认 B8-01、B8-08 原始路径闭合；B8-02/B8-04/B8-05/B8-06 保持有效。
- 关键残余仍为 B9-01、B9-02、B8-03、B8-06、B8-07，均低优先级、不阻塞。
- 允许第 3 批正式关闭并进入第 4 批 CR-006。

---

## 第 4 批：CR-006 编辑服务器地址的缓存身份隔离

> 修复日期：2026-11-16
> 分支：`fix/security-data-correctness`
> 基于：第 3 批提交 `4ecbe9d`（复审记录 `57f2e04`）
> 状态：已实现并完成 B11～B18 复审修复与独立复核；**APPROVED**（`docs/FIX_REVIEW.md` 第 33 节）。第 4 批 commit 已提交。

### 25. 范围与修改

- 地址变化（scheme/host/port）生成新 `serverId`；只改名称/头像沿用原 id。
- 旧主机归档为 `ArchivedServer`，旧缓存目录不迁移、不删除。
- DataStore 同一 `edit` 替换/删除 profile、写入归档和 activeId。
- TaskManager 以 `ServerIdentity(serverId, endpointKey)` 作为缓存身份。
- History 主机分组使用归档名称；AI host 脱敏集合包含归档 host。
- 地址变化确认 UI；头像 staged 保存/回滚。

新增生产文件：

- `core/model/ServerEditPlanner.kt`
- `core/model/ArchivedServer.kt`
- `core/datastore/ServerConfigReplacement.kt`
- `data/repository/ServerIsolationCoordinator.kt`
- `data/repository/TaskRequestGuard.kt`
- `data/repository/TaskEventGuard.kt`
- `feature/history/HistoryHostBuilder.kt`

修改生产文件：

- `core/model/ServerProfile.kt`
- `core/datastore/ServerConfigStore.kt`
- `core/network/ComfyWebSocketManager.kt`
- `core/network/ServerEndpointValidator.kt`
- `data/repository/QueueRepository.kt`
- `data/repository/ServerRepository.kt`
- `data/repository/ServerSensitiveHostProvider.kt`
- `data/repository/ServerAvatarStore.kt`
- `data/repository/TaskManager.kt`
- `feature/history/HistoryViewModel.kt`
- `feature/server/ServerUiState.kt`
- `feature/server/ServerViewModel.kt`
- `feature/server/ServerScreen.kt`
- `res/values/strings.xml`
- `DECISIONS.md`（D-063）

新增测试：

- `core/model/ServerEditPlannerTest.kt`
- `core/datastore/ServerConfigReplacementTest.kt`
- `data/repository/ServerIsolationCoordinatorTest.kt`
- `data/repository/TaskRequestGuardTest.kt`
- `data/repository/TaskEventGuardTest.kt`
- `feature/history/HistoryHostBuilderTest.kt`
- `data/repository/ServerSensitiveHostProviderTest.kt`（归档 host 用例）

### 26. 实现说明

- `ServerEditPlanner` 只比较规范化 `endpointKey`；scheme/host/port 变化要求新 UUID。
- `ServerProfile.endpointKey` 对所有 IPv6 去方括号，`localhost`/`::1` 统一到 `127.0.0.1`。
- `ArchivedServer` 只保存 id、名称、地址、归档时间，不含凭据。
- `ServerConfigReplacementPlanner` 纯逻辑负责替换、删除、activeId 和归档 upsert；`ServerConfigStore` 在同一事务写入 servers/archived/active/cache 身份映射。
- `replaceServerEndpoint` 校验持久化 old endpoint、new id 冲突；失败返回 `Result.failure`，不再误报成功。
- `saveServer` 拒绝已存在 id 的 endpoint 变化和已归档 id 复活；移除未使用的 `save(config)` 兼容入口。
- `ServerViewModel` 地址变化弹确认框；确认生成新 UUID，取消不保存；头像先 stage 并备份旧文件，配置保存成功后才 commit；失败 rollback 并保留 draft/旧头像。
- `TaskManager` 使用 `ServerIdentitySnapshot(identity, config)`、`cache_identities_json` 持久化身份、`blockedIdentities` 集合、`TaskRequestGuard`/generation、`TaskEventGuard`、`stateMutex`；旧在途请求/旧 WebSocket 事件不能写新身份。
- `HistoryHostBuilder` 当前 profile 按 endpoint 分组；归档 id 独立只读组、始终 `active=false`，优先归档名称，无归档回退短 id。
- `ServerSensitiveHostProvider` 合并当前和归档 host。

### 27. 测试与构建结果

实际执行：

```text
.\gradlew.bat :app:testDebugUnitTest --rerun-tasks
.\gradlew.bat :app:lintDebug --no-daemon
.\gradlew.bat :app:assembleDebug
git diff --check
```

结果：

| 项目 | 结果 |
| --- | --- |
| `:app:testDebugUnitTest --rerun-tasks` | **通过**：78 个测试套件，392 tests，0 failures，0 errors |
| `:app:lintDebug --no-daemon` | **通过**：0 errors / 9 warnings / 3 hints |
| `:app:assembleDebug` | **成功** |
| `git diff --check` | **通过**（仅 LF/CRLF 提示） |

新增测试数：30（第 4 批新增；第 3 批基线 362）。

### 28. 手工验收

模拟器 `emulator-5554`：

1. 添加 `http://127.0.0.1:8188` 并连接成功。
2. 编辑 host 为 `127.0.0.2` 保存：显示地址变化确认框；确认后卡片显示新地址并自动探测。
3. 读取 `server_config.preferences_pb`：新 profile id 与旧 id 不同，旧 id 出现在 `archived_servers_json`，旧 host `127.0.0.1` 保留。
4. 再次编辑为 `127.0.0.3` 并取消：配置仍为 `127.0.0.2`，DataStore 没有 `127.0.0.3`。
5. 只修改名称：不出现地址变化确认框，server id 保持不变。
6. 临时 instrumentation 测试已删除，测试 APK 已卸载。

### 29. 已知限制与未解决项

- 未在模拟器制造旧主机的任务/历史/模型缓存后再替换地址；缓存隔离由 identity/token 逻辑、DataStore 归档检查和纯逻辑测试覆盖。
- `ServerConfigStore` 的真实 DataStore 事务未做 JVM 集成测试；使用 `ServerConfigReplacementPlanner` 测试 + 手工 DataStore 检查，不声称已做事务级 JVM 测试。
- 头像文件操作依赖 Android `Uri`/文件系统，未新增完整 JVM 集成测试；已补 staged 失败恢复逻辑。
- 旧版本升级前已发生同 id endpoint 变化且没有 `cache_identities` 的用户，无法在首次启动识别旧缓存；之后保存/替换开始记录身份。
- 归档元数据目前只增不减；历史清空是否清理归档仍待产品策略。
- B9-01/B9-02、B8-03/B8-06/B8-07 等第 3 批低优先级残余仍保留。
- TaskManager 完整集成测试、头像并发测试、`handleEvent` 旧事件测试仍为已知测试缺口。

### 30. 复审修复 B11～B15

- **B11-01～B11-08**：TaskRequestToken/generation、QueueRepository 显式 config、删除/清空历史使用捕获 serverId、activeId stale 修复、saveServer endpoint 守卫、归档 History active=false、队列状态清理。
- **B12-01～B12-06**：ServerIdentitySnapshot 绑定 identity+config；`stateMutex`/`withCurrentState` 原子检查+写回；staged 头像备份/回滚；stale activeId 测试。
- **B13-01～B13-06**：持久化 `cache_identities_json` + blockedIdentities set；stateMutex 覆盖 refresh/loadMore/delete/clear/reloadTasks；restoreTarget Result/rollback 观察；stale activeId 测试。
- **B14-01～B14-05**：ComfyEventEnvelope + TaskEventGuard；移除无条件 seed；restore 失败受控、compress false 检查；cache identity 只在 save/replace/delete 更新。
- **B15-01～B15-06**：WebSocket connectionToken 丢弃旧 socket 事件；identity 加载在锁内确认；commitStaged/rollback 结果观察；无 cache identity 的旧 profile fail-closed；saveServer 修复 stale activeId。
- 当前验证：78 suites / 392 tests / 0 failures；lint 0 errors / 9 warnings / 3 hints；assemble 成功；`git diff --check` 通过。

### 31. 复审修复 B16～B17

- **B16-01/B17-04**：`ComfyEventEnvelope` 携带 connectionToken + socketToken；连接循环每次重连递增 socketToken，旧 socket 的 onMessage/onOpen/onClosed/onFailure 全部校验；TaskManager 在 stateMutex 内先校验连接 token 和 socket token，再校验 endpoint/blocked。
- **B16-02/B17-02**：identity 切换、cache blocked 计算、状态清理合并到同一个 stateMutex 块；本地缓存加载后校验 identity + generation；updateTask 异步写盘前校验 token。
- **B16-03/B17-03**：commitStaged 检查 File.delete 结果并返回 Result；setAvatar/commitProfile 观察 commit/rollback 失败；restoreTarget 使用 ATOMIC_MOVE + fallback；writeBitmap/stageBitmap 失败删除 partial；avatarMutex 串行化所有头像 stage/save/rollback/commit。
- **B16-04**：新增 `ServerError.CacheIdentityUnknown` 与文案；ViewModel 区分缓存身份错误和头像错误。
- **B17-01**：saveServer 校验 cache identity 的值必须等于当前持久化 endpoint，避免改名/头像时把旧缓存 map 从 A 盖章成 B。
- **B17-05/B17-06**：无 cache map 的旧 profile 全部 fail-closed、测试缺口仍记录为低优先级。
- **B18-01～B18-03**：`commitProfile` 成功 cleanup 和 `delete(profile)` 纳入 avatarMutex；同 identity cache 缺失/清空也加入 blocked；`saveServer` 拒绝孤立 cache map；restoreTarget fallback 使用临时文件+rename；writeBitmap 异常删除 partial；cleanup 失败保留在最终卡片状态；`stop()` 递增 token。
- 当前验证：78 suites / 392 tests / 0 failures；lint 0 errors / 9 warnings / 3 hints；assemble 成功；`git diff --check` 通过。

### 32. 独立复审结论

- 第 4 批 CR-006 B18 修复后独立复审：**APPROVED**（`docs/FIX_REVIEW.md` 第 33 节）。
- 独立验证：78 suites / 392 tests / 0 failures / 0 errors；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- 允许提交第 4 批 commit 并进入第 5 批 CR-007。
- 低优先级残余 B19-01～B19-04：同 identity cache 失效时在途 refresh、draft/delete best-effort、新建 profile 旧缓存目录、集成测试缺口，不阻塞本批。
- 第 4 批 commit 已提交为 `fix: 隔离服务器地址变更后的缓存身份`。

### 33. 第 5 批 CR-007 修复（工作区，待最终复审）

> 状态：源码/测试已通过独立复审批次验收（APPROVED，`docs/FIX_REVIEW.md` 第 38 节），准备提交。

- **B20-01～B20-04（CR-007 主体）**：新增 `AtomicFileWriter`（同目录唯一临时文件 + fsync + 原子替换 + 失败保留原文件/清理临时文件）；`TaskStore`、`HistoryStore`、`HistoryAutoSaver`、`ModelCatalogStore`、`PromptLexiconRepository`、`WorkflowRepository` 写盘改用原子写；为任务/历史/模型目录增加 Mutex。
- **B20-05/B21-03**：新增 `TaskPersistenceQueue` 合并进度快照；single-flight drain、flush、仅新 key 淘汰、writer 失败重试一次并回调日志、shutdown 强制落盘；TaskManager 身份切换前后各 flush 一次，`MainActivity.onStop` 调用 `TaskManager.flushPending()`。
- **B21-01/B22-02**：抽取 `WorkflowTemplateStore`，用单一 Mutex 串行化 list/get/update/repair/rename/copy/delete/saveCompatibility/reanalyze/refreshAll；copy/refresh 全程持锁，避免重入。
- **B21-02/B22-01**：`readProfile` 在 sourceHash 不一致时内存重建检测字段、合并兼容候选值并标记 `repairRequired=true`，不再隐藏写回；普通保存经 `WorkflowRepairFlag` 三态 OR 保留标记，只有 `repairTemplate()` 能清除；普通保存与提交都调用 `WorkflowCandidateSafety`。
- **B22-03/B23-03**：队列 drain 区分普通/强制 flush；普通 drain 保留旧 generation 条目而不是丢弃，身份切换/关闭时强制落盘；writer 连续失败通过 `onWriteError` 记录 `AppLog`。
- **B22-04/B23-02**：新增 `WorkflowRepairFlowTest`（hash mismatch 普通保存保留标记、修复清除、修复失败保留、候选值/预设合并、只读/类型/未知候选拒绝、并发 update/repair/copy/refresh）、`JsonStorePersistenceTest`（History/ModelCatalog round-trip、legacy 迁移、损坏文件、原子失败保留、并发保存）、`WorkflowCandidateSafetyTest`、`TaskPersistenceQueueTest` 扩展、`AtomicFileWriterTest` 失败注入/并发写。
- **B23-01**：新增 `WorkflowCandidateSafety`：校验空/重复/不一致 id、只读选中、只读翻转、类型/分组变化、未知候选、INT/FLOAT/BOOLEAN 标量值；普通保存和提交前使用同一校验，失败不写 profile。
- **B23-04**：`AtomicFileWriter` 增加可注入 move seam，覆盖“已有目标文件 + move 失败内容不变 + 临时文件清理”；并发写同目标测试；Windows 下 move 增加有限重试。
- **B23-05**：修复合并仅迁移类型/分组/classType 兼容且值可解析的候选；primary prompt 必须可编辑且为文本类型；预设条目按 id/语义解析后清理失效/只读/类型不兼容项，activePreset 同步失效。
- **测试与验证**：84 suites / 432 tests / 0 failures / 0 errors / 0 skipped；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 38 节），独立统计与本轮一致；B24-01～B24-04 为低优先级残余，不阻塞本批。
- **手工验收**：模拟器 `emulator-5554`（API 28）注入 sourceHash 不一致模板后，列表显示“需修复”且快捷运行按钮 `enabled=false`；详情页显示修复横幅、修复按钮可用、提交生成按钮 `enabled=false`；点击“修复并保存”后横幅消失、profile `repairRequired=false` 且 sourceHash 与 api.json 一致、提交生成恢复可用；全程无 FATAL。
- **测试缺口/限制**：TaskManager 完整集成测试仍无法在无 Android Context/真实依赖下构造；关闭落盘由 `TaskPersistenceQueue.shutdown()`、scope cancel、身份切换双 flush 测试及 `MainActivity.onStop` 手工冒烟覆盖。`HistoryStore/ModelCatalogStore` 通过 internal 临时目录构造测试，生产仍使用 Context 构造。
- 第 5 批 commit 已提交为 `fix: 原子化工作流与任务持久化`（`5ce9d23`）。

### 34. 第 5 批补充 CR-019（已复审 APPROVED）

> 计划中第 5 批包含 CR-007 与 CR-019；前一批只提交了 CR-007，本轮补 CR-019。独立复审见 `docs/FIX_REVIEW.md` 第 40 节。

- **SafeFileNames**：新增 `data/repository/SafeFileNames.kt`。合法 `[A-Za-z0-9_-]{1,64}` 原样保留；已是 `sha256_<64 hex>`（71 字符）直接返回，避免二次哈希；空值、`.`、`..`、路径分隔符、冒号、空白、控制字符、中文、超长值统一哈希为固定 71 字符。
- **TaskStore**：`get/write/update/list/listAll` 全部通过安全文件名定位；`serverId` 目录名和 `promptId` 文件名都应用安全函数；原始 `promptId`/`serverId` 仍保存在 JSON 内容中，读取不从文件名反推；保存前用 `canonicalFile` 校验目标仍在 `rootDir` 内。合法 UUID/default 文件名不迁移；异常旧文件名不做路径回退读取。
- **TaskStore 测试 seam**：新增 internal 构造（临时 `filesDir`），生产 Context 构造不变。
- **新增测试**：`SafeFileNamesTest`（安全值原样、恶意值哈希、固定长度、稳定性/不同值不碰撞、已哈希不二次哈希）；`TaskStorePathTest`（合法 round-trip、`../../evil` 不越界且内容保留原值、恶意 serverId 哈希、list 从内容取 promptId、legacy default 迁移、损坏/非 JSON 文件忽略）。
- **验证**：86 suites / 442 tests / 0 failures / 0 errors / 0 skipped；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- **C20 修复**：`listAll` 不再用 hashed 目录名冒充空 serverId；`list(serverId)` 过滤内容 serverId 不一致的记录；`get` 拒绝内容 serverId 与请求不一致；legacy 迁移增加锁，避免并发 rename/copy 竞争；新增旧 UUID 文件可读、旧异常文件名不回退、serverId 不一致过滤、hashed 目录空 serverId 不复用目录名 4 个测试。
- **限制**：未在模拟器伪造 ComfyUI 返回恶意 promptId；路径穿越防护由纯函数 + 临时目录 TaskStore 测试覆盖，未做真实服务器联调。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 40 节）；86 suites / 446 tests、lint、assemble、diff check 与本地一致；C21-01～C21-04 为非阻塞低优先级残余。
- CR-019 补充 commit 已提交为 `fix: 安全处理任务记录文件名`（`78c474a`）。

### 35. 第 6 批 CR-014（已复审 APPROVED）

> 范围：高级模式把对象/数组等非标量输入当字符串编辑/写回，破坏工作流 JSON 类型。

- **ParameterDetector**：只有非 `JsonNull` 的 `JsonPrimitive` 才生成候选；对象/数组输入直接跳过，已知输入（如 `ckpt_name`）和上游提示词/尺寸解析同样要求标量。
- **WorkflowParser.scalarText()**：对象/数组返回 `null`，不再 `toString()`；JsonNull 也返回 null。
- **WorkflowJsonApplier**：
  - 写入前要求目标输入存在且为原始标量；对象/数组/JsonNull/连线/缺失输入均抛 `WorkflowApplyException`，不新增字段、不写字符串。
  - `UNKNOWN` 按原始标量类型写回：字符串→字符串、布尔→布尔、数字→Long/Double；解析失败抛异常。
  - 新增 `safeCandidates(rawJson, candidates)` 安全视图，只保留原始输入为标量的候选，不修改候选值。
- **WorkflowTemplateStore.readProfile**：读取旧 profile 后用 `safeCandidates` 过滤结构化候选，只影响内存不自动写回；api.json 缺失/不可解析时 fail-closed，候选置空并 `repairRequired=true`。
- **WorkflowRepository.submitSelected**：读取 api.json 后对模板候选和 selected 再做一次 `safeCandidates` 过滤，过滤后为空返回“没有可提交的标量参数”；api.json 缺失仍返回明确错误。
- **测试**：ParameterDetectorTest 对象/数组/已知输入/上游标量；WorkflowJsonApplierTest 对象/数组拒绝、UNKNOWN 字符串/数字/布尔类型保留、非法值/缺失输入拒绝、safeCandidates 过滤；WorkflowParserTest scalarText；WorkflowRepairFlowTest 旧 profile 结构化候选内存过滤 + 不改写 profile、api 缺失 fail-closed。
- **验证**：86 suites / 460 tests / 0 failures / 0 errors / 0 skipped；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- **手工验收**：注入含 `widget` 对象/`items` 数组旧候选的 profile；列表显示“1 项可选”，详情高级仅显示标量“文本”；点击保存后 profile 中结构化候选被清理，`api.json` 的 `widget`/`items` 原结构和类型保持不变；无 FATAL。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 41 节）；86 suites / 460 tests、lint、assemble、diff check 与本地一致；B25-01～B25-04 为非阻塞低优先级残余。
- 第 6 批 commit 已提交为 `fix: 保护工作流非标量输入不被字符串化`（`dd6e900`）。

### 36. 服务页离线徽章高频闪烁修复（已复审 APPROVED）

- **原因**：服务页 5 秒静默轮询在卡片尚无 snapshot 时仍把 `error` 清空并置 `isTesting=true`，导致“离线→检测中→离线”周期闪烁；`LaunchedEffect` 又把 `state.activeCard?.error` 作为 key，错误变化会反复重启轮询循环；另有 id 变化时的重复立即探测。
- **修复**：
  - 新增 `ServerRefreshPolicy.showTesting()`：手动刷新始终显示检测中；静默刷新只有“从未得到任何结果”（snapshot=null 且 error=null）才显示检测中，已在线/已离线卡片保持原徽章。
  - `ServerViewModel.refreshActive()` 跳过 `InvalidConfig`，避免无效地址自动重试；`refreshProfile()` 改用统一策略，不再清空已失败卡片的 error。
  - `ServerScreen` 的轮询 `LaunchedEffect` 移除 `error` key 和重复的立即刷新 effect，仅在 active id/endpoint/lifecycle 变化时重启；循环内 `refreshActive()` 读取最新状态。
  - 新增 `ServerRefreshPolicyTest` 覆盖手动/首次静默/离线/在线/缺失卡片。
- **验证**：87 suites / 465 tests / 0 failures / 0 errors / 0 skipped；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- **手工验收**：API 37 模拟器 `emulator-5554`，active 服务器 `127.0.0.2:8188` 离线；连续 10 次 uiautomator 采样（约 22 秒）状态徽章始终为“离线”，未再出现“检测中/离线”交替。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 42 节）；87 suites / 465 tests、lint、assemble、diff check 与本地一致；S1-01～S1-03 为非阻塞低优先级残余。
- 本次修复 commit 已提交为 `fix: 稳定服务页离线徽章刷新`（`af9696e`）。

### 37. 检测中最短展示时长补充（已复审 APPROVED）

- **问题**：即使后台轮询不再反复清空离线状态，首次/手动探测遇到连接立即失败时，“检测中”只出现几十毫秒就被“离线”替换，看起来仍像闪烁。
- **修复**：
  - `ServerRefreshPolicy` 增加 `MIN_TESTING_VISIBLE_MS = 1200` 和 `remainingTestingMs()`。
  - `ServerViewModel.refreshProfile()` 在网络结果返回后，如果本次显示“检测中”，先补足最短 1.2 秒再应用成功/失败状态；连接本身较慢时不额外延迟。
  - 保留上一轮策略：后台轮询在已有在线/离线结果时不进入“检测中”，只在首次无结果或手动刷新时展示。
  - `ServerRefreshPolicyTest` 增加最短展示剩余时间用例。
- **验证**：87 suites / 466 tests / 0 failures / 0 errors / 0 skipped；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- **手工验收**：API 37 模拟器离线服务器手动刷新；截图像素采样显示徽章背景从 danger 色切到 warning（检测中）并持续 4 帧，约 1.2 秒后才回到 danger（离线），不再瞬时闪一下。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 43 节）；87 suites / 466 tests、lint、assemble、diff check 与本地一致；S2-01～S2-03 为非阻塞低优先级残余。
- 本次补充 commit 已提交为 `fix: 延长检测中状态的最短展示时间`（`23143a0`）。

### 38. 第二轮第 1 批：共享契约 + CR-005/008/009（已复审 APPROVED）

- **共享契约**：
  - 新增 `TaskStatus`（submitting/unknown/queued/running/terminal）和 `TaskStatusSource`（DISK/LOCAL/WS/QUEUE/HISTORY）。
  - `TaskRecord` 增加 `requestedAt/requestedPromptId/statusUpdatedAt/statusSource`，旧 JSON 默认兼容。
  - 新增 `PromptSubmissionAttempt`/`AttemptState` 与可序列化 `ServerBinding`。
  - 新增 `TaskRecordRepository` + `TaskRecordObserver` + `TaskRecordWriteState`：写 TaskStore 后通知内存读模型，写失败可见；recorder 不依赖 TaskManager。
  - `TaskStore.delete(serverId, promptId)` 已实现。
- **CR-005**：`ClientIdStore` 增加 `Mutex`，抽出 `ClientIdAllocator`；32 并发只写一次；空白 ID 重生成；写异常向上传递。`WorkflowRepository` 捕获 clientId 读取异常并返回明确 Error。
- **CR-008**：`TaskStatusSyncPolicy` 改为“来源+时间”合并，不使用单一 rank；本地 `submitting/unknown` 不被旧磁盘 queued 覆盖；`reloadTasks` 合并 stored + live-only，不丢未写盘任务；队列/历史同步产生变更后通过 `TaskRecordRepository`/`TaskPersistenceQueue` 写盘；`success` 清空旧错误；TaskManager 注册 observer 同步内存读模型。
- **CR-009**：新增 `TaskProgressPolicy`，`ProgressState` 的 `finished` 节点计入完成集合；`total=0` 时 `overallPercent=null`，不再生成假 `0/1`；running value/max 只作为当前节点分数。
- **测试**：`ClientIdAllocatorTest`、`TaskStatusSyncPolicyTest`、`TaskProgressPolicyTest`、`TaskRecordRepositoryTest`、`TaskListSyncPolicyTest`、`TaskStorePathTest` 扩展 requested/delete/并发。
- **R2B1 修复**：
  - `TaskStatusSyncPolicy` 仅在 `useIncoming=true` 时采用 incoming 的 finishedAt/error/currentNode/progress；本地较新的终态元数据不被旧磁盘/历史回退。
  - Observer 回调投递到 TaskManager scope，并在 `stateMutex` 内更新 `_tasks`；与 WS/queue/history 串行化。
  - `TaskStore.delete` 使用同一写 Mutex；新增并发 update/delete 测试。
  - 新增 `TaskManager.remove/replace`、`TaskRecordWriteState.Deleted` 和 observer 删除通知。
  - `TaskRecordRepository.upsert` 归一化空白 serverId 后再通知 observer。
  - `ProgressState` 全部 finished 时不再取最后一个节点伪装 running；新增 `TaskProgressPolicy.runningNode()` 测试。
  - 新增 `TaskListSyncPolicy` 纯函数，覆盖 reload live-only、queue 变更只写一次、history 终态、observer 旧记录不覆盖 running。
  - `TaskManager.updateTask` 缺失任务时从 repository 读取或构造 placeholder，保证 WS 先到不丢事件；`TaskListSyncPolicy.applyEvent` 覆盖 upsert。
  - `TaskRecordRepository` 增加写 Mutex + sequence；`TaskRecordEventDispatcher` 单消费者按顺序投递 upsert/delete；TaskManager 丢弃过期 sequence。
  - `TaskManager.remove/replace`、`TaskRecordWriteState.Deleted`、observer 删除通知；record serverId 始终归一化为存储 scope。
  - `TaskProgressPolicy.finishing()` 清除 currentNode；QueueScreen 无 currentNode 时不再显示“未知节点”。
  - `TaskRecordRepository` 增加删除 tombstone：delete 后同一 serverId+promptId 的旧 upsert 被拒绝；不同 promptId 可正常写入。
  - `TaskManager.remove/replace` 改为走 repository delete/upsert，由 sequence/dispatcher 统一排序；replace 不再直接改内存。
  - 新增 `TaskRecordSequenceGate`；TaskManager 只接受递增 sequence，防止迟到事件复活/覆盖。
  - QueueScreen 无 currentNode 时隐藏整个节点步骤行/细进度条，`finishing()` 同时清空 value/max。
  - `updateTask` 对未知任务：仅当队列项属于本机 clientId 时构造内存 placeholder，且不持久化空 template；完整记录仍由预写/队列/历史补齐。
  - `TaskRecordEventDispatcher` 增加 `flush()`/`close()`/超时；`TaskRecordEventCoordinator` 抽出可测的 observer/update/remove/replace 协调器，remove/replace 返回前等待内存消费；replace 同 promptId 直接拒绝。
  - `TaskManager` WS 事件路径使用 `updateTaskLocked()`（调用方已持 stateMutex），避免 coordinator 再次加锁导致非重入死锁；新增持锁调用测试。
  - 未知 clientId/队列未到的事件先进入最多 256 条的 pending 缓冲，待 clientId/队列证据到达后重放；不再直接放行外部事件，也不丢本机事件。
  - 服务器切换清理 pending；dispatcher 关闭/超时返回 false，remove/replace 返回明确失败。
  - clientId 缺失/本机 ID 未加载时不再丢本机 WS 事件；只有双方 ID 都已知且不同才过滤。
  - tombstone 语义定为 v1 同 promptId 不允许重建，使用新 attempt ID；tombstone 仅进程内，重启自然清理。
  - **R2B1f 修复**：已确认外部 clientId 事件直接丢弃，不占 pending；remove/replace 清理对应 pending；flushPendingUpdates 检查 tombstone + 30s TTL；unknown pending 上限 256；clientId/队列证据到达后重放。
  - **R2B1g 修复**：pending map 所有增删/遍历统一 `pendingLock` 保护；新增 5s 周期 prune 与手动 `prunePending`；外部事件在 stored 存在时也检查；新增 external+stored、prune、pending 并发/持锁测试。
  - **R2B1f 修复**：`TaskRecordEventDispatcher.closed` 改 `@Volatile`；`TaskManager.shutdown()` 关闭 coordinator/dispatcher；flush 超时返回“磁盘已写、内存同步未完成（可安全重试）”；新增外部事件丢弃、删除后 pending 拒绝、TTL、flush 超时/close 测试。
- **验证**：95 suites / 519 tests / 0 failures / 0 errors / 0 skipped；lint 0 errors / 9 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 54 节）；R2B1h-01～R2B1h-04 为非阻塞低优先级残余。
- 第二轮第 1 批 commit 已提交为 `fix: 统一任务状态、持久化与进度`（`4036d60`）。

### 39. 第二轮第 2A 批：工作流批量提交后台化（已复审 APPROVED）

- 新增 `data/operation/OperationCenter`：独立 `operationScope`（不修改共享 appScope）、不可变 template 快照、RUNNING/PARTIAL/SUCCESS/FAILED/CANCELLED、success/failed/skipped/total、duplicate template guard、TTL 清理。
- 批量失败矩阵：400/本地校验/Error 记为 failed 并跳过剩余；成功继续；0 成功为 FAILED；支持 cancel（当前无 UI 入口）。
- `WorkflowDetailViewModel.submit()` 改为 OperationCenter.start + 状态观察；页面销毁不取消提交；历史 terminal 操作不会被新页面误当成本次结果；成功后仍同步执行值。
- `WorkflowsViewModel.quickRun()` 改为 OperationCenter + operationId 观察；离开页面继续；结果通知/摘要/刷新列表。
- `AppContainer` 创建独立 operationScope + operationCenter；Chat confirm、Node install 未迁移（按计划留到第 4/5 批）。
- 测试：`OperationCenterTest` 覆盖部分成功/skipped、0 成功、全成功、重复模板拒绝、lastSuccess。
- **R2A 修复**：非取消异常写入 FAILED；启动后立即应用当前 operation 状态；Validation 的 nodeErrors/fieldErrors 映射并触发兼容性复检；OperationCenter 增加 persistExecutionValues（成功执行值在 operationScope 落盘）；Workflows init 订阅 running/recent 操作并恢复摘要；quickRun 部分成功显示 failed/skipped 与错误详情；start 使用 startLock+LAZY job 原子占位；cancel 仅覆盖 RUNNING。
- **R2A2 修复**：Workflows handled 只在 terminal 标记、RUNNING 不吞终态；Detail 先清 UI 再应用 current state；异常 processed/failed 计数修正、success>0 为 PARTIAL 且持久化执行值；lastValidation 进入终态、PARTIAL 映射 Validation；Workflows 恢复 5 分钟窗口内终态；终态写使用 updateTerminal 防止 cancel 被覆盖；PARTIAL 更新 lastTemplate。
- **R2A3 修复**：QuickSubmitted 增加 failed/skipped 摘要并在 Snackbar 渲染（含 4 参字符串）；PARTIAL 摘要显示成功/失败/跳过；executionValuesPersisted 暴露给 ViewModel，成功/部分成功按落盘结果设置 dirty/saved；异常路径 runSucceeded 防双重计数；新增 cancel 不被终态覆盖、计数守恒测试。R2A3-04“提交后台继续”返回提示明确延后到 2B（不改变数据正确性）。
- 验证：96 suites / 525 tests / 0 failures / 0 errors / 0 skipped；lint 0/9/3；assembleDebug 成功；git diff --check 通过。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 58 节）；R2A4-01～03（ViewModel 测试/返回提示/cancel 竞争测试）为 2B 必须跟踪的非阻塞残余。
- 第二轮第 2A 批 commit 已提交为 `fix: 后台批量提交工作流`（`e9efdb2`）。

- **说明**：本批不包含 2B 的预写/unknown 提交路径、Chat、Node install；这些按计划后续批次接入。

### 40. 第二轮第 2B 批：提交幂等与本地任务记录（已复审 APPROVED）

- `WorkflowSubmitResult` 新增 `Unknown(promptId, message)`；`Success` 新增 `localRecordWarning`，用于“已提交但本地记录保存/迁移失败”的非阻断提示。
- `WorkflowRepository` 提交前生成稳定 `promptId` 并预写 `submitting` TaskRecord（`requestedAt/requestedPromptId/values/statusSource`）；预写失败直接返回 Error，不发送 POST。
- POST 复用该 promptId；超时/IO/空响应/429/5xx 写 `unknown` 并返回 Unknown。429/5xx 使用同一 ID 退避重试一次；400/401/403/413/422 写 `failed` 并返回 Validation。
- 服务器返回不同 promptId 时写新记录并携带 `requestedPromptId`，删除旧请求 ID；删除失败保留映射并通过 `localRecordWarning` 提示“本地存在一条旧请求记录”，不静默双记录。最终记录写入失败也返回 Success + warning。
- `WorkflowRepository` 增加 `internal WorkflowRepositoryDependencies`/`forTest` JVM seam：可注入临时 `WorkflowTemplateStore`、config/server/clientId provider、TaskRecordRepository、API factory 和 retry delay，不依赖 Android Context。
- 启动/刷新恢复：`PendingSubmissionRecoveryPolicy` 将超过 30s 的 `submitting` 降级为 `unknown`；TaskManager reload 归一化后落盘，队列/历史命中仍由 TaskListSyncPolicy 升级为 queued/running/终态。
- 队列页新增“本地待确认”区：展示 submitting/unknown 记录；unknown 提供“检查队列/历史”和“复用原 ID 重试”，重试走 `WorkflowRepository.retryUnknown`；历史详情再次生成仍使用新 attempt。
- OperationCenter 新增 UNKNOWN 状态和 unknown 计数：success>0 时为 PARTIAL，success=0 且有 unknown 时为 UNKNOWN；Detail/Workflows 展示未知/部分成功摘要与本地记录 warning。
- R2A4 闭环：新增 `WorkflowsViewModelTest`（RUNNING→terminal 摘要）与 `WorkflowDetailOperationPolicyTest`（快速终态、PARTIAL/UNKNOWN/warning）；Detail 顶部返回在后台提交运行中时 Toast 提示“提交将在后台继续”，不阻断返回；`OperationCenterTest` 新增 NonCancellable 终态写入与 cancel 竞争测试。
- **R2B 修复（第 59 节 CONDITIONAL 后）**：
  - R2B-01：Queue 重试 notice 拼接 `localRecordWarning`；Chat 批量重试把 warning 计入独立警告列表；Detail SUCCESS 合并“执行值落盘失败 + localRecordWarning”，不再只显示一项。
  - R2B-02：`retryUnknown` 重新读取磁盘当前记录，只在 UNKNOWN/SUBMITTING 时继续，并检查 `requestedPromptId` 相同但 promptId 不同的新记录；发现迁移接管则拒绝重试。Queue 本地待确认卡片持久显示“已迁移”及新任务 ID，并禁用重试。
  - R2B-03：补删除旧记录失败 warning、迁移后拒绝重试、空响应 unknown、OperationCenter UNKNOWN/partial 计数、reload 归一化落盘、Queue 重试控制器 Success/Unknown/warning/异常/finally、warning+落盘失败组合测试。
  - R2B-04：Queue 页消费 `TaskRecordWriteState.Failed`，常驻显示“任务记录写入失败”横幅。
  - R2B-05：Queue 重试改由独立 `QueuePendingRetryController` 在 operationScope 执行，try/finally 清理重试中状态；repository 重读存储状态降低旧对象竞态。
  - R2B-06：新增 `/history/{promptId}` 定向查询；Queue“检查”按钮调用 `TaskManager.recheckPending`，先查队列再定向查历史，未找到时明确提示可同 ID 重试。
- **R2B2 修复（第 60 节 CONDITIONAL 后）**：
  - R2B2-01：`QueueViewModel.recheckUnknown` 先解包内层 `Result<Boolean>`，新增 `describeRecheckResult`；网络/服务器失败显示“检查失败，请勿据此重试”，只有明确 false 才提示可复用原 ID。
  - R2B2-04：`/history/{promptId}` 改为 `Response<Map>`，新增 `HistoryLookupPolicy`：404/空 map/promptId 不匹配 -> NotFound；非 2xx -> Failed；只接受精确 promptId 命中，不再回退到其他条目。
  - R2B2-03：`TaskRecordRepository.prepareRetry` 在同一把写锁内复核 UNKNOWN/SUBMITTING、supersededBy 和迁移映射后再预写 SUBMITTING；重试不再有“重读后又被升级”的覆盖窗口。
  - R2B2-05：迁移删除失败时把旧记录持久化为 `unknown` + `supersededBy=新 ID`；`QueueMigrationPolicy` 优先使用该字段，Queue 即使新记录尚未进入内存读模型也显示“已迁移”并隐藏重试。
  - R2B2-02：新增 `PendingRecheckPolicy`（队列命中/历史命中/双未命中/查询失败编排）及 5 项测试、`HistoryLookupPolicy` 3 项、`QueueMigrationPolicy` 4 项、`QueueDiagnosticsPolicy` 2 项、`ChatTaskActionBatchRetryTest`、`TaskRecordRepository.prepareRetry` 4 项测试。
- **R2B3 修复（第 61 节 CONDITIONAL 后）**：
  - R2B3-01：服务器返回不同 promptId 且新记录 `upsert(completed)` 失败时，也把旧 prewrite 记录写为 `unknown + supersededBy=新 ID`；Queue 隐藏重试，`prepareRetry` 拒绝。新增“新记录写入失败 + 旧记录仍在”测试。
  - R2B3-02：新增 `recheckNotice` 作为 QueueViewModel 的实际解包接线，并测试内层 `Result.failure`、外层异常、true/false；避免只测描述函数。
  - R2B3-03：迁移扫描增加方向性：只有原始请求记录（promptId == requestedPromptId）才向后寻找新记录；新记录不会反向显示“已迁移到旧 ID”，`prepareRetry(new)` 也不再被旧记录误伤。补反向测试。
  - R2B3-04：记录为已知窄竞态——`prepareRetry` 读取 TaskStore，而 TaskPersistenceQueue 可能尚未落盘内存升级；正常 UI 已因 QUEUED 卡片消失而不可点击，同 ID 也由服务器去重。本批不引入版本号/CAS。
- **R2B4 修复（第 62 节 CONDITIONAL 后）**：
  - R2B4-01：`WorkflowRepository.retryUnknown` 只在 `current.promptId == requestedPromptId`（原始请求记录）时扫描迁移新记录；重试 ID 改为 `current.promptId`，迁移后的新记录用自己的 new ID 重试，不再被旧记录反向阻断，也不会用旧 ID 提交。
  - R2B4-02：补 `retryUnknown(new)` 测试（old+new 共存、new UNKNOWN，POST 使用 new-id 且不被旧记录阻断）与 `retryUnknown(old)` 对照测试（仍被 new 阻断、0 请求）。
- **R2B5 修复（第 63 节 CONDITIONAL 后）**：
  - R2B5-01：`submitSelected` 分离“POST/预写使用的 promptId”和“TaskRecord 保留的 requestedPromptId”；迁移新记录重试使用 new ID 提交，但记录继续保留 old→new 映射。成功 `completed` 不再覆盖 `requestedPromptId`。
  - R2B5-02：`retryUnknownUsesNewIdForMigratedNewRecord` 增加断言 new.requestedPromptId 仍为 old、重试后再次 `retryUnknown(old)` 返回 Error 且请求数仍为 1。
- 测试：新增 `PromptSubmissionPolicyTest`、`PendingSubmissionRecoveryPolicyTest`、`WorkflowSubmitPersistenceTest`（16 项：预写失败不发 POST、成功预写→queued、IO unknown、429 同 ID 重试、5xx 重试后 unknown、400 不重试、响应 ID 迁移、迁移删除失败 warning、迁移后拒绝重试、superseded 标记拒绝重试、新记录落盘失败标记旧记录、迁移新记录用 new ID 重试并保留映射、旧记录被新记录阻断、空响应 unknown、最终落盘失败 warning、unknown 同 ID 重试）、`WorkflowsViewModelTest`、`WorkflowDetailOperationPolicyTest`、`QueuePendingRetryControllerTest`、`PendingRecheckPolicyTest`、`HistoryLookupPolicyTest`、`QueueMigrationPolicyTest`、`QueueDiagnosticsPolicyTest`、`ChatTaskActionBatchRetryTest`；`TaskListSyncPolicyTest` 增加 unknown 在队列/历史命中后升级、reload 超时归一化、superseded 合并（共 9 项）；`TaskRecordRepositoryTest` 增加归一化落盘与原子 `prepareRetry`（含反向迁移）。
- 验证：107 suites / 591 tests / 0 failures / 0 errors / 0 skipped；lint 0/9/3；assembleDebug 成功；`git diff --check` 通过。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 64 节）；R2B4/R2B5 的迁移 ID 与映射问题已在六轮复审核对闭环。
- 第二轮第 2B 批 commit 已提交为 `fix: 提交幂等与本地任务记录`（`ee106d2`）。
- 未包含：Chat confirm、Node install（按计划留第 4/5 批）；unknown-only 记录在队列页展示，历史页仅在存在匹配 history entry 时显示任务状态。

### 41. 第二轮第 3 批：图片内存与分辨率（已复审 APPROVED）

- **CR-012 蒙版**
  - 新增 `MaskExportPolicy`：最长边 4096、16MP 像素预算、RGB_565、32MB 上限；`targetSize/scale/estimatedBytes` 为纯 JVM 策略。
  - 新增 `MaskStroke` 与 `MaskBitmapRenderer`：Dialog 只收集归一化笔迹；渲染在后台执行，使用 RGB_565、黑底白笔迹，渲染后校验无 alpha 且抽样灰阶；异常路径 recycle。
  - `MaskEditorDialog` 回调改为 `onUpload(strokes, sourceSize)`，点击时不再渲染为主线程工作；`ImageDimensionReader` 预读 PNG/JPEG/WebP 头尺寸。
  - `WorkflowDetailViewModel` 新增 `MaskExportState`（rendering/uploading/error/success），`exportMask` 在 `operationScope` 后台渲染+上传；ViewModel/导出函数是 Bitmap 唯一所有者，`finally` recycle，成功后关闭蒙版对话框并写回候选值。
  - 新增 `ImageHeaderParser` + `ImageDimensionReader`：PNG IHDR/tRNS、JPEG SOF、WebP VP8/VP8L/VP8X；HTTP 使用注入的 image client 且只读 256KB 头，失败返回 Result。
- **CR-013 Chat 图片**
  - `ChatImageEncoder` 不再 `readBytes`：先按 20MB 上限 bounded 复制到 cache，再 `inJustDecodeBounds` + `inSampleSize`（约 2×目标）解码，精确缩放到 1024。
  - 新增 `ChatImageDecodePolicy`（20MB/1024/采样/目标/格式）；照片输出 JPEG，源图 alpha（PNG/tRNS、WebP alpha）输出 PNG；头无法解析时保守按 PNG。
  - 临时文件、decoded/scaled Bitmap 在所有路径 finally 删除/recycle；OOM/解码/编码失败返回 Result.failure。
- **R3 修复（第 65 节 CONDITIONAL 后）**：
  - R3-01：蒙版 Paint 关闭抗锯齿，确保 RGB_565 只有黑白；保留严格灰阶校验。`MaskBitmapRendererInstrumentedTest` 在 Android Canvas 上验证 4000×4000 蒙版、四角黑色、笔迹中心白色、无 alpha。
  - R3-02：`MaskEditorDialog` 分离 `sourceSize`（ImageDimensionReader 头解析，导出用）与 `decodedSize`（Coil 显示用）；Coil 只填充 decoded，源尺寸仅在缺失时兜底，不再覆盖头解析结果。
  - R3-03：`ImageHeaderParser.parseWebP` 对 VP8X/VP8/VP8L 分别做严格长度检查，截断头返回 null；`ChatImageEncoder` 用局部 `runCatching` 解析头，失败按 PNG 保守处理。补截断 VP8X/VP8/VP8L 测试。
  - R3-05：蒙版渲染与 Chat bounded 复制放入 `NonCancellable` 作用域，确保 Bitmap/临时文件在取消窗口中有明确所有者并最终清理。
  - R3-04：新增 7 项 Android instrumentation，并在 `NekoPaint_API_28` 模拟器全部通过：4000×4000 蒙版+擦除（断言角点 (0,0) 黑、笔迹中心白）、4000×3000 JPEG→≤1024、50MP (8160×6120) 照片→≤1024、透明 PNG 保持 PNG、8000×1000 长截图→≤1024、>20MB 文件失败。
- 测试：`MaskExportPolicyTest` 5、`ImageHeaderParserTest` 6（含截断 WebP）、`ChatImageDecodePolicyTest` 4；Android instrumentation 7。
- 验证：110 suites / 606 tests / 0 failures / 0 errors / 0 skipped；lint 0/9/3；assembleDebug 成功；`git diff --check` 通过；`connectedDebugAndroidTest` 7/7 通过。
- **独立复审**：**APPROVED**（`docs/FIX_REVIEW.md` 第 66 节）。
- 第二轮第 3 批 commit 已提交为 `fix: 控制图片内存与分辨率`（`8842943`）。
- 非阻塞残余：R3B-01 `sourceSize` 优先级缺直接 UI/策略断言；R3B-02 NonCancellable 取消窗口缺专门测试；R3B-03 文档“四角黑色”已修正为角点断言。R3B-01/02 留第 4 批跟踪。

### 42. 第二轮第 4 批：会话与参数保存（工作区，待复审）

- **CR-015 会话 revision/tombstone**
  - `StoredSession` 增加 `revision/deleted/deleteGeneration`；`ChatSessionSummary` 暴露 revision；`listSessions` 过滤 deleted，`loadSession` 忽略 tombstone。
  - `ChatHistoryCodec` 新增 `saveSessionWithResult/deleteSessionWithResult/maxRevision`：新 revision 写入、相同 revision 内容一致幂等/不一致拒绝、旧 revision 拒绝、tombstone generation 拒绝在途保存。
  - `ChatHistoryStore.saveSession/deleteSession` 返回 `ChatSessionSaveResult`，并保留旧 `saveSession` 包装给测试/旧调用；`renameSession/setPinned` 递增 revision。
  - `ChatViewModel` 初始化 `nextRevision=maxRevision()+1`；`persistMessages` 捕获 sessionId+revision+snapshot，异步保存后只更新 sessions，不把旧 ID 写回 current；Rejected/Failed 设置 `sessionError` 并 Toast。
  - `newSession/switchSession` 等待当前保存，Failed/Rejected 保持当前；`deleteSession` tombstone + 递增 generation；D2-06：执行中的动作禁止 new/switch/delete。
  - 新增 `ChatActionLocator`（sessionId+proposalId，旧数据 sessionId 为空按当前会话兼容），`confirmAction` 使用定位器。
- **CR-020 参数/元数据 patch**
  - `WorkflowTemplateStore` 新增 `patchPrimaryPrompt/patchPreset/deletePreset/patchActivePreset/patchPromptTagGroups/patchExecutionValues/patchApplyPreset/patchSavePreset`，全部在现有 Mutex/原子写内，只读写对应字段。
  - `patchExecutionValues` 只取快照的 value/selected，不写 label/type/readOnly；提交成功后的执行值落盘改用 `patchExecutionValues`，不再整体 `updateTemplate`。
  - ViewModel：selectPreset 原子写值+active（dirty=false/saved=true）；saveNewPreset 原子写 preset+values；rename/delete preset 与标签组只 patch 元数据，不清 dirty；`setPrimaryPrompt` 只 patch primary。
  - 新增 `WorkflowDirtyPolicy` 纯策略并用于 selectPreset/saveNewPreset。
- **R4 修复（第 67 节 CONDITIONAL 后）**：
  - R4-01：tombstone 后任何保存都拒绝（不再允许高 revision 复活）；空消息保存先做 revision/删除校验并按 tombstone 写入，旧 revision 不能删除较新会话。
  - R4-02：`persistMessages` 捕获 `modeSnapshot`，异步 job 不再读取可变 mode。
  - R4-03：sessionId/revision/pending job 注册使用 `sessionLock` 串行化；save 结果按 revision 取最新，旧 job 不会覆盖新结果。
  - R4-04：动作执行前捕获 sessionId；结果返回时若当前会话已变化，加载原会话、按 proposalId 更新并保存（revision），提示“动作结果已写入原会话”。
  - R4-05：`WorkflowTemplateStore.patch` 复用 `WorkflowCandidateSafety.validate`、primary/preset/active sanitize 和 `repairRequired` 保护，patch 不再绕过候选安全边界。
  - R4-06：新增 `ChatHistoryStoreInstrumentedTest` 在 `NekoPaint_API_28` 真实 DataStore 上验证 revision 递增、tombstone、拒绝复活；`connectedDebugAndroidTest` 8/8 通过。
- **R4B 修复（第 68 节 CONDITIONAL 后）**：
  - R4B-01：`persistMessages` 在 `sessionLock` 内同时读取 snapshot/promptId/mode/title、分配 sessionId/revision，并用 `CoroutineStart.LAZY` 创建 job、锁内登记后再 start；`awaitCurrentSave` 锁内取 currentSessionId+job，避免快照/登记竞态。
  - R4B-03：跨会话动作结果写回原会话并保存 revision；目标会话/动作缺失时通过 `sessionError` 提示，不再静默返回。
  - R4B-04：`WorkflowTemplateStore.patch` 已复用候选 validate/sanitize/repair 保护；补 metadata patch 测试覆盖 executionValues 只写 value/selected、缺失模板失败。
  - R4B-02：DataStore instrumentation 覆盖 revision/tombstone；ChatViewModel 并发保存的 UI 级测试仍未直接构造（依赖较重），记录为残余验收项。
- **R4C 修复（第 69 节 CONDITIONAL 后）**：
  - R4C-01：`newSession`/`switchSession`/`deleteSession` 的 messages/currentSessionId/taskPromptId/mode/nextMessageId 更新全部移入 `sessionLock`；与 `persistMessages` 的快照读取互斥，避免旧 snapshot 配到新 session。
  - R4C-02：ChatViewModel 并发保存/D2-06 UI 测试仍缺（依赖较重），继续记录为残余验收项；DataStore instrumentation 保持 8/8。
- **R4D 修复（第 70 节 CONDITIONAL 后）**：
  - R4D-01：新增 `updateAndPersist`，消息 mutation 与 persist 快照在同一 `sessionLock` 内；发送用户消息、工具消息、视觉消息、finalizeAssistant、appendAssistant、failUserMessage 均已迁移；`switchMode` 的 mode 更新与 persist 也在锁内。
  - R4D-02：ChatViewModel 并发 UI 测试仍缺，保留为残余验收项；DataStore instrumentation 与全量测试保持通过。
- **R4E 自动化验证**：新增 `ChatActionGate`，执行中统一禁止 new/switch/delete 与 switchMode；`ChatActionGateTest` 3 项覆盖 EXECUTING 阻止、PENDING/SUCCESS/FAILED/CANCELLED 放行、sending 阻止。
- 测试：`ChatHistoryCodecRevisionTest` 4、`ChatActionLocatorTest` 2、`ChatActionGateTest` 3、`WorkflowMetadataPatchTest` 6、`WorkflowDirtyPolicyTest` 5；Android instrumentation 8。
- 验证：115 suites / 626 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3（新增一条依赖版本提示，非代码问题）；assembleDebug 成功；`git diff --check` 通过；`connectedDebugAndroidTest` 8/8 通过。
- **R4F 修复（第 72 节 CONDITIONAL 后）**：
  - R4F-01：`newSession`/`switchSession` 在 `awaitCurrentSave` 返回后、`deleteSession` 在加载会话后重新检查 `hasExecutingAction`；`send`/`confirmAction` 在执行中直接拒绝，避免 await 窗口启动新操作。
  - R4F-03：Chat 页新增 `BackHandler`，动作执行中返回被拦截并 Toast“动作执行中，请等待完成”。
  - R4F-04：`updateActionProposal` 已接 `updateAndPersist`；调用点仍会多一次 persist，属低优先级残余。
- 说明：D2-06 的代码门禁已自动化验证；Chat 顶栏在动作执行中已禁用模式切换、新建会话、会话列表、重命名/删除当前会话，返回也已拦截。
- **R4G 修复（第 73 节 CONDITIONAL 后）**：
  - R4G-01：`send`/`runTool`/`runImageTool` 先获取 SEND lease；`confirmAction` 使用 ACTION lease；`newSession`/`switchSession`/`switchMode` 使用 SWITCH lease；`deleteSession` 使用 DELETE lease。lease 在 await/load/store 删除之前获取，apply 前用 token 校验，`finally` 释放；`send`/`confirmAction` 在切换/删除等待期间直接拒绝。
  - R4G-02：新增 `ChatViewModelSessionTest` 5 项，直接构造生产 ChatViewModel，用可挂起 fake store/client/action 覆盖：switch await 中 send 拒绝、保存中 newSession 不恢复旧快照、发送期间切换/删除拒绝且回复留在原会话、动作执行中 new/switch/delete/switchMode/send 全部拒绝、删除 load 中 send/confirm 拒绝。新增 `BackDispatchTest` 2 项覆盖顶栏返回消费/放行。
  - R4G-03：`ChatScreen` 新增 `onBackHandlerChange`，与 `BackHandler` 共用“动作执行中禁止离开”门禁；`NekoPaintNavHost` 传入，`NekoPaintApp` 顶栏返回统一走 `dispatchScreenBack`。
  - R4G-04：移除 `confirmAction`/`cancelAction`/`selectPromptCandidate`/`toggleInstallRestart`/`savePreset` 的重复 persist；动作终态与结果消息一次 `updateAndPersist`，并在释放 registry 前 `awaitCurrentSave()`；同会话保存串行化。
  - R4G-05：`ChatSessionSheet` 新增 `actionExecuting`，新建/切换/菜单在动作执行中禁用。
  - R4G-06：tombstone 单独占用 30 个名额，不再挤掉正常会话；跨会话动作 target 缺失写 `sessionError`；rename/pin 失败提示；补 repairRequired 保留与非法预设条目清理测试。
  - 测试 seam：新增 `ChatSessionStore`/`ChatActionExecutor`/`ChatContextSource`/`ChatToolRuntime` 接口与 `ChatCompletionClient`/`ChatPrivacyGuard`/`ChatImageEncoderApi`/`ChatImageStorage` 契约；`ChatHistoryStore.loadSession` 支持 `activeProposalIds`，后台动作仍活跃时保留 EXECUTING，进程死亡才降级 FAILED。
  - 验证：119 suites / 644 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 8/8。
- **R4H 修复（第 74 节 CONDITIONAL 后）**：
  - R4H-01：`ChatViewModel.init` 加载会话时传入 `actionRegistry.activeProposalIds`；`ChatHistoryCodec.loadSession` 对活跃 proposal 强制恢复 EXECUTING（含存储态仍为 PENDING 的情况）；`send`/`confirmAction`/`switchMode`/`acquireSessionMutation` 统一复核当前/目标会话的 registry 活跃动作。
  - R4H-02：新增 `ChatSendExecutionRegistry`（AppContainer 单例）。send/runTool/runImageTool 登记 session；新 ViewModel 在 send 仍活跃时拒绝切换/删除该会话，并提示“后台操作尚未完成”；发送终态保存完成后才撤销登记。
  - R4H-03：`ChatSessionStore.saveSessionWithNextRevision` 在 DataStore 写锁内分配 revision，后台动作结果写回不再使用旧 ViewModel 计数器；`ChatActionExecutionRegistry` 增加 `activeState` 与 `completions`，新 ViewModel 收到完成事件后刷新原会话。
  - R4H-04：动作执行异常/取消路径会写 FAILED 并释放 registry/lease；不再留下永久 EXECUTING。
  - R4H-05：新增跨实例发送/动作测试、动作异常/取消、保存/删除/加载失败测试；新增 `ChatBackHandlerInstrumentedTest` 验证动作执行中系统返回被消费、顶栏 handler 返回 true；`ChatHistoryStoreInstrumentedTest` 增加 store 分配 revision 用例。
  - 验证：120 suites / 656 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 10/10。
- **R4I 修复（第 75 节 CONDITIONAL 后）**：
  - R4I-01：`ChatActionExecutionRegistry` 增加会话级 `version`；`switchSession` 在 load 前后校验 version，动作在 load 期间完成时丢弃旧快照并重试读取终态；新增 `completionDuringSwitchLoadIsNotLost`。
  - R4I-02：`ChatScreen` 增加 `viewModelOverride` 测试 seam；新增 `ChatScreenBackInstrumentedTest`，用真实 ChatScreen + EXECUTING 状态验证系统返回被消费、顶栏 handler 返回 true；`actionOutcomeWaitsForPendingSaveAndUsesNextRevision` 覆盖 pending save 与 revision 分配。
  - R4I-03：`persistActionOutcomeToSession` 保存前 join 目标会话已有 `pendingSaveJobs`，再由 `saveSessionWithNextRevision` 在 store 写锁内分配 revision；方法改为 internal 供并发测试直接验证。
  - R4I-04：`ChatSendExecutionRegistry` 增加 `completions`；ChatViewModel 在新实例停留在原会话时刷新发送终态。
  - R4I-05：`savePreset` 增加后台操作门禁；rename/pin/clearTaskContext 已在前一轮处理；repairRequired value patch 语义继续作为低优先级残余记录。
  - 验证：120 suites / 659 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **R4I-06/R4I-07 修复（第 76 节 CONDITIONAL 后）**：
  - R4I-06：`ChatSessionOperationGate` 改为 AppContainer 单例并通过 `ChatViewModel` 构造注入；所有 ChatViewModel 共享 SEND/ACTION/SWITCH/DELETE 许可，跨实例“检查通过后另一实例 begin”被 gate 原子拦截；lease 获取失败时提示后台忙。
  - R4I-07：ChatViewModel 订阅 `ChatActionExecutionRegistry.activeState`，其他实例 begin 时把本地同 session/proposal 的 PENDING 提升为 EXECUTING（只更新 UI，不写盘，避免跨实例 revision 冲突）；completion 后刷新终态。
  - R4I-04：`ChatSendExecutionRegistry.completions` 增加跨实例发送完成刷新测试。
  - 新增测试：`sharedGateBlocksNewInstanceWhileActionRunsThenLoadsResult`、`beginAfterApplyIsObservedByOtherInstance`、`sendCompletionRefreshesOtherInstanceOnSameSession`；`ChatViewModelSessionTest` 16 项。
  - 验证：120 suites / 661 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **R4I-08/R4I-09 修复（第 77 节 CONDITIONAL 后）**：
  - R4I-08：`ChatActionExecutionRegistry.completions` 不再要求本地已是 EXECUTING；当前会话匹配且不在发送时一律按 store 终态刷新，覆盖快速 begin/finish 被 StateFlow 合并的路径；新增 `fastActionCompletionRefreshesPendingState`。
  - R4I-09：`ChatSessionOperationGate` 改为按 session 的 SEND/ACTION lease + 全局 mutation lease；SWITCH/DELETE 只检查本次涉及的会话（当前+目标），不同会话的发送/切换不再互相阻塞。新增 `differentSessionsCanSendConcurrently`、`unrelatedSessionSwitchIsAllowedWhileActionRuns`、gate 的 per-session 测试。
  - 验证：120 suites / 666 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **R4I-10/R4I-11 修复（第 78 节 CONDITIONAL 后）**：
  - R4I-10：`refreshCurrentSessionFromStore` 先 `awaitCurrentSave()`，再按 proposalId 合并远程终态/结果，保留本地候选选择、安装重启开关、预设字段；成功结果消息去重追加。动作/发送期间 `cancelAction`/`selectPromptCandidate`/`toggleInstallRestart`/`savePreset` 统一拒绝本地 proposal 编辑。新增 `refreshMergesActionStateWithoutLosingLocalProposalEdit`。
  - R4I-11：`ChatSessionOperationGate` 的 mutation 也按涉及会话分区；不同会话的 switch/delete 可并行，mutation 只阻塞涉及会话的 SEND/ACTION。新增 `mutationOnOneSessionDoesNotBlockSendOnAnother`、`disjointMutationsCanRunConcurrently`，`ChatSessionOperationGateTest` 8 项。
  - 验证：120 suites / 669 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **R4I-12/R4I-13 修复（第 79 节 CONDITIONAL 后）**：
  - R4I-12：refresh 始终使用合并而不是整份替换；远程 PENDING 不覆盖本地 CANCELLED/SUCCESS/FAILED，本地 EXECUTING 仅在 registry 仍活跃时保留，否则降级 FAILED；发送完成也走同一合并，并追加 store 中缺失的消息（按 ID + role/text 去重）。新增 `refreshKeepsLocalCancelledAndActiveExecutingStates`。
  - R4I-13：新增生产 ChatViewModel 集成测试：`mutationOnOneSessionDoesNotBlockSendOnAnotherAtViewModelLevel`、`sameSessionMutationBlocksSendAtViewModelLevel`、`disjointMutationsCanRunConcurrentlyAtViewModelLevel`；`ChatViewModelSessionTest` 24 项。
  - 验证：120 suites / 673 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- 第二轮第 4 批 commit 已提交为 `fix: 会话与参数保存`（`8b66bda`）。

### 43. 第二轮第 5 批：节点安装绑定与队列归属（工作区，待复审）

- **CR-018 服务器绑定**
  - 新增 `ServerBindingPolicy`：`fromProfile/matches/toConfig`；只接受 serverId + endpointKey + scheme/host/port 完全一致的当前 active profile。
  - `NodeInstallPlan` 增加 `binding: ServerBinding? = null`；`preparePlan` 捕获当前 profile 并写入计划；旧计划 binding=null 拒绝安装，要求重新检查。
  - `ChatActionProposal` 增加 `binding`；`proposeNodeInstall` 从 plan 写入，`installNodes` 从 proposal 回填 plan；旧建议 binding=null 时安装失败并提示重新生成。
  - `recheck(templateId, binding)` 校验绑定；工作流详情复检传递当前 plan.binding；绑定变化返回 ServerChanged，不写模板。
- **CR-018 队列归属**
  - 新增 `NodeInstallQueuePolicy`：baseline READY/BUSY/UNAVAILABLE；active/idle；`activeCoversQueued`（total>=queued）。
  - `install` 在第一个 install 之前检查 baseline：busy -> QueueBusy（零 install、不重启）；status null -> StatusUnavailable（零 install）。
  - startQueue 后要求新鲜 active 且 total>=queued；active total<queued -> Unconfirmed；超时 -> Unconfirmed；均不自动重启。
  - active 回到 idle 才视为 Done；只有 Done 才 reboot；reboot 前/后、复检前后均校验绑定。
  - reboot 后 `reanalyzeAndSave` 失败时新增 `recheckFailed`，不再误报“已补齐”。
- **UI**
  - 工作流安装确认框与 Chat 安装卡片显示目标服务器 `host:port`。
- **测试**
  - `NodeInstallQueuePolicyTest` 5、`ServerBindingPolicyTest` 4、`NodeInstallPlanSerializationTest` 3、`NodeInstallRepositoryTest` 9（MockWebServer：busy 零 install、status 不可用、旧计划拒绝、active->idle、never active 不重启、server change、重启+复检、preparePlan 绑定/切换）、`NodeInstallOutcomeTest` 10；`ChatTaskActionHandlerTest` 增加 binding 传递。
  - 验证：124 suites / 698 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **R5 修复（第 81 节 CONDITIONAL 后）**：
  - R5-01：`NodeInstallUiState` 新增 `binding`，install 成功清空 plan 时保留 binding；`recheckBinding()` 统一取 binding ?: plan.binding；`NodeInstallRepository.recheck` 对 null 直接失败，不再回退当前服务器。
  - R5-02：`WorkflowRepository.analyzeCompatibility/saveCompatibility/reanalyzeAndSave` 增加可选 `ServerBinding` 并在分析前、写盘前复核 active binding；`NodeInstallRepository` 的 deps lambda 传递 binding，install reboot 后 recheck 也带 binding。
  - R5-03：`reboot()` 异常或空响应标记 `restartRejected=true`，不进入 reconnect；`waitForServer` 只在 `systemStats()` 成功解析（非 2xx 会抛异常）时视为恢复。
  - R5-04：`NodeInstallRepositoryTest` 扩展到 16 项：recheck 无 binding/切服务器/分析期间切换、active total<queued、reboot 非 2xx、recheckFailed、system_stats 非 2xx 不恢复；新增 `NodeInstallRecheckBindingTest` 3 项。
  - 验证：125 suites / 708 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **R5-06/R5-07 修复（第 82 节 CONDITIONAL 后）**：
  - R5-06：`WorkflowTemplateStore.saveCompatibility/reanalyzeAndSave` 增加 `bindingGuard`，在 store mutex 内、写盘前执行；`WorkflowRepository` 传入 active binding guard，使“检查 + 写盘”在同一锁内完成。新增 `WorkflowBindingGuardTest` 2 项（guard=false 不写 compatibility/缺失节点）。
  - R5-07：`NodeInstallRepository.recheck` 在 `reanalyzeAndSave` 返回 null 时先复核 binding，变化返回 ServerChanged，否则才报“服务器尚未恢复”；新增 `recheckNullResultAfterServerChangeReportsServerChanged`。
  - R5-08（低残余）：`waitForServer` 仍可能在 reboot 后 2s 看到旧进程；记录为低优先级，不影响写模板。
  - 验证：126 suites / 711 tests / 0 failures / 0 errors / 0 skipped；lint 0/10/3；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- 第二轮第 5 批 commit 已提交为 `fix: 绑定安装服务器与队列归属`（`3193e34`）。
- 第二轮第 5 批已复审 **APPROVED**（`docs/FIX_REVIEW.md` 第 83 节），文档提交 `0676d69`。

### 44. 第三轮 3A-1：正确性基线（CR-021/023/026/027）

- **CR-021 LoadImageMask 槽位**
  - `WorkflowCompatibilityAnalyzer` 新增 `isMaskLoader`，`isImageLoader` 排除 `LoadImageMask`；`LoadImageMask` 只生成 `maskSlots`，普通 `LoadImage` 仅按下游 slot 0/1 生成 image/mask。
  - `CURRENT_VERSION` 升至 4，旧模板会自动重算；未接入输出链的 mask loader 仍产生 warning。
  - 新增测试：LoadImageMask 仅 mask slot、slot0 被当 image 消费也不生成 image slot、孤立 mask loader 警告；`WorkflowRepairFlowTest` 增加旧 `analyzerVersion=3` 模板读取后重算为 4 的 store 级回归。
- **CR-023 队列首屏状态**
  - 新增 `QueueLoadState`（7 态）与 `QueueUiStatePolicy`；`QueueViewModel` 注入 `activeServerId`，按配置/加载/刷新/错误/旧数据/空/正常计算状态。
  - `QueueScreen` 不再对 `queue == null` 无限 spinner：未配置显示设置空状态，首次失败显示错误空状态 + 重试，刷新中保留旧内容。
- **CR-026 节点错误精确到输入**
  - `NodeErrorDetailDto` 增加 `input_name`；`NodeErrorInfo` 增加 `inputName/details`；解析保留字段。
  - `WorkflowDetailOperationPolicy` 优先按 `nodeId + inputName` 匹配，节点级错误（inputName=null）才回退到该节点所有输入；提交错误卡片显示输入名。
- **CR-027 历史选择与可见筛选联动**
  - 新增 `HistorySelectionPolicy`；`HistoryScreen` 的 `selectableEntries` 改为基于 `filteredEntries`，切换筛选/主机/数据刷新时 prune 不可见选择；全选只覆盖当前可见可操作条目。
- **测试**
  - 新增 `WorkflowCompatibilityAnalyzerTest` +4、`QueueUiStatePolicyTest` 8、`HistorySelectionPolicyTest` 2、`WorkflowDetailOperationPolicyTest` +2、`WorkflowRepairFlowTest` +1；`WorkflowSubmitPersistenceTest` 增加 `input_name/details` 断言。
  - 验证：**128 suites / 728 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过；API28 connected 仍为 11/11 基线，本轮未新增 instrumentation。
- **复审**：R8-01 已在 `docs/FIX_REVIEW.md` 第 91 节复审闭环；R8-02 已在第 92 节确认，3A-1 获 **APPROVED**。
- **提交**：3A-1 已提交为 `fix: 修正节点槽位、队列状态与历史选择`（`e65ee21`）。

### 45. 第三轮 3A-2：历史筛选与 Chat 权限（CR-022/033/034/046/047）

- **CR-022 temp 筛选与顶部开关**
  - 新增 `HistoryVisibilityPolicy`：TEMP 筛选强制显示 temp 图；ALL/OUTPUTS 仍受全局 `showTempPreviews` 控制；TEMP 下开关禁用且提示“强制显示”，不写回全局设置。
  - `HistoryScreen` 的历史子栏增加“临时图”FilterChip；所有卡片、灯箱、批量导出统一使用 `showTempImages`。
- **CR-033 Chat 工具执行层白名单**
  - `ChatToolPolicy.allowsExecution`：只读工具两模式放行；写工具仅 Agent；未知工具两模式拒绝；`allows` 复用同一白名单。
  - `ChatToolRuntime.execute` 增加 `mode: ChatMode`；`ChatToolExecutionGuard` 在执行入口拒绝未授权工具，不创建 action proposal；ChatViewModel 三个调用点与测试 fake 已更新。
- **CR-034 Chat 任务来源**
  - `ChatActionProposal`/`ChatBatchTarget` 增加 `source: LOCAL/OTHER/UNKNOWN`；`ChatTaskActionDataSource` 增加 `localClientId` 与 `queueClientId`。
  - 来源优先 `TaskRecord.clientId`，缺失时回退 `QueueItem.clientId`；单任务/批量目标均按该规则，空/未知 clientId 归 UNKNOWN；批量任一 OTHER 即 OTHER。
  - 确认卡显示来源；其他客户端任务红色提示，并在中断/删除/批量删除前弹二次确认。
- **CR-046 标签组名称边界**
  - `PromptTagExpander` 改为词边界正则：`#foo` 不匹配 `#foobar`、`##foo`、`#foo_bar` 或 `#foo画质`；长组名优先，未知占位保持原样。
  - `referencedGroups` 复用同一占位正则，避免引用计数误判。
- **CR-047 新会话清理任务上下文**
  - `newSession` 和删除当前会话时清空 `taskPromptId/contextPromptId/taskContext`；`AGENT_SYSTEM_PROMPT` 删除“后续版本接入”过期文案。
- **测试**
  - 新增 `HistoryVisibilityPolicyTest` 6、`ChatToolPolicyTest` 4、`ChatToolExecutionGuardTest` 3、`ChatTaskActionHandlerTest` +8（含 queue-only INTERRUPT/DELETE 与批量来源）、`ChatViewModelSessionTest` +2、`PromptTagExpanderTest` +2、`ChatTaskActionSerializationTest` 1（旧 JSON 缺 source 默认 UNKNOWN）；`ChatScreenBackInstrumentedTest` fake 适配 mode 参数。
  - 验证：**132 suites / 754 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **复审**：第 93 节 R9-01～R9-04、第 94 节 R9-05/R9-06 均已修复；第 95 节复审 **APPROVED**。
- **提交**：3A-2 已提交为 `fix: 收紧 Chat 工具与历史筛选`（`9059b28`）。

### 46. 第三轮 3B-1：用户文案错误模型（CR-035 上半）

- **核心模型**
  - 新增 `core/common/NekoMessage.kt`：`NekoMessageKey`、`NekoMessage(key, args)`、`NekoException(nekoMessage, cause)`、`Throwable.toNekoMessage(fallback)`。
  - 新增 `feature/common/NekoMessageMapper.kt`：key → `@StringRes` 的唯一映射；`NekoMessage.asString()` 统一在 Compose 层取资源。
  - data/network 层不再拼接中文 UI 文案；技术异常与 `NekoException` 的边界保持分离。
- **队列/历史/缓存**
  - `TaskManager` 的 `queueError/historyError/actionError` 改为 `StateFlow<NekoMessage?>`；队列刷新、历史刷新/加载更多/删除/清空、中断/删除动作、服务器缓存身份/端点变化/配置无效均映射到稳定 key。
  - `recheckPending/deleteHistory/clearHistory` 的早期失败改为 `NekoException`（`SERVER_NOT_CONFIGURED`/`SERVER_ENDPOINT_CHANGED`/`SERVER_SWITCHED`）；`QueuePendingRetryController` 的 recheck/retry 失败改为 `QueueNotice.Message`，不再直接显示 data 层 `throwable.message`。
  - `QueueUiState.error/actionError`、`HistoryUiState.error`、`HistoryEditNotice.Error`、`SettingsUiState.error` 改为 `NekoMessage`；Queue/History/Storage 页面统一通过 `asString()` 显示。
  - 服务器域原本已使用 `ServerError` 枚举 + `@StringRes` 映射，未重复改造；仍保留现有类型化错误。
- **测试**
  - 新增 `NekoMessageMapperTest` 5 项：核心 key 映射、全 key 非零资源、缓存清理专用资源、`NekoException` 保留具体文案、普通异常 fallback。
  - 新增 `TaskErrorPolicyTest` 4 项与 `SettingsErrorPolicyTest` 1 项：生产映射策略覆盖队列/历史刷新、加载更多、服务器 block/config、删除/清空、队列动作、缓存清理；不依赖 UI 文案。
  - `QueueUiStatePolicyTest` 适配 `NekoMessage` 错误类型，8 项保持通过。
  - 验证：**135 suites / 764 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **复审**：第 96 节 R10-01、第 97 节 R10-02 均已修复；第 98 节复审 **APPROVED**。
- **提交**：3B-1 已提交为 `refactor: 建立用户文案错误模型`（`bbe1300`）。

### 47. 第三轮 3B-2：工作流/Chat/设置文案迁移（CR-035 下半）

- **WorkflowSubmitResult**
  - `Success.localRecordWarning`、`Validation.summary`、`Unknown.message`、`Error.message` 全部改为 `NekoMessage`；`NoServer` 保持 object，由消费方映射 `WORKFLOW_NO_SERVER`。
  - `WorkflowRepository.resubmit/retryUnknown/submitSelected` 的生产者全部改为 typed key：记录无快照、模板缺失、参数变化、任务记录缺失/被接管/状态不可重试、模板待修复、JSON 缺失、候选/标量参数、应用参数、客户端标识、本地记录、网络请求、提交未知、空响应、HTTP 拒绝、旧记录清理警告。
  - `WorkflowImportResult.Error.message` 同步改为 `NekoMessage`；文件过大/环境不支持/读取失败/解析失败分别映射。
  - `TaskRecord.errorMessage` 仍为持久化字符串字段；服务器校验失败时保留服务器原始摘要，网络创建失败时保留技术异常摘要，不写入中文 UI 文案。
- **六个消费方**
  - `OperationCenter`：`message/localRecordWarning` 改为 `NekoMessage?`；取消/异常/无服务器使用稳定 key。
  - `WorkflowDetailOperationPolicy`：`SubmitErrorUi.message` 改为 `NekoMessage?`，新增 `extraMessages` 与结构化 `BatchSubmitStats`；`WorkflowDetailScreen` 通过 `asString()`/新增 `workflow_batch_stats` 渲染，不再在 policy 内拼接中文。
  - `WorkflowsViewModel`：`errorDetail` 改为 `NekoMessage?`；新增 `operationErrorRes()`/`operationErrorDetail()` 纯函数；快捷运行/重命名/复制/删除错误 typed。
  - `ChatTaskAction`：注入 `NekoMessageFormatter`，`WorkflowSubmitResult` 提交/重试/批量的成功警告、校验、错误、未知、无服务器均经统一映射；节点安装失败改为 typed。
  - `HistoryViewModel`：`HistoryNotice.Success.warning`、`Error.message` typed；新增 `Unknown(promptId, message)` 与 `historyNoticeFor()`，保留任务 ID 提示。
  - `QueuePendingRetryController`：新增 `QueueNotice.Submitted/Unknown` 与 `queueRetryNotice()`；Queue 页用字符串资源渲染任务 ID/警告/未知提示。
- **设置与节点安装**
  - `AiAssistantSettingsPolicy.baseUrlError` 与 `AiAssistantSettingsViewModel.error/testError/baseUrlError` 改为 `NekoMessage?`；Base URL、披露/HTTP 确认、清 Key、连接测试、保存、清除配置均映射 key。
  - `NekoSettingsViewModel.error` 改为 `NekoMessage?`。
  - `NodeInstallRepository` 的错误路径改为 `NekoException`：配置/模板/已齐全/无缺失/Manager 连接/映射读取/计划/服务器切换/重连/包映射/全失败等。
  - `WorkflowDetailViewModel` 的 `NodeInstallUiState.error`、`imageUploadError`、`repairError`、`MaskExportState.error` 改为 `NekoMessage?`；MaskEditorDialog/详情页统一 `asString()`。
  - `AppContainer` 暴露 `appContext`，Chat 工厂注入 `AndroidNekoMessageFormatter`。
- **Allowlist 与豁免**
  - 已迁移 CR-021～041 触及的工作流提交/批量操作/历史重提/队列重试/设置错误/节点安装错误，以及 `WorkflowSubmitResult` 四字段和全部六个消费方。
  - 豁免：系统提示词/工具描述、日志、内部异常技术细节、测试数据；`NodeInstallOutcome.summary()` 与安装进度文本（结构化运行状态，非错误）；设置确认弹窗文案；`TaskRecord.errorMessage` 内服务器原始详情。
- **测试**
  - 新增 `WorkflowSubmitResultMapperTest` 3 项：成功字段、校验摘要/节点错误、未知/错误 typed message。
  - 新增 `WorkflowSubmitResultConsumerTest` 32 项：OperationCenter、WorkflowDetailOperationPolicy、WorkflowsViewModel、ChatTaskAction、HistoryViewModel、QueuePendingRetryController 各覆盖 success/validation/error/unknown/NoServer；ChatTaskAction 另加单次 retry 的 NoServer/Unknown typed 断言。
  - `WorkflowSubmitPersistenceTest` 补 2 项：400 无 `error.message` / 空白 message 时 `TaskRecord.errorMessage` 回退到可读 `HTTP 400`，不再写入裸 key。
  - 适配 `OperationCenterTest`、`WorkflowSubmitPersistenceTest`、`NodeInstallRepositoryTest`、`ChatTaskActionBatchRetryTest`、`QueuePendingRetryControllerTest`、`AiAssistantSettingsViewModelTest`、`WorkflowDetailOperationPolicyTest` 的 typed 断言；未删除既有测试。
  - 验证：**137 suites / 801 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **复审**：第 99 节 R11-01～R11-03 均已修复；第 100 节复审 **APPROVED**。
- **提交**：3B-2 已提交为 `refactor: 迁移工作流与 Chat 用户文案`（`a3728c2`）。

### 48. 第三轮 3C：提交职责与死代码（CR-036/050）

- **WorkflowSubmitter**
  - 新增 `WorkflowSubmitter`、`PreparedSubmission`、`SubmissionRunContext(runIndex, batchIndex, batchCount)`；单次 context 为 `(0, 0, 1)`。
  - `prepare` 严格先 seed、后合并 overrides：`applySeedForRun` → `seeded.selectedCandidates` → 按 candidateId 合并 overrides → 去重；seed 候选不会被 detail/quickRun/Chat 任一 derived selection 覆盖。
  - `OperationCenter` 注入 submitter，不再自己调用 `WorkflowPresetMatcher`；批量循环、1..16 限制、取消、进度、`lastSuccess/lastValidation`、`persistExecutionValues` 仍归 OperationCenter。
  - `WorkflowDetailViewModel.submit`、`WorkflowsViewModel.quickRun` 仍通过 OperationCenter；Chat 通过 `DefaultChatTaskActionDataSource` 直接调用 submitter（单次 context），保留确认卡片与失败分类。
  - `WorkflowRepository.submitSelected` 增加 `context`，创建 `TaskRecord` 时写入 `batchIndex/batchCount`；单次为 null，批量 `batchIndex in 0 until batchCount`。`TaskRecord` 新增可选字段，旧记录兼容。
  - 删除冗余 `WorkflowRepository.submit(template)`，生产/测试统一走 submitter 或 `submitSelected`。
- **ServerFormPolicy**
  - 新增 `ServerFormPolicy.validate`，合并原 `ServerForm.toConfigOrNull` 与 `ServerViewModel.validateForm`；生产与测试共用同一 host/port/endpoint 校验。
  - 删除 `ServerForm.toConfigOrNull`；`ServerViewModel.validateForm` 只负责更新 UI 错误并返回 policy 结果。
- **死代码与依赖**
  - 删除 `TaskManager.historyFetched`（只写不读）与 `ServerRepository.isServerError`（无调用）。
  - 删除未使用的 `ACCESS_NETWORK_STATE`（全项目无 ConnectivityManager/网络状态读取）。
  - 删除未使用的 `turbine` 版本/依赖（全项目无引用）。
  - 保留 `GenerateScreen`/`PlaceholderScreen`（导航仍注册）、`androidTest` 依赖、`sourceHash`、`TaskRecord.currentNode/progressValue/progressMax`、`QueueItem.number`；未修改 `TaskStatusSyncPolicy`/`QueueMapper` 行为。
- **测试**
  - 新增 `WorkflowSubmitterTest` 7 项：detail seed 选中、quickRun 两轮 seed 不同、Chat overrides 合并且保留 seed、批量 context、validation/error/unknown 原样返回。
  - 新增 `ServerFormPolicyTest` 4 项：空 host、非法 host、非法 port、合法表单规范化/默认名。
  - `OperationCenterTest` 适配 submitter 注入并新增 1 项：批量两轮 seed/context 透传；`WorkflowSubmitPersistenceTest` 改用 `submitSelected` 并新增 1 项批量 `batchIndex/batchCount` 落盘；`ServerFormTest`、`WorkflowsViewModelTest`、`WorkflowSubmitResultConsumerTest` 适配 submitter。
  - 验证：**139 suites / 814 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过；API28 `connectedDebugAndroidTest` 11/11。
- **复审**：第 101 节复审 **APPROVED**。
- **提交**：3C 已提交为 `refactor: 统一提交入口并清理死代码`（`20568d5`）。

### 49. 第三轮 3D-1：连接状态、队列指标与徽章（CR-024/025/028）

- **连接状态（CR-025）**
  - `ComfyConnectionState` 迁移为 `Offline/Connecting/Online/Reconnecting/Unconfigured`，全量消费方已同步：`ComfyWebSocketManager`、`TaskManager`、`ChatContextBuilder`、Queue/History ViewModel/Screen、HistoryDetail、Server 相关状态。
  - 新增 `NekoStatusMapper.connection(state, hasError)`：Unconfigured 优先；非 Online 且最近刷新失败显示 Error；Online 忽略旧错误。未向枚举新增 Error 死状态。
  - 新增 `ConnectionStateMapperTest` 5 项、`NekoStatusMapperTest` 3 项。
- **队列指标（CR-024）**
  - `TaskProgress` 新增可选 `nodeStartedAt`；`TaskManager` 在同一节点重复事件时保留起点、切换节点时重置，finishing 时清空。
  - 新增 `QueueMetricsPolicy`：批次仅在 `batchCount > 1` 且 index 合法时显示；ETA 仅在 `nodeStartedAt != null` 且 value/max 有效时计算；overall 仅在 `totalNodes > 0` 时显示；node progress 仅在 value/max > 0 时显示；状态走 `NekoStatusMapper`。
  - Queue 页移除 1/1 固定批次占位，改为结构化批次/ETA/状态；新增 `QueueMetricsPolicyTest` 4 项。
- **徽章、危险操作、触控（CR-028）**
  - `NekoStatusMapper` 统一连接/任务/来源/Server 卡片的文案、tone、图标；删除 History 的 `StatusBadge` 颜色分支与 Queue 的 `SourceBadge`。
  - 新增 `NekoConfirmDialog`，Queue 中断/删除、History 删除/清空/批量删除、Server 删除统一使用 error 色确认，取消在左、确认在右。
  - 新增 `NekoIconButton`（48dp + 必填 contentDescription），替换 Queue 刷新/删除、Chat 附件移除、PromptLexicon 删除、PromptEditor 主提示词、Workflows 更多操作的 28–42dp 图标按钮。
  - Queue 空状态、History 空状态统一使用 `NekoEmptyState`；Server 已有。
- **下拉刷新**
  - Queue/History/Server 内容区接入 `PullToRefreshBox`；Queue 使用 `state.refreshing`，History 使用 `state.refreshing`，Server 使用卡片 testing 状态。
  - API37 手工项：三页下拉出现刷新指示、只触发一次、失败保留旧内容并显示重试入口。
- **测试与验证**
  - 新增 `ConnectionStateMapperTest` 5、`NekoStatusMapperTest` 4、`QueueMetricsPolicyTest` 4、`NekoIconButtonTouchTargetTest` 2（instrumentation），合计 +15。
  - JVM：**142 suites / 827 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：**13/13**。
  - API37 模拟器用于手工检查；Compose/Espresso UI 测试在 API37 上因 `InputManager.getInstance` 反射移除不可运行，自动化为 API28 基线。
- **复审**：第 102 节 R12-01～R12-03、第 103 节 R12-04 均已修复；第 104 节复审 **APPROVED**。
- **提交**：3D-1 已提交为 `fix: 统一连接状态与队列指标`（`9d5f275`）。

## 50. 第三轮 3D-2：设置、Preview、参数控件与 Token（CR-029/045/052/054）

- **设置统一与未保存保护（CR-029）**
  - `AiAssistantSettingsScreen` 全部改为 `SettingsSection`（标题在外、单层 tonal Surface、16dp 圆角），删除 `SettingsGroupCard`。
  - `AiAssistantFormState` 新增 `dirty`，仅由 provider/baseUrl/apiKey/textModel/visionModel 五个服务字段与保存基线比较；persona/preInstruction 不参与。
  - 保存成功后按 trim 后的值更新基线并清除 dirty；清除配置、放弃修改同步重置。
  - AI 页返回门禁使用 `NekoConfirmDialog` 三选一：保存并退出 / 放弃修改 / 取消；顶栏返回与系统返回共用。保存失败或取消确认时不会误触发退出。
  - Neko 页文案明确“人设/预指令需保存、默认模式即时保存”；文本 dirty 只比较 persona/preInstruction，默认模式切换立即持久化且不弹未保存框。
  - `NekoConfirmDialog` 新增可选 `secondaryLabel/onSecondary`，副操作用 error 语义色标记“放弃修改”。
- **Preview 与无障碍（CR-045）**
  - 新增 Server（空态 + 服务器卡片）、Queue（状态头 + 空态）、History（空态）、Settings 根页、Chat（空态 + 用户/助手消息）的 `@Preview`；Workflow 参数沿用既有预览。
  - 装饰性图片/图标 `contentDescription = null` 补充注释说明；本轮屏幕的 icon-only `IconButton` 均已有描述。
- **参数控件与筛选（CR-052）**
  - 新增 `ParameterControlShell`：简单/高级模式共用卡片头、节点标识、值区、只读状态和错误边框。
  - 新增 `ParameterFilterPolicy` 与 `ParameterQuickFilter`（全部/已选/只读/有错误），高级模式在分组筛选下增加快捷筛选行；不改变参数检测与提交逻辑。
- **Token 对齐（CR-054）**
  - `light.primary` 改为 `#4A63E7`；`titleLarge` 改为 20sp/28sp/SemiBold。
  - `Tokens.kt` 新增 `NekoShape`（9/18/20dp 与对应 `RoundedCornerShape`），同步 `design/tokens.json` 的 `shape` 段；AI 预设胶囊、Neko 文本/保存按钮改用 Token。
- **测试与验证**
  - 新增 `AiSettingsDirtyTest` 5、`NekoSettingsSemanticsTest` 2、`ParameterFilterPolicyTest` 2、`TokenMappingTest` 2，合计 +11。
  - JVM：**146 suites / 838 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：**13/13**。
  - API37 手工：AI 设置统一分组、三选一返回门禁（放弃/取消/保存并退出）、Neko 默认模式即时保存与文本保存后退出均正常。
- **复审修复**：第 105 节 R13-01（放弃修改未恢复 API Key 归属）已修复，基线同时保存 `apiKeyOrigin` 并在放弃时复位 `keyEdited`；R13-02（保存中/取消后的待退出状态）已修复，保存中拦截返回，AI/Neko 的未保存弹窗取消/放弃均清除 `exitAfterSave`。新增凭据混合状态回归用例。
- **复审修复手工验收**：API37 先以 `https://old.example.com/v1` + `sk-old` 保存，再改为 `https://new.example.com/v1` + `sk-new` 后放弃；页面恢复 old URL/sk-old，未出现 OriginChanged 警告。保存中返回由 `saving` 门禁拦截（保存窗口过短，未构造慢存储竞态）。
- **复审**：第 105 节 R13-01/R13-02 均已修复；第 106 节复审 **APPROVED**。
- **提交**：3D-2 已提交为 `feat: 统一设置保存语义与参数筛选`（`f9f97e9`）。

## 51. 第三轮 3E：网络、性能与自动保存（CR-037/038/039/040/041）

- **Retrofit 与 object_info 缓存（CR-037）**
  - `ComfyApiFactory` 增加 core/manager 分离的 LRU Retrofit 缓存（上限 8），endpoint 变化自然生成新 key；Server 配置保存/替换/删除时清空缓存。
  - 新增 `NodeCatalogCache`：按 serverId + endpointKey 隔离，写入 `endpointKey/fetchedAt/version`，TTL 5 分钟；内存/文件读取失败返回 null，不删除 last-good 之外的服务器缓存。
  - `WorkflowRepository.loadCatalog(force)` 接入缓存；`reanalyzeAndSave` 与 `refreshAllCompatibility` 强制刷新；请求期间服务器或 endpoint 变化时不写旧 catalog。
  - 新增 `NodeCatalogCacheTest` 6、`NodeCatalogRepositoryCacheTest` 6（MockWebServer 请求计数，覆盖缓存命中、强制刷新、请求中切换、缓存命中切换、模板写入 guard 与不可分析模板保留）；`ComfyApiFactoryTest` 新增 2（复用/LRU 上限、core-manager 隔离）。
- **任务、词库、离线性能（CR-038）**
  - `TaskStore` 每 server 维护内存索引，`list` 不再逐个解析 JSON；终态记录按 `finishedAt ?: submittedAt` 最旧裁剪到 500，submitting/unknown/queued/running 始终保留；写入/删除后索引与文件同步，首次 list 会对旧文件补裁剪。
  - 新增 `PromptLexiconIndex`：按标签/中文/别名首字符分桶，空输入不检索，候选硬上限 50；`PromptTagCatalog` 改用该索引。
  - 新增 `QueueOfflineBackoffPolicy`：离线 2/5/10/30s，Online 恢复 5s 并重置；Queue 轮询改用该策略。
  - 新增 `TaskStoreLimitTest` 5、`PromptLexiconIndexTest` 2、`OfflineBackoffTest` 2。
- **AI 网络与 Key 失效（CR-039）**
  - AI 独立 `connectTimeout = 20s`（ComfyUI 保持 5s），`NetworkConfig.aiClient` 可单测；读取超时仍 60s。
  - 加密 Key 解密失败时 `AiAssistantConfig.apiKeyInvalid = true`，AI 设置页加载即显示 `KEY_INVALID` 提示“重新输入并保存”，不显示密文或异常细节。
  - 新增 `AiTimeoutTest` 1、`SecretCipherTest` 1。
- **日志脱敏（CR-040）**
  - Debug 网络日志改为 `RedactingHttpLogger`：只记录 method/path/status/耗时，host/port、query、header、body 全部不落日志；Release 不添加。
  - 新增 `HttpLogRedactorTest` 2（TEST-NET 地址、失败请求）。
- **自动保存批量与进度（CR-041）**
  - `HistoryAutoSaver` 每轮最多 3 张，`StateFlow<AutoSaveState>`（Idle/Running/Saved/Failed/Cancelled + 进度）；支持 `cancel()`（保留已成功去重 key）和仅保存新任务；失败不写 key，下一轮重试；失败汇总在存储页 Snackbar 提示。
  - 存储页增加运行中进度行与取消按钮；`SettingsViewModel` 暴露并消费自动保存状态。
  - 新增 `HistoryAutoSaverTest` 4（批量上限/去重、失败汇总与重试、取消）。
- **验证**
  - JVM：**155 suites / 869 tests / 0 failures / 0 errors / 0 skipped**（较 3D-2 增加 9 suites / 31 tests）。
  - lint：0 errors / 10 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：13/13。
  - API28 手工：设置 → 图片与存储正常打开，自动保存开关、缓存/聊天图片/历史归档区域无回归。
- **复审修复**：第 107 节 R3E-01（词库内部子串漏召回）已修复，索引改为按所有字符分桶并补 `hair`/`发`/`naga`/alias 用例；R3E-02（切服务器旧 catalog 回写）已修复，`loadCatalog` 失效时返回 null，`refreshAllCompatibility` 前后校验 server/endpoint 并给模板写入增加 guard；R3E-03（TaskStore.get 索引未短路）已修复，命中索引只做路径存在性校验，不再解析 JSON。
- **复审非阻塞改进**：`NodeCatalogCache` 增加内存层（命中不读盘）；`ServerRepository` 同步清理 manager Retrofit 缓存；`HistoryAutoSaver` 增加取消代次，排队轮次不会在取消后继续。
- **复审**：第 107 节 R3E-01～R3E-03 已修复；第 108 节 CONDITIONAL（R3E-02 模板写入时序/缓存命中复核）已修复：模板改为“全部分析完成后统一 guard 再写回”，guard 失败返回 null 且零写入；缓存命中返回前复核 server/endpoint。
- **第 109 节复审修复**：批量刷新保留 `repairRequired`/缺少或不可解析 `api.json` 的模板（仍出现在返回列表且不写回）；写入循环内每个模板写回前再次 guard，切换后立即停止。新增不可分析模板保留与写入中途失败用例。
- **复审**：第 107～109 节问题均已修复；第 110 节复审 **APPROVED**。
- **提交**：3E 已提交为 `perf: 缓存节点目录并优化离线与自动保存`（`069e44e`）。

## 52. 第三轮 3F-1：节点列表、手动绑定、重复导入（CR-030/048）

- **节点摘要（CR-030）**
  - `WorkflowTemplate` 新增 `nodeSummaries`（id/classType/title/reachable/missing），不保存完整 inputs；新增 `WorkflowNodeSummaryPolicy`，在导入、读取旧模板、修复、重新分析、批量兼容性刷新时生成。
  - 详情页概览展开区新增只读节点列表，缺失节点用 error 色标记，不可达节点淡化显示。
- **手动绑定（CR-030）**
  - 新增 `WorkflowManualBindingPolicy`：ID 生成、类型推断（catalog schema 优先，api.json 实际值降级）、标签/重复 ID/类型/值校验。
  - `WorkflowTemplateStore.addManualCandidate` 在同一 mutex 内读取**当前** `api.json` 校验 nodeId/inputName 存在性与类型，catalog 只补充 schema；校验通过后只原子写 profile，不修改 api.json；任何失败不写盘。
  - `WorkflowRepository/WorkflowDetailViewModel` 接线；高级参数页新增“手动绑定参数”入口与弹窗（节点、输入名、标签、类型、分组、值）。
- **重复导入（CR-048）**
  - `WorkflowImportResult.Duplicate(existingId/name/incomingHash)` 与 `DuplicateImportPolicy.OVERWRITE/COPY`。
  - `WorkflowTemplateStore.importTemplate` 在 store mutex 内二次检查 sourceHash（优先）/同名（次之）；覆盖保留原 ID/名称并替换 raw/candidates/compatibility、清理失效 preset；副本使用新 UUID + 名称后缀；取消不写盘。
  - `WorkflowsViewModel` 保存待处理 URI，弹窗提供覆盖/另存副本/取消；所有 `WorkflowImportResult` 分支已更新。
- **测试与验证**
  - 新增 `ManualBindingPolicyTest` 5、`WorkflowTemplateStoreManualBindingTest` 6、`DuplicateImportTest` 4，合计 +15。
  - JVM：**158 suites / 884 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 10 warnings / 3 hints**；assembleDebug 成功；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：13/13。
  - API37/API28 手工：本机无工作流模板，重复导入/手动绑定弹窗以编译、策略与存储测试覆盖；详情页节点列表复用既有概览展开区。
- **第 111 节复审修复**：`refreshAllCompatibility` 重建 `nodeSummaries`；手动绑定检测到 api.json hash 变化时拒绝并要求先修复；成功绑定后只合并 candidates，保留未保存参数值。新增刷新摘要用例。
- **复审**：第 111 节 CONDITIONAL（批量刷新节点摘要）已修复；第 112 节复审 **APPROVED**。
- **提交**：3F-1 已提交为 `feat: 增加节点列表与重复导入策略`（`61b07e8`）。

## 53. 第三轮 3F-2：模型提示与蒙版体验（CR-031/032）

- **模型来源与不支持提示（CR-031）**
  - `ModelsRepository.load` 返回 `ModelFolderResult`：每个目录带 `NETWORK/CACHE/UNSUPPORTED/ERROR` 来源；404 不再静默回退。
  - 网络成功使用 ComfyUI 列表；404 保留缓存并提示“当前服务器不支持模型列表，请用文本输入或到 PC ComfyUI Manager 管理”；其他失败有缓存显示本地缓存，无缓存显示错误，同时保留文本输入。
  - `ParameterConstraints.optionsSource` 记录来源，参数页 ENUM/模型下拉下方显示来源或 404/错误提示。
  - 新增 `ModelFolderResultTest` 3（状态映射、404、缓存回退、API 创建失败 ERROR）。
- **蒙版编辑体验（CR-032）**
  - 新增 `MaskEditorPolicy`：重做栈上限 20、缩放 1x–4x、平移边界、反选、退出确认判定。
  - `MaskEditorDialog`：撤销/重做、双指缩放/平移（单指绘制/擦除）、反选、清空；退出/关闭时若有未提交笔迹或反选，弹 `NekoConfirmDialog` 确认放弃。
  - `MaskBitmapRenderer` 增加 `inverted` 导出：反选后黑白交换；仍为 4K 内 RGB_565 黑白 PNG，不引入灰阶/ALPHA_8。
  - 软硬度按 D-064 延后，保持 D-033 二值蒙版；`DECISIONS.md` 新增 D-064。
  - 新增 `MaskEditorPolicyTest` 6。
- **验证**
  - JVM：**160 suites / 893 tests / 0 failures / 0 errors / 0 skipped**（较 3F-1 增加 2 suites / 9 tests）。
  - lint：0 errors / 10 warnings / 3 hints；`assembleDebug` 成功；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：13/13。
  - 手工限制：本机无工作流/历史模板，蒙版双指缩放、反选、重做和退出确认未做 API37 真机点击；由 `MaskEditorPolicyTest`、编译和现有蒙版 instrumentation 覆盖，建议后续补一次真实 4K 蒙版手工验收。
- **第 113 节复审修复**：`ModelsRepository.load` 在 API 创建失败时返回全 ERROR 快照；UNSUPPORTED/ERROR 且有旧 options 时强制可编辑文本输入；D-063 复审条件恢复，D-064 移到完整 D-063 之后并补蒙版复审条件。新增 API 创建失败用例。
- **复审**：第 113 节 CONDITIONAL（模型异常/文本兜底/D-064 位置）已修复；第 114 节复审 **APPROVED**。
- **提交**：3F-2 已提交为 `feat: 补模型提示与蒙版编辑`（`a163bb7`）。

## 54. 第三轮 3G：大文件拆分（CR-053）

- **拆分结果（只移动代码，行为/接口不变）**
  - `ChatScreen.kt` → 599 行；新增 `ChatMessageList.kt` 765、`ChatComposer.kt` 564、`ChatActionCard.kt` 707、`ChatSessionSheet.kt` 312、`ChatDialogs.kt` 127。主文件保留 `ChatBackHandler`、`ChatScreen` 组合、工具面板和预览。
  - `WorkflowDetailScreen.kt` → 750 行；新增 `WorkflowDetailHeader.kt` 497、`WorkflowParameters.kt` 466、`WorkflowParameterFields.kt` 399、`WorkflowPresetBar.kt` 737、`WorkflowInstallDialog.kt` 253。`WorkflowParameterFields.kt` 为计划外追加拆分，把参数输入控件从参数分组中分离，保证全部文件 <800 行。
  - `HistoryScreen.kt` → 761 行；新增 `HistoryFilters.kt` 430、`HistoryList.kt` 762、`HistoryDialogs.kt` 624、`HistorySelectionBar.kt` 58。多选顶栏动作抽为同包 `historySelectionActions`，只是把原 `buildList` 块原样搬移并参数化，动作顺序、启用条件、回调和文案不变。
  - 所有拆分文件均 <800 行；原 `private` 顶层声明仅因同包跨文件访问改为 `internal`，仅本文件使用的声明保持/恢复 `private`，预览函数保留在主文件。
  - 归一化文本比对 `HEAD` 原文件与拆分后文件（忽略 package/import、`private`/`internal`、`@Preview`）：Chat 2687/2687 行、Workflow 2702/2702 行一致；History 除 `historySelectionActions` 抽取块外一致。
  - **第 115 节非阻塞项处理**：把 `ParameterGroupSection` 与 `StickyBatchBottomBar` 的两段 KDoc 移回原函数；27 个仅本文件使用的声明恢复 `private`；删除 `historySelectionActions` 未使用的 `selectableIds` 参数；清理 `WorkflowParameterFields.kt` 未使用的 `Preview` import 和重复 `DropdownMenuItem` import。
- **验证**
  - 无新增测试；JVM 全量 **160 suites / 893 tests / 0 failures / 0 errors / 0 skipped**。
  - lint **0 errors / 10 warnings / 3 hints**；`assembleDebug` 成功（17,480,471 bytes）；`git diff --check` exit 0。
  - API28 `connectedDebugAndroidTest`：13/13。
- **复审**：第 115 节首次复审 **APPROVED**；第 116 节非阻塞项处理最终确认 **APPROVED**。
- **提交**：3G 已提交为 `refactor: 拆分三大页面组件`（`b0c7c27`）。

## 55. 第三轮 3H：测试补齐与收尾（CR-042）

- **最终集成回归 +4**
  - 新增 `Round3IntegrationRegressionTest` 4 项，覆盖跨批次组合路径：
    - `autoSaveDeduplicatesPerServerAndNotAcrossServers`：自动保存去重 key 按服务器隔离，同一 prompt/图片在 server-b 会重新保存。
    - `copyTemplateManualBindingDoesNotMutateOriginal`：重复导入 COPY 后手动绑定只写副本，原模板候选与 `api.json` 字节不变，删除副本不影响原模板。
    - `expandedPromptTagsFlowIntoSeedSelectionAndAppliedJson`：`#标签组` 展开后经 `WorkflowSubmitter` 合并种子选择，并写入最终 API JSON。
    - `mergedHistoryUsesLatestEntryAndPrunesSelectionByVisibility`：本地/服务器历史合并以最新条目为准，temp 可见性决定可选项，筛选后选择集正确裁剪。
- **全量验证**
  - JVM：**161 suites / 897 tests / 0 failures / 0 errors / 0 skipped**（较 3G 增加 1 suite / 4 tests）。
  - lint：0 errors / 10 warnings / 3 hints；`assembleDebug` 成功（17,480,471 bytes）。
  - `assembleRelease --rerun-tasks` 成功（`app-release-unsigned.apk` 12,353,750 bytes）；unsigned、`minifyEnabled=false`，仅构建烟测，不代表 CR-016 关闭。
  - `git diff --check` exit 0；API28 `connectedDebugAndroidTest` 13/13。
- **API37 手工烟测**
  - 在 `Medium_Phone_API_37.0` 启动 debug APK，进程无崩溃；Server/Workflow/Queue/History/Settings/Chat 入口可打开。
  - 设置 → AI 服务：修改接口参数后系统返回弹出“有未保存的修改”，选择“放弃修改”回到设置且未保存，符合预期。
  - Queue/History 空数据下拉刷新无崩溃。
  - 受限项：本机无真实 ComfyUI、工作流模板和历史图片，未覆盖“失败保留旧内容/重试入口”、历史多选、Chat 动作执行返回门禁、蒙版 redo/zoom/invert/退出确认、4K 预览/保存；真实 ComfyUI 队列/历史、Manager 安装/切服务器、模型列表 404、自动保存验收未执行。
- **文档局部更新**
  - `ARCHITECTURE.md`：改为实际单模块分层（feature/core/data、无 domain/Room）、实际目录结构、三大页面拆分、测试策略与 release 构建现状；清理技术选型和持久化章节的 Room/Turbine 过期表述。
  - `ROADMAP.md`：追加第三轮 3A–3G 与 3H 进度行，记录自动验证与手工缺口。
  - `REQUIREMENTS.md`：FR-MODEL-01/02 补 404/缓存/文本兜底；FR-CANVAS-01 补 redo/zoom/invert/退出确认与 D-064 软硬度延后。
  - `DECISIONS.md`：D-064 状态改为“已执行（软硬度延后）”；新增 D-065 记录大页面拆分约束。
  - 仅局部同步，**CR-043 全量文档同步仍开放**；未修改未跟踪的计划/复审/handoff 文档和 `emulator.png`。
- **第 117 节 R3H-01 修复**：FR-CANVAS-01 改为“重做栈上限 20；撤销不设固定上限”，反选导出黑白交换改为 `[ ]` API37 手工待补；模型验收引用收窄为“来源映射由测试覆盖，文本兜底由代码审查确认”；同步清理 `ARCHITECTURE.md` 的数据库/目标目录/构建过期表述，并把 D-064 状态改为“已执行（延后）”。
- **复审**：第 117 节 CONDITIONAL（R3H-01 文档准确性）已修复；第 118 节复审 **APPROVED**。
- **提交**：3H 测试已提交为 `test: 补齐体验与架构回归`（`58dfe53`）。

## 56. 第四轮审核修复与工作流批量导入（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion` 工作区；HEAD `fd0ba94`；未提交。包含第四轮高优修复的后续体验补齐，以及“工作流导入提醒 + 多选批量导入”。
- **工作流导入/批量导入**
  - 导入前弹窗提示仅支持 ComfyUI API 格式（Export (API)），说明 UI 格式、节点/模型、自定义参数等限制。
  - 文件选择器改为 `OpenMultipleDocuments`；单选成功仍自动进入详情，多选批量导入后留在列表并显示汇总。
  - 批量重复支持“全部覆盖 / 全部另存副本 / 跳过”；按钮顺序统一为“取消最左”。
  - 新增 `WorkflowImportBatchState<T>` 纯状态机：逐文件结果折叠为 imported/duplicates/uiFormat/failed、待处理重复和首个错误；缺失结果与带策略仍返回 Duplicate 均计失败，避免静默丢文件。
  - 新增 `WorkflowImportBatchReducerTest` 10 项 JVM 测试。
- **验证**
  - JVM：**162 suites / 907 tests / 0 failures / 0 errors / 0 skipped**（较 3H 增加 1 suite / 10 tests）。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 成功。
  - `git diff --check` exit 0；API28 `connectedDebugAndroidTest` **13/13**。
  - API37 `connectedDebugAndroidTest`：13 项中 4 项失败，原因为 Espresso 在 API37 反射 `InputManager.getInstance` 失败；与本批导入逻辑无关，不能声称 API37 instrumentation 通过。
  - API37 模拟器手工：2 文件导入提示“已导入 2 个”并留在列表；批量重复取消/全部覆盖、单选自动进入详情均已验证。
- **文档**
  - `AUDIT_ROUND4.md` 新增第八节“修复后状态”，按当前代码标注 9 已修 / 10 部分 / 17 未修。
  - `REQUIREMENTS.md`、`ROADMAP.md` 已更新导入/批量导入需求与 907 tests 验证记录。
  - `FIX_REVIEW.md` 追加第 119 节复审记录。
- **复审**：审核会话首次复审 **CONDITIONAL**（代码/测试通过，要求补文档状态）；文档补齐后第 119 节 **APPROVED**。
- **提交**：本批提交为 `feat: 完善工作流导入提醒与批量导入`。

## 57. 第四轮 R4-05：2.0x 大字体裁切（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `e3c7326`；未提交。
- **改动**
  - `NekoStatusBadge`：固定 `height(24.dp)` 改为 `heightIn(min = 24.dp)`，文本 `maxLines=1/softWrap=false`。
  - `WorkflowPresetBar`：`ModeControlRow` 与编辑胶囊改为 `heightIn`；分段按钮文本禁止换行。
  - `StickyBatchBottomBar`：`fontScale >= 1.5` 时改为上下两行（上行保存/种子策略，下行批次步进+提交）；普通字号保持单行；
  - 抽出 `BottomBarAuxControls`/`BatchSubmitCapsule`，所有按钮文字禁止换行，避免“提交生成”竖排。
  - 新增 `WorkflowBottomBarLayoutPolicy` + 2 项测试：1.0/1.3/1.49 单行，1.5/1.8/2.0 双行。
- **验证**
  - JVM：**163 suites / 909 tests / 0 failures / 0 errors / 0 skipped**（新增 1 suite / 2 tests）。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 模拟器 font_scale=2.0：底栏“提交生成”为单行，文本 bounds 约 261×92px（修复前约 78×344px 竖排）；模式条高度随字体增长。
  - API37 模拟器 font_scale=2.0：临时服务器卡“离线”徽章文本高约 82px（1.0x 约 40px），未被 24dp 固定高度裁切。
  - API37 模拟器 font_scale=1.0：底栏恢复单行，视觉未溢出。
- **复审**：审核会话 **APPROVED**（代码/测试层面），建议提交信息 `fix: 修复 2.0x 大字体裁切`。
- **提交**：本批提交为 `fix: 修复 2.0x 大字体裁切`。

## 58. 第四轮 R4-04：蒙版全屏 Dialog 系统栏图标（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `aa08477`；未提交。
- **改动**
  - `Theme.kt`：新增 `LocalNekoDarkTheme`，由 `NekoPaintTheme(darkTheme)` 提供，跟随应用内主题。
  - `MaskEditorDialog.kt`：通过 `DialogWindowProvider` 获取 Dialog 窗口，`WindowCompat.setDecorFitsSystemWindows(false)`，透明状态栏/导航栏，并按 `!darkTheme` 设置 `isAppearanceLightStatusBars` / `isAppearanceLightNavigationBars`；`DisposableEffect` 随主题更新。
- **验证**
  - JVM：**163 suites / 909 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 浅色模式打开 inpaint 蒙版编辑器：Dialog 窗口 `apr=LIGHT_STATUS_BARS LIGHT_NAVIGATION_BARS`，深色图标。
  - API37 深色模式（`cmd uimode night yes`）打开同一编辑器：Dialog 窗口 `apr=` 不含 `LIGHT_*`，浅色图标。
- **复审**：审核会话 **APPROVED**（代码/验证层面），建议提交信息 `fix: 修复蒙版全屏导航栏图标对比度`。
- **提交**：本批提交为 `fix: 修复蒙版全屏导航栏图标对比度`。

## 59. 第四轮 R4-08：当前 LoadImage 原图加入蒙版来源（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `31e4b38`；未提交。
- **改动**
  - `UploadedImageRef` 增加 `subfolder`、`url`（默认值兼容旧用法）。
  - `WorkflowRepository.uploadPart` 用 `ComfyImageUrlBuilder` 为 input 图片构造 `/view` URL。
  - 新增 `MaskSourcePolicy`：上传图转 input 来源、无 URL 拒绝、上传优先、历史只取 output、按 URL/fallback key 去重、上限 60。
  - `WorkflowDetailViewModel` 增加 `uploadedImageSources`，`maskSourceImages = combine(uploadedImageSources, taskManager.history)`；上传成功立即加入来源。
  - 新增 `MaskSourcePolicyTest` 7 项。
- **验证**
  - JVM：**164 suites / 916 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 + 真实 ComfyUI：上传 `nekopaint_1795250778583_769.png` 后立即打开手绘蒙版，选图页第一项为该上传图，第二项为历史输出图，相册入口保留。
- **复审**：审核会话第 122 节 **APPROVED**（代码/验证层面），允许提交；建议提交信息 `feat: 将当前 LoadImage 原图加入蒙版来源`。
- **非阻塞**：`uploadedImageSources` 收集工作流内全部图片上传，未严格按 `LoadImage` candidate 过滤；多图输入工作流后续收紧。测试图片留在 ComfyUI input 目录。
- **提交**：本批提交为 `feat: 将当前 LoadImage 原图加入蒙版来源`。

## 60. 第四轮 R4-09：后台 WebSocket 生命周期（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `b6325c2`；未提交。
- **改动**
  - 新增 `WebSocketLifecycleGate`：前台立即放行；后台挂起重连入口。
  - `ComfyWebSocketManager` 在重连循环入口和分片退避中检查闸门；退后台不发起新连接/重连，已在线 socket 保持不关闭。
  - 退避改为 500ms 分片等待，退后台快速退出，回前台无需等完剩余退避时间。
  - `TaskManager.setForeground` 转发到 WS 管理器；`MainActivity.onStart/onStop` 接入。
  - 新增 `WebSocketLifecycleGateTest` 3 项：前台立即返回、后台挂起/恢复、再次后台挂起。
- **验证**
  - JVM：**165 suites / 919 tests / 0 failures / 0 errors / 0 skipped**（新增 1 suite / 5 tests）。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 本机 TCP 探针（`127.0.0.1:18188`）：
    - 前台 15s 内观察到 WebSocket `GET /ws?clientId=...` 重连尝试；
    - 退后台 35s 内 **0 次** WS 连接；
    - 回前台 **1s 内**观察到新的 WS 连接。
  - API37 本机 WebSocket 握手持有探针：已在线 socket 在退后台 12s 内未关闭，回前台后仍保持；验证后台不误断连接。
- **复审**：审核会话 **APPROVED**（代码/验证层面），允许提交；建议提交信息 `fix: 暂停后台 WebSocket 重连`。非阻塞边界：真实 Wi‑Fi/蜂窝切换、分屏/画中画未覆盖；暂无 `ComfyWebSocketManager` 生命周期集成测试。
- **提交**：本批提交为 `fix: 暂停后台 WebSocket 重连`。

## 61. 第四轮 R4-10：分层依赖越界（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `4b5a280`；未提交。
- **改动**
  - `NekoPaintNavHost` 与 `NekoPaintApp` 从 `core/ui/navigation`/`core/ui` 移到顶层 `navigation/`，`MainActivity` 更新 import；清理 `core -> feature` 15 个页面 import，`core` 也不再反向依赖 `navigation`。
  - 三个并发门控 `ChatActionExecutionRegistry`、`ChatSendExecutionRegistry`、`ChatSessionOperationGate` 移到 `data/repository/chat/`，测试同步移动。
  - 新增 `data/repository/chat/ChatSessionDataStore`：只负责 DataStore 原始 JSON 读写与进程内锁；`ChatHistoryStore` 留在 `feature/chat` 负责 UI 模型编解码并改用该 data store；`AppContainer` 不再 import `feature`，`ChatViewModel.factory` 构造 store。
  - 新增 `data/repository/ServerConnectionFailure` 与 `Throwable.toServerConnectionFailure()`，把 Retrofit/网络/序列化异常分类收拢到 data 层；`ServerViewModel` 只映射领域分类。
  - `ImagePreviewDialog` 的重试 URL 从 `okhttp3.HttpUrl` 改为 `androidx.core.net.toUri()`。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**（新增 1 suite / 2 tests）。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：**13/13**，包含 `ChatHistoryStore` DataStore 往返/墓碑测试。
  - API37 真机模拟器：安装启动正常，服务器/工作流/任务/设置/Neko I 页面均可打开；Neko I 未配置空态正常。
  - 静态检索：`core -> feature`、`core -> navigation`、`di -> feature`、`feature -> retrofit2/okhttp3`、`data -> feature` 的 import 均为 0。
- **复审**：审核会话 **APPROVED**（代码/验证层面），允许提交；建议提交信息 `refactor: 收口分层依赖`。非阻塞项：`ChatHistoryStore` 物理位置仍在 feature（仅保留 UI 模型编解码），原始坏 JSON 会移除键而非保留。
- **提交**：本批提交为 `refactor: 收口分层依赖`。

## 62. 第四轮 R4-11：超大文件拆分（2026-11-21，第一批）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `da98624`；未提交。本批为行为等价拆分，不改变 UI/存储/并发语义。
- **ServerScreen（1499 → 760）**
  - 新增 `ServerMetricsSections.kt`：连接测试横幅、折叠指标、GPU/系统指标、`formatArgv` 等。
  - 新增 `ServerFormCard.kt`：添加/编辑表单。
  - 新增 `ServerAvatar.kt`：服务器头像；主文件保留列表卡片、操作与弹窗。
- **TaskManager（877 → 699）**
  - 新增 `TaskProgressCalculator.kt`：纯进度/队列同步计算与 `TaskProgressController`。
  - 新增 `TaskEventReducer.kt`：WS 事件折叠（Status/ExecutionStart/Executing/Progress/ProgressState/Success/Error/Interrupted/ExecutionCached/Executed）。
  - 主类保留生命周期、刷新、提交/中断/删除与持久化编排。
- **WorkflowRepository（1032 → 792）**
  - 新增 `WorkflowLibraryService.kt`：图片/蒙版上传、导入、兼容性分析/保存/重分析、文件与哈希辅助。
  - 新增 `WorkflowRetryService.kt`：`resubmit`/`retryUnknown` 与 `WorkflowSubmitSelected` 契约。
  - 主类保留模板 CRUD、预设、提交主流程与服务器切换刷新。
- **PromptEditor（1181 → 781）**
  - 新增 `PromptEditorComponents.kt`：摘要卡、联想行、紧凑按钮、词条 chip。
  - 新增 `PromptTagManager.kt`：标签组创建/列表/删除；主文件保留编辑器状态与 AI 翻译/润色逻辑。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 手工：服务器卡片展开（GPU/系统/内存）、工作流详情提示词编辑器、标签组管理、任务页均正常打开，无崩溃。
- **未完成（留待下一批）**
  - `ChatViewModel` 2099 行、`WorkflowDetailViewModel` 1278 行仍超 800；两者涉及状态机/后台动作，需独立拆分与回归。
  - 清单外仍 >800 的文件：`QueueScreen` 1232、`ChatTaskAction` 1139、`WorkflowsScreen` 995、`HistoryDetailScreen` 980、`WorkflowPresetBar` 852；若 R4-11 最终口径为“全仓单文件 <800”，下一批需一并登记处理。
- **复审**：审核会话 **APPROVED**（代码/行为等价层面），允许提交；建议提交信息 `refactor: 拆分首批超大文件`。非阻塞项：`TaskProgressController` 的 tasks/persist 顺序已按 HEAD 调整为 tasks 先写；剩余大文件与 reducer/controller 单测留待下一批。
- **提交**：本批提交为 `refactor: 拆分首批超大文件`。

## 63. 第四轮 R4-11：超大文件拆分（2026-11-21，第二批）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `e2731bf`；未提交。行为等价拆分。
- **QueueScreen（1232 → 614）**
  - 新增 `QueueCards.kt`：运行/本地等待/服务端等待卡片、队列空态、短 ID 与耗时格式化。
- **ChatTaskAction（1139 → 427）**
  - 新增 `ChatTaskActionHandler.kt`（721 行）：动作提案与执行、参数覆盖校验/应用、模板/预设/安装节点动作；`sourceFor`、批量/预设常量改为 internal。
- **WorkflowsScreen（995 → 547）**
  - 新增 `WorkflowCard.kt`（471 行）：工作流卡片、连发按钮、时间格式。
- **HistoryDetailScreen（980 → 601）**
  - 新增 `HistoryDetailCards.kt`：头部、错误、输出图、图片标签。
- **WorkflowPresetBar（852 → 541）**
  - 新增 `WorkflowBatchBottomBar.kt`（334 行）：底部提交栏、保存/种子策略、批次步进与主按钮。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 手工：工作流列表、任务队列/历史、历史详情、提示词编辑器/底部提交栏均正常，无崩溃。
  - 全仓 >800 文件只剩 `ChatViewModel` 2099、`WorkflowDetailViewModel` 1278。
- **复审**：审核会话 **CONDITIONAL**（代码通过，要求修正 AUDIT 4/6 口径、两处行数和补全 staging）；3 项已修正，代码无需再复审；建议提交信息 `refactor: 拆分第二批超大文件`。
- **提交**：本批提交为 `refactor: 拆分第二批超大文件`。

## 64. 第四轮 R4-11：超大文件拆分（2026-11-21，第三批）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `76e5781`；未提交。行为等价拆分。
- **WorkflowDetailViewModel（1278 → 792）**
  - 新增 `WorkflowDetailModels.kt`：`FieldError`、`WorkflowDetailUiState`、`MaskExportState`、`NodeInstallUiState`、`PresetNotice` 等（89 行）。
  - 新增 `WorkflowPresetController.kt`：预设选择/新建/重命名/删除/清空通知。
  - 新增 `WorkflowNodeInstallController.kt`：节点安装计划、安装、关闭、重启开关、重新检查、兼容性回写。
  - 新增 `WorkflowImageController.kt`：图片上传、蒙版渲染/上传、图片提示清理、蒙版状态重置。
  - 新增 `WorkflowUiStateController.kt`：原始 JSON 显隐、提交错误/成功/Saved 清理。
  - 新增 `WorkflowErrorMessages.kt`：`Throwable.toWorkflowMessage` 共享扩展。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 手工：工作流详情预设“存为新预设”成功；蒙版编辑器选图、绘制、上传成功（`nekopaint_..._mask.png`）；页面无崩溃。
  - 全仓 >800 文件只剩 `ChatViewModel` 2099。
- **复审**：审核会话 **CONDITIONAL**（代码通过，要求修正 8.5 过期表述与模型行数、补全 staging）；3 项已修正，代码无需再复审；建议提交信息 `refactor: 拆分第三批超大文件`。
- **提交**：本批提交为 `refactor: 拆分第三批超大文件`。

## 65. 第四轮 R4-11：超大文件拆分（2026-11-21，第四批，R4-11 收口）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `682c848`；未提交。行为等价拆分。
- **ChatViewModel（2099 → 756）**
  - 新增 `ChatUiModels.kt`：`ChatRole`、`ChatStatus`、`ChatUiMessage`、`ChatUiState`、`ChatAnswer`。
  - 新增 `ChatViewModelFactory.kt`：系统提示词常量与 `chatViewModelFactory`；`ChatScreen` 改用顶层工厂。
  - 新增 `ChatSessionOperations.kt`（492 行）：会话门控/保存、刷新、切换/新建/删除/重命名/置顶。
  - 新增 `ChatActionOperations.kt`（346 行）：动作确认/取消、结果回写、参数覆盖、预设保存。
  - 新增 `ChatSendOperations.kt`（354 行）：发送、工具调用、图片分析入口。
  - 为支持同包扩展，`ChatViewModel` 的私有状态/辅助方法改为 `internal`；`factory` 保留为 companion 委托到顶层工厂，其余公开成员方法改为同包扩展，调用点保持兼容。`runImageTool` 在协程内通过 `viewModel.mode` 读取调用时模式，保持 HEAD 时序。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 手工：Neko I 页面正常打开，会话列表 sheet 正常展示/关闭，无崩溃。
  - 全仓 **0 个** >800 行源文件。
- **复审**：审核会话 **CONDITIONAL**（代码/行为等价通过；要求修正 `ChatViewModel` 行数口径与补全 staging）；`runImageTool` 时序与 factory 委托已确认，文档已统一为 2099→756；建议提交信息 `refactor: 拆分 ChatViewModel 并收口 R4-11`。
- **提交**：本批提交为 `refactor: 拆分 ChatViewModel 并收口 R4-11`。

## 66. 第四轮 R4-12：Release 门禁（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `b6bf6e6`；未提交。
- **构建配置**
  - `isMinifyEnabled = true`、`isShrinkResources = true`，启用 R8。
  - 新增 `keystore.properties` 读取（gitignored）与 release signingConfig；提供 `keystore.properties.example`。
  - `versionCode = 2`、`versionName = "1.0.0"`。
  - `proguard-rules.pro` 补 kotlinx.serialization、Retrofit、OkHttp/Conscrypt/BouncyCastle、Coil 规则。
- **验证**
  - 无 keystore 时 `assembleRelease` 成功（unsigned，R8 生效）。
  - 临时测试 keystore 签名后 `assembleRelease` 成功：`app-release.apk` **3,509,260 bytes**（此前 unsigned 12 MB+）。
  - `apksigner verify`：**Verifies**，APK Signature Scheme v2 true。
  - Release 包安装到 API37：连接真实 ComfyUI 成功，服务器 GPU/系统/内存指标正常；导入 `api_batch_f.json` 成功并打开工作流详情；无崩溃。
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**；lint **0 errors / 19 warnings / 3 hints**；`assembleDebug`/`git diff --check` 通过。
- **非阻塞边界**
  - 临时测试 keystore 在 `%TEMP%`，未提交；生产发布需提供真实 `keystore.properties`。
  - 未做 R8 全量功能回归（聊天流式、历史大图、蒙版导出等），建议发布前补一轮 release 包手工回归。
- **复审**：审核会话 **APPROVED**；建议提交信息 `build: 开启 Release R8 与签名门禁`。非阻塞边界：未做 R8 全量功能回归，生产发布需替换正式 keystore。
- **提交**：本批提交为 `build: 开启 Release R8 与签名门禁`。

## 67. 第四轮 P2/P3 第一批：R4-18/23/30/31/33（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `73527d1`；未提交。
- **R4-18**：`SettingsActionRow` 增加 `isDestructive`；存储页两个清理按钮显式传 `isDestructive = true`，使用 `error` 危险色。
- **R4-23**：Neko I 未配置空态增加说明“可以直接使用画布、工作流和 ComfyUI；不配置 AI 不影响这些功能。”
- **R4-30**：“提交时自动展开标签组”提示色从 `primary` 改为 `onSurfaceVariant`。
- **R4-31**：历史多选模式下“回填工作流”按钮添加 `!selectionMode` 禁用条件。
- **R4-33**：`ServerViewModel.refreshActive(silent: Boolean = true)`；手动下拉传 `silent = false` 并配合 `manualRefreshing` 显示 `PullToRefreshBox` 转圈，后台 5s 轮询保持 `silent = true`，不再触发顶部指示器。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37：Neko I 未配置空态已显示新增说明。
  - R4-18/30/33 以代码 + 编译验证；R4-31 因当前历史为空未做多选手工验证。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 收口 P2/P3 体验问题`。非阻塞：R4-33 在 `refreshProfile` 因解析失败/probe 竞争早退时 `manualRefreshing` 可能残留，常规服务器路径不受影响；R4-31 未做多选手工验证。
- **提交**：本批提交为 `fix: 收口 P2/P3 体验问题`。

## 68. 第四轮 P2/P3 第二批：R4-21/29（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `56d41cf`；未提交。
- **R4-21（AI 服务页）**
  - 披露确认按钮禁用时增加原因：“请先填写 Base URL 并确保格式正确，才能确认披露。”
  - 服务商预设横向列表尾部增加 12dp spacer，“本地 Ollama”不再被硬切。
  - `LabeledInput` 从 `BasicTextField` 改为 `OutlinedTextField`，保留键盘类型/密码变换/trailing 图标。
- **R4-29（详情页顶栏与概览）**
  - `NekoPaintNavHost`/`NekoPaintApp` 增加 `onTopBarTitleChange`；工作流详情顶栏显示模板名，历史详情显示“历史详情”。
  - 非主页面顶栏下方补 50% `outlineVariant` 轻分割线。
  - `CompactOverviewStrip` 在 `name == sourceFileName` 时只显示名称，不再重复 `名称 (文件名)`。
  - “+ 存为新预设”从 `primary` 降为 `secondaryContainer`。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37：导入 `api_batch_f.json` 后工作流详情顶栏显示 `api_batch_f`；AI 服务页预设行完整、Base URL/API Key/模型字段为 outlined 样式。
  - R4-21 披露禁用原因未能在 API37 重新触发（当前设备已确认过披露），仅代码核对。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 收口 AI 表单与详情顶栏`。无必须修改项。
- **提交**：本批提交为 `fix: 收口 AI 表单与详情顶栏`。

## 69. 第四轮 P2/P3 第三批：R4-22/36（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `77b6158`；未提交。
- **R4-22（触控热区 ≥48dp）**
  - `PromptEditorComponents`：提示词“编辑”与词条 `×` 加 `minimumInteractiveComponentSize()`。
  - `PromptEditor`：标签组管理/完成改为 `heightIn(min = 48.dp)`；AI 输入栏移除 42dp 固定高度。
  - `HistoryList`：“回填工作流”改为 `heightIn(min = 48.dp)`。
  - `WorkflowCard`：连发 `×1/×2` 加 `minimumInteractiveComponentSize()`。
  - `WorkflowPresetBar`：“高级”分段标签与“+ 存为新预设”加 `minimumInteractiveComponentSize()`。
  - `WorkflowBatchBottomBar`：保存/种子/批次加减/提交加 `minimumInteractiveComponentSize()`。
- **R4-36（无用依赖 + 文档同步）**
  - 移除 `okhttp-logging` 依赖与 `libs.versions.toml` 对应项。
  - `AGENTS.md`：分层改为 `feature → data → core`；一次性提示改为 State+consume；后台 WS 行为；单文件 <800；项目状态更新到 V1.0。
  - `DECISIONS.md`：补全 D-038～D-061 索引；更新 D-005（事件通道）与 D-024（清空历史已提供）。
  - `PRODUCT.md`：Neko I 定为正式能力；多服务器与历史清空边界更新。
  - `REQUIREMENTS.md`：新增 FR-AI-01～06；多服务器已确认；WS 后台暂停说明。
  - `ARCHITECTURE.md`、`README.md`、`COMFYUI_API.md`、`docs/HANDOFF_QUEUE_HISTORY.md`、`design/CURRENT_STATE.md` 状态与实现同步。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37 uiautomator：提示词“编辑”48dp、词条 `×` 48dp、底栏保存/加减/提交 48dp；工作流详情底栏布局正常。
  - 历史“回填工作流”、连发 `×1/×2` 以代码/编译验证，未逐项手工测量。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 补齐触控热区并同步项目文档`。无非阻塞代码问题；已顺手补齐 3 个文件末尾换行。
- **提交**：本批提交为 `fix: 补齐触控热区并同步项目文档`。

## 70. 第四轮 R4-17：蒙版编辑器两行紧凑工具栏（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `bc0c5dd`；未提交。
- **改动**
  - 底部工具栏从 4～5 行压缩为 2 行：
    - 第一行：画笔/橡皮 `FilterChip` + 笔刷大小滑杆。
    - 第二行：撤销/重做/反相/清空 + 右对齐“上传蒙版”。
  - “换图”从底部移到顶栏图标（`NekoIcons.ImageFrame`），仅在已选图时显示。
  - 说明文字从工具栏移到画布底部空状态浮层，仅在无笔迹时显示，不占布局高度。
  - 移除底部横向滚动与 `TextButton` 换图入口。
- **验证**
  - JVM：**166 suites / 921 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37：`NekoPaint mask test` 工作流打开手绘蒙版，工具栏约 101dp；画笔/橡皮/滑杆/撤销/重做/反相/清空布局正常；空状态提示浮层显示正确；蒙版上传成功（`nekopaint_1795269452620_mask.png`）。
- **未覆盖**：4K 大图、超大字体、横屏与真实缺图/超时路径，建议发布前补一轮。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 压缩蒙版编辑器工具栏`。非阻塞：未覆盖 4K/超大字体/横屏；新工具栏未逐项 uiautomator 测量。
- **提交**：本批提交为 `fix: 压缩蒙版编辑器工具栏`。

## 71. 第四轮 R4-27：原子写入与按会话存储（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `135ea71`；未提交。
- **聊天图片**
  - `ChatImageStore.save()` 从 `File.writeText()` 改为 `AtomicFileWriter.writeText()`，保留 50 张上限与读/删/清理逻辑。
- **会话历史**
  - 新增 `data/repository/chat/ChatSessionFileStore`：按 `sha256(sessionId)` 每个会话一个 JSON 文件，使用 `AtomicFileWriter` 原子替换；支持按 id 读、全量读、写、删、空判断。
  - `ChatHistoryStore` 改为按会话文件读写：保存只重写当前会话；保留 revision、墓碑、30 会话/30 墓碑上限；`maxRevision()` 与 `saveSessionWithNextRevision` 扫全量文件取全局最大值。
  - 旧单键 DataStore 在首次读取时迁移：`ChatHistoryCodec.splitSessions` 拆分后逐会话写入文件，并清理旧 key；`ChatSessionDataStore` 仅保留为迁移来源。
  - `ChatHistoryCodec` 增加 `splitSessions`/`singleSessionId`/`isTombstone`，常量大写为 `MAX_STORED_SESSIONS`/`MAX_STORED_TOMBSTONES`。
- **接线**
  - `AppContainer` 新增 `chatSessionFileStore`，保留 `chatSessionDataStore` 作为迁移源。
  - `ChatViewModelFactory` 构造 `ChatHistoryStore(fileStore, json, legacyRawProvider, clearLegacy)`。
  - `ChatHistoryStoreInstrumentedTest` 改用文件存储，并新增 DataStore 迁移用例。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**（新增 1 suite / 5 tests）。
  - lint：**0 errors / 19 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API28 `connectedDebugAndroidTest`：**14/14**（含 DataStore→按会话文件迁移）。
  - `assembleRelease` 通过（R8），APK **3,527,020 bytes**，`apksigner` v2 true。
- **未覆盖**：真实 AI 多轮会话发送→重启→恢复；发布前建议配置 AI 后补一轮。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 原子化会话文件存储并保证迁移幂等`。非阻塞建议：并发测试可进一步断言 revision 1..10；迁移后可立即 `pruneLocked()`。真实 AI 多轮会话恢复仍未手工覆盖。
- **提交**：本批提交为 `fix: 原子化会话文件存储并保证迁移幂等`。

## 72. R4-22 回归修复：触控热区不再放大视觉（2026-11-21）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `d91f3d7`；未提交。
- **问题**：R4-22 直接给可点击 Surface 加 `minimumInteractiveComponentSize()`，导致“编辑”“标签组管理/完成”、提示词词条等视觉尺寸一起变大，提示词弹窗显得臃肿。
- **改动**
  - `PromptEditor` 头部“标签组管理/完成”：外层 48dp `Box` 承担点击，内层 `Surface` 恢复 34dp 视觉高度。
  - `PromptEditorComponents` “编辑”：外层 48dp `Box` 承担点击，内层 Chip 保持紧凑内边距。
  - `PromptPartChip`：白色 Chip 不再因 `×` 的 48dp 热区整体撑高；`×` 改为右上角 48dp 热区覆盖，Chip 视觉高度约 32dp，仍只点击 `×` 移除。
  - 翻译输入框高度改为 42dp，与“翻译/润色”按钮对齐。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug` 通过；`git diff --check` 通过。
  - API37：工作流详情“编辑”Chip 恢复紧凑；提示词弹窗头部按钮视觉 34dp、热区 48dp；词条 Chip 约 32dp 且 `×` 可点；翻译行输入框与按钮同高。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 分离提示词触控热区与视觉尺寸`。非阻塞：词条外层仍占 48dp 布局高度；未覆盖超大字体/横屏。
- **提交**：本批提交为 `fix: 分离提示词触控热区与视觉尺寸`。

## 73. 分段控件对齐任务页切换栏（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `fc59262`；未提交。
- **问题**：工作流详情“简单/高级”切换栏与右侧“管理常用项”字号不一致；整体偏高。
- **改动**
  - 字号改为 `labelSmall`，与“管理常用项”的 `labelSmall` 对齐；选中 SemiBold，未选中 Medium。
  - 标签水平内边距在 labelSmall 下收紧为 10dp，保持胶囊紧凑。
  - 可见外框高度 50dp → **44dp**；选中胶囊 38dp → **32dp**（内缩仍 6dp）。
  - 点击层保持 **48dp** 高（≥48dp）；按压深色仍只绘制在 32dp 胶囊内。
  - 外层 `surfaceContainer`、16dp 圆角；胶囊 8dp 圆角；选中 `primaryContainer`、未选中透明。
  - 两段等宽，整体最大宽度 184dp；标签完整显示。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：切换栏标签与“管理常用项”字高一致；可见外框约 44dp、胶囊约 32dp；两段点击区域各约 83×48dp；按压深色仅覆盖胶囊。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 对齐分段控件字号并压缩高度`。
- **提交**：本批提交为 `fix: 对齐分段控件字号并压缩高度`。

## 74. 触控热区收口与任务页滑动切换（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `937b7e6`；未提交。
- **触控热区**
  - 任务页 `SegmentPill`：点击层从 38dp 提升到 **48dp**；保留 38dp 胶囊视觉，按压深色仅绘制在胶囊内。
  - 工作流“管理常用项”：外层 48dp 点击层，内层保持 32dp 视觉高度。
- **任务页滑动切换**
  - 用 `HorizontalPager` 替换 `AnimatedContent`，支持左右滑动在队列/历史间切换。
  - 顶部切换栏点击通过 `pagerState.animateScrollToPage` 驱动；滑动后 `selectedSegment` 跟随 `currentPage`，顶栏操作同步切换。
  - 队列页“查看历史”入口也改为滚动到 History 页。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：任务页左右滑动可切换队列/历史，顶部选中态与内容同步；两段点击区约 180×48dp；返回队列正常。
- **复审**：审核会话 **APPROVED**；建议提交信息 `feat: 任务页支持左右滑动并补齐触控热区`。
- **提交**：本批提交为 `feat: 任务页支持左右滑动并补齐触控热区`。

## 75. 恢复分段控件按压扩散动画（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `be00bbf`；未提交。
- **问题**：为把按压深色限制在胶囊内，之前使用 `indication = null` + 静态 10% 深色叠加，导致按住时原来的 ripple 扩散动画消失。
- **改动**
  - 任务页 `SegmentPill` 与工作流 `SegmentedTabItem` 保留 48dp 点击层。
  - 外层点击层 `indication = null`，但共用 `MutableInteractionSource`；内层胶囊挂载 `Modifier.indication(interactionSource, ripple(color = onSurface))`。
  - ripple 被 `clip(shape)` 裁剪在 38dp/32dp 胶囊内，范围仍只覆盖胶囊，同时恢复按住扩散动画。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：按住任务页/工作流分段，深色只在胶囊内扩散，外框 padding 不变色。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 恢复分段控件胶囊内按压扩散动画`。
- **提交**：本批提交为 `fix: 恢复分段控件胶囊内按压扩散动画`。

## 76. AI 服务页服务商下拉与模型输入框定高（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `8c646c5`；未提交。
- **服务商预设**
  - 原横向滚动 Chip 改为 `ExposedDropdownMenuBox` + 只读 `OutlinedTextField` 下拉框。
  - 选中项显示预设名（`DeepSeek` / `硅基流动 SiliconFlow` / `OpenAI` / `本地 Ollama`），非预设状态显示“自定义”。
  - 下拉菜单保留 4 个预设，选择后仍走 `viewModel.applyPreset()`，自动填充 Base URL、文本/视觉模型并沿用原确认流程。
- **模型输入框**
  - 原因：`文本模型（翻译 / 润色）`、`视觉模型（选填，看图提词）` 在半宽输入框内会换行；聚焦后标签浮起并缩小为单行，输入框高度随之收缩。
  - 标签改为单行并在超长时省略；文案缩短为“文本模型”“视觉模型（选填）”，原用途说明移到下方 helper 行。
  - 两个输入框保持 56dp 等高，聚焦与输入过程中不再改变高度；`API Key` 文案同步缩短，避免单行标签被生硬截断。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：下拉可展开并显示 4 个预设；选择 DeepSeek 后 Base URL 与 `deepseek-chat` 自动填充；文本/视觉模型输入框均为 56dp，聚焦并输入后边界保持 `168px @3x`，两框始终等高。
- **复审**：审核会话 **APPROVED**；建议提交信息 `feat: AI 服务页服务商下拉与模型输入框定高`。
- **提交**：本批提交为 `feat: AI 服务页服务商下拉与模型输入框定高`。

## 77. 服务器/工作流对话框与 FAB 一致性（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `e1ba3e0`；未提交。
- **R4-16 FAB 配色**
  - 服务器页 `ExtendedFloatingActionButton` 显式使用 `primary/onPrimary`，与工作流页一致。
  - 工作流页 Snackbar 出现时隐藏 FAB 的逻辑保持不变。
- **R4-20 重命名弹窗**
  - 工作流重命名确认按钮从 `android.R.string.ok`（英文 `OK`）改为 `R.string.workflow_rename`（“重命名”）。
  - 取消按钮继续使用“取消”，保持最左。
- **R4-25 首次添加与安全提示**
  - `ServerFormCard` 移除 `canCancel` 条件，首次添加也显示“取消”；`Dialog` 外部点击/返回仍可关闭。
  - HTTP 安全提示只在服务器列表为空、首次添加时弹出；已有服务器后点击“添加服务器”直接进入表单，不再每次重复。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：服务器页与工作流页 FAB 均为 `primary` 深色；已有服务器时点“添加服务器”不再弹 HTTP 提示，表单直接出现且“取消”可见；工作流重命名弹窗按钮为“取消 / 重命名”。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 统一服务器与工作流 FAB 及弹窗行为`。
- **提交**：本批提交为 `fix: 统一服务器与工作流 FAB 及弹窗行为`。

## 78. 历史图片 key、大字体指标与开关语义（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `1bb1909`；未提交。
- **R4-13 历史图片 key**
  - `HistoryList.kt` 横向图片 `LazyRow` 从 `items(images.size)` 改为按稳定 key 渲染。
  - key 使用 `filename|subfolder|type|url#index`；仅在同一 entry 内图片完全重复时用 index 去重，避免重复 key 崩溃。
  - `CompactAlbumView` 与蒙版选图已有的重复 key 修复保持不变。
- **R4-32 开关与词条语义**
  - `SettingsSwitchRow` 整行改用 `Modifier.toggleable(role = Role.Switch)`，`Switch` 的 `onCheckedChange = null`；读屏和触控都只有整行一个开关目标。
  - `PromptPartChip` 的 `×` 点击区补 `contentDescription = “删除标签 <词条名>”`，内部 `×` 文本用 `clearAndSetSemantics` 避免重复朗读。
  - `HistorySubcomposeImage` 新增 `imageDescription`；时间线、相册、网格、详情和查看器均传入“历史图片：<文件名>”，占位图分支也挂载同一语义。
- **R4-34 大字体长文本（部分收口）**
  - `SystemMetric` 在 `fontScale >= 1.5` 时改为上下排布，值允许 2 行；1.0x 保持原左右布局。
  - GPU 卡名称在大字体下允许 2 行，VRAM 详情允许 3 行。
  - API37 2.0x 下 `PyTorch 2.9.1+cu128`、`NVIDIA GeForce RTX 5060 Laptop` 与 VRAM 详情均可完整阅读。
  - 服务器名称、URL、折叠态指标等仍为单行，2.0x 下仍会省略；R4-34 继续保持部分修复。
- **验证**
  - JVM：**167 suites / 926 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：外观页三行开关各只有一个 `clickable+checkable` 节点（整行 996px @3x，约 332dp），点击行可切换；历史缩略图暴露 `content-desc=“历史图片：ComfyUI高清修复_00113_.png”`；服务器展开卡 2.0x 下 PyTorch/GPU/VRAM 多行显示；字体缩放已恢复 1.0。
- **复审**：审核会话先 **CONDITIONAL**，补齐历史缩略图语义与 996px 单位后 **APPROVED**；建议提交信息 `fix: 收口历史图片 key、缩略图语义与大字体指标`。
- **提交**：本批提交为 `fix: 收口历史图片 key、缩略图语义与大字体指标`。

## 79. R4-26 协程异常、原子令牌与类型化存储错误（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `8aa9e8b`；未提交。
- **应用级 scope 异常处理**
  - `AppContainer.appScope`、`NekoPaintApplication.applicationScope`、`ServerConfigStore` 迁移 scope、`ComfyWebSocketManager` scope、`TaskManager` scope 全部补 `CoroutineExceptionHandler`，通过 `AppLog.w` 记录。
  - `operationScope` 原有处理器保持不变。
- **连接令牌原子化**
  - `ComfyWebSocketManager.connectionToken` / `socketToken` 从 `@Volatile Long` + `++` 改为 `AtomicLong`。
  - 递增统一 `incrementAndGet()`，读取/比较统一 `.get()`；`isCurrentConnection()`、listener 回调、`stop()` 全部同步修改。
- **WebSocket 参数收拢**
  - `NetworkConfig` 新增连接超时 5s、重连初始 1s、上限 30s、切片 500ms、抖动 500ms 常量。
  - `ComfyWebSocketManager` 移除对应魔法数字。
- **类型化存储错误**
  - 新增 `ServerConfigException` + `ServerConfigFailure`，覆盖保存失败、缓存身份冲突/不一致、地址变化、归档复活、替换/删除目标缺失、新 serverId 冲突等。
  - `ServerConfigStore` / `ServerConfigReplacementPlanner` 不再抛硬编码中文 `IllegalStateException`；`ServerViewModel` 按 `failure` 映射 `CacheIdentityUnknown` / `Unknown`，头像缓存冲突判断不再依赖 `error.message.contains("缓存身份")`。
  - `AiAssistantStore` 的 API Key 加密失败改为 `AiAssistantStorageException`（内部技术信息，UI 仍用本地化 `SETTINGS_AI_SAVE_FAILED`）。
- **静默 catch 收口**
  - `ComfyWebSocketManager` 三处、`TaskManager` 两处、`TaskRecordEventDispatcher`、`AiAssistantClient` 隐私配置检查、`ServerSensitiveHostProvider` 两处均记录 `AppLog.w`；`CancellationException` 仍重抛。
- **测试**
  - `ServerConfigReplacementTest` 增加类型化失败断言（EndpointChanged / NewServerIdExists / NewServerIdMustDiffer / ReplaceTargetMissing）。
  - `testOptions.unitTests.isReturnDefaultValues = true`，让本地 JVM 测试中的日志失败路径可运行。
- **验证**
  - JVM：**167 suites / 927 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：冷启动后服务器卡恢复“在线”（22 ms），WebSocket 重连与 UI 状态正常。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 收口 R4-26 协程异常与类型化存储错误`。
- **提交**：本批提交为 `fix: 收口 R4-26 协程异常与类型化存储错误`。

## 80. R4-34 服务器卡 2.0x 布局收口（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `55f8416`；未提交。
- **服务器卡头部**
  - `fontScale >= 1.5` 时服务器名称与 URL 允许 3 行，不再截成“我的 …”“http://12…”。
  - 1.0x 仍保持单行省略，视觉不变。
- **操作栏**
  - `CardActions` 由 `Row` 改为 `FlowRow`；“释放显存”与“删除”在大字体下换行，删除按钮不再被裁掉。
  - 1.0x 下 FlowRow 内 `Spacer(weight(1f))` 仍把“删除”推到最右。
- **折叠指标**
  - `CollapsedMetrics` 改为 `FlowRow`；`fontScale >= 1.5` 时 GPU 型号/显存百分比等指标允许 2 行并自动换行，不再三个指标挤在一行。
- **系统环境 / GPU 卡**
  - 延续上一批：`SystemMetric` 上下排布、GPU 名称 2 行、VRAM 详情 3 行。
- **验证**
  - JVM：**167 suites / 927 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37 2.0x：服务器名称“我的 ComfyUI”与完整 URL 三行显示；刷新/编辑/释放显存与删除分两行；GPU/VRAM/PyTorch 完整；1.0x 折叠与展开卡视觉不变。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 收口服务器卡 2.0x 大字体布局`。
- **提交**：本批提交为 `fix: 收口服务器卡 2.0x 大字体布局`。

## 81. R4-35 设计令牌收口（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `eb7d8ac`；未提交。
- **圆角**
  - `NekoRadius` 新增 `xxs = 4.dp`、`smPlus = 10.dp`、`mdPlus = 14.dp`；`NekoShape` 新增 `pill = RoundedCornerShape(50)`。
  - 全仓 **169 处**简单/命名圆角收敛到 `NekoRadius` / `NekoShape`，覆盖 35 个文件。
  - 2/3dp → `xxs(4)`、7→`sm(8)`、9→`smPlus(10)`、11→`md(12)`、22/26→`xl(24)` 为最近令牌微调；4/6/8/10/12/14/16/18/20/24/50% 保持原值。
- **字号**
  - `Type.kt` 新增 `NekoFontSize`（micro 10、caption 11、label 12、body 13、bodyLarge 14、title 16、titleLarge 17、headline 18、display 20）。
  - feature 代码中 **25 处** `fontSize = N.sp` 全部替换为 `NekoFontSize.*`；原始 sp 仅保留在主题定义 `Type.kt`。
- **色值**
  - `AvatarCropDialog` 的 `Color(0xFF121318)` 改为 `NekoBackgroundDark`；feature 代码不再有 `Color(0xFF...)` 字面量。
  - `design/tokens.json` 同步新增 radius `xxs/smPlus/mdPlus`、shape `pillPercent`、typography `compactFontSize`，`updatedAt` 改为 2026-11-22。
  - `NekoTertiaryDark` 与 `tokens.json` 的 `#B7C4E7` 已一致，无需改动。
- **验证**
  - 全局 grep：feature 代码 `RoundedCornerShape` 内 `N.dp` = 0、`fontSize = N.sp` = 0、`Color(0xFF...)` = 0；仅 `Tokens.kt` / `Type.kt` 保留原始数值。
  - JVM：**167 suites / 927 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37 1.0x：服务器、工作流、任务、设置四页截图核对，未发现布局/圆角回归。
- **复审**：审核会话 **APPROVED**；建议提交信息 `refactor: 收口 R4-35 设计令牌`。
- **提交**：本批提交为 `refactor: 收口 R4-35 设计令牌`。

## 82. R4-28 历史事件收敛与 WebSocket 主动重连（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `4090cba`；未提交。
- **HistoryViewModel 一次性事件收敛**
  - 新增 `HistoryEvent`：`Resubmit` / `Save` / `Share` / `Edit`。
  - `HistoryUiState` 的 `notice`、`saveNotice`、`shareNotice`、`editNotice` 移除，改为 `Channel<HistoryEvent>(BUFFERED)` + `events: Flow<HistoryEvent>`。
  - 每个事件只交付给一个收集者；`HistoryScreen` 处理 `Save` / `Edit` / `Share`，`HistoryDetailScreen` 处理 `Resubmit` / `Save` / `Share` / `Edit`，均用单个 `LaunchedEffect` 顺序处理 Snackbar / 页面跳转 / 分享 Intent，不再依赖 `consumeEvent()` 清空状态。
  - 删除从未赋值的 `exportNotice` / `refillNotice` 及对应 clear 方法。
- **网络切换主动重连**
  - 新增 `NetworkMonitor` / `AndroidNetworkMonitor`，用 `ConnectivityManager.registerDefaultNetworkCallback` 监听网络恢复。
  - Manifest 增加 `ACCESS_NETWORK_STATE`。
  - `ComfyWebSocketManager` 注入 `networkMonitor`；网络恢复时若当前 `Online`，debounce 500ms 后取消旧 socket 并重新启动连接。
- **半开连接检测**
  - `lastSeenAt` 在 `onOpen` 和每条文本消息时更新。
  - 连接建立后每 15s 检查一次；180s 无任何事件视为半开，主动 `ws.cancel()` 并进入重连。
  - 超时/检查间隔收拢到 `NetworkConfig.WebSocketLivenessTimeoutMs` / `WebSocketLivenessCheckMs`。
  - 新增纯函数 `isWebSocketStale()` 与 3 项 JVM 测试。
- **编排器测试清单**
  - `TaskRecordEventCoordinatorTest`：任务记录事件顺序 / flush。
  - `WorkflowSubmitResultConsumerTest`：提交结果与 `HistoryNotice` 映射。
  - `ChatSendExecutionRegistryTest` + `ChatActionExecutionRegistryTest`：聊天发送/动作执行门控。
  - `WebSocketLivenessTest`：本次新增的半开连接判定（3 项）。
- **验证**
  - JVM：**168 suites / 930 tests / 0 failures / 0 errors / 0 skipped**；其中新增 `WebSocketLivenessTest` 3 项。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：冷启动在线；历史页打开、图片查看器保存原图后返回历史页，Snackbar 正常显示“已保存到相册：… (3).png”；历史页图片“分享”正常拉起系统分享面板；Channel 事件按顺序送达，未触发崩溃或重复事件。
- **复审**：审核会话两轮 **CONDITIONAL** 后 **APPROVED**；建议提交信息 `fix: 收口 R4-28 历史事件与 WebSocket 重连`。
- **提交**：本批提交为 `fix: 收口 R4-28 历史事件与 WebSocket 重连`。

## 83. 队列实时采样预览（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `bdd5cbd`；未提交。
- **WebSocket 二进制预览**
  - `ComfyWebSocketManager` 从 `status/execution_start/executing/progress/progress_state/executed` 跟踪 `activePromptId`。
  - 解析 ComfyUI 二进制帧头：big-endian `uint32 eventType=1` + `uint32 imageType(1=JPEG, 2=PNG)` + 图片字节。
  - 预览帧 200ms 节流，经 `previews: SharedFlow<ComfyPreviewFrame>` 发出；带 endpoint/connectionToken/socketToken，避免切服后串图。
- **TaskManager / Queue**
  - 新增 `TaskPreview` 与 `TaskManager.preview: StateFlow<TaskPreview?>`；按 `activePromptId` 归属，缺失时回退到当前 running 队列项。
  - `execution_start`、`success`、`error`、`interrupted`、切服/隔离清理时清空预览。
  - `QueueUiState.preview` 传入 `RunningCard`；运行卡新增“实时预览”图片，使用 `BitmapFactory` 在 `Dispatchers.Default` 解码，最大高度 220dp，`ContentScale.Fit`。
- **测试 / 验证**
  - 新增 `ComfyPreviewParserTest` 5 项：JPEG/PNG、短帧、非预览事件、未知图片类型。
  - JVM：**169 suites / 935 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37 + 真实 ComfyUI 0.27.0（`--preview-method auto`）：以 App client_id 提交 1024×1024 / 200 步任务，队列运行卡显示“实时预览”并随采样更新；任务完成后预览随进度清理。
- **复审**：审核会话 **APPROVED**；建议提交信息 `feat: 增加队列实时采样预览`。
- **提交**：本批提交为 `feat: 增加队列实时采样预览`。

## 84. 提交通知、历史参数与实时预览开关（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `a468861`；未提交。
- **提交后通知重复（含快捷提交）**
  - 第一处根因：提交成功时 `WorkflowDetailOperationPolicy` 把 `saved` 置 true，页面用 `LaunchedEffect(state.saved)` 显示“已保存”；快速离开/返回时可能再次触发 Snackbar。改为一次性 `savedNotice`，仅显式保存成功置 true。
  - 第二处根因：工作流列表快捷提交的 `WorkflowActionNotice.QuickSubmitted` 在 `showSnackbar` 挂起后才 consume；用户此时切页会保留状态，返回后再次弹出“已提交「…」”。
  - 统一改为 **稳定 collector**：`LaunchedEffect(viewModel) + snapshotFlow { state.xxx }` 观察一次性状态，collector 内先清状态再 `showSnackbar`；清空状态不会取消当前 effect，也不会在返回页面时重放。覆盖 `WorkflowsScreen` action/error、`WorkflowDetailScreen` saved/preset/error/upload、`QueueScreen` actionError/localNotice。
  - 新增 `clearError()` 门面；提交成功测试断言 `savedNotice == false`。
- **历史页提示词/采样器**
  - 新增 `HistoryPromptMetadataParser`，支持 ComfyUI `/history` 的数组形式 `[number, promptId, promptObj, extra, outputs]` 和对象形式。
  - 识别标准 `text` / `prompt`，以及自定义节点的 `positive` / `negative` / `text_g` / `text_l` 输入；多段 positive 片段取最长主提示词。
  - `HistoryEntry` 新增 prompt/negativePrompt/seed/steps/cfg/sampler/scheduler/model/width/height，`QueueMapper` 从完整 prompt JSON 提取。
  - `HistoryMetadataExtractor.extract(task, entry)` 优先本地 TaskRecord，缺失时回退历史条目；历史列表、网格、详情、底部抽屉与操作面板统一使用。
  - 旧归档条目没有 prompt 字段时保持为空，不回填猜测数据。
- **实时预览开关**
  - `SettingsStore.showLivePreview` 默认 **true**；`SettingsViewModel` 与外观设置新增“实时采样预览”开关。
  - `QueueViewModel` 接入设置流；关闭后 `RunningCard` 不再渲染预览，WebSocket 解析与任务状态不受影响。
- **验证**
  - JVM：**170 suites / 938 tests / 0 failures / 0 errors / 0 skipped**；新增 `HistoryPromptMetadataParserTest` 3 项。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：`IL_Controlnet_V2.6N` 历史卡显示完整 positive prompt、`采样器 euler_ancestral / normal`、`24 步`、`1456x1128` 与模型名；快捷提交 Snackbar 显示一次，切到服务器页再返回不再重复；外观页“实时采样预览”默认开启并可切换。
- **复审**：审核会话 **APPROVED**；建议提交信息 `fix: 修复提交重复通知、历史参数与实时预览开关`。
- **提交**：本批提交为 `fix: 修复提交重复通知、历史参数与实时预览开关`。

## 85. 一次性通知生命周期与自定义提示词节点（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `a41e2a7`；未提交。
- **通知 effect 生命周期**
  - 上一轮“先清状态再 showSnackbar”仍以状态值为 `LaunchedEffect` key；清空会取消当前 effect，可能把重复通知修成通知不显示。
  - `WorkflowsScreen`、`WorkflowDetailScreen`、`QueueScreen` 的一次性通知改为 `LaunchedEffect(viewModel) + snapshotFlow { state.xxx }` 稳定 collector：
    - collector 内先清状态，再 `showSnackbar`；
    - 清空不会取消 collector，也不会在返回页面时重放。
  - 覆盖：工作流 action/error、详情 saved/preset/error/upload、队列 actionError/localNotice。
  - 动态文案改用 `LocalResources.current` / `message.asString(context)`，避免 `LocalContextGetResourceValueCall`。
- **自定义提示词节点**
  - `IL_Controlnet_V2.6N` 的 positive prompt 在 `WeiLinPromptUIWithoutLora.positive`，不在 `text`。
  - `HistoryPromptMetadataParser` 增加 `positive` / `negative` / `text_g` / `text_l` 输入识别；多段 positive 片段取最长主提示词。
  - 新增第 3 个 parser 测试，覆盖自定义 positive/negative 节点。
- **验证**
  - JVM：**170 suites / 938 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：快捷提交 `IL_Controlnet_V2.6N` 后 Snackbar 显示一次，立即切服务器页再返回不重复；历史卡显示完整 positive prompt、`euler_ancestral / normal`、24 步、1456x1128、模型名。
- **复审**：审核会话 **APPROVED**。
- **提交**：本批提交为 `fix: 修正一次性通知生命周期与自定义提示词解析`。


## 86. 中文文案与术语收口（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `978f69e`；未提交。
- **规模**：103 条 `strings.xml` + 用户可见硬编码文案。
- **语病 / 事实 / 范围**
  - 修正 `error_ai_old_config_invalid`「继续将清空旧 Key」；同步 `AiAssistantSettingsViewModel` 的旧 Key / API Key 确认文案。
  - `server_setup_hint` 补「的」；`server_vram_detail` 去掉「VRAM 显存」重复并改全角括号。
  - `settings_live_preview_desc` 明确 `--preview-method auto`，并拆行避免命令行参数被截断。
  - `history_clear_title` 改为「清空当前服务器的历史？」，与只清当前服务器的实际行为一致。
  - `workflow_quick_submitted` 改为「共 %2$d 个任务」；`queue_prompt_label` 改为 `Prompt ID：%1$s`。
  - `settings_auto_save_failed` 改为「自动保存结束」；`history_empty_desc` 补「中断」状态。
  - AI 测试连接确认改为「使用 AI 功能时…」，不再暗示测试连接会发送提示词/图片。
  - `chat_unconfigured_hint` 移除不存在的「画布」入口。
  - `workflow_mode_auto_detail` 改为「自动细节修复」，同步 `ChatContextBuilder`。
  - 另修正 `workflow_import_summary_duplicate`、`history_delete_*`、`history_clear_message_host`、`server_endpoint_change_message`、`prompt_lexicon_desc`、`ai_assistant_model_hint`、`chat_image_hint`、`chat_tools_*_desc`、`settings_about_privacy_desc` 等文案。
- **术语统一**
  - 用户配置的 ComfyUI 端点统一为「服务器」；`history_host_*`、`history_clear_*`、`settings_history_archive_value`、节点安装提示等不再混用「主机」。
  - 历史预览统一为「草稿预览图 / 草稿图」；最终图统一为「成图」；移除 `temp` / `output` 英文。
  - `本地任务` → `本机任务`；`只读归档` → `只读记录`；`已再次提交` → `已重新提交`；`本地任务记录` → `本机任务记录`。
  - `Prompt:` / `ID:` 等标签统一为 `Prompt ID：` / 中文全角冒号；括号、量词、斜杠按中文排版收口。
  - 队列与历史时长统一使用中文「分 / 秒」，移除英文 `m/s`。
- **开发者腔 / 自然度**
  - `chat_mode_switch_message`、`settings_neko_agent_note`、`chat_tools_agent_note` 改为「提交、中断、删除等操作」的用户语言。
  - `ai_assistant_local_only` 去掉「兜底」；`queue_realtime_unavailable` 改「定时刷新」；`queue_local_*` 改「原任务 ID」。
  - `workflow_preset_save_dialog_desc` 去掉「语义签名容错匹配」；`history_resubmit_*` 统一「重新提交」。
  - 空聊天标语修正「需要帮忙吗」「还在忙吗」「今天也辛苦啦」。
- **硬编码**
  - 同步 `AiSloganProvider`、`ai_slogans.xml`、`ChatContextBuilder`、`NodeInstallRepository`、`TaskRecordRepository` 中的用户可见文案；更新 `NodeInstallOutcomeTest`、`AiSloganProviderTest` 断言。
  - `QueueCards` 的 Prompt ID 最大宽度 100→128dp，避免新标签被截断；PendingCard 的 `ID:` 改为 `Prompt ID：`。
  - 队列时长删除英文 `m/s` 私有实现，复用 `HistoryFilters.durationText` 的中文时长资源。
  - `settings_live_preview_desc` 加 `tools:ignore="TypographyDashes"`，保留真实 CLI 参数。
- **验证**
  - JVM：**170 suites / 938 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：服务器显存「显存占用（…）」、历史「全部服务器 / 全部（9） / 草稿预览」、清空弹窗「清空当前服务器的历史？」、外观页草稿/实时预览、AI 披露、工作流卡片「34 个节点」「1 个蒙版槽」、队列「总进度：17 / 34 个节点」「15 / 24 步（63%）」「Prompt ID：6609bb59」、快捷提交 Snackbar「已提交「…」，共 1 个任务」。
- **复审**：审核会话 **APPROVED**；四项 CONDITIONAL 均已修正并复核。
- **提交**：本批提交为 `fix: 收口中文文案与术语`。
- **非阻塞**：`ChatViewModelFactory` / `ChatToolRegistry` 的 AI 系统提示词仍有“写操作”“确认卡片”“主机”等词，可能影响 AI 回复用词；后续单独调整提示词。


## 87. 任务页后台刷新静默化（2026-11-22）

- **范围**：`feat/ui-tasks-palette-motion`；基于 `219ca83`；未提交。
- **问题**：Queue 每 5s、History 每 10s、HistoryDetail 每 10s 自动调用 `TaskManager.refresh()`，共用 `_refreshing`，任务页顶栏/PullToRefresh/内联刷新指示反复出现，造成闪烁。
- **改动**
  - `TaskManager` 新增 `refreshSilently()`，内部 `refresh(silent)`；静默刷新周期不主动显示刷新指示。
  - 定时轮询、WebSocket 重连、任务事件、恢复连接、中断/删除后刷新、历史重提、设置开关和聊天动作触发的刷新改为静默。
  - 手动刷新按钮、下拉刷新、错误重试仍走 `refresh()`，保留刷新指示。
  - `refreshJob` / `refreshJobSilent` 统一由 `refreshLock` 保护，启动使用 `CoroutineStart.LAZY` 并在锁内登记，完成回调也在同一把锁内清理，避免并发调用启动双请求；切换服务器时的取消与复位同样走该锁。
  - 静默轮询期间手动刷新到来时，不新建并发任务，而是原子地把当前周期升级为手动并补 `_refreshing = true`；清理由 `invokeOnCompletion` 负责，异常、取消和提前返回都不会卡住指示。
  - `QueueViewModel` / `HistoryViewModel` 暴露 `refreshSilently()`；`QueueScreen`、`HistoryScreen`、`HistoryDetailScreen` 的自动轮询改用静默刷新。
  - 首次进入仍由 ViewModel init 的普通 `refresh()` 负责首屏加载，不会把“首次加载”误当成“后台刷新”。
- **验证**
  - JVM：**170 suites / 938 tests / 0 failures / 0 errors / 0 skipped**。
  - lint：**0 errors / 14 warnings / 3 hints**；`assembleDebug`、`git diff --check` 通过。
  - API37：队列空闲和运行中分别录制 12s，自动轮询期间进度/实时预览正常更新，无刷新 spinner 或闪烁；历史页自动轮询不再出现刷新指示。
- **复审**：**APPROVED**（审核会话三轮复核；两轮 CONDITIONAL 的手动刷新吞并、完成状态清理与并发窗口均已收口为 `refreshLock` 锁内单飞）。
- **提交**：尚未提交。
