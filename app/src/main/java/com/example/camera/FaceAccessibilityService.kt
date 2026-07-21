package com.example.camera

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 手势执行结果回调
 * success: 是否执行成功
 * reason: 失败原因（成功时为 null）
 */
typealias GestureCallback = (success: Boolean, reason: String?) -> Unit

class FaceAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "FaceAccessibilityService"
        @Volatile
        var instance: FaceAccessibilityService? = null
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    // 用 AtomicBoolean 保证「检查 + 设置」的原子性
    private val isPressing = AtomicBoolean(false)

    // 新增：标记是否正在结束按压（防止结束过程中被中断）
    private val isEnding = AtomicBoolean(false)

    // 只在主线程中读写
    @Volatile
    private var currentStroke: GestureDescription.StrokeDescription? = null

    // 保存当前按压位置，用于 continuePress 的后续调用
    private var currentPressX: Float = 0f
    private var currentPressY: Float = 0f

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    // ---------------------- 点击 ----------------------

    fun performClickAction(x: Float, y: Float, callback: GestureCallback? = null) {
        mainHandler.post {
            try {
                val path = Path().apply { moveTo(x, y) }
                val stroke = GestureDescription.StrokeDescription(path, 0, 100)
                val gesture = GestureDescription.Builder().addStroke(stroke).build()
                dispatchGestureWithCallback(gesture, callback)
            } catch (e: Exception) {
                Log.e(TAG, "performClickAction failed", e)
                callback?.invoke(false, e.message)
            }
        }
    }

    // ---------------------- 滑动 ----------------------

    fun performSwipeAction(
        startX: Float, startY: Float,
        endX: Float, endY: Float,
        callback: GestureCallback? = null
    ) {
        mainHandler.post {
            try {
                val path = Path().apply {
                    moveTo(startX, startY)
                    lineTo(endX, endY)
                }
                val stroke = GestureDescription.StrokeDescription(path, 0, 300)
                val gesture = GestureDescription.Builder().addStroke(stroke).build()
                dispatchGestureWithCallback(gesture, callback)
            } catch (e: Exception) {
                Log.e(TAG, "performSwipeAction failed", e)
                callback?.invoke(false, e.message)
            }
        }
    }

    // ---------------------- 持续按压 ----------------------

    fun startContinuousPress(x: Float, y: Float, callback: GestureCallback? = null) {
        // 如果正在结束，拒绝新的开始
        if (isEnding.get()) {
            callback?.invoke(false, "正在结束当前按压，请稍后重试")
            return
        }

        if (!isPressing.compareAndSet(false, true)) {
            callback?.invoke(false, "already pressing")
            return
        }

        currentPressX = x
        currentPressY = y

        mainHandler.post {
            try {
                val path = Path().apply { moveTo(x, y) }
                val stroke = GestureDescription.StrokeDescription(path, 0, 200, true)
                currentStroke = stroke
                val gesture = GestureDescription.Builder().addStroke(stroke).build()

                val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        callback?.invoke(true, null)
                        // 只有在仍然按压且没有正在结束的情况下才继续
                        if (isPressing.get() && !isEnding.get()) {
                            continuePress(currentPressX, currentPressY)
                        }
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        callback?.invoke(false, "gesture cancelled")
                        resetPressState()
                    }
                }, null)

                if (!dispatched) {
                    callback?.invoke(false, "dispatchGesture returned false")
                    resetPressState()
                }
            } catch (e: Exception) {
                Log.e(TAG, "startContinuousPress failed", e)
                callback?.invoke(false, e.message)
                resetPressState()
            }
        }
    }

    private fun continuePress(x: Float, y: Float) {
        // 安全检查：如果不是按压状态或正在结束，直接返回
        if (!isPressing.get() || isEnding.get()) {
            return
        }

        val stroke = currentStroke
        if (stroke == null) {
            // 如果 stroke 为 null，可能发生了异常，重置状态
            resetPressState()
            return
        }

        try {
            val path = Path().apply { moveTo(x, y) }
            val nextStroke = stroke.continueStroke(path, 0, 200, true)
            currentStroke = nextStroke

            val gesture = GestureDescription.Builder().addStroke(nextStroke).build()
            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    mainHandler.postDelayed({
                        // 再次安全检查
                        if (isPressing.get() && !isEnding.get() && currentStroke != null) {
                            continuePress(currentPressX, currentPressY)
                        }
                    }, 10)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    resetPressState()
                }
            }, null)

            if (!dispatched) {
                resetPressState()
            }
        } catch (e: IllegalStateException) {
            // 如果抛出 IllegalStateException，说明父 Stroke 未完成
            // 安全处理：延迟重试或重置状态
            Log.w(TAG, "continuePress: 父 Stroke 未完成，等待重试", e)
            mainHandler.postDelayed({
                if (isPressing.get() && !isEnding.get()) {
                    continuePress(currentPressX, currentPressY)
                }
            }, 50)
        } catch (e: Exception) {
            Log.e(TAG, "continuePress failed", e)
            resetPressState()
        }
    }

    fun stopContinuousPress(x: Float, y: Float, callback: GestureCallback? = null) {
        // 设置结束标志，阻止新的 continuePress
        if (!isEnding.compareAndSet(false, true)) {
            // 如果已经在结束中，直接返回成功
            callback?.invoke(true, null)
            return
        }

        // 本来就没在按压，直接重置结束标志并返回
        if (!isPressing.get()) {
            isEnding.set(false)
            callback?.invoke(true, null)
            return
        }

        mainHandler.post {
            val stroke = currentStroke

            // 如果 stroke 为 null 或者已经被结束，直接清理状态
            if (stroke == null) {
                Log.w(TAG, "stopContinuousPress: stroke is null")
                resetPressState()
                isEnding.set(false)
                callback?.invoke(true, null)
                return@post
            }

            try {
                val path = Path().apply { moveTo(x, y) }
                val lastStroke = stroke.continueStroke(path, 0, 100, false)
                currentStroke = lastStroke

                val gesture = GestureDescription.Builder().addStroke(lastStroke).build()

                val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        callback?.invoke(true, null)
                        resetPressState()
                        isEnding.set(false)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        callback?.invoke(false, "gesture cancelled")
                        resetPressState()
                        isEnding.set(false)
                    }
                }, null)

                if (!dispatched) {
                    callback?.invoke(false, "dispatchGesture returned false")
                    resetPressState()
                    isEnding.set(false)
                }
            } catch (e: IllegalStateException) {
                // 如果父 Stroke 未完成，等待完成后自动停止
                Log.w(TAG, "stopContinuousPress: 父 Stroke 未完成，等待自动停止", e)
                // 延迟重试
                mainHandler.postDelayed({
                    if (isPressing.get()) {
                        stopContinuousPress(x, y, callback)
                    } else {
                        callback?.invoke(true, null)
                        isEnding.set(false)
                    }
                }, 100)
            } catch (e: Exception) {
                Log.e(TAG, "stopContinuousPress failed", e)
                callback?.invoke(false, e.message)
                resetPressState()
                isEnding.set(false)
            }
        }
    }

    private fun resetPressState() {
        isPressing.set(false)
        currentStroke = null
        // 注意：不要在这里重置 isEnding，由 stopContinuousPress 负责重置
    }

    // ---------------------- 公共分发逻辑 ----------------------

    private fun dispatchGestureWithCallback(
        gesture: GestureDescription,
        callback: GestureCallback?
    ) {
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                callback?.invoke(true, null)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                callback?.invoke(false, "gesture cancelled")
            }
        }, null)

        if (!dispatched) {
            callback?.invoke(false, "dispatchGesture returned false")
        }
    }

    // ---------------------- 生命周期清理 ----------------------

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        mainHandler.removeCallbacksAndMessages(null)
        isPressing.set(false)
        isEnding.set(false)
        currentStroke = null
        instance = null
    }
}