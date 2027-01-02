# 2.1.65 跨进程安全、应用列表与构建稳定性优化

versionCode 20075。基于 2.1.64，沿用现有配置格式、按键行为与签名证书。

## 安全与跨进程通道

- 删除对外导出的 `LaunchReceiver` 与 `AppListReceiver` 广播入口，改为 `HostBridgeService` Binder 通道。每次应用启动或列表请求都在服务进程内读取 `Binder.getCallingUid()`，只接受模块自身与官方豆包输入法 UID。
- 应用列表广播只作为受信任服务发起的单向数据通道。设置页为每次请求生成随机令牌，模块回传的每个批次和完成消息都必须携带同一令牌，避免其他应用伪造列表或完成事件。
- 保留 URI 指令的 selector、sourceBounds 与授权标志清理；未知或不受信任的调用方不再获得模块进程的后台启动能力。

## 应用选择器性能

- 新增模块进程内共享的 `AppCatalog`。Provider、列表推送和根目录快照共用同一份应用元数据与图标缓存，包安装、卸载、替换或状态变化会使缓存失效。
- Provider 仅在投影明确请求 `icon` 列时解码图标；只取名称、包名与 Activity 的查询不再加载全部图标。
- 设置页收到批量列表后不再预先解码所有 PNG，只在列表行显示时按需解码。
- 含 Base64 图标的 `applist.json` 只在推送失败后的 root 回退中生成，使用唯一临时文件、`fsync` 和原子替换；列表任务改为单线程有界队列，避免并发扫描和固定临时文件互相覆盖。

## 生命周期与网络

- 应用选择器关闭时设置取消状态、中断等待并注销接收器；后台线程改用 Application Context，不再在对话框消失后继续持有 Activity 或回写界面。
- 备份任务不再由后台线程强持有 Activity；文件选择器结果按请求码识别，因此 Activity 因旋转重建后仍能继续处理导入或导出。
- 更新检查将 jsDelivr、README 镜像和 GitHub 三组来源并行执行，所有连接、读取与读取循环共用同一个 6 秒单调时钟期限；旧 Activity 已销毁或视图已脱离窗口时不再显示结果对话框。

## 构建与验证

- 增加 Gradle 9.3.0 Wrapper；`build.gradle` 从当前 Android SDK、compileSdk 与 buildToolsVersion 推导 `android.jar`、D8 及平台可执行文件名。
- 新增 `tools/verify.ps1`，统一执行测试与 Release Lint；`verify.ps1` 和 `sign-release.ps1` 共用 JDK、SDK、Gradle 与 ASCII 暂存目录查找逻辑，并在 `finally` 中清理暂存目录。
- `extractNativeLibs` 从 Manifest 迁移到 `packaging.jniLibs.useLegacyPackaging`，保持原生库解压行为并消除 AGP 迁移提示。
- 新增回归测试覆盖 UID/包名白名单、随机令牌长度、更新读取期限、慢速流中断以及文件选择器结果跨 Activity 重建。

## 验证与产物

- 全部 184 项单元测试通过，0 失败、0 错误、0 跳过。
- Release Lint 为 0 错误；警告主要是宿主适配所需的反射、动态加载与静态视图缓存。
- Release 构建、zipalign 与 v2/v3 签名验证通过，签名证书与历史版本一致。
- 签名 APK：`dist/DoubaoGestureLSP-2.1.65.apk`，349,014 字节；未签名包 334,563 字节。包名 `work.doubao.gesture`，实际版本为 `2.1.65 / 20075`。
- APK SHA-256：`74f8192198f369ee805fe4b73cbf63be110cb1c6943bc233f6acd172a6db8311`。
- 签名证书 SHA-256：`53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`。
- 尚待在真机覆盖安装后回归：应用列表首开速度、应用启动与小窗启动、取消选择器、旋转后备份、更新检查失败超时。
