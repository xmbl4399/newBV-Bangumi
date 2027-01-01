# UGC 合集（ugc_season）分集播放列表修复报告

> 适用对象：B 站第三方客户端（尤其是基于 BV / newBV 架构的 Android TV 应用）中，已能解析 `ugc_season` 但在某些播放入口丢失合集分集列表的问题。本报告记录 newBV-Bangumi v0.1.19 的修复，可直接参考移植。

## 1. 现象

以合集视频 `BV1asXGYfEcm`（`aid=114180967367863`，`cid=28923528243`，合集「24分钟合集」，1 个分段「正片」共 18 集）为例：

| 入口 | 修复前表现 |
| --- | --- |
| 详情页 UGC 合集行 / 「选集」弹窗点某一集 | 正常：播放器「分集」有 18 集，且出现「下一集」 |
| 详情页主「播放」按钮（含断点续播） | 播放列表只剩当前 1 条：没有「分集」/「下一集」，合集丢失 |
| 历史 / 收藏 / 搜索 / 直接进播放器等不经过合集入口的路径 | 同样只剩 1 条（或使用 `ensureVideoList` 单条兜底） |
| 播放器「分集」面板顶部 | 只有剧集标题，看不出所属合集 |

接口与解析层本身没有问题：`/x/web-interface/wbi/view/detail` 返回的 `data.ugc_season` 能被 `BiliResponse<VideoDetail>` → `VideoDetail.fromVideoDetail` 正常解析出 18 集（已用真实响应做过单测）。

## 2. 根因

播放列表是全局单一状态（`VideoInfoRepository.videoList: StateFlow<List<VideoListItem>>`），由各入口在跳转播放器前写入。问题出在写入侧与兜底侧：

1. **详情页主播放按钮覆盖列表**
   `VideoDetailScreen.onPlayVideo` 无条件调用 `viewModel.updateVideoList(detail.aid, playCid, detail.title)`，把列表写成当前视频的单条 `VideoListItem`，即使当前视频属于 `detail.ugcSeason`。
2. **播放器直进兜底只有单条逻辑**
   `PlayerViewModel.ensureVideoList(detail)` 在列表不含当前 `aid` 时，只写入 `VideoListItem(aid, cid, title, ugcPages)` 一条。从历史 / 收藏 / 搜索等直接进入播放器时永远拿不到合集分集。
3. **相关视频切换覆盖列表**
   `PlayerViewModel.playNewVideo` 在目标视频不在当前列表时执行 `updateVideoList(listOf(newVideo))`，即使随后加载的详情表明它属于某个 UGC 合集，也不会恢复合集列表。
4. **列表没有标题字段**
   播放列表模型与播放器分集面板只有条目，没有「合集名 / 番剧名」这一层信息。

本质上：**「当前视频属于哪个合集分段」这一事实没有成为播放列表的准备依据**，只依赖「用户从合集 UI 点进来」这一条路径。

## 3. 修复设计

原则：列表准备统一收口到「按合集分段整段写入」，只在所有入口复用同一套判定；不改数据源和数据库。

### 3.1 公共判定：按 aid 定位分段

`bili-api/.../entity/video/season/PgcSeason.kt`（`UgcSeason` 所在文件）：

```kotlin
/** 查找包含视频 [aid] 的分段在 [UgcSeason.sections] 中的下标；不属于该合集时返回 -1。 */
fun UgcSeason.findSectionIndexByAid(aid: Long): Int =
    sections.indexOfFirst { section -> section.episodes.any { it.aid == aid } }
```

UGC 合集的每一集都是独立稿件（各自 `aid`、`cid` 不同），所以用当前播放的 `aid` 定位所在分段；PGC 番剧走另一条 `SeasonDetailViewModel` 路径，不受影响。

### 3.2 详情页主「播放」按钮

`VideoDetailViewModel` 新增：

```kotlin
fun updateVideoListForPlay(playCid: Long) {
    val detail = _uiState.value.detail ?: return
    val sectionIndex = detail.ugcSeason?.findSectionIndexByAid(detail.aid) ?: -1
    if (sectionIndex >= 0) {
        updateVideoList(sectionIndex)          // 整段合集分集 + 合集标题
    } else {
        updateVideoList(detail.aid, playCid, detail.title) // 原单条行为
    }
}
```

`VideoDetailScreen.onPlayVideo` 改调 `viewModel.updateVideoListForPlay(playCid)`。`updateVideoList(sectionIndex)` 同时把合集名写入列表标题（合集名为空时退回分段名）：

