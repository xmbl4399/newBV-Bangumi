package dev.frost819.newbv.biliapi.http.entity.user

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * UP 主空间「合集和系列」列表（`/x/polymer/web-space/seasons_series_list`）。
 *
 * `items_lists` 下同时包含 `seasons_list`（合集）与 `series_list`（系列），
 * 每项带有 `meta`（标题 / id / 总数）和预置的 `archives`（首屏视频卡片）。
 */
@Serializable
data class UserCollectionSectionsData(
    @SerialName("items_lists")
    val itemsLists: ItemsLists? = null,
) {
    @Serializable
    data class ItemsLists(
        val page: Page? = null,
        @SerialName("seasons_list")
        val seasonsList: List<Section> = emptyList(),
        @SerialName("series_list")
        val seriesList: List<Section> = emptyList(),
    ) {
        @Serializable
        data class Page(
            @SerialName("page_num")
            val pageNum: Int = 1,
            @SerialName("page_size")
            val pageSize: Int = 10,
            val total: Int = 0,
        )
    }

    @Serializable
    data class Section(
        val meta: Meta? = null,
        val archives: List<CollectionArchive> = emptyList(),
    ) {
        @Serializable
        data class Meta(
            @SerialName("season_id")
            val seasonId: Long = 0L,
            @SerialName("series_id")
            val seriesId: Long = 0L,
            val name: String = "",
            val total: Int = 0,
        )
    }

    /** 合集列表内的视频卡片字段与空间投稿 / 合集分集接口略有差异，使用宽松可空字段。 */
    @Serializable
    data class CollectionArchive(
        val aid: Long = 0L,
        val bvid: String = "",
        val cid: Long = 0L,
        val title: String = "",
        val pic: String = "",
        val cover: String = "",
        val duration: Long = 0L,
        val length: String = "",
        val pubdate: Long = 0L,
        val play: Long = 0L,
        val danmaku: Long = 0L,
        val videoReview: Long = 0L,
        val owner: Owner? = null,
        val stat: Stat? = null,
        @SerialName("pub_date")
        val pubDateText: String = "",
    ) {
        @Serializable
        data class Owner(
            val mid: Long = 0L,
            val name: String = "",
        )

        @Serializable
        data class Stat(
            val view: Long = 0L,
            val danmaku: Long = 0L,
            val play: Long = 0L,
        )
    }
}

/**
 * 合集（season）分集列表（`/x/polymer/web-space/seasons_archives_list`）。
 */
@Serializable
data class UserSeasonArchivesData(
    val archives: List<UserCollectionSectionsData.CollectionArchive> = emptyList(),
    val page: UserCollectionSectionsData.ItemsLists.Page? = null,
)

/**
 * 系列（series）视频列表（`/x/series/archives`）。
 */
@Serializable
data class UserSeriesArchivesData(
    val archives: List<UserCollectionSectionsData.CollectionArchive> = emptyList(),
    val page: UserCollectionSectionsData.ItemsLists.Page? = null,
)
