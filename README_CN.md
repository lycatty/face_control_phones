# FaceControl - Android 面部手势辅助工具 🚀

中文版 | [English](./README.md)

**FaceControl** 是一款创新的 Android 开源应用，它利用计算机视觉技术，让用户仅通过面部动作（如眨眼、点头、摇头）即可实现对手机的全局控制。

该项目旨在为残障人士提供一种全新的交互方式，或者在不方便手动操作（如洗手、下厨）时，让手机操作变得触手可及。

---

## ✨ 核心特性

- **实时面部追踪**：基于 **Google MediaPipe Face Mesh**，支持 468 个面部 3D 关键点实时检测。
- **后台持续监听**：结合 **CameraX** 与 **Foreground Service**（前台服务），即使 App 退到后台或屏幕锁定，依然能持续响应。
- **全局手势模拟**：利用 **Accessibility Service**（辅助功能），无需 Root 权限即可在任何第三方应用（如抖音、浏览器）中模拟滑动和点击。
- **防误触逻辑**：内置 EAR（眼径比）状态机判定，支持"双眨眼"触发，区分生理眨眼与控制指令；
  摇头（左右扭头）采用 <b>死区 / 识别区 / 误差区</b> 三区模型，抑制抖动误判，并丢弃关键点不可靠的极端偏转。

---

## 🛠️ 技术栈

- **语言**: Kotlin
- **UI 框架**: Jetpack Compose
- **视觉计算**: [MediaPipe Tasks Vision](https://developers.google.com/mediapipe)
- **相机支持**: CameraX (Camera2)
- **系统接口**: Android Accessibility Service API
- **后台架构**: Lifecycle-aware Foreground Service

---

## 📸 动作映射表

### 竖屏模式（刷短视频/翻页浏览）

| 面部动作 | 模拟手势 | 典型应用场景 |
| :--- | :--- | :--- |
| **双眨眼** | 向上滑动（从底部向顶部） | 刷抖音/TikTok、翻下一页 |
| **左扭头** | 向左滑动（从右向左） | 回退、退出、上一项 |
| **右扭头** | 向右滑动（从左向右） | 前进、下一项 |
| **张嘴** | 持续按压屏幕中心（长按） | 触发长按菜单、加速播放 |
| **闭嘴** | 停止按压 | 释放长按 |
| **点头** | 单次点击屏幕中心 | 选中、确认、暂停播放 |

### 横屏模式（看电影/全屏视频）

| 面部动作 | 模拟手势 | 典型应用场景 |
| :--- | :--- | :--- |
| **双眨眼** | 从左向右滑动（快进） | 视频快进 |
| **点头** | 从右向左滑动（倒退） | 视频倒退 |
| **张嘴** | 持续按压屏幕中心（长按） | 触发播放器菜单/倍速 |
| **闭嘴** | 停止按压 | 释放长按 |

---

## 🎯 摇头识别：死区 / 识别区 / 误差区

摇头（左右扭头）不使用"单一阈值触发"，而是把**鼻尖在人脸横向上的相对位置**划分为三个区域：

```text
ratio = (鼻尖.x - 右侧脸缘.x) / (左侧脸缘.x - 右侧脸缘.x)   // 正对镜头时 ≈ 0.50
```

```text
0        0.18        0.46   0.54        0.82         1
|--误差区--|-- 识别区 --|--死区--|-- 识别区 --|--误差区--|
|  右转头  |   右转头   | 正对  |   左转头   |  左转头  |
```

| 区域 | ratio 范围 | 约等于的头部偏转角 | 是否识别为摇头 |
| :--- | :--- | :--- | :--- |
| **死区** | 0.46 ~ 0.54 | 正对镜头 ±5° 以内 | 否（抑制关键点抖动造成的误判） |
| **识别区** | 0.54 ~ 0.82（左）<br>0.18 ~ 0.46（右） | 约 ±5° ~ ±35° | 是 |
| **误差区** | > 0.82 或 < 0.18 | 超过 ±35° | 否（脸缘/鼻尖被遮挡或漂移，测量已不可靠） |

区域比例（沿 ratio 轴）：**死区 8%、识别区 56%（左右各 28%）、误差区 36%（左右各 18%）**。
死区半宽与误差区起点都可以在 App 的「设置」页实时调整。

**参数是怎么定的**

1. `FaceMesh #234 / #454` 是 MediaPipe 人脸外轮廓的左右两个最外点，`#1` 是鼻尖
   （依据 MediaPipe 官方 [FACEMESH_FACE_OVAL 定义](https://github.com/google-ai-edge/mediapipe/blob/master/mediapipe/python/solutions/face_mesh_connections.py)）；
2. 用 MediaPipe 官方[规范人脸 3D 模型](https://github.com/google-ai-edge/mediapipe/blob/master/mediapipe/modules/face_geometry/data/canonical_face_model.obj)
   绕竖直轴旋转并按典型自拍距离（约 40cm）投影，得到 ratio 与转头角度的对应关系：
   ratio 0.54 ≈ 5°、0.62 ≈ 13°、0.75 ≈ 29°、0.82 ≈ 35°，再往外 ratio 迅速饱和（0.88 ≈ 40°）；
3. 因此取 0.04（≈±5°）作为死区半宽，覆盖关键点抖动（约 ±0.01）并留出数倍余量；
   取 0.32（≈±35°）作为误差区起点，因为更大幅度的偏转下鼻尖与脸缘关键点会互相遮挡、漂移，
   头姿估计误差显著上升（参见 *Deep learning and machine learning techniques for head pose estimation: a survey*, 2024；
   *Dynamic head pose estimation in varied conditions using Dlib and MediaPipe*, IJECE 2025）。

> 注：角度换算基于平均人脸模型，实际会随手机距离、脸型略有变化，因此比例以 ratio 为准。

---

## 🚀 快速开始

### 环境要求
- Android 设备 (运行系统 Android 8.0+ / API 26+)
- 真机测试（模拟器无法提供硬件摄像头加速）

### 1. 克隆并编译

```bash
git clone https://github.com/your-id/FaceControl-Android.git