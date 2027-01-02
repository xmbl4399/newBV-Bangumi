# UGC 合集（ugc_season）分集播放列表修复报告

> 适用对象：B 站第三方客户端（尤其是基于 BV / newBV 架构的 Android TV 应用）中，已能解析 `ugc_season` 但在某些播放入口丢失合集分集列表的问题。本报告记录 newBV-Bangumi v0.1.19 的修复，以及后续移植 UP 主页「合集和系列」入口时踩到的坑（分页与种子列表 key），可直接参考移植。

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
    // 列表已包含当前视频（详情页 / 合集入口准备）时保持原样；
    // 但 cid=0 的合集种子列表是不完整的占位，仍需允许用完整 ugcSeason 替换
    val existingList = videoInfoRepository.videoList.value
    if (existingList.any { it.aid == state.aid } && existingList.none { it.cid == 0L }) return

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
- `VideoListController` 把标题放在 `LazyColumn` **外面**的顶部固定展示（最多 2 行省略），不再作为列表项被 `animateScrollToItem(当前集)` 滚出视野；列表项 key 使用 `"${it.aid}-${it.cid}"`，兼容 `cid = 0` 的占位种子。
- PGC 番剧 `SeasonDetailViewModel` 顺带在写入分集列表时传入 `detail.title`，播放器面板同样显示番剧名。

## 4. 改动文件清单（newBV-Bangumi）

| 文件 | 改动 |
| --- | --- |
| `bili-api/.../entity/video/season/PgcSeason.kt` | 新增 `UgcSeason.findSectionIndexByAid` |
| `app/.../data/VideoInfoRepository.kt` | `videoListTitle` 状态 + 带标题的 `updateVideoList(items, title)` |
| `app/.../viewmodel/detail/VideoDetailViewModel.kt` | `updateVideoListForPlay`；`updateVideoList(sectionIndex)` 写入合集标题 |
| `app/.../ui/screen/detail/VideoDetailScreen.kt` | 主播放按钮改调 `updateVideoListForPlay` |
| `app/.../viewmodel/player/PlayerViewModel.kt` | `applyUgcSeasonVideoList`、`ensureVideoList` 合集优先（并替换 cid=0 的占位种子列表）、`playNewVideo` 详情返回后恢复合集列表 |
| `app/.../viewmodel/player/VideoListViewModel.kt` | 合并 `videoListTitle` 到 `VideoListState` |
| `app/.../ui/state/player/PlayerUiState.kt` | 新增 `videoListTitle` |
| `app/.../ui/screen/player/VideoPlayerScreen.kt` | `mergedUiState` 透传标题 |
| `app/.../ui/component/player/VideoPlayerController.kt` | 传 `title` 给 `VideoListController` |
| `app/.../ui/component/player/VideoListController.kt` | 标题固定在 `LazyColumn` 外顶部；列表 key 改为 `"aid-cid"` |
| `app/.../viewmodel/pgc/SeasonDetailViewModel.kt` | 番剧分集列表写入时带上番剧名 |
| `bili-api/.../http/entity/user/UserCollectionSectionsData.kt` | UP 合集/系列列表、合集分集、系列视频响应实体 |
| `bili-api/.../entity/user/UserCollection.kt` | `UserCollectionSection` / 分页映射、`displayTitle` 去重前缀、时长解析容错 |
| `bili-api/.../http/BiliHttpApi.kt` | 新增 `getUserCollectionSections` / `getUserSeasonArchives` / `getUserSeriesArchives` |
| `bili-api/.../http/util/ApiSign.kt` | `isWbiGetPath` 加入 `/x/polymer/web-space/seasons_series_list` |
| `bili-api/.../repositories/UserRepository.kt` | `getUserCollectionSections` / `getUserCollectionVideos` |
| `app/.../viewmodel/user/UserSpaceViewModel.kt` | 投稿 / 合集与系列 Tab、分段懒加载与分段内分页、`prepareSectionPlaylist` |
| `app/.../ui/screen/user/UserSpaceScreen.kt` | `TopNav` Tab、合集分段整行标题 + 横向 `LazyRow` 卡片、点击写入播放列表 |

