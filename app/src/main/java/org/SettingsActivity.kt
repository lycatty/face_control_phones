package org.npu.face_control

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class SettingsActivity : ComponentActivity() {

    private lateinit var config: SensitivityConfig

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = SensitivityConfig(this)

        setContent {
            SettingsScreen(
                config = config,
                onBack = { finish() }  // 点击返回按钮关闭当前页面
            )
        }
    }
}

@Composable
fun SettingsScreen(
    config: SensitivityConfig,
    onBack: () -> Unit
) {
    // 使用 mutableState 来让 UI 随滑块变化而更新
    var earThreshold by remember { mutableStateOf(config.earThreshold) }
    var shakeDeadZone by remember { mutableStateOf(config.shakeDeadZoneHalfWidth) }
    var shakeErrorZone by remember { mutableStateOf(config.shakeErrorZoneHalfWidth) }
    var nodThreshold by remember { mutableStateOf(config.nodThreshold) }
    var marThreshold by remember { mutableStateOf(config.marThreshold) }

    // 统一两位小数的显示格式
    fun fmt(value: Float): String = String.format("%.2f", value)

    // 保存按钮点击时，将当前 UI 的值保存到 SharedPreferences
    fun saveAndApply() {
        val thresholds = FaceAnalyzer.Thresholds(
            earClose = earThreshold,
            shakeCenterRatio = config.shakeCenterRatio,
            shakeDeadZoneHalfWidth = shakeDeadZone,
            shakeErrorZoneHalfWidth = shakeErrorZone,
            nodRatio = nodThreshold,
            mouthOpenMar = marThreshold
        )
        config.saveThresholds(thresholds)
        // 这里可以调用 FaceAnalyzer 的 updateThresholds 方法，但需要拿到 FaceAnalyzer 实例。
        // 由于 FaceAnalyzer 在 Service 中，我们可以通过 Service 暴露一个更新方法，
        // 或者下次 Service 启动时自动加载最新配置（我们后续优化）。
        onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("灵敏度设置", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(16.dp))

        // 眨眼灵敏度
        Text("眨眼灵敏度: ${String.format("%.2f", earThreshold)}")
        Slider(
            value = earThreshold,
            onValueChange = { earThreshold = it },
            valueRange = 0.1f..0.4f,
            steps = 6
        )
        Spacer(modifier = Modifier.height(16.dp))

        // 张嘴灵敏度
        Text("张嘴灵敏度: ${String.format("%.2f", marThreshold)}")
        Slider(
            value = marThreshold,
            onValueChange = { marThreshold = it },
            valueRange = 0.2f..0.8f,
            steps = 6
        )
        Spacer(modifier = Modifier.height(16.dp))

        // 点头灵敏度
        Text("点头灵敏度: ${String.format("%.2f", nodThreshold)}")
        Slider(
            value = nodThreshold,
            onValueChange = { nodThreshold = it },
            valueRange = 0.4f..0.8f,
            steps = 4
        )
        Spacer(modifier = Modifier.height(16.dp))

        // ---------------- 摇头识别：死区 / 识别区 / 误差区 ----------------
        Text("摇头死区半宽: ±${String.format("%.2f", shakeDeadZone)}")
        Slider(
            value = shakeDeadZone,
            onValueChange = { shakeDeadZone = it },
            // 0.02 / 0.04(默认) / 0.06 / 0.08 / 0.10 / 0.12
            valueRange = 0.02f..0.12f,
            steps = 4
        )
        Spacer(modifier = Modifier.height(8.dp))

        Text("摇头误差区起点: ±${String.format("%.2f", shakeErrorZone)}")
        Slider(
            value = shakeErrorZone,
            onValueChange = { shakeErrorZone = it },
            // 0.20 / 0.24 / 0.28 / 0.32(默认) / 0.36 / 0.40 / 0.44
            valueRange = 0.20f..0.44f,
            steps = 5
        )
        Spacer(modifier = Modifier.height(8.dp))

        // 当前三区在 ratio 轴上的分布（0 = 极端右转头，0.5 = 正对镜头，1 = 极端左转头）
        val center = config.shakeCenterRatio
        val deadFar = (center + shakeDeadZone).coerceAtMost(1f)   // 死区左边界
        val deadNear = (center - shakeDeadZone).coerceAtLeast(0f) // 死区右边界
        val errorFar = (center + shakeErrorZone).coerceAtMost(1f)  // 误差区左边界
        val errorNear = (center - shakeErrorZone).coerceAtLeast(0f) // 误差区右边界
        Text(
            text = buildString {
                appendLine("死区（不识别）: ${fmt(deadNear)} ~ ${fmt(deadFar)}")
                appendLine("左转头识别区: ${fmt(deadFar)} ~ ${fmt(errorFar)}")
                appendLine("右转头识别区: ${fmt(errorNear)} ~ ${fmt(deadNear)}")
                append("误差区（不识别）: < ${fmt(errorNear)} 或 > ${fmt(errorFar)}")
            },
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "参考：死区约等于正对镜头 ±5° 内，误差区约等于转头超过 ±35°" +
                "（由 MediaPipe 规范人脸 3D 模型推导，随手机距离略有变化）",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = onBack) {
                Text("取消")
            }
            Button(
                onClick = { saveAndApply() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("保存")
            }
        }
    }
}