package dev.frost819.newbv.app.ui.screen.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.GridSpacing
import dev.frost819.newbv.app.ui.component.ListFooterTip
import dev.frost819.newbv.app.ui.component.TopNav
import dev.frost819.newbv.app.ui.component.TopNavItem
import dev.frost819.newbv.app.ui.component.TvLazyVerticalGrid
import dev.frost819.newbv.app.ui.component.UpActionButton
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.ui.component.videocard.SmallVideoCard
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.navigation.UserSpaceRoute
import dev.frost819.newbv.app.ui.navigation.navigateFromVideoCard
import dev.frost819.newbv.app.util.ToastUtils
import dev.frost819.newbv.app.util.formatHourMinSec
import dev.frost819.newbv.app.util.toWanString
import dev.frost819.newbv.app.viewmodel.common.CollectWatchLaterEffects
import dev.frost819.newbv.app.viewmodel.common.WatchLaterViewModel
import dev.frost819.newbv.app.viewmodel.user.UserCollectionSectionState
import dev.frost819.newbv.app.viewmodel.user.UserSpaceTab
import dev.frost819.newbv.app.viewmodel.user.UserSpaceUiEffect
import dev.frost819.newbv.app.viewmodel.user.UserSpaceUiState
import dev.frost819.newbv.app.viewmodel.user.UserSpaceViewModel
import dev.frost819.newbv.biliapi.entity.user.SpaceVideo
import dev.frost819.newbv.biliapi.entity.user.UserCollectionSection
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * 用户空间页。
 *
 * 展示用户信息（头像、昵称、关注按钮）和投稿视频网格。
 * 用户名和头像由路由参数传入，不单独调用 API 获取（与原版 BV 行为一致）。
 */
fun NavGraphBuilder.userSpaceScreen(navController: NavController) {
    composable<UserSpaceRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<UserSpaceRoute>()
        val viewModel: UserSpaceViewModel = hiltViewModel()
        UserSpaceScreen(
            mid = route.mid,
            name = route.name ?: "",
            face = route.face,
            viewModel = viewModel,
            navController = navController,
        )
    }
}

@Composable
private fun UserSpaceScreen(
    mid: Long,
    name: String,
    face: String?,
    viewModel: UserSpaceViewModel,
    navController: NavController,
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val focusSaver = rememberFocusSaver()
    val watchLaterViewModel: WatchLaterViewModel = hiltViewModel()
    val context = LocalContext.current

    CollectWatchLaterEffects(watchLaterViewModel)

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is UserSpaceUiEffect.ShowToast -> ToastUtils.show(context, effect.message)
            }
        }
    }

    LaunchedEffect(mid) {
        viewModel.init(mid, name, face)
    }

    focusSaver.RestoreFocus()

    LaunchedEffect(gridState, state.videos.size) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.distinctUntilChanged()
            .filter { index ->
                state.tab == UserSpaceTab.Archive &&
                    index != null &&
                    index >= state.videos.size - 20
            }.collect {
                viewModel.loadVideos(mid)
            }
    }

    if (state.tab == UserSpaceTab.Archive) {
        ArchiveContent(
            state = state,
            mid = mid,
            gridState = gridState,
            focusSaver = focusSaver,
            watchLaterViewModel = watchLaterViewModel,
            navController = navController,
            onToggleFollow = { viewModel.toggleFollow() },
            onRetry = { viewModel.loadVideos(mid) },
            onSelectTab = { viewModel.selectTab(it) },
        )
    } else {
        CollectionsContent(
            state = state,
            mid = mid,
            focusSaver = focusSaver,
            watchLaterViewModel = watchLaterViewModel,
            navController = navController,
            onToggleFollow = { viewModel.toggleFollow() },
            onSelectTab = { viewModel.selectTab(it) },
            onLoadMore = { viewModel.loadCollections(mid) },
            onLoadMoreSectionVideos = { stableId -> viewModel.loadMoreSectionVideos(mid, stableId) },
            onPrepareSectionPlaylist = { section, aid -> viewModel.prepareSectionPlaylist(section, aid) },
        )
    }
}

