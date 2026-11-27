# 曲流时间线 (WaveLine) — Android 横向波浪曲线时间线应用

一款基于 **Kotlin + Jetpack Compose + Material 3 + Room + DataStore** 开发的原生 Android 时间线应用，采用**横向连续波浪曲线**，清晰呈现每个时间节点的**开始时间**、**截止时间 (DDL)** 与**跨时段彩色弧线**。

---

## 核心特性

### 1. 横向波浪曲线与双时间点视觉语言
- **波峰波谷智能排布（默认）**：时间节点按时间顺序精准落在波浪的波峰（卡片在上方）与波谷（卡片在下方），彻底避免卡片重叠；支持一键切换为 **真实时间刻度模式**（支持日 / 周 / 月比例缩放）。
- **三种时间记录模式**：
  - **仅开始时间**：在波浪曲线上显示为**翠绿圆形节点 (`●` + 播放箭头)**。
  - **仅截止时间 (DDL)**：在波浪曲线上显示为**珊瑚红菱形节点 (`◆`)**，临近截止或逾期时自动触发脉冲光晕提醒。
  - **同时设置开始与截止时间**：同一事件在曲线上同时生成**圆形开始节点**与**菱形截止节点**，并以**沿着波浪路径贴合的专属分类彩色发光弧线**相连；若多个事件时间重叠，弧线会自动错层分轨显示；进行中的事件还会实时展示流光进度。
- **此刻 (`NOW`) 信标**：实时定位当前时刻在波浪曲线上的位置，支持一键「回到此刻」平滑滚动居中。

### 2. 自定义分类与筛选高亮
- 内置 5 个预设分类（工作、学习、生活、健康、创作），支持自由新建、编辑和删除自定义分类（12 种精选配色 + 12 种矢量图标）。
- 支持在时间线顶部切换 **高亮模式**（匹配分类保持清晰，其他节点柔和降暗，保留完整时间上下文）或 **仅看此类模式**。

### 3. 实时倒计时与紧急度视觉提醒
- 每 15 秒自动刷新所有节点倒计时与状态（已逾期 / 非常紧急 / 进行中 / 即将到来 / 计划中）。
- 顶部汇总条实时统计「待办 / 进行中 / 紧急 / 逾期」数量；逾期或临近截止节点自动呈现动态脉冲光圈。

### 4. 本地通知推送（支持开机恢复）
- 基于 `AlarmManager`（Android 12+ 自动检测精确闹钟能力并安全降级）+ `BroadcastReceiver` 实现。
- 为「开始提醒」与「截止提醒 (DDL)」分别配置独立通知渠道与提前量（准点 / 提前 5 分 / 15 分 / 30 分 / 1 小时 / 1 天）。
- 内置 `BootCompletedReceiver`，手机重启后自动从 Room 数据库重新调度所有未完成事项的提醒；点击通知可直接深链跳转并打开对应事项详情。

### 5. 子步骤清单、备注与归档管理
- 每个事项支持多行备注与交互式子步骤清单，波浪卡片上直观显示 `已完成/总步骤` 进度标签。
- 支持一键勾选完成、归档留存、关键词搜索、恢复至时间线或永久删除。

### 6. 深色模式、5 种曲线形态与 GitHub 远程更新
- 支持 **跟随系统 / 浅色模式 / 深色模式** 与 4 套精选配色（极光深海、晨雾暖砂、森屿青岚、星夜紫韵）。
- 支持 **山峦峰 / 潮汐波 / 丝带阶 / 节拍脉 / 星桥轨** 5 种曲线实时变形切换。
- **GitHub Releases 在线自更新**：默认绑定 `wenziji-hub/WaveLine`（可在设置页随时修改仓库或配置国内加速镜像前缀），支持启动自动检测新版本、更新日志弹窗、进度条下载 APK 与 `FileProvider` 一键唤起系统安装器覆盖升级。

---

## 远程发版流程（GitHub Releases）

1. 在本地升级 `app/build.gradle.kts` 中的 `versionCode` 与 `versionName`（例如 `3.3.0`）并构建最新 APK。
2. 打开 `https://github.com/wenziji-hub/WaveLine/releases/new`：
   - **Tag** 填写 `v3.3.0`（需高于当前安装版本）
   - **Description** 填写本次更新日志（App 弹窗将直接展示；默认强制要求更新，若某次希望允许跳过则在描述中加入 `[可选更新]`）
   - **Attach binaries** 上传刚刚编好的 `.apk` 文件
   - 点击 **Publish release**（确保不是 Draft/Pre-release）
3. 手机端打开 App 自动弹出更新提醒，或在「外观」页点击「检查更新」一键下载并覆盖安装（本地时间线数据完整保留）。

---

## 技术栈与架构

- **语言**：Kotlin 2.1.10
- **UI**：Jetpack Compose (BOM `2025.05.00`) + Material 3 + 自定义 `Canvas` 波浪引擎
- **本地存储**：Room `2.7.0` (KSP `2.1.10-1.0.31`) + Jetpack Preferences DataStore `1.1.4`
- **构建配置**：AGP `8.8.2` · Gradle `8.11.1` · `compileSdk = 35` · `minSdk = 26` (Android 8.0+)
- **架构分层**：
  - `data/local`：Room 实体 (`CategoryEntity`, `TimelineTaskEntity`, `SubtaskEntity`) 与 DAO
  - `data/preferences`：DataStore 用户偏好设置
  - `data/repository`：统一仓库层与首次启动示例数据初始化
  - `domain/layout`：`WaveLayoutEngine`（连续余弦波峰/波谷坐标映射、多轨重叠弧线分配、`NOW` 插值）
  - `domain/model`：`UrgencyCalculator`（紧急度与倒计时纯函数计算）
  - `notification`：`NotificationHelper`、`ReminderScheduler`、`ReminderReceiver`、`BootCompletedReceiver`
  - `ui`：4 套主题、`WaveTimelineView` 自定义画布、4 个主页面与交互弹窗

---

## 构建与运行指南

### 方式一：使用 Android Studio（推荐）
1. 使用 **Android Studio Meerkat (2024.3) 或更新版本** 打开本目录 (`D:\tools\time app`)。
2. 等待 Gradle Sync 自动下载依赖并完成索引（Android Studio 内置 JDK 21，可直接兼容 Gradle 8.11.1 与 AGP 8.8.2）。
3. 连接 Android 真机或启动模拟器（API 26+），点击 **Run (`app`)** 即可运行体验。
4. 如需打包安装包：菜单栏选择 **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**，产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

### 方式二：命令行构建
确保已安装 **JDK 17 或 JDK 21** 以及 **Android SDK (API 35)**，并在项目根目录配置 `local.properties`（指向 `sdk.dir=...`）：

```powershell
# 运行单元测试（波浪几何布局 & 倒计时紧急度计算）
.\gradlew.bat testDebugUnitTest

# 构建 Debug APK
.\gradlew.bat assembleDebug
```