## 5. 测试

新增 / 调整的用例（全部通过；另跑通 `ktlintCheck`、`detekt`、`:bili-api:test`）：

- `VideoDetailViewModelTest`
  - `updateVideoListForPlay uses ugc season episodes when current video belongs to it`：写 2 集 + 标题「24分钟合集」。
  - `updateVideoListForPlay falls back to single item when no ugc season`：无合集时仍单条。
  - `updateVideoList sectionIndex with ugcSeason episodes`：同时断言合集标题。
- `PlayerViewModelTest`
  - `loadVideoDetail seeds video list from ugc season when current video belongs to it`：直进时写入整段分集 + 标题。
  - `loadVideoDetail replaces incomplete cid-zero seed list with full ugc season`：UP 合集点击写入的 `cid=0` 种子列表会被完整 `ugcSeason` 替换。
  - `loadVideoDetail falls back to single item when video not in ugc season`：合集存在但当前视频不在其中时不误用。
  - `playNewVideo replaces single item list with ugc season from loaded detail`：跨 aid 切换后恢复合集列表。
- `VideoInfoRepositoryTest`：`updateVideoList(items, title)` 写入标题，单参更新清空标题。
- `VideoListViewModelTest`：标题随仓库同步 / 清空。
- `SeasonDetailViewModelTest`：番剧分集写入时带上番剧名。
- `UserSpaceViewModelTest`：Tab 懒加载合集列表、分段续页去重并按总数结束、`prepareSectionPlaylist` 写入整段与合集标题。
- `UserCollectionTest`：合集/系列列表与分集映射、无效项跳过、`displayTitle` 不重复前缀。
- `ApiSignTest`：`/x/polymer/web-space/seasons_series_list` 需要 WBI 签名。

手工验证建议：用 `BV1asXGYfEcm` 分别从 ①详情主播放、②合集行点单集、③历史/收藏直进、④相关视频切进 验证分集面板 18 集、当前项高亮并自动滚动、顶部显示「24分钟合集」、第 1–17 集出现「下一集」并可跨 aid 连播；再取一个普通单视频确认无标题、无分集。UP 主页「合集和系列」另需验证：横向滑动可加载第 6 集之后的视频、点击卡片进入播放器后打开「分集」面板无崩溃且显示完整分集与合集标题（见第 6 节）。

## 6. UP 主页「合集和系列」入口（二次移植经验）

UP 主页（用户空间页）的「合集和系列」与视频详情页的 `ugc_season` 是两套接口，但可以复用同一套播放列表机制。实现要点与踩坑：

### 6.1 接口与分页

| 接口 | 用途 | 签名 / 备注 |
| --- | --- | --- |
| `GET /x/polymer/web-space/seasons_series_list?mid=&page_num=&page_size=&web_location=333.999` | 合集（`seasons_list`）与系列（`series_list`）分段列表 | **需要 WBI 签名**，已加入 `isWbiGetPath` |
| `GET /x/polymer/web-space/seasons_archives_list?mid=&season_id=&sort_reverse=false&page_num=&page_size=&web_location=333.999` | 合集（season）分集 | 无需 WBI；`archives` + `page.total` |
| `GET /x/series/archives?mid=&series_id=&pn=&ps=&sort=desc&only_normal=true` | 系列（series）视频 | 无需 WBI；`archives` + `page.total` |

