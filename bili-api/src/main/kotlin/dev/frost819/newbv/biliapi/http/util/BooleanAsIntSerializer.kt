package dev.frost819.newbv.biliapi.http.util

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 用于处理 API 返回 Int(0/1) / Boolean / 数字字符串 / null 但代码期望 Boolean 的情况。
 *
 * B 站部分字段在不同登录态下类型不一致（例如动态接口的 `module_author.following`
 * 有数字 `0/1`、布尔 `true/false`，偶发 `null`）。直接按单一类型解码会让整页解析失败，
 * 这里统一基于 [JsonPrimitive] 逐种兼容，无法识别时回退为 `false`。
 */
object BooleanAsIntSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("BooleanAsInt", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean {
        if (decoder !is JsonDecoder) {
            return runCatching { decoder.decodeInt() != 0 }.getOrElse { decoder.decodeBoolean() }
        }
        return when (val element = decoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                when {
                    element.isString ->
                        element.content.trim().let { it == "1" || it.equals("true", ignoreCase = true) }
                    else -> element.intOrNull?.let { it != 0 } ?: element.booleanOrNull ?: false
                }
            }
            // JsonNull 及非原始类型按 false 处理
            else -> false
        }
    }

    override fun serialize(
        encoder: Encoder,
        value: Boolean,
    ) {
        encoder.encodeInt(if (value) 1 else 0)
    }
}
