package dev.frost819.newbv.app.viewmodel.user

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.frost819.newbv.app.data.VideoInfoRepository
import dev.frost819.newbv.app.entity.player.VideoListItem
import dev.frost819.newbv.biliapi.entity.user.SpaceVideo
import dev.frost819.newbv.biliapi.entity.user.SpaceVideoOrder
import dev.frost819.newbv.biliapi.entity.user.SpaceVideoPage
import dev.frost819.newbv.biliapi.entity.user.UserCollectionSection
import dev.frost819.newbv.biliapi.repositories.UserRepository
import dev.frost819.newbv.core.log.Loggers
import dev.frost819.newbv.data.datastore.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import dev.frost819.newbv.biliapi.entity.ApiType as BiliApiType
import dev.frost819.newbv.data.datastore.ApiType as DataApiType

private const val LOAD_TIMEOUT_MS = 10_000L

/** 用户空间页 Tab。 */
enum class UserSpaceTab {
    /** 投稿视频网格 */
    Archive,

    /** 合集和系列 */
    Collections,
}

/** 单个合集 / 系列分段的分页状态。 */
data class UserCollectionSectionState(
    val section: UserCollectionSection,
    val nextPage: Int = 2,
    val hasMore: Boolean = true,
    val loading: Boolean = false,
)

/**
 * 用户空间页 UiState。
 *
 * 与原版 BV 一致：用户名和头像由来源页通过路由传入，不单独调用 API 获取。
 */
data class UserSpaceUiState(
    val mid: Long = 0L,
    val name: String = "",
    val face: String = "",
    val tab: UserSpaceTab = UserSpaceTab.Archive,
    val videos: List<SpaceVideo> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val hasMore: Boolean = true,
    val isFollowing: Boolean = false,
    val followLoading: Boolean = false,
    val collectionSections: List<UserCollectionSectionState> = emptyList(),
    val collectionLoading: Boolean = false,
    val collectionError: Boolean = false,
    val collectionHasMore: Boolean = true,
)

/**
 * 用户空间页一次性 UI 事件。
 */
sealed interface UserSpaceUiEffect {
    /** 显示 Toast 消息。 */
    data class ShowToast(
        val message: String,
    ) : UserSpaceUiEffect
}

/**
 * 用户空间页 ViewModel。
 *
 * 管理用户投稿视频列表分页和当前用户对 TA 的关注状态。
 * 用户名和头像由 [init] 从路由参数传入，不调用 getUserInfo API（与原版 BV 行为一致）。
 *
 * @param userRepository 用户数据仓库。
 */
