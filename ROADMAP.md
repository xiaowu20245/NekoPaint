# ROADMAP.md

> 开发阶段、验收标准与进度
>
> - 版本：v0.2（草案）
> - 更新：2026-11-19
> - 状态：待项目负责人确认
> - 关联文档：`REQUIREMENTS.md`、`COMFYUI_API.md`、`DECISIONS.md`

---

## 0. 规划原则

1. **先验证，再实现。** 每个阶段开始前，先用真实 ComfyUI 确认相关接口。
2. **每个阶段可独立运行。** 不把多个未完成能力绑在一个大版本里。
3. **验收标准可观察。** 不写“体验良好”这类无法判断的句子。
4. **不设虚假日期。** 以阶段门禁和验收清单推进；完成一个再开下一个。
5. **范围变更走决策流程。** 先改 `REQUIREMENTS.md` 与 `DECISIONS.md`，再动代码。

---

## 1. 阶段总览

| 阶段 | 主题 | 核心产出 | 状态 |
| --- | --- | --- | --- |
| 规划 | 文档与决策 | 7 份文档、已确认范围与默认值 | 已完成（核心范围已确认） |
| V0.0 | 技术验证 + 脚手架 | 可构建的空 App、真实接口样本、工程规范 | 已完成 |
| V0.1 | 连接与状态 | 配置服务器、测试连接、GPU/显存面板 | 已完成 |
| V0.2 | 工作流控制 | 导入 API 工作流、参数编辑、提交生成 | 已完成 |
| V0.3 | 任务管理 | WebSocket 进度、队列、中断、历史 | 已完成 |
| V0.4 | 图片管理 | 结果网格、大图预览、保存、分享 | 已完成（真实飞行模式回归列入发布前清单） |
| V0.5 | 进阶能力 | 多服务器、模型列表、蒙版重绘、体验优化 | 已完成 |
| V1.0 | 稳定与发布 | 测试补齐、性能、无障碍、签名、文档 | 进行中（R4 P0/P1 已关闭，剩 P2/P3 与真实服务器回归） |

> 阶段顺序可按反馈调整，但 V0.0 的接口验证不能跳过。

---

## 2. 规划阶段（已完成）

### 产出

- [x] `AGENTS.md`：Agent 协作与工程约束
- [x] `PRODUCT.md`：产品定位、边界、成功标准
- [x] `REQUIREMENTS.md`：功能需求、非功能需求、验收场景
- [x] `ARCHITECTURE.md`：技术选型、分层、目录、数据流
- [x] `COMFYUI_API.md`：接口草案、事件、工作流格式、验证清单
- [x] `ROADMAP.md`：阶段与验收
- [x] `DECISIONS.md`：决策记录与待确认项

### 退出条件

- [x] 用户确认核心范围（Android-only、API 格式、手动导入、单图蒙版、只读模型）
- [x] 用户确认 5 项默认值（包名、后台、多服务器、历史清理、minSdk）
- [ ] 用户审核其余 7 份文档
- [ ] 确认 `DECISIONS.md` 中剩余“提议”条目
- [x] 明确同意创建 Android 工程（V0.0 起点）

---

## 3. V0.0 技术验证与脚手架

> 目标：在写业务代码前，把“能不能做”变成“已经验证”。

### 3.1 接口验证（Spike）

- [x] 在本机启动 ComfyUI，确认局域网可访问（`0.0.0.0:8188`）
- [x] 确认 ComfyUI 版本与硬件（0.27.0 / RTX 5060 Laptop / 7.96 GiB 显存）
- [x] 验证 `/system_stats`、`/queue`、`/history`、`/api/jobs`、`/models`、`/object_info`
- [x] 提交真实任务，验证 `/prompt`、WebSocket 全流程、`/history`、`/view`
- [x] 验证 `client_id` 路由行为（同 clientId 收到全部事件）
- [x] 验证客户端指定 `prompt_id` 可被复用
- [x] 记录 0.27.0 新增的 `progress_state` 事件
- [ ] 完成 `COMFYUI_API.md` 第 16 节清单（失败/中断/上传/重连待测）
- [x] 保存基础脱敏 fixtures：
  - `system_stats.json`
  - `queue_idle.json`
  - `history_success.json`
  - `prompt_success.json`
  - `ws_events_success.jsonl`
  - `workflow_api_t2i.json`
- [ ] 补充 `queue_busy.json` / `history_error.json` / `prompt_error.json` / `ws_events_error.jsonl`
- [ ] 验证 API 格式与 UI 格式导出差异
- [ ] 验证 `/interrupt`、`/upload`、断线重连
- [x] 回写 `COMFYUI_API.md` 的本机版本与已验证端点

### 3.1.1 已确认环境

| 项目 | 值 |
| --- | --- |
| ComfyUI | `0.27.0` |
| 前端 | `1.45.20` |
| Python | `3.13.11` |
| PyTorch | `2.9.1+cu128` |
| GPU | `NVIDIA GeForce RTX 5060 Laptop GPU` |
| 显存 | 约 `7.96 GiB` |
| 系统内存 | 约 `15.36 GiB` |
| 启动参数 | `--listen --auto-launch --preview-method auto --cuda-malloc` |
| 监听 | `0.0.0.0:8188` |
| 工作流目录 | `ComfyUI/user/default/workflows/`（App 不直接读取） |

### 3.2 工程脚手架

> 用户已同意创建；2026-11-04 完成。

- [x] 创建 Android 工程（Kotlin + Compose，单模块 `:app`）
- [x] 配置 `minSdk 26`、`targetSdk 37`、JDK 17
- [x] 配置 Version Catalog
- [x] 建立包结构与空页面（四个主板块：服务器、工作流、队列、设置；生成/历史为子页）
- [x] 配置 Material 3 主题（浅色/深色/动态色）
- [x] 配置导航（单 Activity）
- [x] 配置 `AppContainer`（手动依赖注入）
- [x] 配置 `.gitignore`、`local.properties` 忽略、签名占位
- [x] 配置 `network_security_config.xml`（允许局域网明文 HTTP）
- [x] 建立 `core/network` 的 OkHttp/Retrofit 骨架与超时常量
- [x] 建立统一日志封装（Debug only）
- [x] 建立 `README.md`（如何构建、如何连接 ComfyUI）

### 3.3 验收标准

- [x] `:app:assembleDebug` 成功
- [x] 模拟器启动 App，能在页面间导航，无崩溃
- [x] 浅色/深色主题切换正常
- [x] 单元测试任务通过（5 个测试）
- [x] Lint 无 error（保留提示：Gradle 版本、明文 HTTP、原图图标形状）
- [x] 接口 fixtures 已入库（脱敏）
- [x] `ROADMAP.md` 进度已更新
- [x] 主要接口已验证：system_stats、prompt、queue、history、view、ws

### 3.4 风险门禁

若以下任一未通过，不进入 V0.1：

- 手机无法访问 ComfyUI（网络/防火墙问题未解决）
- 无法稳定获取 `/system_stats`
- WebSocket 无法连接或无法收到事件（需先解决 clientId 问题）

---

## 4. V0.1 连接与状态

> 目标：用户能配置服务器、确认在线、看到 GPU 与显存。

### 4.1 任务

- [x] 服务器配置表单（名称、host、port、scheme）
- [x] 输入校验与规范化
- [x] DataStore 持久化当前服务器
- [x] `GET /system_stats` 连接测试
- [x] 错误分类与中文提示（不可达/超时/HTTP/非 ComfyUI）
- [x] 状态面板：在线状态、延迟、版本、OS
- [x] GPU 卡片：名称、显存总量/可用/已用/百分比
- [x] 内存卡片（有则显示）
- [x] 5 秒自动刷新（页面可见时）+ 手动刷新
- [x] 离线/过期状态
- [x] 安全提示（HTTP、无认证）
- [ ] 设置页：主题模式、关于入口
- [ ] 首次启动引导（可选）

### 4.2 验收标准

- [x] 输入正确 IP/端口，5 秒内显示在线与 GPU 信息
- [x] 服务关闭时显示可行动的离线提示
- [ ] 端口错误、IP 错误、防火墙拦截三种场景提示可区分（已测端口错误，其余待测）
- [x] 杀进程重开，配置仍在并自动检测
- [x] 页面不可见时停止刷新（`repeatOnLifecycle`）
- [x] 深色模式、动态色正常
- [x] 无硬编码地址/密钥
- [x] 单元测试覆盖地址规范化、错误映射、DTO 映射（11 个测试）
- [x] `ROADMAP.md` 更新

### 4.3 演示脚本

1. 首次打开，输入 `192.168.x.x:8188`。
2. 测试连接成功，展示 GPU 名称与显存。
3. 关闭 ComfyUI，下拉刷新，显示“无法连接 + 检查服务/防火墙”。
4. 重新启动 ComfyUI，刷新恢复。

---

## 5. V0.2 工作流控制

> 目标：导入 API 工作流，改常用参数，成功提交任务。

### 5.1 任务

- [x] SAF 导入 JSON（10 MB 限制、错误处理）
- [x] 格式识别（API / UI / 未知）
- [x] UI 格式拒绝并给出导出指引
- [x] 模板 JSON 存文件 + profile 元数据（Room 延后）
- [x] 模板列表（空状态；重命名/删除/复制已完成）
- [x] 模板详情（摘要、可达节点、缺失节点、参数列表）
- [x] 参数自动识别（直接 + 上游）
- [x] 简单模式 / 高级模式
- [x] 参数表单（文本/数字/枚举/布尔）
- [x] 参数校验与错误定位
- [x] 简单模式编辑按钮、完成后再应用勾选
- [x] 简单模式 / 高级模式支持左右滑动切换
- [x] 滚动时“提交生成”进入顶栏
- [x] 数字常用量（宽高/步数/CFG/重绘/批次/放大）
- [x] 绑定与参数选择持久化
- [x] 提交任务：深拷贝、应用参数、注入 client_id
- [x] 解析 400 `node_errors` 并展示
- [x] 提交成功落库（TaskRecord）
- [x] 防止重复提交（提交中禁用）
- [x] `object_info` 检查缺失节点
- [x] 单元测试：解析、可达节点、上游绑定、格式识别、JSON 应用

### 5.2 验收标准

- [x] 导入 ANIMA API JSON：31 节点 / 25 可达 / 13 个默认简单参数
- [x] 简单模式只显示高置信度参数
- [x] 高级模式显示全部可达节点的标量输入
- [x] 上游绑定：宽高解析到 `INTConstant`，提示词解析到上游文本节点
- [x] 多段采样按依赖顺序标记为“采样 1 / 采样 2”
- [x] UI 格式提示“需要 API 格式”，不产生模板
- [x] 重启 App 后模板与参数选择仍在
- [x] 缺失节点检查（服务器连接时）
- [x] 修改提示词/尺寸后提交成功（使用 `words.txt` 提示词，768×768）
- [ ] 使用不存在的模型提交，App 定位到 `ckpt_name`（待补测）
- [x] 提交成功创建 TaskRecord；提交中禁用按钮
- [x] `ROADMAP.md` 更新

### 5.3 演示脚本

1. 从电脑导出 API JSON，发送到手机。
2. 导入，查看识别出的参数。
3. 改提示词和尺寸，提交。
4. 在电脑 ComfyUI 看到任务并生成。
5. 故意填错模型名，展示定位错误。

---

## 6. V0.3 任务管理

> 目标：实时看到进度、队列、历史，能中断任务。

### 6.1 任务

- [x] `ComfyWebSocketManager`：连接、心跳、指数退避重连、事件解析
- [x] 统一 `client_id`（`ClientIdStore`，提交与 WS 一致）
- [x] 事件模型：`status` / `execution_*` / `progress` / `progress_state` / `executed`
- [x] 队列页实时进度：当前节点、节点进度、本机标识
- [x] 断线时进度卡提示“连接已断开，正在重连，进度暂不更新”，旧进度降低透明度
- [x] 队列页：运行中/等待中、序号、来源、空状态
- [x] 中断当前任务（带 prompt_id、二次确认、他人任务文案）
- [x] 删除等待任务（二次确认）
- [x] 历史列表（状态、时间、耗时、prompt_id 短码、图片数量）
- [x] 历史详情（输出图片文件名、错误、参数快照、再次生成）
- [x] 本地任务记录状态收敛与重启恢复（文件 `TaskStore`，非 Room）
- [x] 历史元数据本地缓存（`filesDir/history/history.json`），重启/离线可查看上次结果
- [x] WS 不可用时降级轮询（2 秒；连接正常时 5 秒校准）
- [x] 断线重连后刷新队列/历史（已手工验证：断网启动 → 恢复端口转发后自动重连）
- [x] 二进制帧安全忽略（不崩溃）
- [x] 单元测试：事件解析、队列/历史映射、中断/失败状态判定
- [ ] 历史缩略图（V0.4 图片预览一起做）
- [x] 历史分页/增量加载（默认 100 条，每次追加 50 条）
- [x] 删除服务器单条历史（二次确认，详情页自动返回）
- [x] 历史长按多选、底部选择栏、全选/取消/批量删除
- [x] 清空服务器历史入口与二次确认（未在本机实际清空）
- [ ] MockWebServer WebSocket 测试
- [ ] 重连退避与断网恢复的自动化测试

### 6.2 验收标准

- [x] 提交任务后进入“排队中/运行中”（队列刷新或 `execution_start`）
- [x] 进度与电脑端一致（观察到 `11/14`、`8/13` 等节点进度更新）
- [x] 任务完成、中断状态正确区分（真实中断记录显示“已中断”）
- [x] 失败任务状态（真实 `execution_error`：损坏图片触发，历史显示失败/节点 1/原因）
- [x] 中断后任务状态收敛，队列继续
- [x] 断网启动后恢复连接，状态自动恢复（用移除/恢复 `adb reverse` 模拟）
- [x] 离线期间完成的任务，恢复后进入历史（真实任务，单条记录，无重复）
- [x] 飞行模式 10 秒再恢复（2026-11-08 真实飞行模式验证：显示重连中/轮询降级，恢复后自动重连）
- [x] 100 条历史滚动（100 条测试数据：625 帧，6.88% janky，PSS 116 MB，无 OOM）
- [x] 未知事件/二进制帧不会导致崩溃（单元测试）
- [x] `ROADMAP.md` 更新

### 6.3 演示脚本

1. 提交 2 个任务，查看队列顺序。
2. 观察第一个任务的节点进度。
3. 中断第一个，确认状态与队列变化。
4. 关闭 Wi-Fi 10 秒，再恢复，检查状态。
5. 打开历史，查看成功与失败记录。

---

## 7. V0.4 图片管理

> 目标：把生成结果方便地看、存、分享。

### 7.1 任务

