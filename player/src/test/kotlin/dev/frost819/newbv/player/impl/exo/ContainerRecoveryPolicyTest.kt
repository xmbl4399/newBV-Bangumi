package dev.frost819.newbv.player.impl.exo

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [ContainerRecoveryPolicy] 的单元测试。
 *
 * 恢复阶梯：原地重载（RELOAD_SAME_CDN）→ 换 CDN（NEXT_CDN）→ 放弃（GIVE_UP），
 * 走完后一直返回 GIVE_UP，直到 reset。
 */
class ContainerRecoveryPolicyTest {
    @Test
    fun `steps escalate in order then give up`() {
        val policy = ContainerRecoveryPolicy()

        assertThat(policy.next()).isEqualTo(RecoveryStep.RELOAD_SAME_CDN)
        assertThat(policy.next()).isEqualTo(RecoveryStep.NEXT_CDN)
        assertThat(policy.next()).isEqualTo(RecoveryStep.GIVE_UP)
        assertThat(policy.next()).isEqualTo(RecoveryStep.GIVE_UP)
        assertThat(policy.usedCount).isEqualTo(2)
    }

    @Test
    fun `reset restarts the ladder`() {
        val policy = ContainerRecoveryPolicy()
        repeat(2) { policy.next() }

        policy.reset()

        assertThat(policy.usedCount).isEqualTo(0)
        assertThat(policy.next()).isEqualTo(RecoveryStep.RELOAD_SAME_CDN)
    }

    @Test
    fun `maxSteps caps how many recoveries are allowed`() {
        val policy = ContainerRecoveryPolicy(maxSteps = 1)

        assertThat(policy.next()).isEqualTo(RecoveryStep.RELOAD_SAME_CDN)
        assertThat(policy.next()).isEqualTo(RecoveryStep.GIVE_UP)
    }

    @Test
    fun `zero budget gives up immediately`() {
        assertThat(ContainerRecoveryPolicy(maxSteps = 0).next()).isEqualTo(RecoveryStep.GIVE_UP)
    }

    @Test
    fun `budget above the ladder length is clamped`() {
        val policy = ContainerRecoveryPolicy(maxSteps = 10)

        repeat(2) { policy.next() }

        assertThat(policy.next()).isEqualTo(RecoveryStep.GIVE_UP)
        assertThat(policy.usedCount).isEqualTo(2)
    }
}
