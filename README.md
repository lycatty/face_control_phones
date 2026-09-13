# FaceControl - Android Face Gesture Assistant 🚀

[中文版](./README_CN.md) | English

**FaceControl** is an innovative Android open-source application that leverages computer vision to enable users to control their devices through simple facial gestures such as blinking, nodding, and shaking.

This project aims to provide a new way of interaction for people with disabilities, or to make device operation accessible when manual handling is inconvenient (e.g., washing hands, cooking).

---

## ✨ Key Features

- **Real-time Face Tracking**: Powered by **Google MediaPipe Face Mesh**, supporting 468 3D facial landmarks detection in real-time.
- **Continuous Background Monitoring**: Combines **CameraX** with a **Foreground Service**, ensuring the app responds even when in the background or when the screen is locked.
- **Global Gesture Simulation**: Utilizes the **Accessibility Service API** to simulate swipe and click gestures across any third-party apps (e.g., TikTok, Browser) without requiring Root access.
- **Anti-Mistouch Logic**: Built-in EAR (Eye Aspect Ratio) state machine with support for "Double Blink" triggering to distinguish between natural blinks and control commands;
  head shake (left/right turn) uses a <b>dead zone / recognition zone / error zone</b> model that suppresses landmark jitter
  and discards unreliable extreme turns.

---

## 🛠️ Tech Stack

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose
- **Vision Computing**: [MediaPipe Tasks Vision](https://developers.google.com/mediapipe)
- **Camera Support**: CameraX (Camera2)
- **System Interface**: Android Accessibility Service API
- **Background Architecture**: Lifecycle-aware Foreground Service

---

## 📸 Gesture Mapping

### Portrait Mode (Scrolling / Browsing)

| Facial Gesture | Simulated Action | Use Case |
| :--- | :--- | :--- |
| **Double Blink** | Swipe Up (bottom to top) | Scrolling TikTok / Next page |
| **Head Shake Left** | Swipe Left (right to left) | Back / Exit / Previous item |
| **Head Shake Right** | Swipe Right (left to right) | Forward / Next item |
| **Mouth Open** | Long press at screen center | Trigger long-press menu / Speed up |
| **Mouth Close** | Release long press | Release long-press action |
| **Head Nod** | Single click at screen center | Confirm / Select / Pause |

### Landscape Mode (Video Playback / Fullscreen)

| Facial Gesture | Simulated Action | Use Case |
| :--- | :--- | :--- |
| **Double Blink** | Swipe Right (fast forward) | Video fast forward |
| **Head Nod** | Swipe Left (rewind) | Video rewind |
| **Mouth Open** | Long press at screen center | Trigger player menu / Speed control |
| **Mouth Close** | Release long press | Release long-press action |

---

## 🎯 Head Shake Detection: Dead Zone / Recognition Zone / Error Zone

Head shake (turning the head left/right) no longer uses a single trigger threshold. Instead the
**horizontal position of the nose tip relative to the face width** is split into three zones:

```text
ratio = (nose.x - rightFaceEdge.x) / (leftFaceEdge.x - rightFaceEdge.x)   // ≈ 0.50 when facing the camera
```

```text
0        0.18        0.46   0.54        0.82         1
|--error--|-- recognize --|--dead--|-- recognize --|--error--|
|  turn R |     turn R     |  face  |     turn L     |  turn L |
```

| Zone | ratio range | Approx. head yaw | Treated as a shake? |
| :--- | :--- | :--- | :--- |
| **Dead zone** | 0.46 ~ 0.54 | within ±5° of facing the camera | No (suppresses landmark jitter) |
| **Recognition zone** | 0.54 ~ 0.82 (left)<br>0.18 ~ 0.46 (right) | about ±5° ~ ±35° | Yes |
| **Error zone** | > 0.82 or < 0.18 | beyond ±35° | No (contour/nose landmarks get occluded or drift) |

Along the ratio axis the split is **dead 8%, recognition 56% (28% per side), error 36% (18% per side)**.
Both the dead-zone half width and the error-zone start are adjustable on the in-app **Settings** screen.

**How the numbers were derived**

1. `FaceMesh #234 / #454` are the outermost left/right points of the MediaPipe face oval and `#1` is the nose tip
   (see the official [FACEMESH_FACE_OVAL definition](https://github.com/google-ai-edge/mediapipe/blob/master/mediapipe/python/solutions/face_mesh_connections.py));
2. rotating the official [canonical 3D face model](https://github.com/google-ai-edge/mediapipe/blob/master/mediapipe/modules/face_geometry/data/canonical_face_model.obj)
   around the vertical axis and projecting it at a typical selfie distance (~40 cm) gives the ratio-vs-yaw mapping:
   0.54 ≈ 5°, 0.62 ≈ 13°, 0.75 ≈ 29°, 0.82 ≈ 35°, and the ratio saturates beyond that (0.88 ≈ 40°);
3. hence a dead-zone half width of 0.04 (≈ ±5°) covers landmark jitter (about ±0.01) with several times the margin, while an
   error-zone start of 0.32 (≈ ±35°) rejects poses where the nose tip and the face contour occlude each other and head-pose
   error grows sharply (see *Deep learning and machine learning techniques for head pose estimation: a survey*, 2024;
   *Dynamic head pose estimation in varied conditions using Dlib and MediaPipe*, IJECE 2025).

> Note: the angle figures assume an average face; the ratio values are the source of truth.

---

## 🚀 Quick Start

### Requirements
- Android Device (Running Android 8.0+ / API 26+)
- Physical device for testing (Emulators do not support hardware camera acceleration well)

### 1. Clone and Build

```bash
git clone https://github.com/your-id/FaceControl-Android.git