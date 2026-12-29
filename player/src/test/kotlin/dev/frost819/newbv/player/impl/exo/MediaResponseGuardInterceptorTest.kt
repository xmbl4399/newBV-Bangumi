package dev.frost819.newbv.player.impl.exo

import com.google.common.truth.Truth.assertThat
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException

/**
 * [MediaResponseGuardInterceptor] 的单元测试。
 *
 * 与 [MediaRangeInterceptor] 组合挂载时：206 响应的 `Content-Range` 起点必须与请求的
 * `Range` 起点一致；不一致要抛 [IOException] 触发重试 / 换源，其余情况放行。
 */
class MediaResponseGuardInterceptorTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client =
            OkHttpClient
                .Builder()
                .addInterceptor(MediaRangeInterceptor)
                .addInterceptor(MediaResponseGuardInterceptor())
                .build()
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `mismatched 206 content range throws IOException`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 0-99/1000")
                .setBody("wrong-bytes"),
        )

        assertThrows<IOException> {
            client.newCall(request(range = "bytes=100-")).execute().close()
        }
    }

    @Test
    fun `matching 206 passes body through`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 100-199/1000")
                .setBody("ok"),
        )

        client.newCall(request(range = "bytes=100-")).execute().use { response ->
            assertThat(response.code).isEqualTo(206)
            assertThat(response.body?.string()).isEqualTo("ok")
        }
    }

    @Test
    fun `206 without content range passes`() {
        server.enqueue(MockResponse().setResponseCode(206).setBody("ok"))

        client.newCall(request(range = "bytes=100-")).execute().use { response ->
            assertThat(response.body?.string()).isEqualTo("ok")
        }
    }

    @Test
    fun `200 ignored range passes`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("full"))

        client.newCall(request(range = "bytes=100-")).execute().use { response ->
            assertThat(response.code).isEqualTo(200)
            assertThat(response.body?.string()).isEqualTo("full")
        }
    }

    @Test
    fun `request without range skips validation`() {
        // MediaRangeInterceptor 会补 Range: bytes=0-，响应 206 起点 0 与之一致，正常放行
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 0-9/1000")
                .setBody("1234567890"),
        )

        client.newCall(request(range = null)).execute().use { response ->
            assertThat(response.code).isEqualTo(206)
        }
    }

    private fun request(range: String?): Request {
        val builder = Request.Builder().url(server.url("/video.m4s"))
        range?.let { builder.header(MediaRangeInterceptor.RANGE_HEADER, it) }
        return builder.build()
    }
}
