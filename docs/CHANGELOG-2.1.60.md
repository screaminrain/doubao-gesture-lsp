# 2.1.60 热路径反射缓存、配置快照与构建修复

签名版，versionCode 20070。基于 2.1.59，功能与配置格式不变，主要是性能、稳定性与边界收紧。

## 性能

- `Bridge.install()` 安装 hook 时一次性解析 donor `before(Object[], Decision)` 回调的 `Method`、`Decision` 构造器和 `handled`/`value` 字段，按键热路径不再每次 `getMethods()` 遍历、查构造器和两次 `getField()`。
- `HostAnchors` 的主输入根视图、键盘视图、常用语容器、翻译框可见性四个字段读取改为按宿主 `Class` 键的 `ConcurrentHashMap` 无锁缓存，失败结果也记住；不再每次 `synchronized` 并拼接字符串 key。
- 数字符号栏 guard、剪贴板置顶 hook 在安装时缓存反射方法/字段；文字编辑按钮振动缓存宿主枚举常量；`Clipboard()`/`CommonPhrase()` 复用懒加载的主线程 `Handler`。
- 应用选择器：图标 PNG 解码从主线程广播接收器移到后台线程，列表行改用 ViewHolder 复用，打开和滚动时减少主线程工作。

## 稳定性与正确性

- `SwipeManager` 的配置缓存改为不可变 `Map` 快照整体 `volatile` 替换，`loadConfigToMemory()`/`saveSwipeConfig()` 同步；不再出现 `clear()` 后逐个 `put()` 期间其他线程读到半份配置的窗口。
- 自定义 `sh:` / `sh:su:` 指令改用 `ProcessBuilder` 启动，并在后台 daemon 线程持续读取合并后的 stdout/stderr 后 `waitFor()`，避免命令输出填满管道后子进程阻塞和 fd 滞留；启动失败时仍走原有 Shizuku 回退。
- `AppLauncher.hasRoot()` 改用带 2 秒超时的 `su -c id -u`，不会因 su 授权弹窗或守护进程无响应而永久阻塞；无 root 结果只缓存 30 秒，之后授权 root 无需重启进程。小窗反射方法改为缓存。
- 应用选择器的 root 通道在触发 dump 前先删除旧 `applist.json`，修复文件已存在时直接读到上一次列表、新装应用不出现的问题。
- `AppListProvider` 监听包安装/卸载/替换/变更广播并清空缓存，列表不再在进程存活期间永不更新；`loadRows()` 加同步。
- `UpdateChecker` 只接受本项目 GitHub 仓库前缀的 `html_url`，其余回退到固定发布页。

## 安全边界

- `AppListProvider.query()` 用 `Binder.getCallingUid()` 校验调用方，只允许宿主输入法或本模块查询完整应用列表与图标。
- `AppListReceiver` 的 `reply_to` 只允许宿主输入法包名或本模块包名，其他应用不能再订阅推送的应用列表。

## 构建

- `compileSwipeJava` 每次先清空自定义输出目录并关闭该任务的增量编译，避免删除运行时源文件后旧 `.class` 残留进 `swipe.dex`。

## 验证与产物

- 全部 144 项单元测试通过，0 失败、0 错误、0 跳过。
- Release Lint 为 0 错误，保留 46 条警告。
- Release 构建、zipalign 与 v2/v3 签名校验通过，签名证书与历史版本一致（SHA-256 `53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`）。
- 签名 APK 为 340,822 字节（未签名包 326,499 字节），SHA-256 为 `8234a66f80f395c748f0a2c84a025b6dd0d96cfe4f71fd11871da406ec44dcf8`。
- APK 内 `swipe_1_5_10.dex` 与 `lib/arm64-v8a/libdoubao_ime_patch.so` 与 2.1.59 逐字节相同；`classes.dex` 与 `swipe.dex` 包含本轮改动。
- 本版未进行设备实测。快速连打、长按重复、滑选/滑移、双指、文字编辑面板、剪贴板置顶/自动关闭、应用选择器（root 与非 root 通道）、备份恢复和检测更新建议在真机回归。
