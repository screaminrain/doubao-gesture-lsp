# 2.1.61 应用列表批量推送、备份异步化与导出组件收紧

签名版，versionCode 20071。基于 2.1.60，功能与配置格式不变。

## 性能与内存

- 应用列表推送不再“一个应用一条广播”：`AppListReceiver` 每批最多 24 个应用打包为 `ArrayList<Bundle>`，通过新的 `APP_BATCH` 广播发送；`AppPicker` 同时接收新批次和旧的逐条 `APP_ITEM`。上百个应用的跨进程广播从上百次降到个位数，主线程 onReceive 次数同步减少。
- `AppPicker` 的 provider 回退通道不再请求图标列，`AppListProvider` 按 projection 决定是否填充图标 blob，避免上百张 96px PNG 触发 CursorWindow/Binder 大小限制导致整条通道失败；推送通道仍带图标。
- `AppListProvider`/`AppListReceiver` 的 `iconBytes()` 在编码后回收自己创建的临时 Bitmap（不回收宿主 `BitmapDrawable` 持有的位图）。
- `ThemeManager` 的 `sKeyRects` 改为 `ConcurrentHashMap`；按键盘类型缓存键名列表，未知标签推断只遍历当前键盘的键，不再每次扫描全部键盘类型，缓存未命中时仍回退完整扫描保证正确。
- `SwipeManager` 缓存已解析的 `monet:` 颜色；壁纸变化和 `ACTION_CONFIGURATION_CHANGED` 都会清空颜色缓存、`PaletteColors` 与标签缓存，主题切换后配色能及时刷新。
- `Bridge.keyboardJni()` 在宿主类/方法解析失败后 5 秒内不重复 `Class.forName` 和四次 `getMethod()`。
- `AppLauncher` 改用单线程 daemon executor 串行执行应用/URI 启动，连续快速下滑不会并发争抢启动顺序。
- `RuntimeBootstrap` 的常用语点击监听字段 `b`/`c` 改为安装时解析一次。
- `UpdateChecker` 的版本号/发布标签正则与 `SettingsAugment.isSwipeKey` 的两个正则改为预编译；版本前缀比较不再调用 `replaceAll`。
- 首次写入横屏默认值和默认键位改用 `SharedPreferences.apply()`，不再在启动路径同步落盘。

## 稳定性与安全边界

- 备份导出与恢复的 SAF 读写、JSON 解析、`SharedPreferences.commit()` 与配置重载全部移到后台线程；`AtomicBoolean` 防止重复进入；结果通过主线程提示并重建设置页（Activity 已销毁/结束时跳过 `recreate()`）。
- `LaunchReceiver`：API 34+ 用 `getSentFromUid()` 校验调用方，只接受宿主输入法进程或本模块；URI 指令解析出的 Intent 会清除 selector、sourceBounds 与 URI 授权标志。
- `AppListReceiver`：API 34+ 校验触发 dump 的发送方（宿主、模块、root/shell 允许），其他应用不能再触发写文件；`reply_to` 白名单保持。
- `AppPicker`：API 34+ 校验应用列表广播来自本模块包名，无法映射 uid 时保留旧版兼容行为。

## 验证与产物

- 全部 146 项单元测试通过（新增 `AppListBatchTest` 2 项），0 失败、0 错误、0 跳过。
- Release Lint 为 0 错误，警告由 46 条降到 44 条（消除两处 `ApplySharedPref`）。
- Release 构建、zipalign 与 v2/v3 签名校验通过，签名证书与历史版本一致（SHA-256 `53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`）。
- 签名 APK 为 340,822 字节（未签名包 329,143 字节），SHA-256 为 `a79f8582e38c2ae3209cd3336933397caf4e621807073203635523ded2154e4b`。
- APK 内 `swipe_1_5_10.dex` 与 `lib/arm64-v8a/libdoubao_ime_patch.so` 与 2.1.60 逐字节相同；`classes.dex` 与 `swipe.dex` 包含本轮改动。
- 本版未进行设备实测。快速连打、应用选择器（推送/provider/root 三条通道）、备份导出与恢复、主题切换后的配色、API 34+ 设备的启动与列表推送建议在真机回归。