```kotlin
val season = detail.ugcSeason ?: return
val section = season.sections.getOrNull(sectionIndex) ?: return
val partVideoList = section.episodes.map { VideoListItem(aid = it.aid, cid = it.cid, title = it.title) }
videoInfoRepository.updateVideoList(partVideoList, season.title.ifBlank { section.title })
```

### 3.3 播放器直进兜底（`ensureVideoList`）

```kotlin
private fun ensureVideoList(detail: VideoDetail?) {
    val state = _uiState.value
    if (state.aid <= 0L) return
    if (videoInfoRepository.videoList.value.any { it.aid == state.aid }) return

    // 新增：详情带 ugcSeason 且当前视频属于其中某分段 → 整段写入
    if (applyUgcSeasonVideoList(detail, state.aid)) return

    // 原单条兜底保持不变（普通视频 / 分 P 视频）
    videoInfoRepository.updateVideoList(
        listOf(VideoListItem(aid = state.aid, cid = state.cid, title = ..., ugcPages = detail?.pages?.takeIf { it.size > 1 })),
    )
}

private fun applyUgcSeasonVideoList(detail: VideoDetail?, aid: Long): Boolean {
    val season = detail?.ugcSeason ?: return false
    val section = season.sections.getOrNull(season.findSectionIndexByAid(aid)) ?: return false
    if (section.episodes.isEmpty()) return false
    val items = section.episodes.map { VideoListItem(aid = it.aid, cid = it.cid, title = it.title) }
    videoInfoRepository.updateVideoList(items, season.title.ifBlank { section.title })
    return true
}
```

`ensureVideoList` 在 `loadVideoDetail` 结束时调用，因此历史 / 收藏 / 搜索 / 直接播放（`showVideoInfo=false`）等入口只要拿到详情，都会补成整段合集。详情加载失败（`detail == null`）时仍退回单条，面板不空白。

### 3.4 相关视频等跨 aid 切换

`playNewVideo` 中保留原有「目标不在列表时先写单条」以保证立即可用；当异步详情加载完成、且当前仍是该视频时，再尝试用合集列表替换：

```kotlin
if (shouldUpdateList && _uiState.value.aid == newVideo.aid) {
    applyUgcSeasonVideoList(detail, newVideo.aid)
}
```

`_uiState.value.aid == newVideo.aid` 用于防止快速连续切换时过期详情覆盖当前列表。

### 3.5 列表标题（合集名 / 番剧名）

- `VideoInfoRepository` 新增 `videoListTitle: StateFlow<String?>`；`updateVideoList(items)` 委托给 `updateVideoList(items, title = null)`，保证普通单视频 / 分 P 切换时清掉旧标题；空白标题归一为 `null`。
- `VideoListViewModel` 用 `combine(videoList, videoListTitle)` 同步到 `VideoListState.videoListTitle`；`PlayerUiState` 增加 `videoListTitle`，`VideoPlayerScreen.mergedUiState` 与 `VideoPlayerController` 透传到 `VideoListController`。
- `VideoListController` 在 `LazyColumn` 顶部按需插入标题项（最多 2 行省略）；自动滚动到当前集时下标 `+1` 补偿标题项。
- PGC 番剧 `SeasonDetailViewModel` 顺带在写入分集列表时传入 `detail.title`，播放器面板同样显示番剧名。

## 4. 改动文件清单（newBV-Bangumi）

| 文件 | 改动 |
| --- | --- |
| `bili-api/.../entity/video/season/PgcSeason.kt` | 新增 `UgcSeason.findSectionIndexByAid` |
| `app/.../data/VideoInfoRepository.kt` | `videoListTitle` 状态 + 带标题的 `updateVideoList(items, title)` |
| `app/.../viewmodel/detail/VideoDetailViewModel.kt` | `updateVideoListForPlay`；`updateVideoList(sectionIndex)` 写入合集标题 |
| `app/.../ui/screen/detail/VideoDetailScreen.kt` | 主播放按钮改调 `updateVideoListForPlay` |
| `app/.../viewmodel/player/PlayerViewModel.kt` | `applyUgcSeasonVideoList`、`ensureVideoList` 合集优先、`playNewVideo` 详情返回后恢复合集列表 |
| `app/.../viewmodel/player/VideoListViewModel.kt` | 合并 `videoListTitle` 到 `VideoListState` |
| `app/.../ui/state/player/PlayerUiState.kt` | 新增 `videoListTitle` |
| `app/.../ui/screen/player/VideoPlayerScreen.kt` | `mergedUiState` 透传标题 |
| `app/.../ui/component/player/VideoPlayerController.kt` | 传 `title` 给 `VideoListController` |
| `app/.../ui/component/player/VideoListController.kt` | 面板顶部渲染标题；滚动下标补偿 |
| `app/.../viewmodel/pgc/SeasonDetailViewModel.kt` | 番剧分集列表写入时带上番剧名 |