@Composable
private fun UserSpaceTabBar(
    state: UserSpaceUiState,
    onSelectTab: (UserSpaceTab) -> Unit,
) {
    TopNav(
        items = UserSpaceTab.entries.map { UserSpaceTabItem(it) },
        selectedIndex = state.tab.ordinal,
        isLargePadding = false,
        onSelectedChanged = { onSelectTab((it as UserSpaceTabItem).tab) },
        onClick = { onSelectTab((it as UserSpaceTabItem).tab) },
    )
}

private data class UserSpaceTabItem(
    val tab: UserSpaceTab,
) : TopNavItem {
    override val displayName: String
        get() =
            when (tab) {
                UserSpaceTab.Archive -> "投稿"
                UserSpaceTab.Collections -> "合集和系列"
            }
}

@Composable
private fun ArchiveContent(
    state: UserSpaceUiState,
    mid: Long,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    focusSaver: FocusSaver,
    watchLaterViewModel: WatchLaterViewModel,
    navController: NavController,
    onToggleFollow: () -> Unit,
    onRetry: () -> Unit,
    onSelectTab: (UserSpaceTab) -> Unit,
) {
    TvLazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(GridSpacing.contentPadding),
        horizontalArrangement = Arrangement.spacedBy(GridSpacing.horizontal),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            UserSpaceHeader(
                state = state,
                focusSaver = focusSaver,
                onToggleFollow = onToggleFollow,
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            UserSpaceTabBar(state = state, onSelectTab = onSelectTab)
        }

        itemsIndexed(
            items = state.videos,
            key = { _, item -> item.aid },
        ) { index, video ->
            val cardData = remember(video, mid) { video.toCardData(mid) }
            SmallVideoCard(
                modifier = Modifier.focusSaverItem(focusSaver, "user_space_$index"),
                data = cardData,
                onClick = { navController.navigateFromVideoCard(cardData) },
                onGoToDetailPage = {
                    navController.navigateFromVideoCard(cardData, forceDetail = true)
                },
                onGoToUpPage = {},
                onAddWatchLater = { watchLaterViewModel.addToView(aid = video.aid) },
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            ListFooterTip(
                isLoading = state.loading,
                isError = state.error,
                hasMore = state.hasMore,
                itemsIsEmpty = state.videos.isEmpty(),
                onRetry = onRetry,
            )
        }
    }
}

@Composable
private fun CollectionsContent(
    state: UserSpaceUiState,
    mid: Long,
    focusSaver: FocusSaver,
    watchLaterViewModel: WatchLaterViewModel,
    navController: NavController,
    onToggleFollow: () -> Unit,
    onSelectTab: (UserSpaceTab) -> Unit,
    onLoadMore: () -> Unit,
    onLoadMoreSectionVideos: (String) -> Unit,
    onPrepareSectionPlaylist: (UserCollectionSection, Long) -> Unit,
) {
    val listState = rememberLazyGridState()
    LaunchedEffect(listState, state.collectionSections.size) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.distinctUntilChanged()
            .filter { index -> index != null && index >= state.collectionSections.size + 1 }
            .collect { onLoadMore() }
    }

    TvLazyVerticalGrid(
        state = listState,
        columns = GridCells.Fixed(1),
        contentPadding = PaddingValues(GridSpacing.contentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            UserSpaceHeader(
                state = state,
                focusSaver = focusSaver,
                onToggleFollow = onToggleFollow,
            )
        }
        item {
            UserSpaceTabBar(state = state, onSelectTab = onSelectTab)
        }

        itemsIndexed(
            items = state.collectionSections,
            key = { _, item -> item.section.stableId },
        ) { index, sectionState ->
            CollectionSectionRow(
                sectionState = sectionState,
                mid = mid,
                focusSaver = focusSaver,
                index = index,
                watchLaterViewModel = watchLaterViewModel,
                navController = navController,
                onLoadMoreVideos = { onLoadMoreSectionVideos(sectionState.section.stableId) },
                onPreparePlaylist = onPrepareSectionPlaylist,
            )
        }

        item {
            ListFooterTip(
                isLoading = state.collectionLoading,
                isError = state.collectionError,
                hasMore = state.collectionHasMore,
                itemsIsEmpty = state.collectionSections.isEmpty(),
                onRetry = onLoadMore,
            )
        }
    }
}