- [x] 引入 Coil 3.6.3（复用应用 OkHttpClient）
- [x] 历史卡片缩略图（最多 3 张，懒加载）
- [x] 历史详情图片网格（2 列、文件名、加载/失败占位）
- [x] 大图预览（双指缩放、双击放大/还原、平移、左右切换）
- [x] 预览页显示文件名、页码、缩放比例
- [x] 失败占位与重试（大图预览可重试；网格显示失败图标）
- [x] 图片 URL 构造与转义（中文、空格、`#`、`?`、IPv6）
- [x] 单元测试：`/view` URL 构造（4 项）
- [x] 保存到相册（MediaStore `Pictures/NekoPaint`，Android 10+ 无权限）
- [x] 同名文件自动加序号，不覆盖旧图
- [x] 保存成功 Snackbar + “查看”打开系统相册
- [x] Android 8/9 写入权限：API 28 模拟器验证拒绝/允许、Snackbar、设置入口、保存与同名序号
- [x] 保存命名与 MIME 单元测试（4 项）
- [x] 分享（FileProvider + ACTION_SEND + ClipData 授权）
- [x] 分享临时文件写入 `cacheDir/share`，每次分享前清理
- [x] 图片缓存上限：内存 25%、磁盘 500 MB
- [x] 设置页缓存统计与清理（不删除相册图片）
- [x] 历史预览图过滤：默认只显示最终 `output`，设置页可全局开启 `temp` 预览，历史顶部可快捷切换
- [x] 缓存大小格式化与单元测试
- [ ] 独立结果页/按任务分组的完整网格
- [ ] 图片尺寸/文件信息
- [ ] 可选：PNG 元数据读取
- [ ] 缓存命中率/键的进一步测试

### 7.2 验收标准

- [x] 4K 图片网格/预览无 OOM（3840×2160，PSS 135–146 MB，缩放正常）
- [x] 双指缩放/双击缩放可用，返回后详情网格位置保持
- [x] 保存后系统相册可见，重复保存不覆盖（已验证自动生成 `(1)`）
- [x] 系统分享面板可打开，FileProvider URI 授权正常（用户已验证分享）
- [x] 清理缓存不删除相册图片（验证：缓存 7.6 MiB → 0 B，相册 3 张保留）
- [x] 404 图片显示失败占位，大图预览可重试（修复重试缓存与居中问题）
- [x] `ROADMAP.md` 更新

---

## 8. V0.5 进阶能力

> 目标：按真实使用反馈补齐高频需求。除已确认的“单图蒙版重绘”外，其余项目仍需逐项确认，不默认全做。

### 8.1 候选任务（按优先级）

- [x] 多服务器配置与快速切换
- [x] 服务器折叠卡片、单卡展开、添加/编辑/删除/设为当前
- [x] 任务、历史、模型缓存按服务器隔离（`files/servers/<serverId>/`）
- [x] 旧单服务器配置与旧缓存自动迁移
- [x] 工作流兼容性分析与输入槽识别（文生图/图生图/蒙版重绘/自动部位重绘）
- [x] 检测 D站外部提示词接入生成链路（如 `DanbooruGallery → PreviewAny → opt_text`）
- [x] 高级模式搜索（参数/节点/模型）与分组类型筛选
- [x] 兼容性报告：检查必需输入、孤立 LoadImage、UI 占位值、缺失节点
- [x] 图片/蒙版文件上传到 `/upload/image` 并写回 `LoadImage.image` / `LoadImageMask.image`
- [x] 上传使用流式请求，限制 50 MB，文件名自动加时间戳避免覆盖
- [x] 单图蒙版画布：画笔、橡皮、撤销、清空、半透明预览
- [x] 蒙版导出为黑底白图 PNG（最长边 4096），上传后自动写回蒙版槽
- [x] 真实 inpaint 工作流验收：原图 + 画布蒙版 + 提示词/重绘幅度完整链路成功
- [x] 验证生成结果只改变蒙版区域（1000×1000：蒙版内平均色差 174.9，蒙版外 5.7）
- [x] 旧模板首次打开时自动补做兼容性分析（只更新界面，不回写参数）
- [x] 模型只读列表与参数下拉（checkpoint/UNet/CLIP/VAE/LoRA/ControlNet 等）
- [x] 模型目录缓存 `filesDir/models/catalog.json`
- [x] `/models/{folder}` 兼容裸数组与 `{value,Count}` 两种响应
- [x] 模型列表失败/404 时降级为文本输入
- [x] 单图蒙版重绘（图片/蒙版上传、画布、真实 inpaint 验收均完成）
- [ ] 评估 UI 工作流只读展示 + 旁路/分组开关（D-035，提案，暂不实施）
- [ ] 实时预览帧（二进制帧解析）
- [ ] 前台服务/通知（后台进度）
- [ ] HTTPS/自签名证书
- [ ] UI 格式工作流转换（评估后决定）
- [x] 模板重命名/复制/删除（复制自动追加“副本”序号，删除二次确认）
- [x] 模板原始 JSON 只读查看与复制
- [x] 主题切换（跟随系统/浅色/深色，持久化）
- [x] 脱敏诊断信息导出（分享文本，不含提示词、图片、服务器 IP、文件名）
- [ ] 模板导入导出/分享
- [ ] 批量生成/批量保存
- [ ] 英文界面

### 8.1.1 视觉与交互打磨（建议功能稳定后统一做）

- [x] 页面转场改为水平滑动，避免文字重叠
- [ ] 刷新/数据更新过渡：骨架屏、Crossfade、数字动画
- [ ] 图标体系：GPU、内存、队列状态、空状态插画
- [ ] 触觉反馈与按钮按压反馈
- [ ] 空状态/错误状态统一样式
- [ ] 减少动画/无障碍设置

> 这些改动会随着页面结构变化返工，建议 V0.4 之后统一处理。

### 8.2 验收标准

每个子功能单独定义，遵循 `REQUIREMENTS.md` 对应条目。共同要求：

- [ ] 不破坏 V0.1–V0.4 已有路径
- [ ] 新增能力有降级方案
- [ ] 有对应测试或手工验收记录
- [ ] 文档与决策同步

### 8.3 明确暂缓

- 完整图层绘画与笔刷引擎（P3）
- 公网访问/内网穿透
- Windows 中转服务
- 模型下载/删除
- 自动发现局域网设备

---

## 9. V1.0 稳定与发布

### 9.1 任务

- [ ] 核心路径单元测试覆盖率达标（解析/仓库/状态机优先）
- [ ] Compose UI 测试覆盖关键表单与空/错状态
- [ ] 性能：冷启动、列表、图片内存
- [ ] 无障碍：内容描述、对比度、触控目标
- [ ] 崩溃与错误日志脱敏检查
- [ ] Release 构建、R8、签名
- [ ] 隐私说明与开源许可
- [ ] 安装/升级/卸载验证
- [ ] README、用户手册、FAQ
- [x] 宣传视频（`promo/`，代码生成）已完成；v2 去噪叙事版已完成；v3 漫画画报版已完成；v4 电影运镜版已完成；v5 大字几何版已完成；v6 BGM踩点波普版已完成；v7 多风格BGM混剪版已完成
- [ ] 版本号与更新日志

### 9.2 验收标准

- [ ] 30 分钟连续使用无崩溃
- [ ] 3 次生成 + 1 次断网恢复 + 1 次中断全部通过
- [ ] Release 包可安装、可升级
- [ ] 无硬编码敏感信息（用扫描确认）
- [ ] 文档与实现一致
- [ ] 用户验收通过

---

## 10. 风险登记

| # | 风险 | 可能性 | 影响 | 应对 |
| --- | --- | --- | --- | --- |
| R1 | ComfyUI API 随版本变化 | 高 | 高 | 能力探测、容错解析、fixtures、真机验证 |
| R2 | 用户导出的是 UI 格式而非 API 格式 | 高 | 中 | 明确提示导出步骤；后续评估转换器 |
| R3 | `client_id` 不一致导致收不到进度 | 中 | 高 | 提交与 WS 共用同一 UUID；V0.0 验证 |
| R4 | 无法列出电脑本地工作流 | 高 | 中 | V1 只支持手动导入；文件浏览另立项 |
| R5 | 局域网不可达/防火墙 | 中 | 高 | 连接诊断提示；文档给排查步骤 |
| R6 | 明文 HTTP 与无认证 | 高 | 中 | 仅可信局域网；风险提示；未来 HTTPS |
| R7 | 锁屏/后台断连 | 高 | 中 | 回前台恢复；V0.5 评估前台服务 |
| R8 | 大图 OOM | 中 | 高 | 采样解码、缓存上限、测试 4K |
| R9 | 自定义节点导致工作流不兼容 | 高 | 中 | 缺失节点提示；不假设节点结构 |
| R10 | 过度设计导致进度慢 | 中 | 中 | 单模块、手动 DI、阶段门禁 |
| R11 | 范围蔓延（画布/模型管理） | 高 | 高 | 明确 P2/P3；先确认真实需求 |
| R12 | 只在模拟器验证，真机网络不同 | 中 | 中 | 每个阶段至少一次真机验证 |
| R13 | 历史/队列响应含隐私数据 | 中 | 中 | 不记录日志；只展示必要字段 |
| R14 | 老版本 ComfyUI 缺少端点 | 中 | 中 | 404 降级；不阻塞核心流程 |

---

## 11. 进度日志