@HiltViewModel
class UserSpaceViewModel
    @Inject
    constructor(
        private val userRepository: UserRepository,
        private val videoInfoRepository: VideoInfoRepository,
    ) : ViewModel() {
        private val logger = Loggers.get("UserSpaceViewModel")

        private val _uiState = MutableStateFlow(UserSpaceUiState())
        val uiState: StateFlow<UserSpaceUiState> = _uiState.asStateFlow()

        private val _uiEffect = MutableSharedFlow<UserSpaceUiEffect>()
        val uiEffect: SharedFlow<UserSpaceUiEffect> = _uiEffect.asSharedFlow()

        private var videoPage = SpaceVideoPage()
        private var collectionPage = 1
        private var collectionTotalPages = 1
        private var collectionRequestToken = 0
        private val loadedCollectionIds = mutableSetOf<String>()

        private fun prefApiType(): BiliApiType =
            when (Prefs.apiType) {
                DataApiType.Web -> BiliApiType.Web
                DataApiType.App -> BiliApiType.App
            }

        /**
         * 初始化：设置用户信息（由路由传入），加载投稿视频列表。
         *
         * @param mid 用户 MID
         * @param name 用户名（从详情页/播放器/卡片传入）
         * @param face 头像 URL（可选）
         */
        fun init(
            mid: Long,
            name: String = "",
            face: String? = null,
        ) {
            val sameMid = _uiState.value.mid == mid
            val hasCachedVideos = sameMid && _uiState.value.videos.isNotEmpty()

            if (!hasCachedVideos) {
                _uiState.update {
                    it.copy(
                        mid = mid,
                        name = name,
                        face = face ?: "",
                        // 切换到其他用户时先清空关注状态，等待本次查询返回
                        isFollowing = if (sameMid) it.isFollowing else false,
                        tab = if (sameMid) it.tab else UserSpaceTab.Archive,
                        collectionSections = if (sameMid) it.collectionSections else emptyList(),
                        collectionHasMore = true,
                    )
                }
                if (!sameMid) resetCollections()
                loadVideos(mid)
            }

            // 列表可复用，但关注状态每次进入都要刷新：用户可能刚从详情页关注/取关后返回本页
            viewModelScope.launch { refreshFollowStatus(mid) }
        }

        /**
         * 切换关注状态。
         *
         * 未关注时关注，已关注时取消关注。请求失败或接口返回非 0 码时
         * 通过 [uiEffect] 发出 Toast，并保持原状态不变。
         */
        fun toggleFollow() {
            val state = _uiState.value
            if (state.mid == 0L || state.followLoading) return

            val wasFollowing = state.isFollowing
            val preferApiType = prefApiType()
            _uiState.update { it.copy(followLoading = true) }

            viewModelScope.launch {
                runCatching {
                    withTimeout(LOAD_TIMEOUT_MS) {
                        if (wasFollowing) {
                            userRepository.unfollowUser(mid = state.mid, preferApiType = preferApiType)
                        } else {
                            userRepository.followUser(mid = state.mid, preferApiType = preferApiType)
                        }
                    }
                }.onSuccess { success ->
                    if (success) {
                        _uiState.update { it.copy(isFollowing = !wasFollowing, followLoading = false) }
                    } else {
                        _uiState.update { it.copy(followLoading = false) }
                        _uiEffect.emit(
                            UserSpaceUiEffect.ShowToast(
                                "${if (wasFollowing) "取消关注" else "关注"}失败",
                            ),
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) {
                        throw error
                    }
                    logger.error(error) { "Failed to toggle follow" }
                    _uiState.update { it.copy(followLoading = false) }
                    _uiEffect.emit(
                        UserSpaceUiEffect.ShowToast(
                            "${if (wasFollowing) "取消关注" else "关注"}失败: ${error.message ?: "未知错误"}",
                        ),
                    )
                }
            }
        }

        /**
         * 拉取当前用户对 [mid] 的关注状态。
         *
         * 用户在本页手动切换关注期间（[UserSpaceUiState.followLoading] 为 true）忽略结果，
         * 避免慢查询返回后用旧值覆盖刚切换的状态。
         */
        private suspend fun refreshFollowStatus(mid: Long) {
            if (mid == 0L) return

            runCatching {
                userRepository.checkIsFollowing(mid)
            }.onSuccess { following ->
                if (!_uiState.value.followLoading) {
                    _uiState.update { it.copy(isFollowing = following ?: false) }
                }
            }.onFailure { error ->
                if (error is CancellationException && error !is TimeoutCancellationException) {
                    throw error
                }
                logger.error(error) { "Failed to fetch following status" }
            }
        }

        fun selectTab(tab: UserSpaceTab) {
            if (_uiState.value.tab == tab) return
            _uiState.update { it.copy(tab = tab) }
            if (tab == UserSpaceTab.Collections) {
                loadCollections(_uiState.value.mid)
            }
        }

        /**
         * 为合集 / 系列中的某个分段准备播放列表并带上合集标题。
         *
         * 点击分段内任一视频时，把该分段已加载的视频作为「分集」列表，
         * 播放器「分集」面板顶部显示合集名，与详情页合集入口保持一致。
         */
        fun prepareSectionPlaylist(
            section: UserCollectionSection,
            clickedAid: Long,
        ) {
            val items =
                section.videos.map {
                    VideoListItem(aid = it.aid, cid = 0L, title = it.title, authorMid = _uiState.value.mid)
                }
            if (items.isEmpty()) return
            val ordered =
                if (items.any { it.aid == clickedAid }) {
                    items
                } else {
                    items + VideoListItem(aid = clickedAid, cid = 0L, title = "")
                }
            videoInfoRepository.updateVideoList(ordered, section.displayTitle)
        }

        fun refresh(mid: Long) {
            videoPage = SpaceVideoPage()
            resetCollections()
            _uiState.update {
                it.copy(
                    videos = emptyList(),
                    hasMore = true,
                    error = false,
                )
            }
            loadVideos(mid)
            if (_uiState.value.tab == UserSpaceTab.Collections) loadCollections(mid)
        }

        private fun resetCollections() {
            collectionRequestToken++
            collectionPage = 1
            collectionTotalPages = 1
            loadedCollectionIds.clear()
            _uiState.update {
                it.copy(
                    collectionSections = emptyList(),
                    collectionHasMore = true,
                    collectionError = false,
                )
            }
        }

        fun loadCollections(mid: Long) {
            val state = _uiState.value
            if (mid <= 0L || state.collectionLoading || !state.collectionHasMore) return

            _uiState.update { it.copy(collectionLoading = true, collectionError = false) }
            val targetPage = collectionPage
            viewModelScope.launch {
                runCatching {
                    withTimeout(LOAD_TIMEOUT_MS) {
                        userRepository.getUserCollectionSections(mid = mid, pageNumber = targetPage)
                    }
                }.onSuccess { data ->
                    collectionPage = targetPage + 1
                    collectionTotalPages = data.totalPages
                    val inserted =
                        data.sections
                            .filter { loadedCollectionIds.add(it.stableId) }
                            .map { UserCollectionSectionState(section = it) }
                    _uiState.update {
                        it.copy(
                            collectionSections = it.collectionSections + inserted,
                            collectionLoading = false,
                            collectionHasMore = targetPage < collectionTotalPages,
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) {
                        throw error
                    }
                    logger.error(error) { "Failed to load user collection sections" }
                    _uiState.update { it.copy(collectionLoading = false, collectionError = true) }
                }
            }
        }

        /** 分段内横向滚动到末尾时加载下一页视频。 */
        fun loadMoreSectionVideos(
            mid: Long,
            sectionStableId: String,
        ) {
            val state = _uiState.value
            if (mid <= 0L || state.collectionLoading) return
            val index = state.collectionSections.indexOfFirst { it.section.stableId == sectionStableId }
            if (index == -1) return
            val sectionState = state.collectionSections[index]
            if (sectionState.loading || !sectionState.hasMore) return

            val section = sectionState.section
            val targetPage = sectionState.nextPage
            // 列表接口的每页 page_size 固定为 6（预置卡片），续页必须用同样的 6 才能不跳过视频
            val pageSize = 6
            val requestToken = collectionRequestToken
            updateSectionState(sectionStableId) { it.copy(loading = true) }

            viewModelScope.launch {
                runCatching {
                    withTimeout(LOAD_TIMEOUT_MS) {
                        userRepository.getUserCollectionVideos(
                            mid = mid,
                            kind = section.kind,
                            sectionId = section.id,
                            pageNumber = targetPage,
                            pageSize = pageSize,
                        )
                    }
                }.onSuccess { page ->
                    if (requestToken != collectionRequestToken) return@launch
                    val existingBvids = section.videos.map { it.bvid }.toSet()
                    val newVideos = page.videos.filter { it.bvid.isNotBlank() && it.bvid !in existingBvids }
                    val total = page.totalCount
                    updateSectionState(sectionStableId) { current ->
                        val merged = current.section.copy(videos = current.section.videos + newVideos)
                        // 接口按 (page_num-1)*6 跳过条目；空页并不等于后面没有数据，按总数判断是否结束
                        val reachedTotal = total != null && total > 0 && merged.videos.size >= total
                        current.copy(
                            section = merged,
                            nextPage = targetPage + 1,
                            hasMore = !reachedTotal && page.videos.isNotEmpty(),
                            loading = false,
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) {
                        throw error
                    }
                    logger.error(error) { "Failed to load section videos: $sectionStableId" }
                    if (requestToken == collectionRequestToken) {
                        updateSectionState(sectionStableId) { it.copy(loading = false) }
                    }
                }
            }
        }

        private fun updateSectionState(
            stableId: String,
            transform: (UserCollectionSectionState) -> UserCollectionSectionState,
        ) {
            _uiState.update { state ->
                state.copy(
                    collectionSections =
                        state.collectionSections.map { item ->
                            if (item.section.stableId == stableId) transform(item) else item
                        },
                )
            }
        }

        fun loadVideos(mid: Long) {
            if (_uiState.value.loading || !_uiState.value.hasMore) return

            _uiState.update { it.copy(loading = true, error = false) }

            viewModelScope.launch {
                runCatching {
                    withTimeout(LOAD_TIMEOUT_MS) {
                        userRepository.getSpaceVideos(
                            mid = mid,
                            order = SpaceVideoOrder.PubDate,
                            page = videoPage,
                            preferApiType = prefApiType(),
                        )
                    }
                }.onSuccess { data ->
                    _uiState.update {
                        it.copy(
                            videos = it.videos + data.videos,
                            loading = false,
                            hasMore = data.page.hasNext,
                        )
                    }
                    videoPage = data.page
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) {
                        throw error
                    }
                    logger.error(error) { "Failed to load space videos" }
                    _uiState.update { it.copy(loading = false, error = true) }
                }
            }
        }
    }