- 每个分段 `meta` 有 `season_id` / `series_id`、`name`、`total`，并**固定预置 6 个 `archives`**（与请求的 `page_size` 无关，实测 `total=5/9/17/25/71` 都只给 6 个或不足 6 个）。
- **坑 1：续页 `page_size` 必须与预置条数一致，否则跳集**。实测 `/x/polymer/web-space/seasons_archives_list` 按 `(page_num - 1) * page_size` 跳过条目：预置 6 条后若请求 `page_num=2, page_size=30`，拿到的是第 31–60 条，`total=17` 的合集直接返回空列表，前端误判 `hasMore=false`，表现为「每行永远只有 6 个」。正确做法：续页用 `page_size=6`（`page_num=2` → 7–12，`page_num=3` → 13–17），并按 `merged.size >= total` 判断结束；末页之后可能再有空页，空页只应结束分页，不能因为 `page_num` 越界而跳过前面的数据。
- 点击卡片时先用分段预置的 6 条写入播放列表作为**占位种子**，播放器加载详情后再由 `ensureVideoList` 用完整 `ugcSeason` 分集替换（见 6.2），因此播放器分集面板最终一定是完整 17 集，而不是 6 集。
- 分段列表的分页参数（10 段/页，`items_lists.page.total` 为总页数）与分段内分页相互独立；分段内分页不要被分段列表的 `loading` 状态挡住。

### 6.2 占位种子与 `cid=0`

`prepareSectionPlaylist` 写入的 `VideoListItem(aid = it.aid, cid = 0L, title = it.title, authorMid = ...)` 没有 cid，因为列表接口不返回 cid。这带来两个必须同时处理的后果：

1. **`cid=0` 导致分集面板崩溃**：`VideoListController` 原来用 `key = { it.cid }`，6 个种子条目 key 全是 `0`，打开分集面板时 Compose 抛
   `IllegalArgumentException: Key "0" was already used. If you are using LazyColumn/Row please make sure you provide a unique key for each item.`
   表现为点「分集」按钮直接闪退。修复：`items(items = videoList, key = { "${it.aid}-${it.cid}" })`（种子列表里 `aid` 唯一；正式列表两者都唯一）。
2. **`ensureVideoList` 必须允许替换不完整种子**：原判断「列表包含当前 aid 就 return」会把 6 条占位当成已准备好的完整列表，播放器永远不会拉取 `ugcSeason`，于是只有 6 集且 cid 全为 0。修复为：
   ```kotlin
   val existingList = videoInfoRepository.videoList.value
   if (existingList.any { it.aid == state.aid } && existingList.none { it.cid == 0L }) return
   ```
   这样普通入口（真实 cid 列表）保持不动，`cid=0` 的占位种子会在详情返回后被 `applyUgcSeasonVideoList` 整体替换为真实 cid 与完整分集。

### 6.3 标题展示与文案

- 播放器分集面板标题从 `LazyColumn` 的 `item` 改为 `Column` 顶部固定 `Text`：原来作为列表第 0 项，`animateScrollToItem(当前集)` 在播到第 4 集以后会把标题滚出屏幕；固定后任意集都能看到合集名。
- `displayTitle` 避免重复前缀：接口 `meta.name` 本身可能是「合集·第九卷」，直接拼「合集：」会变成「合集：合集·第九卷」。规则：`title` 以「合集 / 系列」开头时原样使用，否则补「合集：/ 系列：」，总数 `> 0` 时追加 `（N）`。
- 时长字段在不同接口里有 `duration`（秒）与 `length`（`MM:SS`）两种，`parseDurationSeconds` 对缺冒号 / 非数字做容错返回 0，避免单个视频字段异常导致整段解析失败。

### 6.4 模拟器验证路径（无 deep link 时）

newBV 没有 `bilibili://space/<mid>` deep link，且未登录时关注列表 / 搜索不可用。验证 UP 主页可走：详情页点 UP 名进入 `UserSpaceRoute(mid, name, face)`。要直达指定 UP（如 `mid=181699543`），可在 debug 包里临时用 instrumentation 往 `AppDatabase.db` 的搜索历史表插入一条 `BV号`，重启后在搜索页点历史 → 进视频详情 → 点 UP 名。观察 `adb logcat -d | grep -A5 "FATAL EXCEPTION"` 确认无崩溃；分集面板按钮为底部控件栏第 3 个图标（`ControllerIcon` 顺序：播放/暂停 → 下一集 → 分集）。

## 7. 边界与注意事项