| 日期 | 阶段 | 内容 | 状态 | 备注 |
| --- | --- | --- | --- | --- |
| 2026-11-03 | 规划 | 创建 7 份项目文档 | 已完成 | 待用户审核 |
| 2026-11-03 | 规划 | 整理 ComfyUI 路由/事件草案 | 已完成 | 已按 0.27.0 源码与实测修正 |
| 2026-11-03 | 规划 | 用户确认核心范围与 5 项默认值 | 已完成 | Android-only、API 格式、手动导入、单图蒙版、只读模型 |
| 2026-11-03 | V0.0 | 打通局域网访问（`--listen` + 防火墙） | 已完成 | `0.0.0.0:8188` 可访问 |
| 2026-11-03 | V0.0 | 核对 HTTP 端点 | 已完成 | `/system_stats`、`/queue`、`/history`、`/api/jobs`、`/models`、`/object_info` |
| 2026-11-03 | V0.0 | 核对 WebSocket 首条 status | 已完成 | `sid` 回显 `clientId`，`queue_remaining=0` |
| 2026-11-04 | V0.0 | 提交真实测试任务（64×64 / 1 step） | 已完成 | `prompt_id` 复用；事件、历史、图片全通 |
| 2026-11-04 | V0.0 | 记录 0.27.0 `progress_state` 事件 | 已完成 | 已写入接口与架构文档 |
| 2026-11-04 | V0.0 | 创建 Android 工程并构建 | 已完成 | AGP 9.3.1 / Kotlin 2.4.21 / Gradle 9.7.0 |
| 2026-11-04 | V0.0 | 模拟器验证导航与主题 | 已完成 | 页面切换、设置页、深色模式正常 |
| 2026-11-04 | V0.0 | 单元测试与 Lint | 已完成 | 5 个测试通过；Lint 无 error |
| 2026-11-04 | V0.0 | 脱敏 fixtures 入库 | 已完成 | system_stats / ws / history / workflow |
| 2026-11-04 | V0.0 | 替换应用图标 | 已完成 | 使用 Neko 头像，自适应图标 + 各密度 PNG |
| 2026-11-04 | V0.0 | 调整主导航 | 已完成 | 底部四板块：服务器、工作流、队列、设置 |
| 2026-11-04 | V0.0 | 分析 ANIMA API 工作流 | 已完成 | 31 节点；确认上游绑定与只读节点策略 |
| 2026-11-04 | V0.0 | 分析 IL_Controlnet UI 工作流 | 已完成 | 197 节点 / 48 类型 / 41 旁路；需 API 导出 |
| 2026-11-04 | V0.1 | 服务器配置与状态页 | 已完成 | 表单、DataStore、连接测试、GPU/显存/系统信息 |
| 2026-11-04 | V0.1 | 真实连接验证 | 已完成 | 在线 0.27.0、GPU/显存显示、错误提示、重启恢复 |
| 2026-11-04 | V0.1 | 页面转场优化 | 已完成 | 水平滑动 + 淡入，解决文字重叠 |
| 2026-11-04 | V0.2a | 工作流导入与解析 | 已完成 | API 格式、可达节点、缺失节点检查 |
| 2026-11-04 | V0.2a | 参数识别与绑定 | 已完成 | 直接 + 上游绑定，ANIMA 识别 13 个默认参数 |
| 2026-11-04 | V0.2a | 简单/高级模式 | 已完成 | 高级模式显示全部可达节点输入 |
| 2026-11-04 | V0.2a | 模板文件持久化 | 已完成 | API JSON + profile.json |
| 2026-11-04 | V0.2b | 参数表单与校验 | 已完成 | 文本/整数/小数/枚举/布尔 |
| 2026-11-04 | V0.2b | 提交 `/prompt` | 已完成 | 深拷贝 JSON、client_id、prompt_id |
| 2026-11-04 | V0.2b | 真实生成验证 | 已完成 | words.txt 提示词，768×768，任务成功 |
| 2026-11-04 | V0.2b | TaskRecord 落库 | 已完成 | files/tasks/<promptId>.json |
| 2026-11-04 | V0.2b | 交互优化 | 已完成 | 顶栏提交、简单模式编辑、数字常用量 |
| 2026-11-04 | V0.3 | WebSocket 与稳定 client_id | 已完成 | 同一 ID 用于提交与 WS；事件解析拆出可测试 |
| 2026-11-04 | V0.3 | 队列页与实时进度 | 已完成 | 运行中/等待中、本机标识、序号、节点进度 |
| 2026-11-04 | V0.3 | 中断与删除 | 已完成 | 真实中断后历史显示“已中断”；删除等待任务成功 |
| 2026-11-04 | V0.3 | 历史列表/详情 | 已完成 | 状态、耗时、图片数、错误、参数快照、再次生成 |
| 2026-11-04 | V0.3 | 断线恢复 | 已完成 | 修复超时被误判为取消；断网启动后恢复端口转发可自动重连 |
| 2026-11-04 | V0.3 | 单元测试 | 已完成 | 事件解析 3 项、队列/历史映射 6 项 |
| 2026-11-04 | V0.4a | 接入 Coil 3.6.3 | 已完成 | 复用应用 OkHttpClient，缩略图与预览共用加载器 |
| 2026-11-04 | V0.4a | 历史缩略图与详情网格 | 已完成 | 中文文件名 URL 编码正确，图片请求返回 200 |
| 2026-11-04 | V0.4a | 大图预览 | 已完成 | 双击缩放 250%、放大后禁用翻页、还原后可左右切换 |
| 2026-11-04 | V0.4a | 图片 URL 单元测试 | 已完成 | 4 项：普通/转义/IPv6/非法地址 |
| 2026-11-04 | V0.4b | 保存到相册 | 已完成 | MediaStore Pictures/NekoPaint；保存成功可“查看” |
| 2026-11-04 | V0.4b | 同名处理 | 已完成 | 第二次保存自动生成 ` (1).png`，不覆盖 |
| 2026-11-04 | V0.4b | 保存命名测试 | 已完成 | 4 项：原名/序号/路径剥离/MIME |
| 2026-11-04 | V0.4c | FileProvider 分享 | 已完成 | ACTION_SEND + ClipData + 外层 Chooser 授权；分享面板可打开 |
| 2026-11-04 | V0.4c | 缓存上限与清理 | 已完成 | 内存 25% / 磁盘 500 MB；设置页显示并清理 |
| 2026-11-04 | V0.4c | 缓存隔离验证 | 已完成 | 清理后相册图片保留，分享临时文件被清理 |
| 2026-11-05 | 验收 | 4K 图片测试 | 已完成 | 3840×2160；PSS 135–146 MB；无 OOM |
| 2026-11-05 | 验收 | 404 图片测试 | 已完成 | 临时改名输出文件；占位/重试正常；修复重试缓存与居中 |
| 2026-11-05 | 验收 | 100 条历史 | 已完成 | 625 帧 / 6.88% janky / PSS 116 MB；测试记录已清理 |
| 2026-11-05 | 验收 | 失败任务 | 已完成 | 损坏图片触发真实 `execution_error`；失败/节点/原因正确 |
| 2026-11-05 | 验收 | 离线完成任务 | 已完成 | 断网期间 6 秒任务完成，恢复后历史出现且不重复 |
| 2026-11-05 | 交互 | 断线进度提示 | 已完成 | 运行卡显示“连接已断开，正在重连，进度暂不更新” |
| 2026-11-06 | 修复 | 历史重启丢失 | 已完成 | 新增 `HistoryStore`，启动先读缓存，联网成功后覆盖 |
| 2026-11-06 | V0.5a | 模型列表与参数下拉 | 已完成 | `/models/{folder}` + 缓存；UNet 下拉实测可选 4 个模型 |
| 2026-11-06 | V0.5a | 模型列表兼容性 | 已完成 | 同时支持裸数组和 `{value,Count}` 响应 |
| 2026-11-06 | V0.5b | 多服务器卡片 | 已完成 | 折叠摘要、单卡展开、添加/编辑/删除/设为当前 |
| 2026-11-06 | V0.5b | 服务器数据隔离 | 已完成 | 旧配置迁移到 `default`；任务/历史/模型缓存按服务器分目录 |
| 2026-11-06 | V0.5c | 工作流兼容性分析 | 已完成 | 识别运行类型、图片/蒙版槽、缺失必需输入、UI 占位值 |
| 2026-11-06 | V0.5c | 兼容性 UI | 已完成 | 工作流详情显示类型、外部输入、问题列表 |
| 2026-11-06 | V0.5c | D站提示词检测 | 已完成 | 识别 `405 → 96.opt_text` 路径并在详情页报错 |
| 2026-11-06 | V0.5c | 高级模式搜索/筛选 | 已完成 | 搜索参数/节点/模型；按提示词/图像/采样/模型/高级/其他筛选 |
| 2026-11-06 | V0.5d | 临时预览图过滤 | 已完成 | 默认只显示 output；设置全局开关 + 历史快捷切换；详情/大图同步过滤 |
| 2026-11-06 | V0.5d | 图片/蒙版上传 | 已完成 | `/upload/image` 流式上传；写回 LoadImage/LoadImageMask；真实 128×128 图与蒙版任务均成功 |
| 2026-11-06 | V0.5d | 单图蒙版画布 | 已完成 | 历史图片选源；画笔/橡皮/撤销/清空；导出 1000×1000 黑白 PNG 并上传，蒙版任务成功 |
| 2026-11-08 | V0.5d | 真实 inpaint 验收 | 已完成 | 原图+蒙版+提示词；1000×1000 输出只改蒙版区域（内 174.9 / 外 5.7 色差）；Prompt `cdb159c3` |
| 2026-11-08 | V0.5d | 蒙版加载失败修复 | 已完成 | 20 秒超时、明确错误、重试；断网时显示“图片加载失败”，恢复后重试成功 |
| 2026-11-08 | 验收 | 真实飞行模式断网 | 已完成 | 局域网 IP 配置；飞行模式 10 秒：重连中/轮询降级；恢复后自动重连，离线完成任务只出现一次 |
| 2026-11-08 | V0.5d | 模板管理 | 已完成 | 重命名、复制、删除、原始 JSON 查看/复制；复制自动生成“副本”序号 |
| 2026-11-08 | V0.5d | 历史分页与清理 | 已完成 | 加载更多（100+50/次）；单条删除成功；清空入口/确认框完成，未实际清空服务器历史 |
| 2026-11-08 | V0.5d | 历史长按多选 | 已完成 | 长按进入选择；底部全选/取消/批量删除；实测一次删除 2 条 |
| 2026-11-08 | V0.5d | 主题与诊断 | 已完成 | 系统/浅色/深色持久化；诊断分享文本脱敏，实测无 IP/提示词/文件名 |
| 2026-11-08 | V1.0 | 视觉设计 Batch 1 | 已完成 | 接入颜色/字阶/间距/圆角 Token；新增 NekoStatusBadge / NekoEmptyState；编译、测试、Lint 通过 |
| 2026-11-08 | V1.0 | 视觉设计 Batch 2（服务器页） | 已完成 | 终版三栏头部、折叠指标、任务徽章、GPU/系统图标卡、启动参数、添加时安全弹窗、自定义图标；截图已归档 |
| 2026-11-08 | V1.0 | 服务器弹窗与头像裁剪 | 已完成 | 添加/编辑改为 24dp 圆角 Dialog（主机:端口 2:1）；测试成功/失败 Banner；AvatarCropDialog 拖动/捏合/滑块/重置，导出 256×256 PNG；表单头像草稿隔离，取消不覆盖旧图标；64 测试通过、Lint 0 错误；截图已归档 |
| 2026-11-08 | V1.0 | 跨平台文案与取消按钮 | 已完成 | 移除“Windows 电脑”限定；删除/清理弹窗统一使用应用内“取消”，避免英文系统显示 Cancel |
| 2026-11-09 | V1.0 | 服务器页 4 项收尾 | 已完成 | 顶栏 titleLarge Bold / 卡片名 Medium；5 秒轮询与已有快照的展开刷新静默化；列表图标纯展示；启动参数移至系统环境标题行，操作栏最多 4 项；64 测试通过、Lint 0 错误 |
| 2026-11-09 | V1.0 | 服务器指标自适应换行 | 已完成 | 展开态延迟/更新时间用 FlowRow 原子项；折叠态恢复单行 Row（正常 4dp，列宽不足自动 10sp/12dp 紧凑，不换行）；411dp/393dp + 3 位数延迟验证单行完整；64 测试通过、Lint 0 错误 |
| 2026-11-09 | V1.0 | 工作流 Batch 3（方案 B + 预设） | 已完成 | 列表分体运行/连发抽屉；详情极简概览、参数预设双重匹配、Bento 数值网格、单行步进底栏；预设匹配补强 + 3 项新测试 + 卡片/详情 Preview；70 测试通过、Lint 0 错误 |
| 2026-11-09 | V1.0 | 提示词卡与标签组编辑器 | 已完成 | 顶部概览/预设/模式固定，仅下半区参数列表左右滑动切换；简略提示词卡+编辑 Dialog 精修（内嵌 tokens、首行高亮联想、本地中英词条翻译、双行标签卡、标签组管理/提交展开）；新增 6 项测试、Preview；76 测试通过、Lint 0 错误 |
| 2026-11-10 | V1.0 | 工作流 7 项 UI 返工 | 已完成 | 按钮图标化去 emoji；去除多层描边；翻译栏三件套等高 42dp；tokens 移入输入容器底栏；ModeControlRow 定高 36dp；下滑自动收起概览/预设；数值常用项改为输入框内下拉；补全/加入后光标置尾；76 测试通过、Lint 0 错误 |
| 2026-11-10 | V1.0 | 设置方案 A 与 AI 提示词助手 | 已完成 | 设置主页二级入口（词库/AI）；词库 CSV/JSON 导入即时扩充联想与翻译、清空外部、标签组导出；Keystore 加密 API Key、4 服务商预设、测试连接；提示词本地优先翻译、长句 AI 翻译/润色（替换/追加）、未配置跳转；88 测试通过、Lint 0 错误；模拟器验收 |
| 2026-11-10 | V1.0 | OpenCode Go 真实连接 | 已完成 | 按官方要求补 `x-opencode-session` 与自有 User-Agent；真实 Key 测试连接 2076 ms；`deepseek-v4.1-flash` 润色与长句翻译成功；构建/测试/Lint 通过 |
| 2026-11-10 | V1.0 | 交互细节 4 项修复 | 已完成 | 工作流外层卡片显式 `border = null`；设置页缓存 ON_RESUME 静默刷新不闪“读取中”；系统返回与顶栏返回统一未保存拦截（保存并退出/放弃/取消）；提示词中文逗号实时纠偏并补偿光标；新增 4 项单测；92 测试通过、Lint 0 错误 |
| 2026-11-10 | V1.0 | 卡片描边与弹窗按钮返工 | 已完成 | 工作流列表卡片、服务器活动卡、GPU 卡、系统环境卡全部 `border = null`；未保存弹窗按钮顺序改为「取消 / 放弃修改 / 保存并退出」；92 测试通过、Lint 0 错误 |
| 2026-11-10 | V1.0 | 服务器内卡对比度方案 A | 已完成 | GPU 卡与系统环境卡改为 `surfaceContainerLowest` 纯白；OS/ComfyUI/Python/PyTorch 与内存行加 `surface` 微底网格；收紧内边距保证 PyTorch 版本完整显示；92 测试通过、Lint 0 错误 |
| 2026-11-10 | V1.0 | 队列与历史页重构 | 已完成 | 队列运行/等待卡、ETA/速率/批次、纯白数据面板；历史时间轴/画廊/矩阵三视图、长按多选两行操作栏、参数抽屉、完整详情、失效降级；回填改为一次性内存中转，用户确认后才保存；97 测试通过、Lint 0 错误 |
| 2026-11-11 | V1.0 | 历史页极简单行 Sub-header | 已完成 | 移除顶部大 Card；左侧无边框筛选药丸（含全部计数），右侧纯图标视图切换；刷新/多选/清空移入 TopAppBar 图标 Actions；空闲/离线提示；三视图、抽屉、队列实机验收；97 测试通过、Lint 0 错误 |
| 2026-11-11 | V1.0 | 历史详情页视觉统一 | 已完成 | 详情页对齐三视图：16dp 外层卡片、纯白参数面板、胶囊操作按钮、成图/草稿角标、失效图片占位、错误信息独立面板；暗色模式核对层级与对比度；移除 2 个失效字符串；97 测试通过、Lint 0 错误 |
| 2026-11-11 | V1.0 | 历史页顶栏与筛选精修 | 已完成 | 清空历史收进「更多 (⋮)」菜单；勾选圆圈改为「选择 / 完成」文字按钮；视图切换改为顶栏单一循环图标；Sub-header 移除右侧灰色胶囊，筛选改为 M3 椭圆 FilterChip；模拟器截图验收；97 测试通过、Lint 0 错误 |
| 2026-11-12 | V1.0 | 历史页 V3 交互打磨 | 已完成 | 标准 M3 Checkbox（48dp）；单行 60dp 选择底栏，删除使用 errorContainer；回填文案精简为 4 字；顶栏恢复纯图标并把批量选择/清空全部历史收进更多菜单；参数透镜长按操作菜单 + 全屏 Lightbox 长按联动；移除卡片 ID 调试文本与空参数面板；97 测试通过、Lint 0 错误 |
| 2026-11-12 | V1.0 | 历史页 V4 去遮挡与多选迁移 | 已完成 | 移除参数透镜图片提示遮罩；删除底部多选浮条，全选/导出/删除/完成迁至顶栏右上角，Sub-header 显示已选药丸；列表底部留白收敛，视口全部还给内容；97 测试通过、Lint 0 错误 |
| 2026-11-12 | V1.0 | 队列运行卡双进度 | 已完成 | RunningCard 新增工作流总进度（5/8 节点、65%、6dp Primary 主条）；当前节点保留 4dp Secondary 次条；TaskProgress 增加 completed/total/overall 字段；TaskManager 跟踪执行与缓存节点并计算总进度；demo-run-001 注入 65%；97 测试通过、Lint 0 错误 |
| 2026-11-12 | V1.0 | 队列遥测与历史大图打磨 | 已完成 | 指标行改为点号分隔紧凑排布，Prompt ID 限宽省略防挤压；耗时每秒心跳自增；历史缩略图点击直达全屏 Lightbox，卡片主体仍开透视镜；抽屉图片高度 180~340dp，支持双指 1x~4x 缩放与拖动；97 测试通过、Lint 0 错误 |
| 2026-11-12 | V1.0 | 工作流分类 V3 与布局修复 | 已完成 | 分类升级为主分类 + 能力标签，节点族识别覆盖 SD3/Flux latent、扩展图片加载、生成蒙版、视频与细节修复；旧模板按 analyzerVersion 自动重算；修复队列头部挤压与工作流卡片运行按钮/警告标签错位；104 测试通过、Lint 0 错误 |
| 2026-11-12 | V1.0 | Chat 助手 MVP 界面 | 已完成 | 顶栏 Sparkles 全局入口（不占底部 Tab）；多轮文字对话、图片选择与视觉模型调用；空状态快捷问题、消息气泡、输入栏、未配置引导、清空对话；104 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 本地只读上下文 | 已完成 | 本地意图路由识别队列/历史/工作流/失败诊断；只读取任务与工作流元数据注入系统上下文，不依赖 function calling；系统提示约束不编造、不发送完整提示词与服务器 IP；116 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 模型自主只读工具 | 已完成 | 接入 OpenAI tools 四工具（队列/历史/工作流/失败诊断），模型自行决定查询，最多 3 轮；工具不支持或失败自动回退本地意图路由；聊天中显示查询状态；117 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 任务上下文入口 | 已完成 | 历史抽屉与任务详情新增「问问 Neko I」，导航携带 promptId；聊天顶部显示关联任务卡片，可取消关联；任务摘要注入系统提示，diagnose_task 默认诊断该任务；空状态提供「分析这个任务/失败原因」快捷提问；120 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 时间标语与工具可视化 | 已完成 | 空状态标语按深夜/睡眠/早晨/常规/晚间分池，自动配同池颜文字并避免连续重复，常规池新增「在忙什么？」；助手回答上方新增可展开的「已查询 N 项」卡片，显示工具名、历史筛选、关键词、关联任务及执行失败标记；124 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I Markdown 渲染 | 已完成 | 本地轻量解析，无新增依赖；支持标题、段落、引用、围栏代码块、有序/无序列表、分割线，以及行内加粗/斜体/删除线/代码/可点击链接；markdown 源码围栏内可嵌套语言围栏，不再误闭合；系统提示放宽为允许简单 Markdown，表格与图片仍不渲染；134 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 多会话与流式输出 | 已完成 | 顶栏提供新会话、会话列表、更多三个入口，空白新会话隐藏新建；会话支持搜索、重命名、置顶、删除，更多菜单可重命名/删除当前会话及跳转 AI 设置；普通与任务会话独立，每会话最多 100 条、总计 30 个，自动迁移旧存储；文本对话 SSE 流式输出，流式不可用时重试非流式；148 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 确认式写操作 | 已完成 | 新增 propose_task_action，模型只能为重试/中断/删除等待任务创建确认卡片，不能直接执行；卡片展示本地任务名、状态和 promptId，确认后再次校验并调用现有仓库；支持执行中/成功/失败/取消状态，执行中断进程后恢复为失败避免重复；157 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 历史图片展示 | 已完成 | 新增只读工具 get_history_images，按 promptId 或最近历史读取最多 6 张图片；模型只拿到文件名与类型，URL 由 App 直接渲染为缩略图网格，点击复用历史全屏预览；图片元数据随会话持久化，URL 失效时显示占位；162 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 文生图提交 | 已完成 | 新增 propose_submit_task，仅支持无图片/蒙版的文生图模板；工作流页可标记主提示词，提交时优先使用标记，确认卡片展示实际写入字段并允许切换，确认后重载模板并提交；成功后追加任务 ID 消息；需要图片或复杂参数的任务仍走工作流页；167 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I Chat/Agent 模式分离 | 已完成 | 会话持久化模式；切换在同一对话内完成并保留全部消息；Chat 只注册只读工具且禁用遗留写操作按钮，Agent 才注册写操作建议工具；权限在工具注册层执行；顶栏与会话列表显示模式；179 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 临时参数覆盖 | 已完成 | 新增 get_workflow_parameters 只读参数 schema；propose_submit_task 支持 parameters 临时覆盖，本地校验类型、范围、枚举、只读/提示词/图片字段；覆盖只作用于模板副本，确认卡片可展开查看旧值→新值，不改原工作流；176 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 提交后保存预设 | 已完成 | 提交成功卡片增加「保存为预设」，弹窗命名后把提示词、字段选择和参数覆盖追加到 WorkflowPreset；不改当前参数值和 activePresetId，同名预设拒绝；178 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | Neko I 批量任务操作 | 已完成 | 新增 propose_batch_task_action，仅 Agent 模式；支持最多 10 个失败/中断任务批量重试，或等待任务批量删除；创建时整批校验，确认卡片列出任务，执行前再次校验，部分成功/失败分别汇总；184 测试通过、Lint 0 错误 |
| 2026-11-13 | V1.0 | 缺失节点安装 | 已完成 | 工作流详情页新增「安装缺失节点」，Agent 模式新增 propose_install_missing_nodes；通过 ComfyUI-Manager 查询 getmappings、排队 install、启动 queue、轮询状态并按需 reboot；确认页列出包名/来源/安全警告，重启后复检并回写缺失节点；切换服务器后工作流列表自动批量复检节点状态；Manager 缺失、403、队列失败、重连失败均给出明确状态；208 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | Neko I 新对话启动策略 | 已完成 | 每次打开 Neko I 都从空白新对话开始，不自动恢复上次普通或任务会话；未发送消息不创建会话记录；新对话默认 Chat，New 和删除当前会话后也重置 Chat；历史会话通过会话列表手动打开；211 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | 历史记录跨 ComfyUI 重启保留 | 已完成 | ComfyUI 的 /history 只存在于进程内；刷新时把服务器历史与本地缓存按 promptId 合并，服务器数据覆盖同 ID，旧记录保留并最多归档 200 条；App 主动删除/清空仍同时清理本地；215 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | 历史图片自动保存 | 已完成 | 设置新增「自动保存生成图片」开关；历史刷新后把尚未保存的 output 图片保存到相册 Pictures/NekoPaint，跳过 temp；用持久化 key 去重，首次开启会补齐已缓存历史；API 28 开启时请求存储权限；218 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | Neko I 图片标签分析 | 已完成 | 发送图片时使用视觉模型和专用标签提示词，先给中文画面描述，再输出 ```tags 代码块；标签以全宽大块卡片展示，预览前 4 行和标签数，点击打开可滚动详情并复制全部标签；多词标签使用下划线；未配置视觉模型时保留提示；226 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | Neko I 模型自主图片分析 | 已完成 | 新增 analyze_image 工具，文本模型自行决定是否调用视觉模型；图片按 imageId 缓存到 App 私有目录，最多 50 张；分析结果按图片/模式/问题缓存，同会话追问可复用；文本模型不再直接接收图片，Chat/Agent 都可调用；保留无工具时的视觉回退；235 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | Neko I 后台完成回复 | 已完成 | 聊天请求改到应用级协程，离开 Neko I 页面不再取消；响应完成或失败后仍写入会话，图片分析和其他工具调用同样继续；回到 Neko I 后可从会话列表打开结果；系统杀进程仍会中断；235 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | Neko I 用户直调工具与图片恢复 | 已完成 | 图片按钮改为「工具与附件」面板，集成图片选择、标签/描述/问答和队列/历史/工作流/诊断/历史图片快捷工具；用户可直接执行只读工具，模型工具保留；直调图片工具走视觉模型并复用缓存；会话恢复时从 chat_images 加载压缩图片，聊天界面重新显示附件；239 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | Neko I 工具箱图标与人设预指令 | 已完成 | 工具按钮和面板改为自绘工具箱图标；AI 设置新增人设、预指令多行输入并持久化；文本系统提示注入人设与预指令，明确工具确认与安全规则优先；视觉标签提示保持独立；239 测试通过、Lint 0 错误 |
| 2026-11-14 | V1.0 | 跨主机历史归档与主机筛选 | 已完成 | 历史记录增加 serverId；启动和切换主机时读取所有主机本地归档；历史页改为单行主机下拉菜单 + 媒体筛选；服务器按地址分组，同一电脑的别名配置共享主机组和可操作历史，卡片标记主名称 +N；不同物理主机保持只读，回填/删除/详情/Neko I 需切换主机；删除/清空同步清理同一地址别名归档；250 测试通过、Lint 0 错误 |
| 2026-11-15 | V1.0 | 页面切换与工作流详情流畅度 | 已完成（首轮优化） | 底部 Tab 改为即时切换，二级页使用 120ms 淡入；工作流列表兼容性检查、详情模型/兼容性刷新延后到首帧之后；蒙版来源图改为按需订阅；提示词统计缓存；Server/Queue/History 首个刷新延后 250ms，减少转场期间的状态更新和重组；250 测试通过、Lint 0 错误 |
| 2026-11-15 | V1.0 | 设置页 MD3 概览式重构 | 已完成 | 设置根页改为概览 + 二级页；拆分 AI 服务、Neko I 助手、外观与交互、图片与存储、诊断与关于；使用 MD3 ListItem/单层 tonal Surface，取消双层卡片；新增动态取色、减少动画、Neko I 默认 Chat/Agent、聊天图片缓存清理、隐私/开源许可/GitHub；251 测试通过、Lint 0 错误 |
| 2026-11-15 | V1.0 | 词库统计与自定义标签 | 已完成 | 词库页改为三列大数字统计卡；新增自定义标签增删、中文别名、持久化并接入补全词库；导入/清空外部词表保留自定义标签；一级页面及设置二级页取消转场动画；251 测试通过、Lint 0 错误 |
| 2026-11-15 | V1.0 | 移除队列与历史演示数据 | 已完成 | 删除队列/历史空状态演示按钮、硬编码演示任务与历史、调试模板映射逻辑和相关字符串；空状态只保留真实队列/历史入口；251 测试通过、Lint 0 错误 |
| 2026-11-15 | V1.0 | 标语颜文字整块换行 | 已完成 | 标语拆分为正文和颜文字，使用 FlowRow 布局；正文过长时自动换行，颜文字整体换到下一行，不再被逐字拆开；252 测试通过、Lint 0 错误 |
| 2026-11-19 | V1.0 | 第二轮可靠性修复全部提交 | 已完成（待手工验收） | CR-005/008/009/010/011/012/013/015/018/020：任务状态/进度、后台批量提交、提交幂等与本地任务恢复、蒙版/Chat 图片内存、会话 revision+tombstone+跨实例 lease/patch、参数元数据 patch、节点安装服务器绑定与队列归属；126 suites/711 tests、lint 0/10/3、API28 instrumentation 11/11、release assemble 成功；R5-08/R5-09 与真实 Manager 切服务器手工验收留后续 |
| 2026-11-20 | V1.0 | 第三轮安全/正确性修复 3A–3G | 已完成 | CR-021～CR-041、CR-045～CR-048、CR-050、CR-052～CR-054：节点兼容/队列状态、Chat 工具、错误文案模型、统一提交入口、连接状态、设置保存、网络缓存、节点绑定/重复导入、模型提示/蒙版、三大页面拆分；每批独立复审并提交 |
| 2026-11-20 | V1.0 | 第三轮 3H 收尾 | 已完成（手工待补） | +4 最终集成回归（跨服务器自动保存去重、复制模板手动绑定、标签展开+种子选择、历史合并/可见性/选择）；161 suites/897 tests、lint 0/10/3、API28 13/13、debug/release 构建、diff check 通过；API37 烟测启动/导航/设置未保存返回通过；真实 ComfyUI、历史多选、蒙版手势、4K 仍待手工；文档仅局部更新，CR-043 全量同步仍开放 |
| 2026-11-21 | V1.0 | 任务页合并、雾蓝配色与 MD3 动效 | 已完成 | 浅/深色回调柔和雾蓝并修复深色系统栏适配；队列与历史合并为“任务”Tab 顶部圆角方双分段切换并按 NavBackStackEntry.id 隔离顶栏动作；全应用接入 MD3 Crossfade + Shared Axis X 与底栏平滑收起，移除“减少动画”开关；服务器页合并状态/任务胶囊并保留当前轻描边；设置页补齐 Neko I 图标；897 单测全过、Lint 0 错误 |
| 2026-11-21 | V1.0 | 第四轮审核高优修复与日常体验增强 | 已完成 | 修复 2 个 P0 回归（编辑切服锁死队列/历史、API 37 蒙版导出报错）与 LazyGrid 重复 key 隐患；补齐大图预览底部保存/分享栏、蒙版相册选图、提交成功弹窗中文与一键查看任务；新增服务器释放显存（POST /free，ComfyUI 0.27.0 实测 200 OK）及生成完成/失败本地通知开关 |
| 2026-11-21 | V1.0 | 工作流导入提醒与批量导入 | 已完成 | 打开文件选择器前提示仅支持 API 格式及节点/模型限制；文件选择器改为多选，单选成功仍自动进入详情，多选批量导入后留在列表并显示成功/重复/UI 格式/失败汇总；批量重复支持全部覆盖、全部另存副本或跳过；确认弹窗统一为“取消”最左；新增 `WorkflowImportBatchReducer` 纯状态机与 10 项 JVM 回归（162 suites / 907 tests），debug 构建通过，Lint 0 errors / 19 warnings / 3 hints，API 37 模拟器已验证多选导入、重复处理与单选自打开 |
| 2026-11-21 | V1.0 | R4-05 2.0x 大字体裁切 | 已完成 | `NekoStatusBadge`/模式切换条改为 `heightIn` 并禁止文本换行；工作流底部提交栏在 `fontScale >= 1.5` 时降级为上下两行，普通字号保持单行；新增底栏布局策略与 2 项测试（163 suites / 909 tests）；Lint 0 errors / 19 warnings / 3 hints；API37 2.0x 已验证“提交生成”单行、徽章随字号增高，1.0x 仍单行 |
| 2026-11-21 | V1.0 | R4-04 蒙版全屏系统栏图标 | 已完成 | 新增 `LocalNekoDarkTheme` 跟随应用内主题；蒙版全屏 Dialog 通过 `DialogWindowProvider` 同步透明系统栏与 `isAppearanceLightStatusBars/NavigationBars`；API37 浅色 `dumpsys` 为 `LIGHT_*`、深色无 `LIGHT_*`；163 suites / 909 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过 |
| 2026-11-21 | V1.0 | R4-08 当前 LoadImage 加入蒙版来源 | 已完成 | 上传到 ComfyUI input 的原图通过 `/view` URL 加入蒙版来源并优先展示；新增 `MaskSourcePolicy` 与 7 项测试（164 suites / 916 tests）；历史只取 output、按 URL/fallback 去重、上限 60；API37 + 真实 ComfyUI 已验证上传图第一项、历史输出第二项、相册入口保留 |
| 2026-11-21 | V1.0 | R4-09 后台 WebSocket 生命周期 | 已完成 | `MainActivity.onStart/onStop` 接入 `TaskManager.setForeground`；新增 `WebSocketLifecycleGate`，退后台暂停新连接/重连、已在线连接保留、回前台立即恢复；退避改为分片等待；3 项闸门测试（165 suites / 919 tests）；API37 探针验证后台 35s 无 WS、回前台 1s 内重连、在线 socket 后台不关闭 |
| 2026-11-21 | V1.0 | R4-10 分层依赖越界 | 已完成 | `NekoPaintNavHost`/`NekoPaintApp` 移至顶层 `navigation/`；三个聊天并发门控移至 `data/repository/chat`；新增 `ChatSessionDataStore` 承接 DataStore 原始读写，`di` 不再依赖 `feature`；`ServerConnectionFailure` 收拢 Retrofit/网络异常分类；`ImagePreviewDialog` 改用 `toUri()`；2 项分类测试（166 suites / 921 tests）；lint 0 errors / 19 warnings / 3 hints；API28 13/13、API37 页面烟测通过 |
| 2026-11-21 | V1.0 | R4-11 超大文件拆分（第一批） | 部分完成 | `ServerScreen` 1499→760、`TaskManager` 877→699、`WorkflowRepository` 1032→792、`PromptEditor` 1181→778；新增服务器指标/表单/头像、任务进度/事件折叠、工作流导入/重试、提示词组件/标签组管理等文件；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 服务器卡片、提示词编辑器、标签组管理、任务页烟测通过；`ChatViewModel`、`WorkflowDetailViewModel` 及清单外 5 个 >800 文件留待下一批 |
| 2026-11-21 | V1.0 | R4-11 超大文件拆分（第二批） | 部分完成 | `QueueScreen` 1232→614、`ChatTaskAction` 1139→427（handler 721）、`WorkflowsScreen` 995→549、`HistoryDetailScreen` 980→601、`WorkflowPresetBar` 852→541；新增队列卡片、聊天动作 handler、工作流卡片、历史详情卡片、批量提交栏等文件；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 工作流/任务/历史详情/编辑器烟测通过；全仓仅剩 `ChatViewModel` 2099、`WorkflowDetailViewModel` 1278 |
| 2026-11-21 | V1.0 | R4-11 超大文件拆分（第三批） | 部分完成 | `WorkflowDetailViewModel` 1278→792；新增 `WorkflowDetailModels`、`WorkflowPresetController`、`WorkflowNodeInstallController`、`WorkflowImageController`、`WorkflowUiStateController`、`WorkflowErrorMessages`；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 预设保存、蒙版选图/绘制/上传烟测通过；全仓仅剩 `ChatViewModel` 2099 |
| 2026-11-21 | V1.0 | R4-11 超大文件拆分（第四批） | 已完成 | `ChatViewModel` 2099→756；新增 `ChatUiModels`、`ChatViewModelFactory`、`ChatSessionOperations`、`ChatActionOperations`、`ChatSendOperations`；私有状态改为 internal 以支持同包扩展；factory 保留 companion 委托，公开成员方法改为同包扩展，调用点保持兼容；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 Neko I/会话列表烟测通过；全仓 0 个 >800 行源文件 |
| 2026-11-21 | V1.0 | R4-12 Release 门禁 | 已完成 | Release 开启 R8/资源压缩并补 kotlinx.serialization/Retrofit/OkHttp/Coil 规则；新增 `keystore.properties` 签名配置与 `.example`；版本号 1.0.0（versionCode 2）；签名 release APK 3,509,260 bytes，apksigner v2 通过；API37 release 包连接真实 ComfyUI、导入工作流并打开详情；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过 |
| 2026-11-21 | V1.0 | P2/P3 第一批（R4-18/23/30/31/33） | 已完成 | 存储清理按钮显式危险色；Neko I 未配置空态说明；自动展开标签组提示改 onSurfaceVariant；历史多选禁用回填；refreshActive(silent) 区分手动下拉与后台轮询，后台不再触发下拉转圈；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 空态说明已验，其余以代码/编译验证 |
| 2026-11-21 | V1.0 | P2/P3 第二批（R4-21/29） | 已完成 | AI 披露禁用原因 + 预设尾部 spacer + `OutlinedTextField`；详情顶栏显示模板名/“历史详情” + 轻分割线；概览同名去重；“存为新预设”降为 secondaryContainer；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 顶栏标题 `api_batch_f` 与 AI 表单样式已验，披露原因仅代码核对 |
| 2026-11-21 | V1.0 | P2/P3 第三批（R4-22/36） | 已完成 | 提示词编辑/词条 ×、历史回填、连发 ×1/×2、高级、底栏加减/提交/保存、存为新预设补齐 ≥48dp 热区；移除 okhttp-logging；AGENTS/DECISIONS/PRODUCT/REQUIREMENTS/ARCHITECTURE/README/COMFYUI_API 等根文档同步（含 D-038～D-061 索引与 FR-AI-01～06）；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；API37 uiautomator 验证主要热区为 48dp |
| 2026-11-21 | V1.0 | R4-17 蒙版两行工具栏 | 已完成 | 底部压缩为两行（画笔/橡皮+滑杆；撤销/重做/反相/清空+上传）；“换图”移到顶栏图标；说明改为画布底部空状态浮层；工具栏约 101dp；API37 蒙版上传成功；166 suites / 921 tests、Lint 0 errors / 19 warnings / 3 hints、assemble/diff 通过；4K/大字体/横屏未覆盖 |
| 2026-11-21 | V1.0 | R4-27 原子写入与会话文件存储 | 已完成 | `ChatImageStore` 改用 `AtomicFileWriter`；新增 `ChatSessionFileStore`，按会话 JSON 文件存储并保留 revision/墓碑/30 上限；旧单键 DataStore 首次读取迁移并清理；新增 5 项 JVM 文件测试 + 1 项 API28 迁移测试（167 suites / 926 tests）；API28 14/14、Lint 0 errors / 19 warnings / 3 hints、assembleDebug/diff 通过；release 3,527,020 bytes 且 v2 验签通过；真实 AI 多轮会话手工回归未覆盖 |
| 2026-11-21 | V1.0 | R4-22 视觉回归修复 | 已完成 | “编辑”、头部“标签组管理/完成”、提示词词条 `×` 改为外层 48dp 点击层 + 内层紧凑视觉；词条 Chip 约 32dp；翻译输入框与“翻译/润色”同高 42dp；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 弹窗与工作流详情截图验证 |
| 2026-11-21 | V1.0 | 分段控件内边距 | 已完成 | 简单/高级分段控件对齐“管理常用项”字号（labelSmall）；可见外框 44dp、胶囊 32dp；点击层 48dp，按压深色仅覆盖胶囊；surfaceContainer/primaryContainer、16/8dp 圆角；整体最大 184dp；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 截图验证 |
| 2026-11-22 | V1.0 | 恢复分段控件按压扩散动画 | 已完成 | 任务页 SegmentPill 与工作流 SegmentedTabItem 保留 48dp 点击层；外层 indication=null，内层胶囊挂 bounded ripple，共用 interactionSource，按压深色只在胶囊内扩散；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 按压验证 |
| 2026-11-22 | V1.0 | 触控热区收口与任务页滑动切换 | 已完成 | 任务页 SegmentPill 点击层 38→48dp，按压深色仅覆盖胶囊；工作流“管理常用项”外层 48dp 点击层、内层 32dp 视觉；任务页改用 HorizontalPager，支持左右滑动队列/历史，顶栏选中态与操作同步；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 滑动与点击验证 |
| 2026-11-22 | V1.0 | AI 服务页下拉与输入框定高 | 已完成 | 服务商预设由横向 Chip 改为 ExposedDropdownMenuBox 下拉，选中项显示预设名/自定义；模型标签缩短为单行，文本/视觉模型输入框保持 56dp 等高，聚焦输入不再改变高度；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 下拉与输入验证 |
| 2026-11-22 | V1.0 | 对话框与 FAB 一致性 | 已完成 | 服务器/工作流 FAB 统一 primary/onPrimary；工作流重命名确认按钮改为中文“重命名”；首次添加服务器也显示“取消”；HTTP 安全提示只在首次添加弹出；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 两页 FAB、二次添加与重命名弹窗验证 |
| 2026-11-22 | V1.0 | 历史图片 key 与大字体可访问性 | 已完成 | HistoryList 横向图片改用稳定 key；设置开关整行唯一 toggleable，Switch 不再重复可点击；提示词词条 × 增加“删除标签 <名称>”语义；服务器系统指标在 ≥1.5x 上下排布，PyTorch/GPU/VRAM 允许多行；R4-34 仍留服务器标题/URL 等 2.0x 收口；167 suites / 926 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过 |
| 2026-11-22 | V1.0 | R4-26 协程异常与原子令牌 | 已完成 | 5 个应用级 scope 补 CoroutineExceptionHandler；WebSocket 令牌改 AtomicLong，退避/超时收拢到 NetworkConfig；ServerConfigStore/Planner 改类型化错误，ServerViewModel 按 failure 映射；静默 catch 补 AppLog；167 suites / 927 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 冷启动在线 |
| 2026-11-22 | V1.0 | R4-34 服务器卡 2.0x 布局 | 已完成 | ≥1.5x 时服务器名称/URL 三行、操作栏 FlowRow、折叠指标 FlowRow + 两行；系统指标上下排布、GPU/VRAM 多行；1.0x 视觉不变；167 suites / 927 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 2.0x 验证 |
| 2026-11-22 | V1.0 | R4-35 设计令牌收口 | 已完成 | 新增 NekoRadius xxs/smPlus/mdPlus 与 NekoShape.pill；169 处圆角、25 处 feature 字号、AvatarCropDialog 硬编码色全部收敛到令牌；design/tokens.json 同步；167 suites / 927 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 四页视觉验证 |
| 2026-11-22 | V1.0 | R4-28 历史事件与 WS 重连 | 已完成 | `HistoryUiState` 四类 notice 收敛为 `Channel<HistoryEvent>(BUFFERED)` 队列，删除死字段；新增 `NetworkMonitor` 网络恢复主动重连；`lastSeenAt` 半开检测（15s 检查/180s 超时）；新增 3 项 liveness 测试；168 suites / 930 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 历史保存/分享验证 |
| 2026-11-22 | V1.1 | 队列实时采样预览 | 已完成 | 解析 ComfyUI WebSocket 二进制预览帧（8 字节头，JPEG/PNG），200ms 节流并归属 activePromptId；TaskManager 暴露最新 TaskPreview，运行卡显示“实时预览”；新增 5 项解析测试；169 suites / 935 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 + 真实 ComfyUI 验证 |
| 2026-11-22 | V1.1 | 提交通知、历史参数与预览开关 | 已完成 | 提交成功/快捷提交等一次性通知改用 snapshotFlow 稳定 collector，避免切页后重复；新增 HistoryPromptMetadataParser，兼容 standard/positive/negative/text_g 输入，从 /history 完整 prompt 提取提示词/采样器/步数/模型/尺寸；实时采样预览新增设置开关（默认开启）；170 suites / 938 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 历史卡与开关验证 |
| 2026-11-22 | V1.1 | 一次性通知生命周期与自定义提示词 | 已完成 | 一次性通知改为 `LaunchedEffect(viewModel)+snapshotFlow` 稳定 collector，清状态不再取消 Snackbar；HistoryPromptMetadataParser 支持 positive/negative/text_g/text_l；170 suites / 938 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 快捷提交与历史卡验证 |
| 2026-11-22 | V1.1 | 中文文案与术语收口 | 已完成 | 修正语病/事实/范围文案；统一服务器、草稿预览图、成图、本机任务等术语；103 条 strings + 硬编码文案；170 suites / 938 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 服务器/历史/队列/外观/AI 页验证 |
| 2026-11-22 | V1.1 | 任务页后台刷新静默化 | 已完成 | TaskManager 新增 refreshSilently；Queue/History/Detail 自动轮询、重连、事件与操作后刷新不再置 refreshing；refreshJob 由 refreshLock 保护并 LAZY 锁内登记，手动刷新在静默轮询期间原子合并补指示，完成回调与切服取消统一清理；170 suites / 938 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug/diff 通过；API37 队列空闲/运行中 12s 录屏无闪烁 |
| 2026-11-24 | V1.1 | 工作流 LoRA 堆管理 | 已完成 | 新增 LoRA 适配层：WeiLin `lora_str` 可增删、排序、搜索选择、模型/CLIP 双权重；rgthree `Lora Loader Stack` 4 槽与 CR `CR LoRA Stack` 3 槽可填充/清空；标准 `LoraLoader` 链仅编辑现有节点；选项走 `/models/loras` 网络/缓存/手动回退；旧模板修复时保留已配置 `lora_str`；新增 `LoraStackCodecTest`、`LoraEditorPolicyTest` 与 5 项既有测试补充；172 suites / 952 tests、Lint 0 errors / 14 warnings / 3 hints、assembleDebug 通过；API37 验证添加/移除/排序/权重/列表选择；2026-11-30 用户实测真实 LoRA 提交通过 |
| 2026-11-30 | V1.1 | LoRA/模型列表刷新与防覆盖修复 | 已完成 | 抽离 `WorkflowModelOptionsController`（同时将 `WorkflowDetailViewModel` 从 813 行压回 771 行）；修复切换/保存预设、手动绑定与模板修复后被磁盘旧 `options` 快照覆盖的缺陷；新增切回前台自动刷新、打开 LoRA 选择器自动刷新及卡片/弹窗手动刷新按钮；修复空列表打开选择器锁死手动模式；新增 `WorkflowModelOptionsPolicyTest` 3 项回归（173 suites / 955 tests），assembleDebug 与 lintDebug 通过；用户实测验证成功 |
| 2026-11-30 | V1.1 | LoRA 卡片与选择弹窗视觉完善 | 已完成 | 拆分 `LoraPickerDialog.kt`（574 行）与 `LoraEditorCard.kt`（680 行），0 硬编码令牌；弹窗改宽边距 + `surfaceContainer` 底色 + 纯白 `surfaceContainerLowest` 独立条目卡与 8dp 间距，新增顶部总数胶囊、带状态色点的来源提示、搜索一键清空、子目录横向筛选芯片、已添加高亮与徽章、以及手动/列表按钮文案修正；卡片内层条目改双层纯白子卡与节点药丸，「+ 添加」胶囊移至卡片/段落顶栏右侧（48dp 热区、32dp 胶囊），名称内框收紧并居中，顶栏额头收紧并隐藏常态在线来源行，空态卡可直点；按方案 B 统一全页参数输入框为 `smPlus` 柔和圆角 + `outlineVariant` 边框 + `body Medium` 等宽数字，下方 2×2 数值格整组包进纯白子卡并改浮动标签，LoRA 权重补常用值下拉；173 suites / 955 tests、assembleDebug、lintDebug 全通过，桌面模拟器验收通过 |
| 2026-11-30 | V1.1 | 工作流参数预设顶栏胶囊与管理弹窗 | 已完成 | 移除顶部占高的横向 Chip 大卡与下滑态挤压的静态标签；顶栏右侧常驻可点击预设胶囊（书签+当前预设名+已修改黄点+下拉箭头，限宽 152dp 防挤标题，48dp 热区），模式行仅保留简单/高级与管理；新增 `WorkflowPresetDialog`（双层卡片纵向列表，≥5 个自定义预设自动带搜索，支持一键切换、直接重命名/二次确认删除任意预设，底部常驻「+ 存为新预设」，有修改时上方提供快捷更新条）；扩展 `WorkflowPresetController` 支持按 ID 重命名/删除；173 suites / 955 tests、assembleDebug、lintDebug 全通过，桌面模拟器验收 |
| 2026-11-30 | V1.1 | 工作流详情按钮图标化与说明精简 | 已完成 | 种子随机按钮改为纯骰子图标（48dp 热区）；模型下拉隐藏正常在线常态来源行（仅缓存/不支持/错误时显示）；顶部概览条精简为 `{ }` 与展开箭头纯图标按钮；提示词卡片右上角「编辑」改为纯铅笔图标；LoRA 顶栏刷新与添加合并为一体式双按钮胶囊（`[ ↻ | + ]`）；「管理常用项」收短为「管理」；全部保留完整中文 contentDescription；173 suites / 955 tests、assembleDebug、lintDebug 全通过，桌面模拟器验收 |
| 2026-11-30 | V1.1 | 参数详情抽屉底部按钮防挤压修复 | 已完成 | `HistoryDialogs.kt`（754 行）中 `HistoryDetailDrawerContent` 改为「固定头部 + `weight(1f, fill=false)` 独立垂直滚动中间区 + 固定底部操作栏」；图片预览区接入 `transformable(canPan = { scale > 1f })` 避免未缩放时抢占垂直滚动手势，底部按钮统一 `heightIn(min = 44.dp)`，彻底解决长图或电脑端长提示词压扁底部按钮问题；173 suites / 955 tests、assembleDebug、lintDebug 全通过，桌面模拟器验收通过 |
| 2026-11-30 | V1.1 | 队列快捷操作与中断弹窗重新生成 | 已完成 | 队列页顶部新增紧凑单行「上次任务」快捷条（`QueueQuickActionCard.kt`，左模板名+上次提示词摘要，右分开式 38dp/10dp 同心圆角方形「修改」图标与「再生成」按钮，保留 48dp 热区）；`NekoConfirmDialog` 支持非危险语义中间按钮；运行中任务中断确认弹窗在有本机参数快照时展示「取消 / 重新生成 / 中断」三按钮，点「重新生成」先串行中断成功再重提；工作流 `WorkflowTemplate` 持久化 `seedStrategy`（随机/递增/固定），队列重提按 `ResubmitSeedMode.FOLLOW_TEMPLATE` 跟随原工作流种子规则（递增从上一轮种子 +1）；新增 `QueueQuickActionPolicyTest` 6 项与 `WorkflowRetrySeedModeTest` 5 项单测（175 suites / 966 tests），桌面模拟器验收通过 |
| 2026-11-30 | V1.1 | 同机 IP 变动原地更新地址（D-063 修订） | 已完成 | 编辑服务器修改 IP/端口时，确认弹窗升级为二选一（「更新地址（同一台服务器）」vs「作为新服务器（隔离缓存）」）；新增 `ServerConfigReplacementPlanner.updateEndpointInPlace`、`ServerConfigStore.updateServerEndpointInPlace`（单事务同步刷新 `cacheIdentities` 并将旧 host 保留至 `historicalHosts` 供 AI 脱敏）；新增 `HistoryImageUrlRewriter` 与 `HistoryStore.rewriteImageUrls` 重建旧缓存历史的 `/view` 图片链接，并在 `TaskManager` 加载时兜底重写、放行合法同 ID 新地址；同步更新 `DECISIONS.md` D-063；新增 7 项单测（176 suites / 973 tests），桌面模拟器验收通过 |
| 2026-11-30 | V1.1 | 保存图片提示置顶至最上层窗口 | 已完成 | 新增 `HistorySnackbarLayerPolicy` 按窗口叠层优先级（操作菜单 > 全屏大图 > 参数抽屉 > 主页面）动态将唯一 `SnackbarHost` 挂载到当前最上层 Android Window，并在退出参数抽屉/全屏大图切换窗口时自动 dismiss 已显示的旧提示（离开操作菜单时保留），避免提示在底层重新弹出并重置计时；覆盖 `HistoryLightboxDialog`、参数抽屉、`HistoryImageActionSheet` 及详情页 `ImagePreviewDialog`；新增 6 项单测（177 suites / 979 tests），桌面模拟器验收通过 |
| 2026-11-30 | V1.1 | 修复工作流提交提示切页返回重复弹出 | 已完成 | `SubmissionOperationState` 新增 `ownedByDetail` 与 `acknowledged`；`OperationCenter` 新增 `claimDetailOwner` / `releaseDetailOwner` / `acknowledge`，详情页展示提交结果后立即确认，避免后台的 `WorkflowsViewModel` 在切回工作流列表或重建 ViewModel 时重复弹出「已提交」Snackbar；详情页中途返回且任务仍在后台运行时自动释放归属，仍由工作流列表恢复提示；新增 `WorkflowsViewModelTest` 回归测试（177 suites / 980 tests），桌面模拟器验收通过 |
| 2026-11-30 | V1.1 | 大图预览页精简、双指缩放、保存冷却与跨批次滑动 | 已完成（待验收） | 拆分 `HistoryLightboxDialog.kt`：移除顶部标题栏与底部按钮文字说明，仅留右上角轻量关闭按钮与右下角紧凑纯图标胶囊（保存/分享/更多，保留 48dp 热区与完整中文 contentDescription）；接入 `HorizontalPager` 展平当前筛选下所有批次成图实现左右跨批次流畅滑动（`HistoryLightboxPolicy`）；支持双指 1x~4x 缩放与松手弹性回弹、双击聚焦平滑过渡动画、按图片真实渲染尺寸限制平移边界防拖出黑边、放大自动淡出按钮（缩回 1x 恢复）、单击淡入/淡出与长按更多；新增 `ImageSaveCooldownGate`（同图 3s 冷却 + 全局 600ms 防抖 + 保存按钮 3s `✓` 状态反馈）；新增 6 项单测（178 suites / 986 tests），已安装至桌面模拟器 |
| 2026-12-01 | V1.1 | 提示词联想全量匹配与可滚动列表 | 已完成（待验收） | `PromptLexiconIndex` 与 `PromptTagCatalog` 新增 `searchAll` 返回全部匹配词条（保留前缀优先与原 `search` 50 条上限兼容）；`PromptEditor` 移除 `limit = 6` 与标签组 `.take(4)` 截断；抽离 `PromptSuggestionPanel` 至 `PromptEditorComponents.kt`（含匹配总数标题、紧凑关闭按钮、切换关键词回顶、带纵向滚动条的限高 240dp `LazyColumn` 与恢复原先紧凑行高）；新增 1 项索引全量检索单测（178 suites / 987 tests），`assembleDebug` 与 `lintDebug` 通过，已安装至 `emulator-5554` |
| 2026-12-01 | V1.1 | 提示词中英双向联想、跟随光标替换与翻译框本地词库联想 | 已完成（待验收） | `PromptLexiconIndex` 升级为三段式双向相关度排序（精确 > 前缀 > 子串，覆盖英文 tag / 中文释义 / 别名）；`PromptCommaNormalizer` 支持中文顿号 `、` 转 `, ` 并同步光标偏移；新增 `PromptCursorSuggestionHelper`（`extractCursorSegment` / `replaceCursorSegment` / `removeCursorSegment` / `formatSuggestionSecondary`）实现主输入框跟随光标所在词段触发联想、点选原地替换不覆盖前后词段、命中别名时副文案显示 `中文 · 别名`；下方中文翻译框同步接入可滚动 `PromptSuggestionPanel`（点选直接加入主框并移除当前已选词段，降低非必要 AI 翻译调用）；新增/扩充 `PromptLexiconIndexTest`、`PromptCommaNormalizerTest`、`PromptCursorSuggestionHelperTest`（179 suites / 995 tests），`assembleDebug` 与 `lintDebug` 通过，已安装至 `emulator-5554` |
| 2026-12-01 | V1.1 | 扩大已选词条芯片删除按钮触控热区 | 已完成（待验收） | 修复 `PromptEditorComponents.kt` 中 `PromptPartChip` 因 `.minimumInteractiveComponentSize()` 写在 `.clickable(...)` 之前导致实际点击区域仍仅围绕 `×` 字符的小区域问题；改用 `Surface + Row` 与右侧内收 `padding(end = 4.dp, top = 4.dp, bottom = 4.dp)` + `size(32.dp)` 圆形涟漪区 `.clickable(...)`，保持 `×` 字号外观不变的同时保留顺手可点范围并避免按压灰块铺满边缘；179 suites / 995 tests、`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-01 | V1.1 | 已选提示词芯片长按调权、改词与排序弹窗 | 已完成（待验收） | 新增 `PromptPartWeightCodec`（顶层括号/花括号/尖括号外安全拆词、`\( \)` 转义保护、`artist:name` 冒号保护、支持显式 `(tag:1.2)` 与叠括号 `(tag)` 权重解析、回到 `1.0` 自动去括号、`movePart` 与 `expandGroupPart`）；新增 `PromptPartActionDialog`（`±0.1` 步进 + `0.8/1.0/1.2/1.4` 快捷档位 + 重置、单条文本编辑、前移/后移与位置指示、标签组展开为独立词条、危险删除与 `@Preview`）；`PromptPartChip` 剥离权重匹配中文释义并以高对比 `primary`/`warning` 实底展示权重小徽章、长按主芯片触发震动反馈打开弹窗（与右侧 `×` 删除互不冲突）；抽离 `PromptSelectedPartsCard` 至 `PromptEditorComponents.kt`；新增 `PromptPartWeightCodecTest` 6 项单测（180 suites / 1001 tests），`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-01 | V1.1 | 特殊提示词标签识别与内联 LoRA 调整 | 已完成（待验收） | `PromptPartWeightCodec` 新增 `PromptPartSpecialKind`、`classifyPart` 与 `formatInlineLora`，识别 `embedding:xxx`（嵌入词）、`<lora:名称:权重>`（内联 LoRA）、`{a\|b\|c}`（随机抽选 N 项）、`artist:`（画师）、`character:`（角色）与大写 `BREAK`（分块断点）；`PromptPartChip` 按类型展示对应名称、中文类别副标题及识别态底色（内联 LoRA 同步展示模型权重徽章）；`PromptPartActionDialog` 针对 `<lora:...>` 提供专属名称/权重调整（写回尖括号语法而非外层加括号）与 ComfyUI 原生节点提示；补充 `classifyPart` / `formatInlineLora` 单测（180 suites / 1003 tests），`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-01 | V1.1 | 工作流详情概览节点列表支持独立滚动 | 已完成（待验收） | `WorkflowDetailHeader.kt` 中 `OverviewDetailPanel` 位于顶部固定非滚动区导致节点过多时溢出屏幕无法滑动，现改为顶部固定分隔线 + 限高 `320dp` 的 `LazyColumn`（含节点总数提示与右侧细滚动条指示，能力标签保留横向滚动），使长工作流节点列表、槽位与提示均可上下顺畅浏览；180 suites / 1003 tests、`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-01 | V1.1 | 工作流详情底边栏窄屏与系统缩放防挤压修复 | 已完成（待验收） | `WorkflowBottomBarLayoutPolicy` 新增按可用宽度与字号/按钮态估算的自动双行切换判断；`WorkflowBatchBottomBar` 接入 `BoxWithConstraints`，收敛提交胶囊 `−/＋` 内部多余横向占位（`34dp × 44dp` 热区置前）、为左侧辅助区加 `weight(1f)` 保证至少 `8dp` 间距并在空间不足时自动切上下两行，防止窄屏或系统缩放下按钮贴死及“提交生成”裁切；补充 `WorkflowBottomBarLayoutPolicyTest` 跨宽测试（180 suites / 1004 tests），`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-02 | V1.1 | 全局提示词标签组共享与标签组创建管理升级 | 已完成（待验收） | 将 `PromptTagGroup` 拆出为全局持久化仓库 `PromptTagGroupRepository`（`prompt_tag_groups/groups.json`，首次加载从旧模板幂等迁移去重），跨工作流共享标签组管理、提示词联想、导出与提交展开；升级 `PromptTagManager`（多行词条、中英逗号/顿号纠偏与双向词库联想、实时预览芯片、从当前提示词勾选打包+可选替换、组名非法字符/重名校验、已有组一键插入/编辑改名同步/删除二次确认）；新增 `PromptTagGroupFormHelper`、`PromptTagGroupRepositoryTest` 与 `PromptTagGroupFormHelperTest`（182 suites / 1011 tests），`assembleDebug`、`lintDebug` 全通过，`DECISIONS.md` 补充 D-067，已安装至 `emulator-5554` |
| 2026-12-02 | V1.1 | 标签组管理分页限高、卡片重构与接入设置词库页 | 已完成（待验收） | `PromptTagManager` 顶部改为 `已有标签组 (N) ｜ 新建/编辑标签组` 双分页切换（≥6 组带搜索框），勾选词区（限高 `136dp`）与预览芯片区（限高 `112dp`）均改独立纵向滚动防大量提示词遮挡底部按钮；抽离 `PromptTagGroupCard.kt`（纯白底色+细边框、`N 词`精简计数、`插入`胶囊+柔和铅笔/垃圾桶图标、最多 6 个轻芯片+`+N`/点击展开全部）与 `PromptTagGroupEditorDialog`；将全局标签组完整管理接入「设置 → 提示词词库」（4 列统计卡、独立新建/编辑弹窗与删除确认）；补充 `filterTagGroups` 单测（182 suites / 1012 tests），`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-02 | V1.1 | 自定义标签支持编辑、别名与覆盖词库已有词条（方案 B） | 已完成（待验收） | `PromptTagCatalog` 新增 `CustomPromptTag`、`parseCustomAliases`、`findBaseSuggestion` 与 `setOverlaySuggestions`（按「自定义 > 内置 > 外部」优先级合成，留空中文自动沿用底层释义并合并搜索别名）；`PromptLexiconRepository` 新增 `updateCustomTag`（支持改名、改中文释义、改别名且保持顺序）并放开添加已存在于内置/外部词库的同名标签；`PromptLexiconScreen` 抽离 `CustomTagEditorDialog` 与新版 `CustomTagChip`（白卡展示英文+中文/别名摘要+「覆盖」徽章，点击编辑、点 `×` 二次确认删除，弹窗遇到已有词展示当前释义并支持「填入现有」）；补充 `PromptTagCatalogExternalTest` 与 `PromptLexiconRepositoryTest`（183 suites / 1019 tests），`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-02 | V1.1 | 历史筛选栏单行分层与边缘渐隐优化（方案 A） | 已完成（待验收） | 重构 `HistoryFilters.kt` 中的 `HistorySubHeader`：左侧主机筛选改用紧凑 `32dp`（`44dp` 触控热区）微圆角方形纯白下拉按钮 `HostFilterButton` 并加 `1dp` 竖向分割线区分层级；右侧滚动区去除 `16dp` 右侧硬切限制，改为贴边滚动（末项保留 `16dp` 内边距）并按可滚动方向叠加左右边缘背景渐隐遮罩；筛选胶囊改为 `32dp` 紧凑 `HistoryFilterPill`（选中高亮 `primaryContainer`、未选 `surfaceContainerLowest` + 细边框）与独立状态圆点开关 `HistoryTempTogglePill`，新增 `360dp` `@Preview`；`183 suites / 1019 tests`、`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-02 | V1.1 | 相册网格与画廊网格日期分组、隐藏冗余主机角标 | 已完成（待验收） | 抽离 `HistoryGridViews.kt`（497 行，`HistoryList.kt` 降至 416 行、`HistoryScreen.kt` 790 行）；新增共享 `HistoryDateGroupHeader`，为时间轴、2 列画廊网格（`GalleryGridView`）与 3 列相册网格（`CompactAlbumView`）统一按「今天/昨天/日期/更早」分组并附条目或张数统计（3 列先展平可见图再分组防空标题）；`HistoryVisibilityPolicy` 新增 `shouldShowHostBadge`，单主机或已指定主机筛选时隐藏图片左上角服务器角标仅保留多主机「全部服务器」视图展示；补充 `HistoryVisibilityPolicyTest`（183 suites / 1020 tests），`assembleDebug`、`lintDebug` 全通过，已安装至 `emulator-5554` |
| 2026-12-03 | V1.1 | 全仓非法数字与数值边界加固（8 项） | 已完成（待设备核验） | 统一过滤 `NaN`/`Infinity`/`1e500`：修复 `WorkflowJsonApplier`、`WorkflowManualBindingPolicy`、`LoraStackCodec`、`LoraEditorPolicy`（4 个适配器 + `fieldText`）、`NodeCatalog`（过滤非有限/倒置上下界与非正步长）、`ComfyEventParser`、`QueueMetricsPolicy`/`QueueCards`、`ChatContextBuilder`、`ChatTaskAction`（对齐 `Long`/`Double` 边界并防 `BigDecimal.valueOf(NaN)` 抛错）；修复 3 处自定义滚动条窄高度 `coerceIn` 空区间崩溃；`LoraStrengthField` 增加无效权重红框提示；`ParameterDetector` 补齐采样器/潜空间/缩放/ControlNet 离线兜底范围；`WorkflowPresetMatcher` 种子递增防 `Long.MAX_VALUE` 溢出；新增 `WorkflowParameterValidator` 抽离提交/保存/存预设统一校验（含数字型 `UNKNOWN`），接入 `WorkflowDetailViewModel` 的 `submit`/`save`/`saveNewPreset`；新增 `WorkflowParameterValidatorTest` 与 9 组回归单测（184 suites / 1032 tests），`assembleDebug`、`lintDebug` 全通过（0 errors、改动文件 0 命中）；当前无在线设备，待模拟器上线后安装验证 |
| 2026-12-03 | V1.1 | 非生图工作流识别、引导与历史输出摘要（档位 1） | 已完成（待真机/实机非生图验证） | `WorkflowParser` 扩展视频/音频/3D/文本终端输出；`NodeInfoDto` 与 `NodeCatalog` 新增读取 `output` 与输入类型元数据；`WorkflowModels` 新增 `WorkflowMode.AUDIO`/`THREE_D`/`OTHER`（`isNonImageMode`）与对应能力标签；`WorkflowCompatibilityAnalyzer`（v5）实现“末端节点 + `/object_info` 类型 + 关键词”三层识别并防止图生视频/图生 3D 被误判为图生图，对视频/音频/3D 文件输入与非生图工作流发出温和 `WARNING`（不拦截提交）；`WorkflowPage` 新增非生图提示横幅并在简单模式参数为空时引导「切换到高级模式」；`QueueModels` 与 `QueueMapper` 兼容解析 `outputs` 中 `gifs`/`videos`/`audio`/`3d`/`text` 及文件后缀推断至 `otherOutputs`，历史时间轴/画廊/详情卡片用摘要和电脑端提示替代「无图片」；同步更新 `WorkflowsScreen`、`ChatContextBuilder` 与 `COMFYUI_API.md`；补充 `WorkflowParserTest`、`WorkflowCompatibilityAnalyzerTest` 与 `QueueMapperTest`（184 suites / 1039 tests），`assembleDebug`、`lintDebug` 全通过（0 errors、改动文件 0 命中）；当前无在线模拟器且未接真实非生图服务端，实机链路待验证 |
| 2026-12-03 | V1.1 | 公开工作流兼容性加固（Flux/Qwen/视频/音频/Hy3D） | 已完成（待真机/实机验证） | 基于 35 份公开工作流审计结果完成兼容性升级：`WorkflowParser` 与 `WorkflowCompatibilityAnalyzer`（v6）新增 `Hy3DExportMesh`/`hy3d` 与 `EmptyLatentAudio` 等命名支持，且存在明确音频输出节点时不受未知潜空间节点误导为文生图；抽离 `ParameterKnownInputs.kt`（`ParameterDetector` 降至 485 行），新增支持分体采样（`RandomNoise`/`BasicScheduler`/`Flux2Scheduler`/`LTXVScheduler`/`SamplerCustom`/`KSamplerSelect`/`FluxGuidance`/`CFGGuider`）、现代生图与视频潜空间尺寸（`EmptySD3LatentImage`/`EmptyFlux2LatentImage`/`EmptyHunyuanLatentVideo`/`EmptyLTXVLatentVideo`/`WanImageToVideo`）、`TextEncodeQwenImageEdit` 提示词回溯、音频参数（`EmptyLatentAudio`/`EmptyAceStepLatentAudio`/`TextEncodeAceStepAudio`）与 `ControlNetApply`/`ImageOnlyCheckpointLoader`/`Dual~QuadrupleCLIPLoader`/`DiffControlNetLoader`（同步扩展 `ModelInputResolver`）；新增 8 项单测（184 suites / 1047 tests）及 35 份公开工作流复测全部 `apply` 通过/零校验报错 |
| 2026-12-03 | V1.1 | 历史相册/画廊多选锁定横滑翻页并支持滑动多选 | 已完成（模拟器验收通过） | `HistoryScreen` 对外同步 `onSelectionModeChange`，`TasksScreen` 在历史处于多选态时关闭 `HorizontalPager` 的 `userScrollEnabled` 防止误翻页到队列；`HistorySelectionPolicy` 新增 `applyDragRange`（基于起点快照支持正反向扩选/回退反选与只读主机过滤）；新增 `HistoryDragSelectModifier.kt`（按 `LazyGridState` 坐标命中测试与近邻容错、不以 `selectionMode` 重置手势、支持多选态横向直接滑选、非多选态长按无缝接续拖拽、以及上下边缘 56dp 自动平滑滚动），接入 `CompactAlbumView` 与 `GalleryGridView`；将 `copyPromptToClipboard` 迁至 `HistoryDialogs.kt` 保持 `HistoryScreen` 为 758 行（全仓 `<800` 行）；补充 3 项 `HistorySelectionPolicyTest`（184 suites / 1050 tests），`assembleDebug`/`lintDebug` 均通过，已在 `emulator-5554` 实测横向划选（`已选 3 项`）、反向划取消（`已选 0 项`）及退出后恢复翻页 |
| 2026-12-03 | V1.1 | 标准单模型工作流支持动态原生 LoRA 链（D-068 方案 A） | 已完成（模拟器验收通过） | 不修改原始 `api.json`，为唯一 `CheckpointLoaderSimple`/`UNETLoader` 的单主模型生图/视频工作流开放自由增删、排序与权重调整 LoRA：`WorkflowCompatibilityAnalyzer`（v7）接入 `DynamicLoraInjector.detectTarget`（严格排除 WeiLin/rgthree/CR 堆、双模型与音频/3D/文本流程），按是否消费 CLIP 槽位自动切换 `LoraLoader` / `LoraLoaderModelOnly`；`WorkflowModelOptionsController` 按需拉取 `/models/loras`；`LoraEditorPolicy`（`dynamic-lora`）统一呈现与编辑；提交、执行记忆、预设切换/保存、重试及历史/队列「回填工作流」全链路携带 `dynamicLoras`；`WorkflowLibraryService` 承接文件命名辅助，保持全仓所有文件 `<800` 行；新增 `DynamicLoraInjectorTest` 与 `LoraEditorPolicyTest` 用例（185 suites / 1056 tests），`assembleDebug`、`lintDebug` 与 `emulator-5554` 实测通过 |
| 2026-12-03 | V1.1 | 任务页「队列」分段标题计数实时刷新修复 | 已完成（模拟器验收通过） | 将 `TasksScreen` 顶部 `activeQueueCount` 从已卸载子页 `QueueScreen` 回调提升为直接订阅 `TaskManager.queueRemaining`，同时在 `TaskEventReducer` 监听 `ComfyEvent.Status`（含负值归一、与快照不一致兜底）、`Error` 与 `Interrupted` 触发静默 `/queue` 校准，并在 `TaskManager` 用 `queueStatusVersion` + `refreshPending` 避免长耗时 `/history` 刷新覆盖并发队列状态或漏掉挂起刷新；移除 `QueueScreen` 冗余 `onActiveCountChange` 回调；新增 `TaskEventReducerTest` 6 项单测（186 suites / 1062 tests），`assembleDebug`、`lintDebug`（0 errors）通过，并在 `emulator-5554` 停留在「历史」页实时实测 `队列` → `队列（2）` → `队列（1）` → `队列` 自动刷新 |
| 2026-12-03 | V1.1 | 历史图直发工作流、图片槽位从历史选图与缩略图预览 | 已完成（模拟器验收通过） | `ComfyImageUrlBuilder` 新增 `buildInputPreview` 支持解析原文件名、`subfolder` 及 `[output]/[temp]/[input]` 后缀；新增 `WorkflowImageSendPolicy`（优先匹配非蒙版主图像槽位并按图生图/重绘/超分/ControlNet/视频优先排序）；`WorkflowLibraryService`/`WorkflowRepository` 新增 `uploadImageFromUrl`/`uploadHistoryImage`，`PendingWorkflowRefillStore` 新增 `putImageSend` 携带待发图片与目标槽位；`WorkflowParameterFields` 为 `IMAGE` 槽位增加 `64dp` 缩略图预览与「相册选图 / 从历史选图」双入口并独立展示 `HistoryImagePickerDialog`；`HistoryLightboxDialog`、`HistoryImageActionSheet`、`HistoryDetailCards` 接入「发送到工作流」与 `HistorySendToWorkflowSheet`，同步抽离 `HistoryConfirmDialogs` 保持全仓源文件 `<800` 行；新增 `WorkflowImageSendPolicyTest` 并扩展 `ComfyImageUrlBuilderTest`/`PendingWorkflowRefillStoreTest`（187 suites / 1070 tests），`assembleDebug`、`lintDebug`（0 errors）及 `emulator-5554` 实机双向链路实测通过 |
| 2026-12-03 | V1.1 | 画幅比例预设与互换、历史搜索与收藏、蒙版自动载入原图及 PNG 导入 | 已完成（模拟器验收通过） | 新增 `ResolutionPresetPolicy` 与 `WorkflowParameters` 内 `ResolutionQuickBar`（支持 `1:1`、`2:3`、`3:4`、`9:16`、`4:3`、`16:9`、`512` 预设及同节点 W↔H 互换，接入 `WorkflowDetailViewModel.onBatchValueChange`）；新增 `HistoryFavoritesStore`、`HistorySearchPolicy` 与 `HistoryTopBarActions`（支持「收藏」筛选、多关键词搜索提示词/工作流/模型/采样器/文件名，并在时间轴/画廊/相册/大图/详情/操作菜单同步星标切换与金星角标，同时抽离 `HistoryHostBuilder.buildHostMaps` 保持 `HistoryScreen` 为 795 行 `<800`）；`MaskSourcePolicy.resolveInitialMaskImage` 在工作流已选定非蒙版原图时为 `MaskEditorDialog` 自动预载入原图（保留重做/换图能力）；新增 `PngWorkflowExtractor` 支持解析 PNG `tEXt`/`iTXt`/`zTXt` 内嵌 ComfyUI `prompt` 与 `workflow` 识别，`WorkflowLibraryService.import` 与 `WorkflowsScreen` 开放原图 PNG 直接导入（上限 25 MB）；新增 `ResolutionPresetPolicyTest`、`HistoryFavoritesStoreTest`、`HistorySearchPolicyTest`、`PngWorkflowExtractorTest` 并扩展 `MaskSourcePolicyTest`（191 suites / 1079 tests），`assembleDebug`、`lintDebug`（0 errors）及 `emulator-5554` 实机全链路验证通过 |
| 2026-12-03 | V1.1 | 预置基础工作流库（第 1 批）、模型自动匹配、内置彩色草图/色块画板与重绘幅度快捷档位 | 已完成（模拟器与真机级 ComfyUI 实测通过） | 新增 `BuiltinWorkflowCatalog`（预置 5 套 100% ComfyUI 原生工作流：`基础文生图`、`文生图 + 高清放大`、`图生图 / 色块草图重绘`、`局部重绘（蒙版 Inpaint）`、`单图高清放大`，其中 `Inpaint` 使用 `LoadImageMask(channel="red")` + `VAEEncodeForInpaint`，放大采用原生 `ImageScaleBy` 无外置放大模型依赖）、`BuiltinWorkflowModelMatcher`（自动跳过误放于 `checkpoints` 下的 SAM/Pose 等辅助权重，优先选择真实 SDXL/Illustrious 主模型，同步接入 `WorkflowModelOptionsPolicy` 对空白模型项自动填充）及 `BuiltinWorkflowSheet` 统一收纳进列表空状态与右下角「添加工作流」入口弹窗（可选「添加预置工作流」或「导入工作流」，`WorkflowAddChoiceSheet`）；新增手机端彩色草图/色块画板（`SketchStroke`、`SketchEditorPolicy`、`SketchBitmapRenderer` 含两遍盒式柔和色块模糊 `boxBlurPixels`、`SketchEditorDialog` 支持 6 种画布比例、5 种底色、14 色画笔、橡皮、撤销/重做/清空与直传底图）、采样组 `DenoisePresetPolicy` 与 `DenoiseQuickBar`（`微调 0.35` / `轻重绘 0.55` / `重绘 0.75` / `草图色块 0.85` / `重画 1.0`），并抽离 `WorkflowDetailPreviews` 保持全部源文件 `<800` 行；补充 `BuiltinWorkflowCatalogTest`、`BuiltinWorkflowModelMatcherTest`、`DenoisePresetPolicyTest`、`SketchEditorPolicyTest`、`SketchBitmapRendererTest` 并扩展 `WorkflowModelOptionsPolicyTest`（196 suites / 1092 tests），`assembleDebug`、`lintDebug`（total=30 errors=0 touched=0）通过，并在 `emulator-5554` 连接本机 ComfyUI（RTX 5060）实测跑通 5 套预置流程出图（`NekoPaint_Txt2Img_00001_.png`、`NekoPaint_Img2Img_00001_.png`、`NekoPaint_Inpaint_00001_.png`、`NekoPaint_Hires_00001_.png` 及 `单图高清放大` 界面检查） |
| 2026-12-04 | V1.1 | 预置进阶构图工作流（第 2 批）：四周扩图（Outpaint）可视化卡片与双区构图可视化布局 | 已完成（模拟器与真机级 ComfyUI 实测通过） | 扩充 `BuiltinWorkflowCatalog` / `BuiltinWorkflowTemplates` 至 7 套纯原生预置模板，新增「四周扩图（Outpaint）」（`LoadImage → ImagePadForOutpaint → VAEEncodeForInpaint`）与「双区构图（左右 / 上下）」（双 `CLIPTextEncode → ConditioningSetArea → ConditioningCombine` + 全局/区域标签区分）；`ParameterKnownInputs` 补充 `ImagePadForOutpaint` / `ConditioningSetArea` 语义与约束，`ParameterDetector` 扩展 `ConditioningCombine` 角色溯源；新增 `OutpaintLayoutPolicy` 与 `OutpaintVisualCard`（通过 `ImageDimensionReader` 读取原图尺寸，支持扩成 `16:9`/`9:16`/`1:1`、四周 `+128`/`+256`、归零、四方向 64px 步进及羽化快捷档，并叠加可视化扩图框预览）；新增 `AreaCompositionPolicy` 与 `AreaCompositionCard`（可视化双区画布预览、左右/上下切换、分割比例滑块与快捷比、交界柔和过渡、区域权重强度），并在 `WorkflowDetailViewModel.onBatchValueChange` 联动实现修改画布分辨率时自动重算区域坐标；抽离 `WorkflowQuickBars` 保持全仓改动文件 `<800` 行；补充 `OutpaintLayoutPolicyTest`、`AreaCompositionPolicyTest` 并扩展 `BuiltinWorkflowCatalogTest`（198 suites / 1102 tests），`assembleDebug`、`lintDebug`（total=31 errors=0）通过，并在 `emulator-5554` 连接本机 ComfyUI（RTX 5060）实测跑通「双区构图」（`NekoPaint_Area_00001_.png`）与「四周扩图」（`NekoPaint_Outpaint_00001_.png`） |
| 2026-12-04 | V1.1 | 草图画板自定义 HSV 调色盘、笔刷透明度与预置工作流「分体 Diffusion」切换（方案 A） | 已完成（模拟器与真机级 ComfyUI 实测通过） | 预置工作流弹窗（`BuiltinWorkflowSheet`）顶部新增「单文件底模（SDXL / ILL / Pony）」与「分体 Diffusion（Anima / Qwen / MOSS）」双档切换，不扩卡数量且按架构区分后缀（`*.diffusion.json` / `（Diffusion）`）；新增 `BuiltinWorkflowArchitecture` 动态将 `CheckpointLoaderSimple` 拆分为 `UNETLoader + CLIPLoader + VAELoader` 并重连节点槽位、设为 `euler / simple / cfg 4.0`（保留扩图/重绘步数与降噪），`ParameterKnownInputs` 补齐 `UNETLoader.weight_dtype` 与 `CLIPLoader.type`，`BuiltinWorkflowModelMatcher` 与 `WorkflowModelOptionsPolicy` 新增 UNet/CLIP/CLIP 类型/VAE 自动匹配（支持 Anima `stable_diffusion` + `qwen_3_06b_base` + `qwen_image_vae`、Qwen `qwen_image` 与 MOSS `moss_image`/`qwen_image` 兜底，跳过 `pixel_space` 与优先根路径去重）；草图画板新增 `SketchStroke.alpha`、`SketchBitmapRenderer` 透明度绘制、独立 `SketchColorPickerDialog`（纯 Kotlin `SketchColorMath` HSV/RGB 互转、色相/饱和度/明度条 + 6 个同色系深浅推荐色）及「调色盘」入口、最近 4 个自定义色板、画笔「不透明度（15%–100%）」滑块；全部改动文件 `<800` 行（`WorkflowRepository` 769、`SketchEditorDialog` 727），新增/扩展 `BuiltinWorkflowCatalogTest`、`BuiltinWorkflowModelMatcherTest`、`WorkflowModelOptionsPolicyTest` 与 `SketchColorMathTest`（`199 suites / 1108 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（total=31 errors=0 touched=0）通过，已在 `Medium_Phone_API_37.0` 模拟器（`emulator-5554`）+ 本地 ComfyUI `0.27.0`（RTX 5060）实测跑通 Anima `基础文生图（Diffusion）`（`NekoPaint_Txt2Img_00002_.png`）与自选色块半透明涂鸦上传 `图生图 / 色块草图重绘（Diffusion）`（`NekoPaint_Img2Img_00008_.png`） |
| 2026-12-04 | V1.1 | 提示词编辑器新增「复制」与「清空（二次确认）」快捷操作 | 已完成（模拟器验收通过） | 抽离 `PromptEditorInputCard.kt`（243 行，`PromptEditor.kt` 降至 775 行 `<800` 行）并接入提示词输入区底栏左对齐「复制」/「清空」胶囊按钮（带 `minimumInteractiveComponentSize` 触控热区、空态置灰禁用与 `已复制` 1.6s 高亮反馈）；`PromptCommaNormalizer` 新增 `cleanPromptForOutput` 统一纠偏中英文逗号及裁剪多余首尾逗号与空白，供「完成」与剪贴板复制复用；点「清空」弹出 `NekoConfirmDialog` 二次确认防误触；补充 `PromptCommaNormalizerTest` 2 项单测（`199 suites / 1110 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（`total=31 errors=0 touched=0`）通过，已在 `Medium_Phone_API_37.0`（`emulator-5554`）实测复制写入系统剪贴板与二次确认清空至空态 |
| 2026-12-04 | V1.1 | 标准文生图按需挂载动态参考图（D-069 方案 A，高级添加 + 简单控卡） | 已完成（模拟器与真机级 ComfyUI 实测通过） | 为标准单采样器文生图开放按需动态「参考图（色块 / 底图）」外挂，未添加时简单模式零占位，从高级模式顶部点「添加参考图（色块 / 底图）」后即在简单与高级模式同步展示 `DynamicReferenceImageCard`（支持顶部开关临时暂停回原纯文生图、彻底移除、相册/历史/草图画板三入口、重绘幅度快捷档与滑块）；新增 `DynamicReferenceImageInjector` 在提交期临时注入 `LoadImage → ImageScale(lanczos, center crop 8px 对齐画布防手机大图爆显存) → VAEEncode` 并接管采样器 `denoise`，不修改磁盘原始 `api.json`；`WorkflowCompatibilityAnalyzer` 升至 `CURRENT_VERSION = 8`，持久化打通 `WorkflowTemplate`、`WorkflowPreset`、`TaskRecord`、执行回写、`resubmit`/`retryUnknown` 与 `PendingWorkflowRefillStore`，抽离 `WorkflowReferenceController` 保持全仓 19 个改动/新建文件均 `<800` 行（`WorkflowTemplateStore` 785、`WorkflowRepository` 781、`WorkflowDetailViewModel` 781、`WorkflowParameters` 741）；新增 `DynamicReferenceImageInjectorTest` 并扩展 `WorkflowParameterValidatorTest`（`200 suites / 1114 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（`total=32 errors=0`）通过，已在 `emulator-5554` + 本地 ComfyUI `0.27.0`（Anima `基础文生图（Diffusion）`）实测跑通开启参考图草图重绘出图（`NekoPaint_Txt2Img_00003_.png`，图内含 `LoadImage/ImageScale/VAEEncode`）、开关暂停纯文生图出图（`NekoPaint_Txt2Img_00004_.png`）及一键移除卡片；决策已记录至 `DECISIONS.md` D-069 |
| 2026-12-04 | V1.1 | 预设切换未保存提醒与草图画板跟随比例、缩放平移及现有底图编辑（仅模糊笔迹） | 已完成（模拟器验收通过；双指多点手势待真机手指实测） | 预设弹窗（`WorkflowPresetDialog`）在 `dirty` 时切换或恢复预设前新增三选项确认框（「保存并切换」/「放弃并切换」/「取消」，经 `WorkflowDetailScreen` 串联 `onSaveAndSelectPreset`）；`SketchEditorPolicy.resolveCanvasOptions` 配合 `ResolutionPresetPolicy.findWidthHeightPair` 与 `ImageDimensionReader` 让画板默认按「已有底图宽高 → 工作流宽高节点 → 2:3 默认」确定比例；抽离 `SketchCanvasStage.kt`（354 行）承载外层坐标逆映射与内层 `graphicsLayer` 缩放平移（`1.0x–4.0x` + 悬浮「1.0x 重置」胶囊）及离屏透明笔迹层（`BlendMode.Clear` 橡皮不抹除原图，开启「柔和色块」仅模糊笔迹）；`WorkflowLibraryService` / `WorkflowRepository` 新增 `downloadImageBitmap`、`SketchBitmapRenderer.render(..., baseImage)` 新增预乘 Alpha 盒式模糊 `boxBlurPremultipliedArgb` 保持底层原图清晰、`SketchEditorDialog` 接入「原图」与纯色底板切换并贯通 `WorkflowImageController` / `WorkflowDetailViewModel` 合成上传（全仓改动文件均 `<800` 行，`WorkflowDetailViewModel` 790、`WorkflowRepository` 769、`SketchEditorDialog` 706）；扩展 `SketchEditorPolicyTest` 与 `SketchBitmapRendererTest`（`200 suites / 1116 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（`total=32 errors=0`）通过，已在 `emulator-5554` + ComfyUI `0.27.0` 实测预设未保存保存切换、画布跟随工作流 `1:1` 比例、自动载入现有底图「原图」+ 仅模糊新增红笔迹（`nekopaint_1796381658634_sketch.png` 上传回显清晰）；双指多点触控缩放手势受限于单指 ADB 注入待真机实测 |
| 2026-12-04 | V1.1 | 工作流列表固定顶栏筛选、通用垂直滚动条与预置工作流跨架构多选批量添加 | 已完成（模拟器验收通过） | 新增 `NekoVerticalScrollbar.kt`（`155` 行，`computeLazyScrollbarMetrics` + `Modifier.nekoVerticalScrollbar`，不可滚动时隐藏，滚动显示、静止约 900ms 延迟淡出）及 `NekoVerticalScrollbarTest`；`WorkflowsScreen.kt`（`656` 行）将分类筛选芯片栏固定于列表顶部并随 `canScrollBackward` 显示分隔线、切换分类回顶，并在右侧挂载垂直滚动条（底部预留 `88dp` 避让悬浮按钮）；`BuiltinWorkflowSheet.kt`（`767` 行）与 `WorkflowsViewModel.kt`（`761` 行）升级为支持跨「单文件底模 / 分体 Diffusion」累计勾选、右上角一键「全选未添加 / 全选本页 / 取消本页」及底部确认「添加 (N)」（单选直达详情，多选 `addBuiltinWorkflows` 批量写入并停留列表展示汇总）；补充 `BuiltinWorkflowSelectionPolicyTest`（全仓共 `202 suites / 1125 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（`total=32 errors=0 touched_hits=0`）通过，已在 `emulator-5554` 实测列表下滑顶栏固定与滚动条同步、预置弹窗跨架构全选/取消与双选批量添加提示「已添加 2 个预置工作流」 |
| 2026-12-04 | V1.1 | 全应用其余长列表与网格统一接入静止淡出垂直滚动条 | 已完成（模拟器验收通过） | `NekoVerticalScrollbar.kt`（`300` 行）抽离共用 `rememberScrollbarAlpha` / `computeScrollbarMetricsFromUnits` / `drawScrollbarThumb`，新增 `computeLazyGridScrollbarMetrics` 与 `Modifier.nekoVerticalScrollbar(LazyGridState)` 重载（按可见行高汇总估算，兼容带跨列日期头的网格列表）；统一接入队列（`QueueScreen.kt` 686 行）、历史时间轴（`HistoryList.kt` 472 行）、历史画廊 2 列与相册 3 列网格（`HistoryGridViews.kt` 615 行）、历史详情（`HistoryDetailScreen.kt` 627 行）、工作流详情参数列表（`WorkflowParameters.kt` 749 行）、历史选图网格弹窗（`HistoryImagePickerDialog.kt` 155 行）、LoRA 选择弹窗（`LoraPickerDialog.kt` 583 行）、提示词词库（`PromptLexiconScreen.kt` 523 行）与 Neko I 对话页（`ChatScreen.kt` 606 行），所有改动文件均 `<800` 行；扩展 `NekoVerticalScrollbarTest` 覆盖网格滚动条计算（全仓共 `202 suites / 1127 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（`total=32 errors=0`，无新增 Lint 问题）通过，并在 `emulator-5554` 实测历史时间轴、历史 2 列画廊网格及工作流详情参数列表滑动显现与静置约 1.6s 自动淡出效果正常 |
| 2026-12-04 | V1.1 | 列表滚动帧率与冷启动/切页加载性能优化 | 已完成（模拟器验收通过） | 优化滚动条重排：`NekoVerticalScrollbar.kt`（`307` 行）将 `alpha` 动画状态推迟至 `drawWithContent` 绘制阶段读取，并使用 `derivedStateOf` 监听可滚动状态；消除缩略图子组合掉帧：`HistoryDialogs.kt`（`698` 行）与 `HistoryImagePickerDialog.kt`（`154` 行）改用 `AsyncImage` + `ImageRequest.Builder.size(...)` 下采样加载（时间轴 118dp 与 3 列相册 `384px`、2 列画廊 `512px`、历史选图 `360px`）并在 `HistoryList.kt`（`477` 行）/ `HistoryGridViews.kt`（`620` 行）以 `remember` 缓存可见图集与 `HistoryMetadataExtractor.extract`；消除工作流切页重复读盘与强拉目录：新增 `WorkflowTemplateProfileCache.kt`（`74` 行）接入 `WorkflowTemplateStore.kt`（`777` 行），按 `profile.json`/`api.json` 文件签名缓存并在写/删时失效，`WorkflowRepository.kt`（`769` 行）的 `refreshAllCompatibility()` 改用 `loadCatalog(force = false)` 复用 `NodeCatalogCache`；`AppContainer.kt`（`263` 行）将非首屏服务改用 `by lazy` 按需初始化。补充 `WorkflowTemplateProfileCacheTest`（全仓共 `203 suites / 1129 tests`，0 失败 0 跳过），`:app:assembleDebug`、`:app:lintDebug`（`total=32 errors=0 touched_hits=0`）通过，`emulator-5554` 实测 `dumpsys gfxinfo`：`95th` 帧耗时 `46ms → 36ms`、`99th` `150ms → 65ms`、`Missed Vsync` `9 → 1` |
| 2026-12-04 | V0.1.0-beta | 版本调整至 `0.1.0-beta`（`versionCode = 3`）并完成正式签名 Release（R8 压缩）打包与模拟器烟测 | 已完成（模拟器 R8 烟测通过） | 更新 `app/build.gradle.kts` 为 `versionCode = 3`、`versionName = "0.1.0-beta"`，启用用户自建 `.jks` 正式签名完成 `:app:assembleRelease` 与 `lintVitalRelease`，产出 `app/build/outputs/apk/release/app-release.apk`（`3.74 MB`，`3,923,824 bytes`，较 `19.99 MB` Debug 包缩减约 `81.3%`）。在 `emulator-5554` 卸载签名不同的 Debug 包后全新安装 Release 包，实测添加 `http://127.0.0.1:8188/` 在线（ComfyUI `0.27.0` / RTX 5060）、「设置 → 诊断与关于」显示版本 `0.1.0-beta」、预置多选批量添加 2 套分体 Diffusion 工作流并打开详情解析无异常、`dumpsys gfxinfo` 测得历史时间轴与 2 列「仅成图」画廊滚动 `90th = 27ms` / `95th = 34ms` / `99th = 48ms` / `Missed Vsync = 0` / `Slow bitmap uploads = 0`，`logcat` 无任何 `AndroidRuntime` 崩溃 |
| 2026-12-07 | V0.1.0-beta.2 | 修复外部导入工作流动态参考图分辨率锁死 `1024×1024` 与草图画板未自动绑定比例并发布 `v0.1.0-beta.2`（`versionCode = 4`） | 已完成（真机覆盖安装验收通过） | 修复 `DynamicReferenceImageInjector` 对潜空间上游连线直接透传 `ImageScale` 并兼容浮点标量避免静默回退 `1024`；升级 `ParameterDetector.resolveUpstreamScalar` 区分 `width`/`height` 优先名，避免单上游比例节点输入混淆；升级 `ResolutionPresetPolicy.findWidthHeightPair` 优先潜空间节点并支持 `upstreamNodeId`/`upstreamInput` 连线配对；`WorkflowDetailScreen` 与 `SketchEditorPolicy` 兼容浮点字符串并在已有底图时同步保留自定义工作流比例选项。新增 4 组单元测试（`203 suites / 1132 tests`，`lintDebug` 0 errors），正式签名 Release 包经真机覆盖安装与外部工作流实测通过 |
| 2026-12-24 | V0.1.1-beta | 全屏 MD3 沉浸画板、差分扩散局部重绘羽化、工作流置顶与最近使用排序、应用内更新检查下载并发布 `v0.1.1-beta`（`versionCode = 5`） | 已完成（真机覆盖安装多轮验收通过） | 内置局部重绘升级为 `DifferentialDiffusion + VAEEncode + SetLatentNoiseMask + ImageCompositeMasked` 链路并支持 3 档蒙版边缘羽化；修复缩放平移后画笔落点偏移；新增 `DESIGN.md`（MD3 规范），将草图与蒙版画板重构为对齐官方 `FloatingToolbarTokens`、`Material Icons`、全顶无边界暗角与 M3 Expressive 弹簧动效的全屏画板，支持离屏均匀遮罩与反选实时预览及与历史灯箱一致的缩放/轻点显隐；工作流列表新增「置顶优先 + 最近使用倒序」排序（`WorkflowTemplateSortPolicy`）；新增 GitHub Releases 应用内静默（24h 冷却）/手动检查更新与带进度条 APK 下载、`FileProvider` 安装及未知来源权限引导；将 `DECISIONS.md` 转为本地私有不再公开。全仓单测 `206 suites / 1144 tests`、`lintDebug` 0 errors、真机实测与签名 Release 打包通过 |
| 2026-11-05 | 验收 | Android 8/9 权限 | 已完成 | API 28：拒绝显示说明+设置入口；允许后保存成功；重复保存生成 `(1)` |
| 2026-11-04 | V0.0 | 验证失败/上传/重连 | 未开始 | 中断与队列删除已验证；失败/重连仍待验证 |

