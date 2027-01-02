package dev.frost819.newbv.biliapi.entity.user

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.http.entity.user.UserCollectionSectionsData
import dev.frost819.newbv.biliapi.http.entity.user.UserSeasonArchivesData
import dev.frost819.newbv.biliapi.http.entity.user.UserSeriesArchivesData
import org.junit.jupiter.api.Test

class UserCollectionTest {
    @Test
    fun `fromHttp parses seasons and series in order and skips invalid items`() {
        val season =
            UserCollectionSectionsData.Section(
                meta = UserCollectionSectionsData.Section.Meta(seasonId = 5011426, name = "第九卷", total = 17),
                archives =
                    listOf(
                        UserCollectionSectionsData.CollectionArchive(
                            aid = 100L,
                            bvid = "BV100",
                            title = "第一集",
                            pic = "https://example.com/1.jpg",
                            length = "10:41",
                            play = 199000,
                        ),
                    ),
            )
        val series =
            UserCollectionSectionsData.Section(
                meta = UserCollectionSectionsData.Section.Meta(seriesId = 99, name = "广播剧", total = 9),
                archives =
                    listOf(
                        UserCollectionSectionsData.CollectionArchive(
                            aid = 200L,
                            bvid = "BV200",
                            title = "第一回",
                            cover = "https://example.com/2.jpg",
                            length = "07:12",
                            owner = UserCollectionSectionsData.CollectionArchive.Owner(name = "UP"),
                        ),
                    ),
            )
        val empty =
            UserCollectionSectionsData.Section(
                meta = UserCollectionSectionsData.Section.Meta(seasonId = 0, name = "无效"),
            )

        val page =
            UserCollectionSectionsDataPage.fromHttp(
                UserCollectionSectionsData(
                    itemsLists =
                        UserCollectionSectionsData.ItemsLists(
                            page = UserCollectionSectionsData.ItemsLists.Page(total = 3),
                            seasonsList = listOf(season, empty),
                            seriesList = listOf(series),
                        ),
                ),
            )

        assertThat(page.totalPages).isEqualTo(3)
        assertThat(page.sections.map { it.stableId }).containsExactly("SEASON:5011426", "SERIES:99").inOrder()
        assertThat(page.sections[0].displayTitle).isEqualTo("合集：第九卷（17）")
        assertThat(
            page.sections[0]
                .videos
                .single()
                .duration,
        ).isEqualTo(641)
        assertThat(
            page.sections[0]
                .videos
                .single()
                .play,
        ).isEqualTo(199000)
        assertThat(page.sections[1].displayTitle).isEqualTo("系列：广播剧（9）")
        assertThat(
            page.sections[1]
                .videos
                .single()
                .author,
        ).isEqualTo("UP")
    }

    @Test
    fun `displayTitle avoids duplicated collection prefix`() {
        val section =
            UserCollectionSection(
                kind = UserCollectionKind.SEASON,
                id = 1L,
                title = "合集·第九卷",
                totalCount = 17,
            )
        assertThat(section.displayTitle).isEqualTo("合集·第九卷（17）")
    }

    @Test
    fun `fromSeason and fromSeries map archives`() {
        val archive =
            UserCollectionSectionsData.CollectionArchive(
                aid = 10L,
                bvid = "BV10",
                title = "分集",
                pic = "https://example.com/c.jpg",
                duration = 378L,
                stat = UserCollectionSectionsData.CollectionArchive.Stat(view = 225000, danmaku = 9602),
            )
        val seasonPage =
            UserCollectionVideosPage.fromSeason(
                UserSeasonArchivesData(
                    archives = listOf(archive),
                    page = UserCollectionSectionsData.ItemsLists.Page(total = 17),
                ),
            )
        val seriesPage =
            UserCollectionVideosPage.fromSeries(
                UserSeriesArchivesData(
                    archives = listOf(archive),
                    page = UserCollectionSectionsData.ItemsLists.Page(total = 9),
                ),
            )

        assertThat(seasonPage.totalCount).isEqualTo(17)
        assertThat(seriesPage.totalCount).isEqualTo(9)
        assertThat(seasonPage.videos.single().duration).isEqualTo(378)
        assertThat(seasonPage.videos.single().play).isEqualTo(225000)
        assertThat(seasonPage.videos.single().danmaku).isEqualTo(9602)
    }
}
