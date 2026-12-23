# DESIGN.md — Material Design 3（MD3）设计规范与 NekoPaint 落地手册

> 本文档整理自 Google 官方 **Material Design 3（M3）** 与 **Jetpack Compose Material 3** 规范，并映射到 NekoPaint 现有的代码令牌（`core/ui/theme/`），供后续新页面设计与 UI 返工直接对照使用。
>
> **官方来源**：
> - Material Design 3 官方规范：https://m3.material.io/
> - Jetpack Compose Material 3 指南：https://developer.android.com/develop/ui/compose/designsystems/material3

---

## 1. 核心原则（MD3 思维）

1. **色阶分层替代厚重阴影**：M3 用 5 级 `surfaceContainer` 浅深色调区分层次，而不是堆叠重阴影或双层边框。
2. **语义角色配对（Role Pairing）**：背景色必须和对应的 `on*` 前景色配对使用（如 `primaryContainer` 配 `onPrimaryContainer`），禁止硬编码裸色值，确保浅色、深色与 Android 12+ 动态取色（Dynamic Color）下都满足对比度要求。
3. **单一视觉重点**：同一屏内只保留 1 个高强调主操作（`Filled Button` / `FAB`），其余操作按重要度逐级降档。
4. **系统一致性与无障碍前置**：所有可点击元素触控热区 ≥ `48×48dp`，字号使用 `sp` 随系统缩放，全屏弹窗同步系统栏图标对比度。

---

## 2. 色彩系统（Color Roles & Surface Hierarchy）

### 2.1 官方颜色角色分工

| 角色族 | 典型角色 | 用途 |
| --- | --- | --- |
| **Primary（主色）** | `primary` / `onPrimary`<br>`primaryContainer` / `onPrimaryContainer` | 核心主操作按钮、选中态指示、FAB、高强调状态胶囊 |
| **Secondary（辅色）** | `secondary` / `onSecondary`<br>`secondaryContainer` / `onSecondaryContainer` | 次级按钮（Filled Tonal）、筛选芯片（FilterChip）选中态、导航选中指示 |
| **Tertiary（第三色）** | `tertiary` / `onTertiary`<br>`tertiaryContainer` / `onTertiaryContainer` | 互补强调、徽章区分、次要高亮 |
| **Error（错误色）** | `error` / `onError`<br>`errorContainer` / `onErrorContainer` | 校验错误、危险删除操作、失败提示横幅 |
| **Outline（描边）** | `outline` / `outlineVariant` | `outline` 用于输入框/OutlinedButton 边框；`outlineVariant` 用于轻分隔线、弱边界 |

### 2.2 官方五级 `surfaceContainer` 表面层级（核心！）

M3 推荐使用以下 5 级容器角色替代旧版纯靠 `elevation` 叠半透明遮罩的做法：

| 官方角色 | 强调度 | 推荐场景 | NekoPaint Light | NekoPaint Dark |
| --- | --- | --- | --- | --- |
| `surface` / `background` | 页面底板 | 页面背景 | `#F8F9FC` | `#111318` |
| `surfaceContainerLowest` | 最低 | 纯白输入块、画布衬底、弱化底槽 | `#FFFFFF` | `#14161D` |
| `surfaceContainerLow` | 低 | 轻量分组区、次级信息条 | `#F2F3F8` | `#191B22` |
| `surfaceContainer` | **默认** | 标准 Filled 卡片、底部工具栏、导航栏 | `#ECEEF5` | `#1D2028` |
| `surfaceContainerHigh` | 高 | 突出卡片、弹窗/对话框（Dialog）、底部表单 | `#E6E8F0` | `#272A34` |
| `surfaceContainerHighest` | 最高 | 顶部浮层、下拉菜单、未选中紧凑胶囊、图片占位底色 | `#E0E2EC` | `#323541` |

### 2.3 NekoPaint 主题实现映射
- **源码位置**：[Theme.kt](app/src/main/java/io/github/xiaowu20245/nekopaint/core/ui/theme/Theme.kt)、[Color.kt](app/src/main/java/io/github/xiaowu20245/nekopaint/core/ui/theme/Color.kt)
- **默认品牌色**：柔和雾蓝（Light Primary `#4F63AC` / Dark Primary `#B8C6FF`），Android 12+ 支持 `dynamicColor` 动态取色开关。
- **扩展状态色（`NekoTheme.colors`）**：`success` / `warning` / `danger` / `info` 及其 `Container` / `on*Container`（用于服务器在线状态、风险提醒、任务状态徽章）。
- **禁止项**：不要在 `feature/` 页面硬编码 `Color(0xFF...)`（画板专用笔刷/蒙版色板除外）；不要在卡片内套另一张高对比描边卡片（遵循 D-059 单层 tonal Surface 原则）。

---

## 3. 排版字阶（Typography Scale）

### 3.1 官方 M3 基准字阶（15 级，单位 `sp`）

