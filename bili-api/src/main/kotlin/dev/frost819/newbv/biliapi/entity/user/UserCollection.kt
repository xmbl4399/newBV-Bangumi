package dev.frost819.newbv.biliapi.entity.user

import dev.frost819.newbv.biliapi.http.entity.user.UserCollectionSectionsData
import dev.frost819.newbv.biliapi.http.entity.user.UserSeasonArchivesData
import dev.frost819.newbv.biliapi.http.entity.user.UserSeriesArchivesData
import dev.frost819.newbv.biliapi.http.util.toSmartDate

/** 合集 / 系列分类。 */
enum class UserCollectionKind {
    SEASON,
    SERIES,
}

/** 合集和系列中的一个分段（合集或系列）及其首屏视频。 */
data class UserCollectionSection(
    val kind: UserCollectionKind,
    val id: Long,
    val title: String,
    val totalCount: Int = 0,
    val videos: List<SpaceVideo> = emptyList(),
) {
    val stableId: String get() = "${kind.name}:$id"

    val displayTitle: String
        get() {
            val prefix = if (kind == UserCollectionKind.SEASON) "合集" else "系列"
            val base =
                if (title.startsWith("合集") || title.startsWith("系列")) {
                    title
                } else {
                    "$prefix：$title"
                }
            return if (totalCount > 0) "$base（$totalCount）" else base
        }

    companion object {
        fun fromHttp(
            http: UserCollectionSectionsData.Section,
            kind: UserCollectionKind,
        ): UserCollectionSection? {
            val meta = http.meta ?: return null
            val id =
                when (kind) {
                    UserCollectionKind.SEASON -> meta.seasonId
                    UserCollectionKind.SERIES -> meta.seriesId
                }
            if (id <= 0L || meta.name.isBlank() || http.archives.isEmpty()) return null
            return UserCollectionSection(
                kind = kind,
                id = id,
                title = meta.name.trim(),
                totalCount = meta.total,
                videos = http.archives.map { it.toSpaceVideo() },
            )
        }
    }
}

/** 合集和系列列表的一页。 */
data class UserCollectionSectionsDataPage(
    val sections: List<UserCollectionSection> = emptyList(),
    val totalPages: Int = 1,
) {
    companion object {
        fun fromHttp(data: UserCollectionSectionsData): UserCollectionSectionsDataPage {
            val lists = data.itemsLists
            val sections =
                buildList {
                    lists?.seasonsList?.forEach {
                        UserCollectionSection
                            .fromHttp(
                                it,
                                UserCollectionKind.SEASON,
                            )?.let(::add)
                    }
                    lists?.seriesList?.forEach {
                        UserCollectionSection
                            .fromHttp(
                                it,
                                UserCollectionKind.SERIES,
                            )?.let(::add)
                    }
                }
            return UserCollectionSectionsDataPage(
                sections = sections,
                totalPages = (lists?.page?.total ?: 1).coerceAtLeast(1),
            )
        }
    }
}

/** 合集 / 系列内分集列表的一页。 */
data class UserCollectionVideosPage(
    val videos: List<SpaceVideo> = emptyList(),
    val totalCount: Int? = null,
) {
    companion object {
        fun fromSeason(data: UserSeasonArchivesData) =
            UserCollectionVideosPage(
                videos = data.archives.map { it.toSpaceVideo() },
                totalCount = data.page?.total?.takeIf { it > 0 },
            )

        fun fromSeries(data: UserSeriesArchivesData) =
            UserCollectionVideosPage(
                videos = data.archives.map { it.toSpaceVideo() },
                totalCount = data.page?.total?.takeIf { it > 0 },
            )
    }
}

private fun parseDurationSeconds(length: String): Int {
    val parts = length.split(":")
    val minutes = parts.firstOrNull()?.toIntOrNull() ?: 0
    val seconds = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return minutes * 60 + seconds
}

private fun UserCollectionSectionsData.CollectionArchive.toSpaceVideo(): SpaceVideo {
    val duration =
        when {
            duration > 0L -> duration.toInt()
            length.isNotBlank() -> parseDurationSeconds(length)
            else -> 0
        }
    val view = stat?.view?.takeIf { it > 0 } ?: stat?.play?.takeIf { it > 0 } ?: play
    val danmakuCount = stat?.danmaku?.takeIf { it > 0 } ?: danmaku ?: videoReview
    return SpaceVideo(
        aid = aid,
        bvid = bvid,
        title = title,
        cover = pic.ifBlank { cover },
        author = owner?.name.orEmpty(),
        duration = duration,
        play = view,
        danmaku = danmakuCount.toInt(),
        pubTime = pubdate.takeIf { it > 0 }?.toSmartDate() ?: pubDateText.ifBlank { null },
    )
}
