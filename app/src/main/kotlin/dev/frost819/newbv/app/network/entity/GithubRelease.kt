package dev.frost819.newbv.app.network.entity

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 匹配 Release 标题末尾括号内的版本号，兼容全角与半角括号。 */
private val PARENTHESIZED_VERSION = Regex("[（(]([^（()）]+)[)）]\\s*$")

/**
 * GitHub Release 数据模型。
 *
 * 对应 `GET /repos/{owner}/{repo}/releases/latest` 响应。
 *
 * @property assets 附件列表（APK 等）。
 * @property body Release Notes 正文。
 * @property name Release 标题。
 * @property tagName Git 标签名。
 * @property prerelease 是否为预发布。
 */
@Serializable
data class GithubRelease(
    val assets: List<Asset>,
    @SerialName("assets_url")
    val assetsUrl: String,
    val body: String,
    @SerialName("created_at")
    val createdAt: String,
    val draft: Boolean,
    @SerialName("html_url")
    val htmlUrl: String,
    val id: Int,
    val name: String,
    val prerelease: Boolean,
    @SerialName("published_at")
    val publishedAt: String,
    @SerialName("tag_name")
    val tagName: String,
    @SerialName("tarball_url")
    val tarballUrl: String,
    @SerialName("target_commitish")
    val targetCommitish: String,
    @SerialName("upload_url")
    val uploadUrl: String,
    val url: String,
    @SerialName("zipball_url")
    val zipballUrl: String,
) {
    val isPreRelease: Boolean get() = prerelease

    /**
     * 用于展示的版本号，与 [dev.frost819.newbv.BuildConfig.VERSION_NAME] 的格式保持一致。
     *
     * 兼容两种 Release 标题写法：
     * - 上游/早期：`newBV 1.1.0.r145.0b1c2d3e` → `1.1.0.r145.0b1c2d3e`
     * - 本 fork：`newBV-Bangumi v0.1.14（0.1.14.r238.7a7a16f0）` → `0.1.14.r238.7a7a16f0`
     *
     * 本 fork 的标题把版本号放在末尾括号内，直接去前缀会得到
     * `-Bangumi v0.1.14（0.1.14.r238.7a7a16f0）` 这类残渣，故优先取括号内容。
     */
    val versionLabel: String
        get() {
            // 全角/半角括号都认：标题由发布脚本手写，两种括号都出现过
            PARENTHESIZED_VERSION.find(name)?.let { return it.groupValues[1].trim() }
            return name
                .removePrefix("newBV-Bangumi")
                .removePrefix("newBV")
                .trim()
                .removePrefix("v")
                .trim()
        }

    /**
     * Release 附件（APK 文件等）。
     *
     * @property browserDownloadUrl 直链下载地址。
     * @property name 文件名。
     * @property size 文件大小（字节）。
     * @property contentType MIME 类型。
     */
    @Serializable
    data class Asset(
        @SerialName("browser_download_url")
        val browserDownloadUrl: String,
        @SerialName("content_type")
        val contentType: String,
        @SerialName("download_count")
        val downloadCount: Int,
        val id: Int,
        val name: String,
        val size: Int,
        val state: String,
        val url: String,
    )
}