@Composable
private fun CollectionSectionRow(
    sectionState: UserCollectionSectionState,
    mid: Long,
    focusSaver: FocusSaver,
    index: Int,
    watchLaterViewModel: WatchLaterViewModel,
    navController: NavController,
    onLoadMoreVideos: () -> Unit,
    onPreparePlaylist: (UserCollectionSection, Long) -> Unit,
) {
    val section = sectionState.section
    val rowState = rememberLazyListState()
    LaunchedEffect(rowState, section.videos.size) {
        snapshotFlow {
            rowState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.distinctUntilChanged()
            .filter { last -> last != null && last >= section.videos.size - 3 }
            .collect { onLoadMoreVideos() }
    }

    Column {
        Text(
            text = section.displayTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(GridSpacing.horizontal),
            verticalAlignment = Alignment.Top,
        ) {
            itemsIndexed(
                items = section.videos,
                key = { _, video -> video.bvid.ifBlank { video.aid.toString() } },
            ) { videoIndex, video ->
                val cardData = remember(video, mid) { video.toCardData(mid) }
                SmallVideoCard(
                    modifier =
                        Modifier
                            .width(210.dp)
                            .focusSaverItem(focusSaver, "user_collection_${index}_$videoIndex"),
                    data = cardData,
                    onClick = {
                        onPreparePlaylist(section, video.aid)
                        navController.navigateFromVideoCard(cardData)
                    },
                    onGoToDetailPage = {
                        onPreparePlaylist(section, video.aid)
                        navController.navigateFromVideoCard(cardData, forceDetail = true)
                    },
                    onGoToUpPage = {},
                    onAddWatchLater = { watchLaterViewModel.addToView(aid = video.aid) },
                )
            }
            if (sectionState.loading) {
                item {
                    Box(
                        modifier = Modifier.width(210.dp).height(130.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "加载中…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

private fun SpaceVideo.toCardData(mid: Long): VideoCardData {
    val durationMs = duration * 1000L
    val progressRatio =
        if (playbackPosition > 0) {
            playbackPosition / 100f
        } else {
            null
        }
    return VideoCardData(
        avid = aid,
        bvid = bvid,
        title = title,
        cover = cover,
        playString = play.takeIf { it != -1L }.toWanString(),
        danmakuString = danmaku.takeIf { it != -1 }.toWanString(),
        timeString = durationMs.formatHourMinSec(),
        upName = author.ifBlank { "" },
        upMid = mid,
        pubTime = pubTime,
        progress = progressRatio,
    )
}

@Composable
private fun UserSpaceHeader(
    state: UserSpaceUiState,
    focusSaver: FocusSaver,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.face.isNotEmpty()) {
            AsyncImage(
                model = state.face,
                contentDescription = state.name,
                modifier =
                    Modifier
                        .size(80.dp)
                        .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            Spacer(modifier = Modifier.width(16.dp))
        }

        // fill = false 让名称列只占内容宽度，关注按钮紧跟名称右侧，而不是被顶到屏幕最右
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = state.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        UpActionButton(
            text = if (state.isFollowing) "已关注" else "关注",
            icon = if (state.isFollowing) Icons.Rounded.PersonAdd else Icons.Outlined.PersonAdd,
            highlighted = state.isFollowing,
            onClick = onToggleFollow,
            modifier = Modifier.focusSaverItem(focusSaver, "follow"),
        )
    }
}