## 5. 测试

新增 / 调整的用例（全部通过；另跑通 `ktlintCheck`、`detekt`、`:bili-api:test`）：

- `VideoDetailViewModelTest`
  - `updateVideoListForPlay uses ugc season episodes when current video belongs to it`：写 2 集 + 标题「24分钟合集」。
  - `updateVideoListForPlay falls back to single item when no ugc season`：无合集时仍单条。
  - `updateVideoList sectionIndex with ugcSeason episodes`：同时断言合集标题。
- `PlayerViewModelTest`
  - `loadVideoDetail seeds video list from ugc season when current video belongs to it`：直进时写入整段分集 + 标题。
  - `loadVideoDetail falls back to single item when video not in ugc season`：合集存在但当前视频不在其中时不误用。
  - `playNewVideo replaces single item list with ugc season from loaded detail`：跨 aid 切换后恢复合集列表。
- `VideoInfoRepositoryTest`：`updateVideoList(items, title)` 写入标题，单参更新清空标题。
- `VideoListViewModelTest`：标题随仓库同步 / 清空。
- `SeasonDetailViewModelTest`：番剧分集写入时带上番剧名。

手工验证建议：用 `BV1asXGYfEcm` 分别从 ①详情主播放、②合集行点单集、③历史/收藏直进、④相关视频切进 验证分集面板 18 集、当前项高亮并自动滚动、顶部显示「24分钟合集」、第 1–17 集出现「下一集」并可跨 aid 连播；再取一个普通单视频确认无标题、无分集。

## 6. 边界与注意事项

- **多分段合集**：`findSectionIndexByAid` 只取所在分段，不把其他分段混入列表，与原合集 UI 的行为一致。
- **视频不在合集分段中**（例如合集信息存在但当前稿件是番外 / 已被移出）：返回 -1，走单条兜底，不能仅凭 `detail.ugcSeason != null` 就判定。
- **`aid` 才是合集分集主键**：UGC 合集各集 `cid` 也不同，但 `aid` 是分段定位与「是否已在列表」判断（`videoList.any { it.aid == aid }`）的稳定键；`hasNextEpisode` / 下一集查找同样按 `aid` 定位。
- **列表已有当前视频时不要覆盖**：`ensureVideoList` 先判断列表是否已包含当前 aid，避免覆盖详情页 / 合集入口已准备好的多集列表。
- **详情加载失败的降级**：保持单条条目与 `ugcPages`，分集入口至少能看到当前视频，不出现空面板。
- **异步竞态**：`playNewVideo` 的详情回填以 `_uiState.value.aid == newVideo.aid` 守卫。
- **标题清理**：每次无标题更新（详情页普通播放、分 P 播放、播放器单条兜底）都传 `null` 覆盖，避免上一个合集的标题残留。
- **解析层是前提**：若目标项目 UI 层已支持合集但问题依旧，先确认 HTTP / gRPC 两侧的 `ugc_season`（`ugcSeason`）映射都完整（本仓库 `VideoDetail.fromVideoDetail` 与 `fromViewReply` 均有映射），再用真实接口响应做一次反序列化测试。

## 7. 移植到其他同类项目的检查清单

1. 找到「跳转播放器前写播放列表」的所有入口：详情主按钮、分 P / 合集行、选集弹窗、番剧分集页、历史 / 收藏 / 搜索直接起播、相关视频切换。
2. 确认列表数据源有「整段写入」的 API；若没有标题字段，按需增加可空的列表标题（或把标题放进列表状态容器），并确保单条写入时清空旧标题。
3. 增加公共的「aid → 合集分段下标」判定函数，**只匹配当前 aid 所在分段**，不匹配时保持原单条行为。
4. 详情主播放按钮改为：属于合集 → 整段写入；否则原逻辑。
5. 播放器 `ensureVideoList` 类兜底函数：列表无当前 aid 时，合集优先、单条兜底；详情为空时不崩。
6. 跨 aid 切换（相关视频）在详情加载完成后尝试恢复合集列表，并加 `aid` 竞态守卫。
7. 分集面板展示标题并补偿自动滚动下标（`currentIndex + headerCount`）。
8. 补齐测试：合集命中 / 合集未命中 / 无合集 / 跨 aid 切换 / 标题写入与清空；跑 lint、detekt 与全量单测。
9. 用真实合集稿件（如 `BV1asXGYfEcm`）走一遍四类入口回归。
