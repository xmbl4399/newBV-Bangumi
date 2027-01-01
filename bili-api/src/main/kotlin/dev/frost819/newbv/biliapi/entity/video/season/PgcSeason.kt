package dev.frost819.newbv.biliapi.entity.video.season

import dev.frost819.newbv.biliapi.http.entity.season.OtherSeason

data class UgcSeason(
    val id: Int,
    val title: String,
    val cover: String,
    val sections: List<Section>,
) {
    companion object {
        fun fromUgcSeason(ugcSeason: bilibili.app.view.v1.UgcSeason) =
            UgcSeason(
                id = ugcSeason.id.toInt(),
                title = ugcSeason.title,
                cover = ugcSeason.cover,
                sections = ugcSeason.sectionsList.map { Section.fromSection(it) },
            )

        fun fromUgcSeason(ugcSeason: dev.frost819.newbv.biliapi.http.entity.video.UgcSeason) =
            UgcSeason(
                id = ugcSeason.id,
                title = ugcSeason.title,
                cover = ugcSeason.cover,
                sections = ugcSeason.sections.map { Section.fromSection(it) },
            )
    }
}

/**
 * 查找包含视频 [aid] 的分段在 [UgcSeason.sections] 中的下标；不属于该合集时返回 -1。
 *
 * UGC 合集的每一集都是独立稿件（各自 aid 不同），用它按当前播放的 aid 定位所在分段。
 */
fun UgcSeason.findSectionIndexByAid(aid: Long): Int =
    sections.indexOfFirst { section -> section.episodes.any { it.aid == aid } }

/**
 * 剧集信息
 *
 * @param seasonId 剧集id
 * @param title 剧集标题，仅 App 端
 * @param shortTitle 剧集短标题，用于 TabRow 处显示
 */
data class PgcSeason(
    val seasonId: Int,
    val title: String?,
    val shortTitle: String,
    val cover: String,
    val horizontalCover: String?,
) {
    companion object {
        fun fromSeason(season: OtherSeason): PgcSeason =
            PgcSeason(
                seasonId = season.seasonId,
                title = season.title,
                shortTitle = season.seasonTitle,
                cover = season.cover,
                horizontalCover = season.horizontalCover ?: season.newEp.cover,
            )
    }
}