| 角色 | Large | Medium | Small | 官方用途 |
| --- | --- | --- | --- | --- |
| **Display** | `57 / 64` (400) | `45 / 52` (400) | `36 / 44` (400) | 大屏主视觉数字、引导封面（手机工具类较少用） |
| **Headline** | `32 / 40` (400) | `28 / 36` (400) | `24 / 32` (400) | 大页头、模态大标题、关键数据突出 |
| **Title** | `22 / 28` (400) | `16 / 24` (500) | `14 / 20` (500) | TopAppBar 标题、分组标题、卡片标题 |
| **Body** | `16 / 24` (400) | `14 / 20` (400) | `12 / 16` (400) | 正文段落、列表说明、辅助说明文案 |
| **Label** | `14 / 20` (500) | `12 / 16` (500) | `11 / 16` (500) | 按钮文字、Tab、Chip、时间戳、微标签 |

### 3.2 NekoPaint 排版映射（[Type.kt](app/src/main/java/io/github/xiaowu20245/nekopaint/core/ui/theme/Type.kt)）
- 优先使用 `MaterialTheme.typography.*`（已定制 `titleLarge 20/28`、`titleMedium 16/24`、`titleSmall 14/20`、`bodyMedium 14/20`、`bodySmall 12/16`、`labelSmall 11/16`）。
- 节点 ID、Prompt ID、URL、数值读数、JSON 源码使用 **`NekoMonoSmall`**（`FontFamily.Monospace`, `12sp / 18sp`）。
- 仅在紧凑标签或特殊等宽覆写场景使用 `NekoFontSize`（`micro 10sp` ～ `display 20sp`），不直接在 UI 写裸 `13.sp`。

---

## 4. 形状与圆角（Shape Scale）

### 4.1 官方 M3 圆角刻度

| 官方级别 | 基准圆角 | 典型组件 |
| --- | --- | --- |
| **None** | `0dp` | 全屏容器、全宽分隔条 |
| **Extra Small** | `4dp` | 菜单项高亮、小提示条、输入框局部圆角 |
| **Small** | `8dp` | Chip（芯片）、小缩略图、辅助按钮 |
| **Medium** | `12dp` | 标准卡片、中号输入框、列表子容器 |
| **Large** | `16dp`（M3 Expressive 扩展至 `20dp`） | 大卡片、FAB、底部面板顶角 |
| **Extra Large** | `28dp` | 对话框（AlertDialog）、ModalBottomSheet 顶角 |
| **Full** | `50%` / `999dp` | 胶囊按钮、SearchBar、状态徽章、分段胶囊 |

### 4.2 NekoPaint 圆角令牌（[Tokens.kt](app/src/main/java/io/github/xiaowu20245/nekopaint/core/ui/theme/Tokens.kt)）
- `NekoRadius`：`xxs (4dp)`、`xs (6dp)`、`sm (8dp)`、`smPlus (10dp)`、`md (12dp)`、`mdPlus (14dp)`、`lg (16dp)`、`xl (24dp)`、`pill (999dp)`。
- `NekoShape`：`small (9dp)` 紧凑分段/预设胶囊、`medium (18dp)` 卡片、`large (20dp)` 大容器、`pill (50%)` 胶囊。
- **规则**：嵌套圆角遵循“内圆角 ≈ 外圆角 − 内边距”，避免外小内大造成视觉生硬。

---

## 5. 布局、间距与层级（Layout & Elevation）

### 5.1 官方窗口断点（Window Size Classes）
- **Compact**：宽 `< 600dp`（竖屏手机，NekoPaint 当前主力形态）→ 单列流式布局、底部 `NavigationBar`、边距 `16dp`。
- **Medium**：`600dp – 839dp`（折叠屏 / 竖屏平板）→ 可升级为 `NavigationRail`、双栏网格。
- **Expanded**：`≥ 840dp`（横屏平板 / 桌面）→ 列表-详情双栏（List-Detail）。

### 5.2 间距基准（4dp / 8dp 网格）与 NekoPaint 令牌
见 [Tokens.kt](app/src/main/java/io/github/xiaowu20245/nekopaint/core/ui/theme/Tokens.kt) 的 `NekoSpacing`：
- 页面水平边距：`pagePaddingHorizontal = 16.dp`，垂直边距：`pagePaddingVertical = 12.dp`。
- 卡片间距：`cardGap = 12.dp`；卡片内边距：`cardPadding = 16.dp`（紧凑卡片 `cardPaddingCompact = 12.dp`）。
- 区块间距：`sectionGap = 20.dp`；底部有悬浮按钮（FAB）时列表底部预留 `bottomFabClearance = 96.dp`。

### 5.3 官方静息高度（Elevation Levels）

| 级别 | 数值 | 适用组件 | NekoPaint 令牌 |
| --- | --- | --- | --- |
| Level 0 | `0dp` | 背景、Filled/Outlined 卡片、列表、未滚动 TopAppBar | `NekoElevation.level0` |
| Level 1 | `1dp` | Elevated 卡片、ModalBottomSheet、Banner | `NekoElevation.level1` |
| Level 2 | `3dp` | 滚动后 TopAppBar、NavigationBar、下拉菜单 | `NekoElevation.level2` |
| Level 3 | `6dp` | FAB、Modal Dialog、时间/日期选择器 | `NekoElevation.level3` |
| Level 4–5 | `8dp` / `12dp` | 仅用于悬停/拖拽等瞬态交互 | — |

