package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FaceMath 纯数学逻辑的单测 — 不需要 Android 环境，JVM 上直接跑
 *
 * 覆盖：
 *   - dist() 的精度和几何关系
 *   - calculateEAR() 睁眼/闭眼阈值
 *   - 边界情况（除零、对称性）
 */
class FaceAnalyzerTest {

    // ================================================================
    // dist()
    // ================================================================

    @Test
    fun `dist 计算 X 轴距离`() {
        assertEquals(5f, FaceMath.dist(0f, 0f, 5f, 0f), 1e-6f)
    }

    @Test
    fun `dist 计算 Y 轴距离`() {
        assertEquals(3f, FaceMath.dist(0f, 0f, 0f, 3f), 1e-6f)
    }

    @Test
    fun `dist 计算 3-4-5 三角形斜边`() {
        assertEquals(5f, FaceMath.dist(0f, 0f, 3f, 4f), 1e-6f)
    }

    @Test
    fun `dist 相同点距离为 0`() {
        assertEquals(0f, FaceMath.dist(1f, 2f, 1f, 2f), 1e-6f)
    }

    @Test
    fun `dist 交换两点结果相同`() {
        val d1 = FaceMath.dist(1f, 5f, 4f, 9f)
        val d2 = FaceMath.dist(4f, 9f, 1f, 5f)
        assertEquals(d1, d2, 1e-6f)
    }

    @Test
    fun `dist 负坐标正确计算`() {
        assertEquals(5f, FaceMath.dist(-1f, -2f, 2f, 2f), 1e-6f)
    }

    // ================================================================
    // calculateEAR()
    // ================================================================

    @Test
    fun `睁眼 EAR 大于闭眼 EAR`() {
        val open = FaceMath.calculateEAR(
            0f, 0f,      // p1
            0f, 0.25f,   // p2
            0f, 0.30f,   // p3
            1f, 0f,      // p4
            0f, 0.35f,   // p5
            0f, 0.30f,   // p6
        )
        val closed = FaceMath.calculateEAR(
            0f, 0f,
            0f, 0.05f,
            0f, 0.06f,
            1f, 0f,
            0f, 0.07f,
            0f, 0.06f,
        )
        assertTrue("睁眼 EAR($open) 应大于闭眼 EAR($closed)", open > closed)
    }

    @Test
    fun `闭眼 EAR 应非常小`() {
        val ear = FaceMath.calculateEAR(
            0f, 0f, 0f, 0.02f, 0f, 0.02f,
            1f, 0f, 0f, 0.03f, 0f, 0.02f,
        )
        assertTrue("闭眼 EAR($ear) 应小于 0.05", ear < 0.05f)
    }

    @Test
    fun `眼角重合时 EAR 为 0 不抛异常`() {
        val ear = FaceMath.calculateEAR(
            0f, 0f, 0f, 0.2f, 0f, 0.3f,
            0f, 0f,     // p4 与 p1 重合
            0f, 0.3f, 0f, 0.2f,
        )
        assertEquals(0f, ear, 0f)
    }

    @Test
    fun `EAR 对称性`() {
        val ear1 = FaceMath.calculateEAR(
            0f, 0f, 1f, 0.2f, 1f, 0.3f,
            2f, 0f, 1f, 0.3f, 1f, 0.2f,
        )
        val ear2 = FaceMath.calculateEAR(
            2f, 0f, 1f, 0.2f, 1f, 0.3f,
            0f, 0f, 1f, 0.3f, 1f, 0.2f,
        )
        assertEquals(ear1, ear2, 1e-6f)
    }

    // ================================================================
    // headTurnRatio() / classifyHeadTurn() — 摇头三区模型
    //
    // 默认比例（见 FaceAnalyzer.Thresholds）：
    //   0       0.18        0.46   0.54        0.82        1
    //   |--误差区--|-- 识别区 --|--死区--|-- 识别区 --|--误差区--|
    // ================================================================

    @Test
    fun `正对镜头时鼻子比例约为 0_5`() {
        assertEquals(0.5f, FaceMath.headTurnRatio(0.5f, 0f, 1f), 1e-6f)
        // 鼻尖位置随脸缘整体平移，比例不变
        assertEquals(0.5f, FaceMath.headTurnRatio(0.35f, -0.15f, 0.85f), 1e-6f)
    }