> 每次任务结束追加一行；不要删除历史记录。

---

## 12. 阶段门禁（Definition of Ready / Done）

### 进入下一阶段前必须满足

- [ ] 当前阶段验收清单全部通过
- [ ] 没有阻塞级 bug
- [ ] 文档已更新
- [ ] 用户已确认演示
- [ ] 下一阶段范围已确认，无“待定但先做”

### 每个任务的完成定义

见 `AGENTS.md` 第 8 节。

---

## 13. 变更控制

- 新增功能：先改 `REQUIREMENTS.md`（编号、优先级、验收），再排入阶段。
- 技术方案变化：新增 `DECISIONS.md` ADR，说明背景、选项、结论、影响。
- 接口认知变化：更新 `COMFYUI_API.md` 的验证状态与 fixtures。
- 阶段调整：更新本文件总览与进度日志，并说明原因。

---

## 14. 下一步

当前进度：V0.5c 工作流兼容性分析完成；V0.5a 模型列表、V0.5b 多服务器、临时预览图过滤、图片/蒙版上传、单图蒙版画布、真实 inpaint 验收、真实飞行模式断网测试、模板管理、历史分页与清理、主题切换与诊断导出均已完成。
剩余：视觉打磨与 V1.0 测试/发布准备。

建议按以下顺序继续：

1. 统一视觉打磨（空/错状态、骨架屏、图标体系、触觉反馈）。
2. V1.0：测试补齐、Performance/无障碍检查。
3. Release 构建、R8、签名、隐私说明与发布准备。