---

## 6. 常用组件选型规范（Components）

### 6.1 按钮强调度梯度（从高到低）
1. **Filled `Button`**：一屏内唯一主操作（如「生成」「保存」「发布」）。
2. **`FilledTonalButton`**：次级重点操作（如「绘制草图」「添加参考图」），比纯描边更有引导感又不抢主按钮风头。
3. **`OutlinedButton`**：中立并行操作（如「相册选图」「从历史选图」「测试连接」）。
4. **`ElevatedButton`**：仅在复杂图片/深色背景上需要浮起分离时使用。
5. **`TextButton`**：最低强调操作（如对话框「取消」、折叠项「查看全部」）。

### 6.2 卡片与列表（Cards & ListItem）
- **优先 Filled Card**（用 `surfaceContainer` / `surfaceContainerLow` 区分背景，无阴影、无粗边框）；仅需突出交互或无色差背景时用 `Outlined`（`outlineVariant` 1dp 轻描边）或 `Elevated`。
- **设置项/条目列表**：优先使用 MD3 **`ListItem`** 布局（左侧 24dp 图标 + 标题 + 副标题 + 右侧开关/箭头/值），避免把每个简单设置项包成独立双层卡片。

### 6.3 导航与浮层（Navigation / Dialog / Sheet / Snackbar）
- **底部导航 `NavigationBar`**：官方规定 **3–5 个**顶级入口（NekoPaint 当前 4 个：服务器 / 工作流 / 任务 / 设置），切页时不保留深层栈外多余按钮；进入二级详情页时平滑收起底栏。
- **分段切换（Segmented）**：同一顶级页内的视图切换（如 任务页的 队列/历史、历史页的 时间轴/画廊/相册）使用 2–3 项分段控件，不额外增加底栏 Tab。
- **`AlertDialog`**：用于简短确认、破坏性操作二次确认（如清空提示词、放弃未保存修改、删除模板）；确认按钮放右侧，取消放左侧。
- **`ModalBottomSheet`**：用于选项较多的面板（如添加工作流、预置选择、图片操作菜单），高度不宜强占满屏且支持下滑关闭。
- **`Snackbar`**：用于轻量短暂反馈（保存成功、已复制、上传完成），不阻断操作；有底栏或底部操作栏时须避让其高度。

---

## 7. 动效规范（Motion）

- **官方理念**：M3（及 M3 Expressive）强调自然、有响应感、可中断的物理/强调曲线动效，服务于空间连续性而非炫技。
- **时长分档（`NekoMotion`）**：
  - `FastMs = 150ms`：微交互（芯片选中、图标切换、控件显隐、淡出）。
  - `StandardMs = 220ms`：常规容器展开收起、底栏显隐、局部状态过渡。
  - `EmphasizedMs = 280ms`：页面级转场（顶层 Tab 切换用 **Crossfade**，父子层级进出用 **Shared Axis X**）。
- **性能底线**：列表滚动驱动的动画（如自动淡出滚动条）将动画值读取推迟到绘制阶段（`drawWithContent` / `graphicsLayer`），避免滚动中触发整树重组。

---

## 8. 无障碍与系统适配红线（Accessibility & Edge-to-Edge）

1. **触控热区**：任何可点击图标、胶囊、复选框的最小交互热区必须 ≥ **`48×48dp`**（视觉紧凑控件须附加 `minimumInteractiveComponentSize()` 或足够外扩点击区）。
2. **对比度（WCAG AA）**：
   - 正文文字对比度 ≥ **`4.5 : 1`**；
   - 大字号标题（≥ 18sp 常规 / ≥ 14sp 粗体）、图标与控件边框对比度 ≥ **`3 : 1`**。
3. **语义描述**：所有有含义的 `Icon` / `Image` 必须提供中文 `contentDescription`（放 `strings.xml`）；纯装饰图标明确传 `null`。
4. **全屏弹窗与 Edge-to-Edge**：
   - 沉浸式全屏 `Dialog`（如草图画板、蒙版编辑器、大图灯箱）必须处理 `WindowInsets.statusBars` 与 `navigationBars` 安全区，并通过 `LocalNekoDarkTheme` 同步系统栏图标亮暗，禁止内容被刘海或手势条遮挡。

---

## 9. 新页面 / UI 改动自检清单

- [ ] 颜色全部来自 `MaterialTheme.colorScheme` 或 `NekoTheme.colors`，浅色/深色/动态取色均清晰可读
- [ ] 圆角、间距、图标尺寸、动效时长全部使用 `NekoRadius` / `NekoShape` / `NekoSpacing` / `NekoIconSize` / `NekoMotion`
- [ ] 字号使用 `MaterialTheme.typography`、`NekoMonoSmall` 或 `NekoFontSize`
- [ ] 同一屏内按钮强调度有明确主次，无多层套娃卡片与多余描边
- [ ] 空态、加载态、错误态、断线态均有明确界面反馈
- [ ] 所有可点控件热区 ≥ `48dp`，可见文案全部放入 `strings.xml`，屏幕提供 `@Preview`