- **多分段合集**：`findSectionIndexByAid` 只取所在分段，不把其他分段混入列表，与原合集 UI 的行为一致。
- **视频不在合集分段中**（例如合集信息存在但当前稿件是番外 / 已被移出）：返回 -1，走单条兜底，不能仅凭 `detail.ugcSeason != null` 就判定。
- **`aid` 才是合集分集主键**：UGC 合集各集 `cid` 也不同，但 `aid` 是分段定位与「是否已在列表」判断（`videoList.any { it.aid == aid }`）的稳定键；`hasNextEpisode` / 下一集查找同样按 `aid` 定位。
- **列表已有当前视频时不要覆盖**：`ensureVideoList` 先判断列表是否已包含当前 aid，避免覆盖详情页 / 合集入口已准备好的多集列表；但 `cid=0` 的占位种子列表是例外，必须允许被完整 `ugcSeason` 替换。
- **`cid=0` 占位条目必须有唯一 key**：任何用 `key = { it.cid }` 的 `LazyColumn` / `LazyRow` 遇到多条 `cid=0` 都会崩（`Key "0" was already used`），统一改为 `"${it.aid}-${it.cid}"`。
- **续页 page_size 必须与服务端首屏预置条数一致**：列表接口预置 6 条时，续页要用 `page_size=6` 从 `page_num=2` 起翻，否则 `(page_num-1)*page_size` 会跳过中间条目，前端把空页误判为「已加载完」。
- **标题放在滚动容器外**：合集标题固定在分集面板顶部，不要作为 `LazyColumn` 第一项，否则自动滚动到当前集后标题会被滚出视野。
- **详情加载失败的降级**：保持单条条目与 `ugcPages`，分集入口至少能看到当前视频，不出现空面板。
- **异步竞态**：`playNewVideo` 的详情回填以 `_uiState.value.aid == newVideo.aid` 守卫。
- **标题清理**：每次无标题更新（详情页普通播放、分 P 播放、播放器单条兜底）都传 `null` 覆盖，避免上一个合集的标题残留。
- **解析层是前提**：若目标项目 UI 层已支持合集但问题依旧，先确认 HTTP / gRPC 两侧的 `ugc_season`（`ugcSeason`）映射都完整（本仓库 `VideoDetail.fromVideoDetail` 与 `fromViewReply` 均有映射），再用真实接口响应做一次反序列化测试。

## 8. 移植到其他同类项目的检查清单

1. 找到「跳转播放器前写播放列表」的所有入口：详情主按钮、分 P / 合集行、选集弹窗、番剧分集页、历史 / 收藏 / 搜索直接起播、相关视频切换。
2. 确认列表数据源有「整段写入」的 API；若没有标题字段，按需增加可空的列表标题（或把标题放进列表状态容器），并确保单条写入时清空旧标题。
3. 增加公共的「aid → 合集分段下标」判定函数，**只匹配当前 aid 所在分段**，不匹配时保持原单条行为。
4. 详情主播放按钮改为：属于合集 → 整段写入；否则原逻辑。
5. 播放器 `ensureVideoList` 类兜底函数：列表无当前 aid 时，合集优先、单条兜底；详情为空时不崩。
6. 跨 aid 切换（相关视频）在详情加载完成后尝试恢复合集列表，并加 `aid` 竞态守卫。
7. 分集面板展示标题：标题固定在滚动容器外（不要作为列表项）；列表 key 用 `"aid-cid"`，不要用单独的 `cid`。
8. 若还移植 UP 主页「合集和系列」：列表接口（`seasons_series_list`）加 WBI 签名；预置 6 条的分段续页必须用 `page_size=6` 从第 2 页起翻，并按 `total` 判断结束；点击卡片写入的占位种子 `cid=0`，要保证 key 唯一且 `ensureVideoList` 允许被完整 `ugcSeason` 替换。
9. 补齐测试：合集命中 / 合集未命中 / 无合集 / 跨 aid 切换 / 标题写入与清空 / 种子列表替换 / 分段续页去重与总数判断；跑 lint、detekt 与全量单测。
10. 用真实合集稿件（如 `BV1asXGYfEcm`）走一遍四类入口回归；UP 主页合集另验证横向滑动加载第 6 集之后的内容、点击进入播放器打开「分集」无 `Key "0"` 崩溃且列表为完整分集。
