# 2.1.57 更新说明

- 修复文字编辑圆盘移动光标时，顶部工具栏左上角图标每按一次闪烁一次的问题：
  - 根因：原生工具栏刷新会反复调用 `applyToolbarIcon(...)`，旧实现每次都重新 `setImageDrawable(new CursorIconDrawable(...))`，导致图标被反复替换重建。
  - 修复：检测到当前 Drawable 已是 `CursorIconDrawable` 时直接复用并 `invalidateSelf()`；工具栏宫格图标路径同步处理。
- 修复输入框为空时操作圆盘会选中宿主应用控件的问题：
  - 方向移动不再通过 `InputConnection.sendKeyEvent(...)` 发送 DPAD / HOME / END 键，全部改为读取 `ExtractedText` 后直接 `setSelection`。
  - 空文本时所有方向动作直接返回；上下移动按硬换行划分逻辑行并保持列位置，单行文本不发送方向键。
  - 普通模式保留字符边界移动与选区折叠，选择模式保留锚点；避免未消费的方向键冒泡到宿主窗口移动应用控件焦点。
- 竖屏圆盘、「开头 / 结尾」及其他面板布局保持原样，本次只修复功能问题。
- 新增回归测试覆盖空输入框方向操作、非空文本选区移动、无 DPAD 事件泄漏，以及工具栏图标 Drawable 复用。

## 验证

- 全量单元测试 **63/63** 通过。
- 版本 `2.1.57`（`versionCode 20067`），`testDebugUnitTest` / `assembleRelease` 在 ASCII 镜像目录构建通过。
- `apksigner verify`（v2/v3）与 `zipalign -c 4` 校验通过，签名证书 SHA-256 与上一版一致：`53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`。
- `dist/DoubaoGestureLSP-2.1.57.apk`：484,182 字节，SHA-256 `7fca03a17a08a45539cdd67cfaac067b331f3c54548e87baaf987709579edfc9`。
- 当前环境未连接 Android 设备；安装后需强制停止豆包输入法再验证实机闪烁、空输入焦点和最终视觉间距。
