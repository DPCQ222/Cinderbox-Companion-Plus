# Cinderbox 伴侣+ / Cinderbox Companion+

> **简体中文** | [English](#english)

面向 **《星露谷物语》Android / Cinderbox** 玩家的增强版伴侣应用（独立 Fork 自 [ObfuscatedVoid/Cinderbox-Companion](https://github.com/ObfuscatedVoid/Cinderbox-Companion)，包名 `com.sdvsync.plus`，可与原版双开共存）。

---

## 核心特性

### 1. Steam 云存档同步与深度存档查看器
- **更稳健的 Steam 登录与同步**：OkHttp WebSocket 优先连接 + 多 CM 节点轮换、全阶段可取消与断线恢复、严格防覆盖冲突保护。
- **可扩展的自动同步**：默认手动模式（绝不静默覆盖本地存档），支持存档白名单、Shizuku 检测游戏退出自动触发、同步完成一键启动 Cinderbox。
- **原版像素风读档卡片**：直读手机本地已安装正版游戏目录（`GameFiles/Content/*.xnb`，内置纯 Kotlin **LZ4 + MS-LZX** 实时解码器，APK 不夹带任何版权素材），**1:1 像素级合成你的专属农夫全身立绘**（发型/发色/发卡帽子/上衣/裙子裤子/鞋/肤色），搭配原版金币与时钟图标及四季 16-bit 风景画卷。
- **全模块存档查看器（内置离线星露谷 1.6 中英字典）**：
  - **社区中心收集包**：按房间折叠、显示修复奖励、支持 1.6 混合收集包与 Joja 路线识别，双列物品木格直显官方图标、品质星标与已捐/缺失状态；
  - **博物馆 95 件完整图鉴**：原版 5 列藏品木格图鉴（已捐亮色、缺失暗影剪影、点击查看中文详情）+ 详细列表切换；
  - **制作与烹饪**：完整 1.6 中文翻译 + 直读 `springobjects.xnb` / `Craftables.xnb` 官方图标 + 网格/列表与未制作筛选；
  - **好感度与农场动物**：直读 `Portraits/*.xnb` 64×64 官方村民立绘、像素红心、`Animals/*.xnb` 官方动物精灵与心情进度。

### 2. 全能 SMAPI 模组管理
- 支持 `.zip` / `.7z` / `.rar` 纯 Java 解压、多选批量启用/禁用/删除、乐观即时局部更新（60fps 不闪屏、不丢滚动位置）。
- Nexus Mods 浏览排序/分类/收藏、缺失前置一键解析跳转、SMAPI 日志智能诊断与 `smapi.io/log` 一键上传、可视化 `config.json` 表单编辑、`.sdvmods.json` 轻量化模组配置分享导入。

### 3. 星露谷原生视觉与安全架构
- 完整简体中文与英文切换、昼间羊皮纸 / 夜间矿洞双主题、内置像素中文字体与 16-bit 昼夜/四季视觉素材。
- 使用 Google Tink 本地硬件密钥加密存储 Steam 会话与 Nexus API Key，严格网络安全策略（默认禁止明文 HTTP），开启 R8 代码混淆与资源压缩。

---

## 下载与安装

前往本仓库的 [Releases 页面](https://github.com/DPCQ222/Cinderbox-Companion-Plus/releases) 下载最新 `CinderboxCompanionPlus-v*.apk` 安装即可。首次打开请按提示授予「所有文件访问权限」，以便读取 `StardewValley` 存档、模组与正版游戏图集。

---

## 从源码构建 & 自动发版（GitHub Actions）

### 本地编译
```bash
git clone https://github.com/DPCQ222/Cinderbox-Companion-Plus.git
cd Cinderbox-Companion-Plus
./gradlew ktlintCheck testDebugUnitTest lintDebug assembleDebug
```

### 配置签名 Release 自动发版
1. 生成你的 Release 签名密钥：
   ```bash
   keytool -genkeypair -v -keystore keystore.jks -alias cinderbox \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. 将 `keystore.jks` 转为 Base64：
   ```bash
   base64 -w 0 keystore.jks
   ```
3. 在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中添加：
   - `KEYSTORE_BASE64`：上一步的 Base64 字符串
   - `STORE_PASSWORD`：Keystore 密码
   - `KEY_PASSWORD`：Key 密码
   - `KEY_ALIAS`：`cinderbox`（可选，默认 `cinderbox`）
4. 推送版本标签即可自动编译签名 APK 并发布 Release：
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

---

<a id="english"></a>

## English Overview

**Cinderbox Companion+** (`com.sdvsync.plus`) is an enhanced open-source Android companion app for *Stardew Valley* / Cinderbox, independently forked from [ObfuscatedVoid/Cinderbox-Companion](https://github.com/ObfuscatedVoid/Cinderbox-Companion).

### Highlights
- **Reliable Steam Cloud Sync & Save Viewer**: OkHttp WS-first Steam login, manual-first extensible Auto-Sync (with save whitelist & Shizuku game-exit detection), and a full Stardew-styled Save Viewer (Community Center bundles by room with item slots & quality stars, 95-item Museum collections grid with silhouettes, complete 1.6 Crafting/Cooking catalog, NPC portraits & Farm Animal sprites).
- **Zero-Copyright Runtime XNB Asset Reader**: Pure-Kotlin MonoGame/XNA `.xnb` decoder supporting uncompressed (`0x00`), LZ4 (`0x40`), and MS-LZX (`0x80`) textures directly from the user's own installed Cinderbox `GameFiles/Content/` directory to composite 1:1 official farmer sprites, item icons, portraits, and Junimos (with clean built-in fallbacks).
- **Modern Mod Manager**: `.zip`/`.7z`/`.rar` extraction, SMAPI compatibility & dependency diagnostics, SMAPI log analyzer, visual `config.json` form editor, shareable `.sdvmods.json` profiles, and 60fps optimistic UI updates.
- **Security & Architecture**: Google Tink encrypted credential storage, strict `network_security_config.xml`, R8 minification & resource shrinking, and full Simplified Chinese / English localization.

---

## Credits & License

- Upstream project: [ObfuscatedVoid/Cinderbox-Companion](https://github.com/ObfuscatedVoid/Cinderbox-Companion)
- Pixel Chinese font: Fusion Pixel Font (SIL OFL)
- Licensed under the [MIT License](LICENSE). *Stardew Valley* is copyright ConcernedApe LLC; this app bundles zero game assets.
