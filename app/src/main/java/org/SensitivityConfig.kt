package org.npu.face_control

import android.content.Context
import android.content.SharedPreferences

/**
 * 灵敏度配置管理类
 * 负责保存和加载用户设置的阈值
 */
class SensitivityConfig(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("face_control_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SHAKE_CENTER_RATIO = "shake_center_ratio"
        private const val KEY_SHAKE_DEAD_ZONE_HALF_WIDTH = "shake_dead_zone_half_width"
        private const val KEY_SHAKE_ERROR_ZONE_HALF_WIDTH = "shake_error_zone_half_width"

        /** 旧版本使用过的单一摇头阈值（保存过一次设置后才会存在） */
        private const val LEGACY_KEY_SHAKE_THRESHOLD = "shake_threshold"
    }

    init {
        migrateLegacyShakeThreshold()
    }

    /**
     * 旧版本只有一个「摇头阈值」（触发点），新版本改为三区模型。
     *
     * 迁移方式：把旧阈值当作新模型的误差区起点（外边界），死区使用新默认值，
     * 这样老用户原本的灵敏度手感得以保留，同时获得极小死区带来的防抖收益。
     */
    private fun migrateLegacyShakeThreshold() {
        if (prefs.contains(KEY_SHAKE_ERROR_ZONE_HALF_WIDTH)) return
        if (!prefs.contains(LEGACY_KEY_SHAKE_THRESHOLD)) return

        val legacyThreshold = prefs.getFloat(LEGACY_KEY_SHAKE_THRESHOLD, 0.75f)
        val errorHalfWidth = (legacyThreshold - 0.5f).coerceIn(0.10f, 0.45f)
        prefs.edit()
            .putFloat(KEY_SHAKE_ERROR_ZONE_HALF_WIDTH, errorHalfWidth)
            .apply()
    }

    // 默认阈值（与 FaceAnalyzer.Thresholds 默认值保持一致）
    var earThreshold: Float
        get() = prefs.getFloat("ear_threshold", 0.2f)
        set(value) = prefs.edit().putFloat("ear_threshold", value).apply()

    // ------- 摇头三区模型参数（详见 FaceMath 顶部注释）-------
    /** 正对镜头时的基准比例，一般保持 0.5 */
    var shakeCenterRatio: Float
        get() = prefs.getFloat(
            KEY_SHAKE_CENTER_RATIO,
            FaceAnalyzer.DEFAULT_SHAKE_CENTER_RATIO
        )
        set(value) = prefs.edit().putFloat(KEY_SHAKE_CENTER_RATIO, value).apply()

    /** 死区半宽，越大越不容易被关键点抖动误触发 */
    var shakeDeadZoneHalfWidth: Float
        get() = prefs.getFloat(
            KEY_SHAKE_DEAD_ZONE_HALF_WIDTH,
            FaceAnalyzer.DEFAULT_SHAKE_DEAD_ZONE_HALF_WIDTH
        )
        set(value) = prefs.edit().putFloat(KEY_SHAKE_DEAD_ZONE_HALF_WIDTH, value).apply()

    /** 误差区起点，偏离基准超过该值视为关键点不可靠 */
    var shakeErrorZoneHalfWidth: Float
        get() = prefs.getFloat(
            KEY_SHAKE_ERROR_ZONE_HALF_WIDTH,
            FaceAnalyzer.DEFAULT_SHAKE_ERROR_ZONE_HALF_WIDTH
        )
        set(value) = prefs.edit().putFloat(KEY_SHAKE_ERROR_ZONE_HALF_WIDTH, value).apply()

    var nodThreshold: Float
        get() = prefs.getFloat("nod_threshold", 0.6f)
        set(value) = prefs.edit().putFloat("nod_threshold", value).apply()

    var marThreshold: Float
        get() = prefs.getFloat("mar_threshold", 0.5f)
        set(value) = prefs.edit().putFloat("mar_threshold", value).apply()

    // 加载所有配置，返回一个 Thresholds 对象，用于更新 FaceAnalyzer
    fun loadThresholds(): FaceAnalyzer.Thresholds {
        return FaceAnalyzer.Thresholds(
            earClose = earThreshold,
            shakeCenterRatio = shakeCenterRatio,
            shakeDeadZoneHalfWidth = shakeDeadZoneHalfWidth,
            shakeErrorZoneHalfWidth = shakeErrorZoneHalfWidth,
            nodRatio = nodThreshold,
            mouthOpenMar = marThreshold
        )
    }

    // 保存所有配置（从 UI 传入的 Thresholds 保存到 SharedPreferences）
    fun saveThresholds(thresholds: FaceAnalyzer.Thresholds) {
        earThreshold = thresholds.earClose
        shakeCenterRatio = thresholds.shakeCenterRatio
        shakeDeadZoneHalfWidth = thresholds.shakeDeadZoneHalfWidth
        shakeErrorZoneHalfWidth = thresholds.shakeErrorZoneHalfWidth
        nodThreshold = thresholds.nodRatio
        marThreshold = thresholds.mouthOpenMar
    }
}