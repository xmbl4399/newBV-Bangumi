package dev.frost819.newbv.player.impl.exo

/** 容器解析失败后的下一级恢复动作。 */
internal enum class RecoveryStep {
    /** 原地重载：清掉脏掉的 extractor，同一地址同一起点重来。 */
    RELOAD_SAME_CDN,

    /** 换 CDN：交给上层切到下一个候选地址后重播。 */
    NEXT_CDN,

    /** 放弃，交给上层显示错误。 */
    GIVE_UP,
}

/**
 * 一次播放（一次 `playUrl` 起）内的容器恢复阶梯：原地重载 → 换 CDN → 放弃。
 *
 * 错位最常见的原因是一次坏节点，原地重载就能救；救不回来再换节点。换节点也不行说明这批
 * 地址已经不能用了，交给上层显示错误或由用户重试。阶梯走完后一直返回 [RecoveryStep.GIVE_UP]，
 * 直到 [reset]。
 *
 * 参考 aaa1115910/bv fork `fantasytyx/bv@f00dfdc158` 的 `ContainerRecoveryPolicy`。
 */
internal class ContainerRecoveryPolicy(
    private val maxSteps: Int = STEPS.size,
) {
    private var usedSteps = 0

    /** 已经用掉的恢复次数，用于日志与调试面板。 */
    val usedCount: Int get() = usedSteps

    fun next(): RecoveryStep {
        if (usedSteps >= maxSteps.coerceIn(0, STEPS.size)) return RecoveryStep.GIVE_UP
        return STEPS[usedSteps++]
    }

    fun reset() {
        usedSteps = 0
    }

    private companion object {
        val STEPS = arrayOf(RecoveryStep.RELOAD_SAME_CDN, RecoveryStep.NEXT_CDN)
    }
}
