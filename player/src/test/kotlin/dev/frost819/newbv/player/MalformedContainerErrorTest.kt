package dev.frost819.newbv.player

import androidx.media3.common.PlaybackException
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [isMalformedContainerError] 的单元测试。
 *
 * 覆盖 CDN 字节错位造成的两类错误：容器解析失败（PARSING_CONTAINER_MALFORMED），
 * 以及解码器侧的 DECODING_FAILED + `Invalid NAL length`。
 */
class MalformedContainerErrorTest {
    @Test
    fun `parsing container malformed is malformed container error`() {
        assertThat(
            isMalformedContainerError(
                errorCode = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                throwable = null,
            ),
        ).isTrue()
    }

    @Test
    fun `decoding failed with invalid nal length cause is malformed container error`() {
        val cause = IllegalArgumentException("Invalid NAL length")
        val error = RuntimeException("decode failed", cause)

        assertThat(
            isMalformedContainerError(
                errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
                throwable = error,
            ),
        ).isTrue()
    }

    @Test
    fun `decoding failed without invalid nal cause is not malformed container error`() {
        val error = RuntimeException("decoder init failed")

        assertThat(
            isMalformedContainerError(
                errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
                throwable = error,
            ),
        ).isFalse()
    }

    @Test
    fun `other errors are not malformed container errors`() {
        assertThat(
            isMalformedContainerError(
                errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                throwable = null,
            ),
        ).isFalse()
        assertThat(isMalformedContainerError(errorCode = null, throwable = RuntimeException("boom"))).isFalse()
    }
}
