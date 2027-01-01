<div align="center">

<img src="app/src/main/res/drawable/ic_banner.webp" style="border-radius: 24px; margin-top: 32px;"/>

# newBV · Bangumi 二改版

**BV 的架构重构版 · 现由本仓库独立维护**

[![Android Sdk Require](https://img.shields.io/badge/Android-5.0%2B-informational?logo=android)](https://apilevels.com/#:~:text=Jetpack%20Compose%20requires%20a%20minSdk%20of%2021%20or%20higher)
[![License](https://img.shields.io/badge/license-MIT-blue)](./LICENSE)
[![Release](https://img.shields.io/github/v/release/xmbl4399/newBV-Bangumi?label=release&logo=github)](https://github.com/xmbl4399/newBV-Bangumi/releases)

**newBV 不支持在中国大陆地区内使用，如有相关使用需求请使用 [云视听小电视](https://app.bilibili.com)**

</div>

---

> ## ⚠️ 项目状态：上游已删除，本仓库独立维护
>
> 本仓库原为 [Frost819/newBV](https://github.com/Frost819/newBV) 的二改版（fork）。上游随作者账号已于 **2026-12 删除**
> （`github.com/Frost819` 及其全部仓库均 404），本仓库最后同步到上游最终提交 **`9ea43419`**（2026-12-15，
> v1.2.3 之后的 6 个未发版提交）。**此后不再有上游更新**，本仓库以自身为准继续维护，当前最新版本见
> [Releases](https://github.com/xmbl4399/newBV-Bangumi/releases)。二改内容见[本仓库的二改与上游状态](#本仓库的二改与上游状态)。

## 下载与安装

- **下载**：[GitHub Releases](https://github.com/xmbl4399/newBV-Bangumi/releases)（当前最新 `v0.1.19`）。
  APK 命名格式：`newBV_<versionCode>_<versionName>_release.apk`。
- **安装要求**：Android 5.0+（minSdk 21）；应用名 `new BV`，包名 `dev.frost819.newbv`。
- **覆盖升级**：与上游官方 newBV 签名不同，**无法覆盖安装官方版本**；与本仓库 `v0.1.12` 及以上版本同签名，可直接覆盖升级。
- **应用内更新**：「设置 → 关于 → 检查更新」检查本仓库的 Release，下载到的是同签名 APK。
- **签名证书**：`CN=xmbl4399, OU=blbl, O=blbl`，SHA-256 `05:1D:03:78:6B:A5:C9:8A:D0:F7:F2:EA:A1:5A:E4:9F:F6:19:37:86:47:77:E9:BF:3A:97:37:97:8E:B0:8A:D8`。
- **版本号**：`<major>.<minor>.<patch>.r<versionCode>.<短提交>`，基础版本号由 `v` 前缀的 tag 推导
  （例如 `v0.1.17` → `0.1.17.r278.2e3eb1bd`）；本仓库独立维护 `v0.1.x` 版本线。
- **更新日志**：各版本说明见 [Releases](https://github.com/xmbl4399/newBV-Bangumi/releases)。

## 简介

newBV 是基于 [BV](https://github.com/aaa1115910/bv) 重构的 [哔哩哔哩](https://www.bilibili.com) 第三方 `Android TV`
客户端，使用 `Jetpack Compose` 开发，支持 `Android 5.0+`（minSdk 21）。

**这不是 BV 的 1:1 复刻，而是架构重构 + 功能增强。保留了原版 BV 核心使用体验的同时，新增了许多呼声很高的功能，并重构了软件架构。**

> 原版 BV 的代码仍保留在本仓库的 [`bv-feature`](../../tree/bv-feature) 分支。

## 基于 BV 的升级点

### 功能升级

- **直播观看**：直播首页（推荐 / 分区 / 关注 / 直播排行榜）、直播播放（HLS/FLV，多线路手动切换）、HDR 档位（按设备解码能力过滤与展示）、WebSocket 实时弹幕、实时人气
- **评论**：详情页评论预览、独立评论弹窗（全部 / 热门、无限滚动、楼中楼、评论点赞）、根评论楼中楼预览、评论相对时间、回复手动分页、播放器内评论
- **缓存自动清理**：缓存阈值可调（50/100/200/500MB / 不限制）、LRU 自动清理、手动清理、日志占用查看及清理
- **触屏适配**：D-pad / 触屏运行时双模式，播放器手势（快进 / 亮度 / 音量）
- **主题**：黑夜 / 白天 / 跟随系统三档，全新品牌配色
- **视频卡片已播进度条**：历史 / 稍后再看 / UP 主页卡片显示观看进度
- **播放器增强**：点赞·投币·收藏快捷键（长按一键三连）、同时观看人数、自定义快捷键触发提示、起播自动降档与线路切换提示、打开详情 / UP 主空间返回后续播、弹幕分段加载（基于 AkDanmaku 自研 `danmaku-engine`）
- **诊断与崩溃**：关键操作诊断日志 + 局域网日志网页端；本地崩溃日志 + 可选自建端点上报

### 架构

- 单 Activity + Navigation-Compose
- 完全基于 StateFlow 重构，单向数据流（UDF）
- Hilt 依赖注入
- 仅 Media3 播放器，VOD + Live 双兼容
- 完全删除代理逻辑（ProxyArea / Ali CDN 等）
- 模块化拆分：

| 模块 | 说明 |
|---|---|
| `app` | 应用入口、Compose 界面、ViewModel、导航 |
| `core` | 通用工具、日志、崩溃处理 |
| `data` | DataStore 偏好、Room 数据库、仓库实现 |
| `bili-api` / `bili-api-grpc` | B 站 Web / App / gRPC 接口与实体 |
| `bangumi-api` | Bangumi（bgm.tv）接口（本仓库新增） |
| `player` | Media3 播放器封装 |
| `danmaku` / `danmaku-engine` | 弹幕业务与自研渲染引擎（AkDanmaku vendored） |
| `bili-subtitle` | 字幕解析 |

### 性能

以下为上游 newBV 公布的数据（TV 1080p 模拟器 x86 / API 28、release 混淆构建），本仓库未单独复测：

| 指标 | newBV | 原版 BV | 提升 |
|---|---|---|---|
| 冷启动 → 首页首帧 | 576 ms | 1076 ms | **快 46.5%**（约 1.87×） |
| Release APK 体积 | 7.20 MiB | 11.97 MiB | **小 39.8%**（约 1.66×） |

### 测试

- 各模块单元测试（`./gradlew test`），以及依赖真实接口的集成测试（需要 `local.properties` 中的测试凭证）
- GitHub Actions CI（[`ci.yml`](.github/workflows/ci.yml)）：`ktlintCheck` + `detekt` 静态检查、全量单元测试

## 本仓库的二改与上游状态

本仓库原跟随上游 `Frost819/newBV` 同步，上游删除后以本仓库为准独立维护（提交历史与 MIT 版权保留）。
App 名称、包名（`dev.frost819.newbv`）与产物命名均与上游保持一致，在此基础上叠加以下改动。

### 新增 / 保留的功能

- **新番表**：首页新增「新番表」Tab（位于 TV动画 之前），数据取自 Bangumi 周历接口，按「今日 → 往前回溯」排列，今天分组标题高亮；接口自带 1 小时缓存，菜单键可强制刷新。
- **可调网格列数**：「界面设置」新增视频 / 番剧网格列数（默认视频 5 列、番剧 6 列），全部分页网格跟随设置。
- **Bangumi 设置**：「BGM 接口设置」（官方 / 反代自动切换）、「隐藏无评分条目」。
- **搜索增强**：所有搜索入口统一记录历史；搜索结果页分类栏按 ↓ 直接聚焦第一条结果。
- **播放器入口**：底部控件提供「下一集」与「分集」入口（仅在确有下一集 / 多集内容时显示）；直进播放器（无详情页上下文）时由 `loadVideoDetail` 内的 `ensureVideoList` 兜底补种播放列表。
- **界面缩放**：按屏幕长边自适应（720P = 1.0 基准，逻辑宽度恒定约 1280dp；1080P→1.5、1440P→2.0、4K→3.0、540P→0.8），不再需要首次启动的模式选择页；手动改过后不再被覆盖。
- **更新检查**：检查本仓库 `xmbl4399/newBV-Bangumi` 的 Release，下载到的是同签名 APK，可直接覆盖升级。
- **网络地址族偏好**（上游 v1.2.1 功能，本仓库沿用）：「设置 → 其他 → 网络地址族」支持自动 / IPv4 优先 / IPv6 优先 / 仅 IPv4。

### 与上游的差异

- `docs/` 开发文档保留在版本控制内（上游已移出）。
- 首页默认 Tab 为「推荐」。
- 崩溃上报端点可配置且默认关闭（上游硬编码其自有后端），见下方「上游状态」。

### 已放弃的自研改动

- 播放器三栏整合页（`PlayerExploreController`）与触屏长按倍速手势是本仓库早期（2026-10）的自研改动，
  **并非上游功能**；已在 `756bceab`（2026-11-10 合入上游 v1.2.0）时主动移除，当前版本不包含。
  （上游随后在 v1.2.2 加入了独立实现的长按倍速手势，与本仓库旧实现无关，本仓库随上游包含。）

### 上游状态

- 上游 `Frost819/newBV` 随作者账号于 2026-12 删除（`github.com/Frost819` 及其全部仓库均 404），
  最后公开提交为 `9ea43419`（2026-12-15），本仓库已合并到该状态，之后不再有上游更新。
- 对上游基础设施的依赖已清理：崩溃上报不再硬编码旧后端，改由 `local.properties` 的
  `crashReport.endpoint` / `crashReport.token` 配置（见 [`local.properties.template`](local.properties.template)），
  留空则只保留本地崩溃日志、不上传；GitHub Actions 的 Release 流程改为手动触发（上游的
  R8 mapping 上传步骤已移除）。

## 构建

### 环境要求

- JDK 17
- Android SDK：compileSdk 36（需 platform `android-36` 与 build-tools `36.0.0`）

### 配置

1. `local.properties`（参考 [`local.properties.template`](local.properties.template)，勿提交）：
   - `sdk.dir`：Android SDK 路径（或使用环境变量 `ANDROID_HOME`）
   - `test.*`：接口集成测试用的 B 站账号凭证（可选）
   - `crashReport.endpoint` / `crashReport.token`：崩溃日志上报端点与 token（可选；任一为空则只保留本地日志、不上报）
2. `signing.properties`（参考 [`signing.properties.template`](signing.properties.template)，仅打 Release 包需要，勿提交）：
   - `releaseStoreFile`、`releaseStorePassword`、`releaseKeyAlias`、`releaseKeyPassword`

### 常用命令

```bash
./gradlew assembleDebug        # Debug APK（applicationId 带 .debug 后缀，可与正式版共存）
./gradlew assembleRelease      # 签名 Release APK，输出到 app/build/outputs/apk/release/
./gradlew ktlintCheck detekt   # 静态检查
./gradlew test                 # 单元测试（CI 同款）
```

> **Windows 提示**：本机跑全量 `test` 时，`data` / `app` 模块中依赖 DataStore 临时文件重命名的用例，
> 以及文件名含 `:` 的 `HttpServerTest` 等用例可能因 Windows 文件系统语义失败；Linux CI 不受影响，属本机环境问题。

### 发版流程

1. 在 [`.github/release-notes/`](.github/release-notes/) 写好 `<tag>.md` 更新摘要并提交；
2. 打并推送 `v0.1.x` 的 tag（版本号由 `git describe --tags --match=v[0-9]*` 与提交数推导，`NEWBV_VERSION_BASE` 可覆盖基础版本号）；
3. 本地 `./gradlew assembleRelease` 后，用 `gh release create <tag> <apk> --notes-file <body>` 发布（正文可由
   [`.github/scripts/generate_release_body.py`](.github/scripts/generate_release_body.py) 生成，追加「全部提交」与 Full Changelog 链接）；
4. `.github/workflows/release.yml` 目前为手动 `workflow_dispatch`：仓库尚未配置签名 secrets（`SIGNING_PROPERTIES` / `SIGN_KEY`），
   配好之后可按文件内注释改回「推送 tag 自动发版」并重新接入 R8 mapping 上传（如有自建崩溃后端）。

## 开发文档

- [AGENTS.md](AGENTS.md) — AI 协作开发规范（架构决策、代码规范、测试策略、踩坑经验）
- [更新日志](https://github.com/xmbl4399/newBV-Bangumi/releases) — 各版本发布说明与 APK 下载

## 致谢

- [aaa1115910/bv](https://github.com/aaa1115910/bv) — 本项目源自 BV 的重构
- Frost819/newBV — 本仓库二改所基于的上游项目（上游仓库已于 2026-12 删除，感谢原作者）
- [cat3399/blbl](https://github.com/cat3399/blbl) — 部分实现（弹幕分段加载等）参考 / 移植自该项目
- akdanmaku — 弹幕渲染引擎（原仓库已随上游删除，源码 vendored 在 [`danmaku-engine/`](danmaku-engine/)）

## License

[MIT](LICENSE) © aaa1115910, Frost819
