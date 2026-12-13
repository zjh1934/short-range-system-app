package com.yuanbao.shortrange.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** 后端降级链纯函数测试：覆盖 L2→L1→L0→NONE 全部组合。 */
class BackendSelectionTest {
    @Test fun `设备所有者优先`() = assertEquals(Backend.L2_DEVICE_OWNER, BackendManager.select(true, true, true))
    @Test fun `没有DO时降到Shizuku`() = assertEquals(Backend.L1_SHIZUKU, BackendManager.select(false, true, true))
    @Test fun `只有无障碍时降到L0`() = assertEquals(Backend.L0_ACCESSIBILITY, BackendManager.select(false, false, true))
    @Test fun `全挂时仅通知兜底`() = assertEquals(Backend.NONE, BackendManager.select(false, false, false))
    @Test fun `DO不可用但Shizuku可用时不误判为NONE`() = assertEquals(Backend.L1_SHIZUKU, BackendManager.select(false, true, false))
}
