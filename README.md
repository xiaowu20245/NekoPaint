# NekoPaint

一个面向局域网直连 Windows 端 **ComfyUI** 的 Android Jetpack Compose 客户端，用于在手机上管理服务器状态、编排工作流与草图重绘、监控生成队列与历史画廊，并保存生成原图。

## 版本信息

| 项目 | 当前值 |
| --- | --- |
| 当前版本 | `0.1.1-beta`（`versionCode = 5`） |
| 支持系统 | Android 8.0+（`minSdk = 26` / `targetSdk = 37`） |
| Release 包体 | 约 `3.80 MB`（已开启 R8 代码与资源压缩） |
| 通信方式 | 局域网直连 ComfyUI HTTP / WebSocket API |
| 开源协议 | [GPL-3.0](LICENSE) |

---

## 核心功能

### 1. 多服务器管理
- 支持添加与切换多个局域网 ComfyUI 服务器，实时查看连接延迟、GPU 与显存占用。
- 支持一键释放显存，并按服务器独立隔离存储工作流模板、历史记录索引与设置状态。

### 2. 工作流与内置模板
- **内置 7 套纯原生 ComfyUI 预置工作流**：基础文生图、文生图 + 高清放大、双区构图、图生图 / 色块草图重绘、局部蒙版重绘、四周扩图、单图高清放大。
- **双架构支持**：支持「单文件底模（Checkpoint，适配 SDXL / Illustrious / Pony）」与「分体 Diffusion（Split Diffusion，适配 Anima / Qwen / MOSS）」切换、自动匹配当前服务器可用模型，并支持跨架构多选批量添加。
- **灵活导入与排序**：支持导入 ComfyUI `Export (API)` 格式 JSON 与含元数据的 ComfyUI 原图 PNG（单选/批量），列表支持**置顶优先 + 最近使用倒序**排序。
- **参数与节点管理**：支持动态 LoRA 增删改与权重调节、高级参数搜索，以及基于 `/object_info` 的节点缺失检测与安装指引。

### 3. 手机端创作与可视化编辑
- **全屏沉浸式画板（草图 / 蒙版）**：采用 Material Design 3 Floating Toolbar + Companion FAB 全屏工作台设计，支持交互式渐变取色、笔刷粗细实时预览、边缘羽化（硬边/柔和/强羽化）、蒙版均匀遮罩与反选实时预览，内置局部重绘采用 `DifferentialDiffusion + SetLatentNoiseMask + ImageCompositeMasked` 高融合原生链路。
- **多样化图像控制**：支持标准文生图按需动态添加参考图、单图蒙版涂抹重绘、四周扩图边界调节与双区构图可视化设置卡片。

### 4. 提示词与参数体验
- 内置基础词库并支持导入外部 CSV / JSON 词表，支持跨工作流全局标签组（`#组名` 语法展开）、快捷复制与清空二次确认。
- 提供常用画幅比例与重绘幅度快捷档位，支持参数预设保存与切换（切换前若存在未保存修改会提示保护）。

### 5. 任务队列与历史画廊（底部「任务」页）
- **队列与实时预览**：展示运行与排队状态，通过 WebSocket 接收实时采样预览，支持断线指数退避重连及异常自动轮询降级。
- **三视图历史画廊**：支持时间轴、2 列画廊、3 列相册三视图切换，支持多关键词搜索与收藏筛选。
- **结果复用与导出**：支持一键保存原图至手机相册 `Pictures/NekoPaint`、系统分享，以及从历史作品一键回填工作流参数或再次生成。

### 6. Neko I 助手（可选）
- 默认关闭且不主动联网。
- 用户自行配置兼容 OpenAI 协议的第三方 AI 服务后，可使用 Chat / Agent 模式、本地只读工作流与状态查询工具、视觉看图分析以及本地多会话保存。

---

## 快速开始

