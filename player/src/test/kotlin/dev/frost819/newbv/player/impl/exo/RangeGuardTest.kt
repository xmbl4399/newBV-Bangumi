package dev.frost819.newbv.player.impl.exo

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [RangeGuard] 的单元测试。
 *
 * 重点保证：只有「确定错位」的 206 才判 Mismatch；200（节点忽略 Range）、缺 Content-Range、
 * 后缀/多段 Range 一律不拦截，避免把正常节点误杀。
 */
class RangeGuardTest {
    @Test
    fun `no range header always passes`() {
        assertThat(RangeGuard.check(null, 200, null)).isEqualTo(RangeDecision.Pass)
        assertThat(RangeGuard.check(" ", 206, "bytes 0-9/100")).isEqualTo(RangeDecision.Pass)
    }

    @Test
    fun `matching 206 start passes`() {
        assertThat(RangeGuard.check("bytes=1234-", 206, "bytes 1234-5678/99999")).isEqualTo(RangeDecision.Pass)
        assertThat(RangeGuard.check("bytes=1234-5678", 206, "bytes 1234-5678/99999")).isEqualTo(RangeDecision.Pass)
        assertThat(RangeGuard.check("bytes=1234-", 206, "bytes 1234-5678/*")).isEqualTo(RangeDecision.Pass)
    }

    @Test
    fun `mismatched 206 start is a mismatch`() {
        val decision = RangeGuard.check("bytes=1234-", 206, "bytes 0-5678/99999")

        assertThat(decision).isInstanceOf(RangeDecision.Mismatch::class.java)
        decision as RangeDecision.Mismatch
        assertThat(decision.requestedStart).isEqualTo(1234L)
        assertThat(decision.actualStart).isEqualTo(0L)
    }

    @Test
    fun `200 means the node ignored range and is unverified`() {
        assertThat(RangeGuard.check("bytes=1234-", 200, null)).isInstanceOf(RangeDecision.PassUnverified::class.java)
    }

    @Test
    fun `206 without usable content range is unverified`() {
        assertThat(RangeGuard.check("bytes=1234-", 206, null)).isInstanceOf(RangeDecision.PassUnverified::class.java)
        assertThat(RangeGuard.check("bytes=1234-", 206, "bytes oops"))
            .isInstanceOf(RangeDecision.PassUnverified::class.java)
    }

    @Test
    fun `suffix and multi range requests pass untouched`() {
        assertThat(RangeGuard.check("bytes=-500", 206, "bytes 0-499/1000")).isEqualTo(RangeDecision.Pass)
        assertThat(RangeGuard.check("bytes=0-99,200-299", 206, "bytes 0-99/1000")).isEqualTo(RangeDecision.Pass)
    }

    @Test
    fun `non 200 and non 206 responses pass`() {
        assertThat(RangeGuard.check("bytes=1234-", 416, null)).isEqualTo(RangeDecision.Pass)
        assertThat(RangeGuard.check("bytes=1234-", 302, null)).isEqualTo(RangeDecision.Pass)
    }

    @Test
    fun `request range is parsed case insensitively and tolerates spaces`() {
        assertThat(RangeGuard.check(" Bytes = 1234- ", 206, " Bytes 1234-5678/99999 "))
            .isEqualTo(RangeDecision.Pass)
    }
}
