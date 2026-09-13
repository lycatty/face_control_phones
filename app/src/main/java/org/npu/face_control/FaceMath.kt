package org.npu.face_control

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * ============================================================
 * 人脸检测数学工具 — 纯计算逻辑，无任何 Android / MediaPipe 依赖
 *
 * 提取原因：MediaPipe 的 NormalizedLandmark 仅在 Android 环境可用，
 * 纯 JVM 单元测试无法实例化。将核心算法放在这里，方便测试。
 * ============================================================
 */
object FaceMath {

    // ============================================================
    // 摇头（左右转头）三区模型
    //
    // 判定量是「鼻尖在人脸横向上的相对位置」ratio：
    //
    //     ratio = (nose.x - 右侧脸缘.x) / (左侧脸缘.x - 右侧脸缘.x)
    //
    // 正对镜头时 ratio ≈ 0.5；头向一侧转时，ratio 单调地趋向 0 或 1。
    //
    // 以正对镜头为基准，沿 ratio 轴划分三个区域（默认值见 FaceAnalyzer.Thresholds）：
    //
    //   0       0.18        0.46   0.54        0.82        1
    //   |--误差区--|-- 识别区 --|--死区--|-- 识别区 --|--误差区--|
    //   |  右转头  |   右转头   | 正对  |   左转头   |  左转头  |
    //
    //   · 死区（DEAD_ZONE）：正对镜头附近极小的范围，抑制关键点抖动造成的误判
    //   · 识别区（TURN_LEFT / TURN_RIGHT）：较宽的有效区间，判定为摇头动作
    //   · 误差区（ERROR_ZONE）：转头角度过大，脸缘/鼻尖关键点被遮挡、漂移，
    //     ratio 已饱和且测量不可靠，不判定为摇头动作
    // ============================================================

    /** 摇头动作判定区域 */
    enum class HeadTurnZone {
        /** 正对镜头附近的小范围，不触发 */
        DEAD_ZONE,

        /** 左转头识别区 */
        TURN_LEFT,

        /** 右转头识别区 */
        TURN_RIGHT,

        /** 偏转过大、关键点不可靠的误差区，不触发 */
        ERROR_ZONE
    }

    /**
     * 计算鼻尖在人脸横向上的相对位置
     *
     * @param noseX      鼻尖关键点（FaceMesh #1）的 x
     * @param rightEdgeX 右侧脸缘关键点（FaceMesh #234）的 x
     * @param leftEdgeX  左侧脸缘关键点（FaceMesh #454）的 x
     * @return 0~1 的比值，正对镜头 ≈ 0.5；脸宽非法时返回 [Float.NaN] 交由上层丢弃
     */
    fun headTurnRatio(noseX: Float, rightEdgeX: Float, leftEdgeX: Float): Float {
        val faceWidth = leftEdgeX - rightEdgeX
        if (faceWidth <= 0f) return Float.NaN
        return (noseX - rightEdgeX) / faceWidth
    }

    /**
     * 三区判定：把 ratio 映射到死区 / 识别区 / 误差区
     *
     * 判定顺序（保证边界只归属一个区域）：
     *   1. |ratio - center| <= deadZoneHalfWidth   → 死区（含边界）
     *   2. |ratio - center| >= errorZoneHalfWidth  → 误差区（含边界）
     *   3. ratio > center                          → 左转头识别区
     *   4. 其他                                     → 右转头识别区
     *
     * @param ratio              [headTurnRatio] 的计算结果
     * @param centerRatio        正对镜头时的基准值（默认 0.5）
     * @param deadZoneHalfWidth  死区半宽，越大越不容易被抖动误触发
     * @param errorZoneHalfWidth 误差区起点（相对基准的偏移量），超过它即认为关键点不可靠
     */
    fun classifyHeadTurn(
        ratio: Float,
        centerRatio: Float = 0.5f,
        deadZoneHalfWidth: Float = 0.04f,
        errorZoneHalfWidth: Float = 0.32f,
    ): HeadTurnZone {
        if (!ratio.isFinite()) return HeadTurnZone.ERROR_ZONE

        val offset = ratio - centerRatio
        val magnitude = abs(offset)
        // 误差区不得比死区更窄，否则异常配置下整个区间都会被死区吃掉
        val errorHalf = maxOf(errorZoneHalfWidth, deadZoneHalfWidth)
        // 浮点容差：0.5f ± 0.04f 这类边界值存在 1-ULP 舍入误差，
        // 加 1e-6 容差才能让「边界归属固定」的语义真正成立
        // （1e-6 换算成头部转角约 0.0001°，对识别没有任何实际影响）
        val eps = 1e-6f

        return when {
            magnitude <= deadZoneHalfWidth + eps -> HeadTurnZone.DEAD_ZONE
            magnitude >= errorHalf - eps -> HeadTurnZone.ERROR_ZONE
            offset > 0f -> HeadTurnZone.TURN_LEFT
            else -> HeadTurnZone.TURN_RIGHT
        }
    }

    /**
     * 计算两点之间的 2D 欧氏距离
     * 使用标量乘法替代 pow(2.0)，提升 10~50 倍性能
     */
    fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    /**
     * 计算 Eye Aspect Ratio (EAR)
     *
     * EAR = (dist(v2, v6) + dist(v3, v5)) / (2 × dist(v1, v4))
     *
     * 其中 v1/v4 = 左右眼角，v2-v6、v3-v5 = 上下眼睑对应点
     *
     * @return EAR 值，正常睁眼 ≈ 0.25~0.35，闭眼 ≈ 0.10~0.18
     */
    fun calculateEAR(
        p1x: Float, p1y: Float,
        p2x: Float, p2y: Float,
        p3x: Float, p3y: Float,
        p4x: Float, p4y: Float,
        p5x: Float, p5y: Float,
        p6x: Float, p6y: Float,
    ): Float {
        val v1 = dist(p2x, p2y, p6x, p6y)
        val v2 = dist(p3x, p3y, p5x, p5y)
        val h  = dist(p1x, p1y, p4x, p4y)
        if (h == 0f) return 0f // 防止除零
        return (v1 + v2) / (2f * h)
    }
}
