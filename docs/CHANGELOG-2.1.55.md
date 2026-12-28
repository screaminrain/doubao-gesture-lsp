# 2.1.55 更新说明

- 修复滑选（`moveselect`）选中文字后，上滑输入数字/符号失效的问题：
  - `Bridge.commitText(String)` 原先通过 `ic.getClass().getMethod("commitText", ...)` 反射调用输入连接，而 Android 返回的 `RemoteInputConnection` 是包私有类，跨包反射抛 `IllegalAccessException` 导致提交静默失败。现改为直接通过公开接口 `InputConnection.commitText(text, 1)` 提交，并优先使用宿主公开的 `ImeService.M()`（`InputConnectionWrapper`），兼容「显示在输入框」模式与 `SelectionTracker` 选区替换。
  - 有文字选区时上滑符号不再先调用 `stopInputAndCommitPinyin()`（避免清除预编辑时破坏选区）；无选区时保持原有清理逻辑。
  - 有选区时，带下滑动作的按键会暂时扣留 `ACTION_DOWN` 以保护选区（见 2.1.29）。原先抬手时无论滑动还是点按都只补发「点按」，导致未配置模块上滑符号的原生上滑数字被当成字母点按。现区分点按与滑动：滑动时补发携带新时间戳（总时长 120ms，避免触发宿主 240ms 延迟队列丢弃）和真实轨迹坐标的 `DOWN + MOVE + UP`，并通过宿主公开方法 `KeyboardView.replayHostPinyinTouch` 交给原生引擎识别原生上滑数字。
- 修复滑选选中文字后，下滑「复制 / 剪切」（含全复制/全剪切）失效的问题：
  - 滑选向左/向上扩展时产生反向选区（`selectionStart > selectionEnd`）。原 `Copy()` / `Cut()` 未归一化区间，`end > start` / `iMin > iMax` 判断直接跳过，导致不写剪贴板也不删除。
  - 现统一使用规范化选区区间（自动交换 `min/max`、处理 `startOffset` 与越界），优先读取 `InputConnection.getSelectedText(0)`，剪切时通过规范化后的 `setSelection(min, max)` + `commitText("", 1)` 删除选中内容；无有效选区时不执行删除。

## 验证

- 新增 `SelectionCopyCutTest`（16 例）、`BridgeCommitTextTest`（3 例）、`HeldGestureReplayTest`（4 例）单元测试，连同既有单测共 **58/58** 全部通过。
- 版本 `2.1.55`（`versionCode 20065`），`testDebugUnitTest` / `assembleRelease` 在 ASCII 镜像目录构建通过；签名证书 SHA-256 与 2.1.54 一致（`53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`），`zipalign` 与 `apksigner verify`（v2/v3）校验通过。
- `dist/DoubaoGestureLSP-2.1.55.apk`：484,182 字节，SHA-256 `73c361da47389c9cf3f526ddb84ef600c439ca2dbc930eb9259396d7f95cc2f7`。
- 构建环境未连接 Android 设备，真机手势效果需安装覆盖后强制停止豆包输入法再验证。
