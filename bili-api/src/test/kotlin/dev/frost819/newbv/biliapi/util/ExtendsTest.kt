package dev.frost819.newbv.biliapi.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [Extends] 扩展函数的单元测试。
 *
 * 验证时长字符串转换（含异常输入的容错）与 AV/BV 号互转。
 */
class ExtendsTest {
    @Test
    fun `convertStringTimeToSeconds parses HH colon MM colon SS`() {
        assertThat("01:30:45".convertStringTimeToSeconds()).isEqualTo(5445)
    }

    @Test
    fun `convertStringTimeToSeconds parses MM colon SS`() {
        assertThat("30:45".convertStringTimeToSeconds()).isEqualTo(1845)
    }

    @Test
    fun `convertStringTimeToSeconds returns zero when input has no colon`() {
        // "45" / 空白 / 普通文本都没有冒号，不能抛异常拖垮整页解析
        assertThat("45".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("   ".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("abc".convertStringTimeToSeconds()).isEqualTo(0)
    }

    @Test
    fun `convertStringTimeToSeconds returns zero for NaN duration`() {
        // Web 接口对没有时长的稿件返回 NaN:NaN:NaN
        assertThat("NaN:NaN:NaN".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("nan:nan:nan".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("NaN".convertStringTimeToSeconds()).isEqualTo(0)
    }

    @Test
    fun `convertStringTimeToSeconds tolerates non-numeric or empty segments`() {
        assertThat("xx:yy".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("::".convertStringTimeToSeconds()).isEqualTo(0)
        assertThat("abc:def:ghi".convertStringTimeToSeconds()).isEqualTo(0)
    }

    @Test
    fun `convertStringTimeToSeconds trims outer whitespace`() {
        assertThat(" 30:45 ".convertStringTimeToSeconds()).isEqualTo(1845)
        assertThat(" 01:30:45 ".convertStringTimeToSeconds()).isEqualTo(5445)
    }

    @Test
    fun `convertStringTimeToSeconds never returns negative values`() {
        assertThat("-1:30".convertStringTimeToSeconds()).isEqualTo(0)
    }

    @Test
    fun `convertStringTimeToSeconds handles zero values`() {
        assertThat("00:00:00".convertStringTimeToSeconds()).isEqualTo(0)
    }

    @Test
    fun `toBv delegates to AvBvConverter`() {
        val bvid = 170001L.toBv()
        assertThat(bvid).isEqualTo("BV17x411w7KC")
    }

    @Test
    fun `toAv delegates to AvBvConverter`() {
        val aid = "BV17x411w7KC".toAv()
        assertThat(aid).isEqualTo(170001L)
    }

    @Test
    fun `toBv and toAv round-trip`() {
        val original = 42L
        val recovered = original.toBv().toAv()
        assertThat(recovered).isEqualTo(original)
    }
}