### 1. 安装客户端
- 可从 GitHub Releases 下载已签名的 `app-release.apk` 直接安装，或参考下文「[从源码构建](#从源码构建)」自行打包。

### 2. 配置 Windows 端 ComfyUI
1. 使用允许局域网访问的监听参数启动 ComfyUI：
   ```powershell
   python main.py --listen 0.0.0.0 --port 8188
   ```
2. 在 Windows 防火墙中放行入站 TCP `8188` 端口（或当前实际监听端口）。
3. 确保手机与电脑处于同一局域网，在手机浏览器访问 `http://<电脑局域网IP>:8188/system_stats`，确认可正常返回 JSON。
4. 打开 NekoPaint 底部「服务器」页，填写服务器地址并点击测试连接。

> **模拟器联调提示**：使用 Android 模拟器访问宿主机上的 ComfyUI 时，可直接填写 `http://10.0.2.2:8188`；也可以在宿主机执行 `adb reverse tcp:8188 tcp:8188` 后填写 `http://127.0.0.1:8188`。

---

## 安全与隐私说明

- **局域网明文 HTTP 风险**：当前 ComfyUI 默认不开启认证且通常以 HTTP 提供服务，NekoPaint 仅建议在可信的个人/家庭局域网环境中使用，并在界面内提示明文传输风险。
- **Neko I 第三方 AI 数据边界**：
  - 默认处于关闭状态，未配置前不会向任何第三方服务发送数据；
  - 首次发送及每次切换服务地址（origin）前，均会弹窗说明发送范围并等待用户显式确认；
  - 仅允许通过 `HTTPS` 连接公网 AI 服务；私网 / 局域网 / `.local` 明文 HTTP 必须由用户在界面内显式确认后才允许连接；
  - API Key 与服务 origin 绑定保存，切换服务地址时自动隔离并清空旧 Key；
  - 发送前会对本地路径与敏感地址执行脱敏处理，Release 构建不输出提示词正文与图片内容日志。

---

## 从源码构建

### 环境要求

| 组件 | 版本 / 要求 |
| --- | --- |
| JDK | 17 |
| Android SDK | Platform 37 / Build Tools 36.0.0 |
| Android Gradle Plugin | `9.3.1` |
| Gradle Wrapper | `9.7.0`（Kotlin `2.4.21` 官方适配上限为 Gradle `9.7`，请勿单独升级至 `9.8.x`） |
| Kotlin | `2.4.21` |
| Compose BOM | `2026.09.00` |
| `minSdk` / `targetSdk` | `26` / `37` |

### 常用构建与检查命令（Windows PowerShell）

```powershell
# 构建 Debug APK
.\gradlew.bat :app:assembleDebug

# 运行本地单元测试
.\gradlew.bat :app:testDebugUnitTest

# 运行 Android Lint 检查
.\gradlew.bat :app:lintDebug

# 构建 Release APK
.\gradlew.bat :app:assembleRelease
```

### Release 签名说明
- 仓库根目录提供了 `keystore.properties.example` 模板（包含 `storeFile`、`storePassword`、`keyAlias`、`keyPassword` 字段）。
- 如需构建正式签名包，请将其复制为本地 `keystore.properties` 后填入签名信息，再执行 `.\gradlew.bat :app:assembleRelease`。
- `keystore.properties` 已被 `.gitignore` 忽略，**切勿提交到仓库**；若本地缺少该文件，构建任务会生成未签名 Release APK。

---

## 项目结构与工程文档

### 代码目录结构

核心源码位于 `app/src/main/java/io/github/xiaowu20245/nekopaint/`，遵循单向依赖分层（`feature -> data -> core`），底部主导航为 **服务器、工作流、任务（队列 / 历史）、设置**：

```text
app/src/main/java/io/github/xiaowu20245/nekopaint/
├── core/         # 跨层模型、网络契约、存储封装、图像处理、安全脱敏、工作流解析与通用 UI
├── data/         # 数据映射、操作执行器与 Repository 实现
├── di/           # 手动依赖注入容器（AppContainer）
├── feature/      # Compose 页面与 ViewModel（server / workflow / generate / queue / history / chat / settings 等）
└── navigation/   # 应用入口与底部主导航路由（NekoPaintApp / NekoPaintNavHost）
```

### 工程文档索引

- [PRODUCT.md](PRODUCT.md)：产品定位、目标用户与范围边界
- [REQUIREMENTS.md](REQUIREMENTS.md)：功能需求与验收标准
- [ARCHITECTURE.md](ARCHITECTURE.md)：技术方案、模块分层与数据流设计
- [DESIGN.md](DESIGN.md)：Material Design 3 设计规范与主题令牌落地
- [COMFYUI_API.md](COMFYUI_API.md)：ComfyUI 接口契约与真机实测记录
- [ROADMAP.md](ROADMAP.md)：开发阶段、进度与风险跟踪
- [AGENTS.md](AGENTS.md)：仓库协作规范与工程约束

---

## 开源协议

本项目基于 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 协议开源。你可以自由使用、修改与再分发本软件；如果基于本项目进行修改并分发衍生版本，须同样以 GPL-3.0 协议公开对应源码。
