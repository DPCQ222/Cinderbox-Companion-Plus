# 祝尼魔工坊 / Junimo Box

> **简体中文** | [English](#english)

面向 **《星露谷物语》Android** 玩家的一体化掌上工坊（`com.sdvsync.plus`）—— 将 **内置 SMAPI 启动器**、**活农场指挥台 & 像素沙盘**、**Steam 云存档安全同步 / 无 Steam 本地模式**、**全模块离线图鉴手册** 与 **全能模组工具箱** 融为单个 ARM64 Android APK，无需再依赖外部 Cinderbox 启动器。

---

## 核心特性（v2.0.0）

### 1. 内置 SMAPI 安卓启动器（单 APK 一体化）
- **无需外部启动器**：直接整合 `.NET 9 Android` SMAPI 宿主运行时（ARM64），一键管理 SMAPI 核心与启动手机上的正版《星露谷物语》。
- **独立 `:game` 进程隔离**：游戏运行在独立 `:game` 进程，退出游戏仅清理游戏子进程，主界面常驻且支持无限次干净重启。
- **游戏内双击返回防误退**：存在可关闭的游戏菜单时优先关闭菜单；主界面下按一次返回提示「2 秒内再按一次返回退出游戏」，防止误触退出。

### 2. 活农场指挥台 & 全屏像素农场沙盘
- **紧凑读档卡片 + 农场指挥详情页**：直读本地正版游戏资产（内置纯 Kotlin **LZ4 + MS-LZX** `.xnb` 解码器，APK 不夹带任何版权素材），1:1 像素级合成专属农夫全身立绘，搭配昼夜双版四季 16-bit 风景画卷。
- **今日农场日报 & 全屏像素沙盘**：100% 只读解析存档（绝不修改原文件），支持双指缩放、拖拽、图层开关与建筑透视（主农场地图、温室透视、机器总账、动物点名、地窖木桶与鱼塘）。
- **Steam 云同步 + 无 Steam 本地模式**：
  - 支持 SHA-256 校验、自动备份与防覆盖冲突保护的 Steam 云同步；
  - 同时也完整支持不登录 Steam 的 **纯本地模式**，普通玩家开箱即用。

### 3. 星露谷手册（离线 1.6 中英图鉴）与模组工具箱
- **手册**：社区中心收集包（支持 1.6 混合收集包与 Joja 路线）、博物馆 95 件藏品图鉴、制作与烹饪目录、村民好感与农场动物、完美度进度总览。
- **工具箱**：支持 `.zip` / `.7z` / `.rar` 解压安装、批量启停、Content Patcher 冲突检测、Nexus Mods 浏览与依赖跳转、SMAPI 日志智能诊断、可视化 `config.json` 表单编辑与 `.sdvmods.json` 模组配置分享。

### 4. 星露谷原生视觉与体验
- 四标签沉浸式空间（**农场 / 手册 / 工具箱 / 菜单**），昼间羊皮纸 / 夜间矿洞双主题与各分页专属像素场景背景，内置星露谷风格像素滑块、四季粒子特效（可开关）与原生交互音效。
- 严格遵循安全架构：Google Tink 本地硬件密钥加密凭证、禁止明文 HTTP、只读存档解析器隔离。

---

## 下载与安装

前往本仓库的 [Releases 页面](https://github.com/DPCQ222/Cinderbox-Companion-Plus/releases) 下载最新 `JunimoBox-v2.0.0-arm64.apk` 安装即可。
1. 请先在手机上安装正版《星露谷物语》Android 版；
2. 首次打开请按提示授予「所有文件访问权限」，并在 **工具箱 → SMAPI 引擎中心** 完成 SMAPI 核心安装即可启动游戏。

---

## 从源码构建

本项目采用 **Kotlin Jetpack Compose AAR + `.NET 9 Android` 宿主** 双段式构建：

```bash
# 1. 运行 Kotlin 静态检查、单元测试并导出 UI AAR
./gradlew ktlintCheck :app:testDebugUnitTest :app:exportJunimoUiForDotnet -PjunimoBuildAar=true

# 2. 将自行提取的正版游戏编译期引用放入 Assemblies-1.6.15.3/（不会纳入 Git）
# 3. 使用 .NET 9 Android 构建统一 ARM64 Release APK
dotnet build smapi-host/Launcher/Launcher.csproj -c Release
```

> 详细 CI 自动发版配置见 [.github/workflows/release.yml](.github/workflows/release.yml)。

---

<a id="english"></a>

## English Overview

**Junimo Box** (`com.sdvsync.plus`) is an all-in-one open-source Android companion & embedded SMAPI launcher for *Stardew Valley* (ARM64 single APK).

### Highlights (v2.0.0)
- **Built-in SMAPI Android Launcher**: Embedded `.NET 9 Android` SMAPI host with isolated `:game` process lifecycle, double-back exit protection, and reliable repeat launches without relying on external launcher apps.
- **Live Farm Command Center & Pixel Sandbox**: 100% read-only save parser with SHA-256 integrity safety, daily farm briefing, seasonal bulletin, and interactive pan/zoom pixel farm sandbox (Main Farm, Greenhouse, Machines, Animals, Cellar, Fish Ponds).
- **Steam Cloud Sync & Steam-Free Local Mode**: Safe SHA-256 verified Steam Cloud sync with atomic backups, plus a full local-only mode for players who don't use Steam.
- **Zero-Copyright Runtime XNB Reader**: Pure-Kotlin `.xnb` (uncompressed / LZ4 / MS-LZX) decoder reading directly from the user's own installed game files to composite official farmer sprites, portraits, and item icons.
- **Handbook & Mod Toolbox**: Complete 1.6 Community Center, 95-item Museum grid, Crafting/Cooking, Perfection tracker, `.zip`/`.7z`/`.rar` mod installer, Content Patcher conflict analyzer, visual `config.json` editor, and SMAPI log diagnostics.

---

## Credits & License

- Companion UI origin: [ObfuscatedVoid/Cinderbox-Companion](https://github.com/ObfuscatedVoid/Cinderbox-Companion)
- Embedded Android SMAPI host: based on SMAPI Android Launcher (GPL-3.0)
- Pixel Chinese font: Fusion Pixel Font (SIL OFL)
- Licensed under the [GNU General Public License v3.0](LICENSE). *Stardew Valley* is copyright ConcernedApe LLC; this repository bundles zero copyrighted game assets or DLLs.
