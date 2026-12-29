package dev.frost819.newbv.player.impl.exo

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * 把 [RangeGuard] 装到 OkHttp 上：请求带 `Range` 且响应是 206 时，校验响应起点。
 *
 * 起点不一致必须抛 [IOException]：只有 IO 错误才会让 media3 的 Loader 走重试，
 * 上层（PlayerViewModel 的自动选源）也只在网络类错误上累计失败并切到下一个候选地址。
 * HLS 分片、点播整段都走这里，不按后缀特判。
 *
 * 必须挂在 [MediaRangeInterceptor] 之后：由它先补齐/确认 `Range` 头，再校验响应。
 */
internal class MediaResponseGuardInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val range = request.header(MediaRangeInterceptor.RANGE_HEADER) ?: return chain.proceed(request)
        val response = chain.proceed(request)
        return when (
            val decision = RangeGuard.check(range, response.code, response.header(CONTENT_RANGE_HEADER))
        ) {
            RangeDecision.Pass,
            is RangeDecision.PassUnverified,
            -> response

            is RangeDecision.Mismatch -> {
                response.close()
                throw IOException(
                    "range mismatch: requested=${decision.requestedStart}, got=${decision.actualStart}",
                )
            }
        }
    }

    private companion object {
        const val CONTENT_RANGE_HEADER = "Content-Range"
    }
}