    @Test
    fun `脸宽非法时比例返回 NaN`() {
        assertTrue(FaceMath.headTurnRatio(0.5f, 1f, 1f).isNaN())
        assertTrue(FaceMath.headTurnRatio(0.5f, 1f, 0f).isNaN())
    }

    @Test
    fun `摇头三区_默认参数下各区域边界正确`() {
        // 死区：0.46 ~ 0.54（含边界，边界值在浮点下也稳定归属死区）
        assertEquals(FaceMath.HeadTurnZone.DEAD_ZONE, FaceMath.classifyHeadTurn(0.5f))
        assertEquals(FaceMath.HeadTurnZone.DEAD_ZONE, FaceMath.classifyHeadTurn(0.46f))
        assertEquals(FaceMath.HeadTurnZone.DEAD_ZONE, FaceMath.classifyHeadTurn(0.54f))

        // 识别区：越过死区即判定为摇头，可一直延伸到误差区之前
        assertEquals(FaceMath.HeadTurnZone.TURN_RIGHT, FaceMath.classifyHeadTurn(0.459f))
        assertEquals(FaceMath.HeadTurnZone.TURN_LEFT, FaceMath.classifyHeadTurn(0.541f))
        assertEquals(FaceMath.HeadTurnZone.TURN_RIGHT, FaceMath.classifyHeadTurn(0.30f))
        assertEquals(FaceMath.HeadTurnZone.TURN_LEFT, FaceMath.classifyHeadTurn(0.70f))
        assertEquals(FaceMath.HeadTurnZone.TURN_RIGHT, FaceMath.classifyHeadTurn(0.1801f))
        assertEquals(FaceMath.HeadTurnZone.TURN_LEFT, FaceMath.classifyHeadTurn(0.8199f))

        // 误差区：偏转过大，关键点不可靠，不判定为摇头（含边界）
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(0.18f))
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(0.82f))
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(0.05f))
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(0.95f))
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(1.2f))
    }

    @Test
    fun `摇头三区_左右对称`() {
        val center = 0.5f
        for (offset in listOf(0f, 0.02f, 0.039f, 0.041f, 0.2f, 0.30f, 0.33f, 0.4f)) {
            val left = FaceMath.classifyHeadTurn(center + offset)
            val right = FaceMath.classifyHeadTurn(center - offset)
            val expected = when (left) {
                FaceMath.HeadTurnZone.DEAD_ZONE -> FaceMath.HeadTurnZone.DEAD_ZONE
                FaceMath.HeadTurnZone.ERROR_ZONE -> FaceMath.HeadTurnZone.ERROR_ZONE
                FaceMath.HeadTurnZone.TURN_LEFT -> FaceMath.HeadTurnZone.TURN_RIGHT
                FaceMath.HeadTurnZone.TURN_RIGHT -> FaceMath.HeadTurnZone.TURN_LEFT
            }
            assertEquals("偏移 $offset 时左右判定应对称", expected, right)
        }
    }

    @Test
    fun `摇头三区_比例非法时判为误差区`() {
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(Float.NaN))
        assertEquals(FaceMath.HeadTurnZone.ERROR_ZONE, FaceMath.classifyHeadTurn(Float.POSITIVE_INFINITY))
    }

    @Test
    fun `摇头三区_死区比误差区更宽时死区优先`() {
        // 异常配置（死区 0.4 > 误差区 0.2）不应让整个区间都被判为误差区
        assertEquals(
            FaceMath.HeadTurnZone.DEAD_ZONE,
            FaceMath.classifyHeadTurn(0.5f, deadZoneHalfWidth = 0.4f, errorZoneHalfWidth = 0.2f)
        )
    }

    @Test
    fun `摇头三区_默认阈值对应的区域比例`() {
        val th = FaceAnalyzer.Thresholds()
        // 死区 0.46~0.54（8%），识别区 0.18~0.46 / 0.54~0.82（各 28%），误差区 36%
        assertEquals(0.5f, th.shakeCenterRatio, 1e-6f)
        assertEquals(0.54f, th.shakeLeftZoneStart, 1e-6f)
        assertEquals(0.82f, th.shakeLeftZoneEnd, 1e-6f)
        assertEquals(0.46f, th.shakeRightZoneEnd, 1e-6f)
        assertEquals(0.18f, th.shakeRightZoneStart, 1e-6f)
    }
}
