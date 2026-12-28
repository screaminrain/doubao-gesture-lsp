# 2.1.56 更新说明

- 修复在配置了「滑选」或「滑移」下滑动作的按键（如 9 键 3 号滑选键、2 号滑移键）上，选中文字后**上滑输入数字仍变成滑选 / 滑移、不出数字**的问题：
  - 根因一：`RuntimeBootstrap.onKeyboardTouch` 的 `ACTION_MOVE` 中，「按住滑移/滑选键直接拖动」分支排在上下滑方向判断**之前**，且只看 `absDx`/`absDy` 是否超过滑移阈值（默认左右 15dp、上下 25dp），完全不判断方向。上滑还没到上滑阈值（默认 30dp），或手指稍微横偏 15dp，就被抢先拦截成滑移/滑选（`consumed = true`），并给宿主发 `ACTION_CANCEL`，后续上滑分支和原生上滑均无法触发。
  - 根因二：`shouldHoldForSelection` 原先排除了 `movecursor` / `moveselect` 键，导致这类键在有选区时按下 `ACTION_DOWN` 直接漏给宿主，宿主在 DOWN 阶段就可能处理选区或进入自己的按键手势状态。
  - 修复：
    - 直接拖动移光标/扩选改为**仅处理横向为主的拖动**（`dy >= 0` 且未向上锁定，`absDx >= absDy` 且超过 `move_threshold_lr`）；向下滑动统一走该键配置的下滑动作；向上滑动一律不进入滑移/滑选分支。
    - 手指向上位移超过 `touchSlop` 后设置 `upwardLocked`，防止上滑途中横向抖动超过阈值又被误判成横向滑移/滑选。
    - 收窄选区保护中扣留 `ACTION_DOWN` 的条件（`shouldHoldForSelection`）：只在「显示在输入框」模式且存在拼音预编辑（`InputView.getInternalEditorIC() != null && KeyboardJni.hasPreedit()`）时才扣留 `DOWN`；**普通文字选区不再扣留 `DOWN`/`MOVE`/`UP`**，全部实时透传给宿主，因此选中文字后的按键气泡、上滑预览等原生动画完全保留，未配置模块 `swipe_symbol_` 的上滑数字也由宿主原生引擎实时识别。
    - 扣留状态（仅拼音预编辑在输入框时）的上滑兜底回放保留 `DOWN + 5 个递增 MOVE + UP` 轨迹（总时长 120ms，通过 `replayHostPinyinTouch` 发送）；配置了模块 `swipe_symbol_` 时直接通过 `InputConnection.commitText` 提交对应符号并替换选区。

## 验证

- 新增上滑/横滑方向判定与扣留条件单元测试，全量单测共 **61/61** 通过。
- 版本 `2.1.56`（`versionCode 20066`），`testDebugUnitTest` / `assembleRelease` 在 ASCII 镜像目录构建通过；签名证书 SHA-256 与上一版一致（`53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`），`zipalign` 与 `apksigner verify`（v2/v3）校验通过。
- `dist/DoubaoGestureLSP-2.1.56.apk`：484,182 字节，SHA-256 `1e9cc8807e11e3c6a3fb5d6cc602cba77afeccf324ab075bbf34ec018badaf58`。
- 构建环境未连接 Android 设备，9 键实机滑选键上滑数字效果需安装覆盖后强制停止豆包输入法再验证。
