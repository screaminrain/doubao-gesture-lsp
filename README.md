# 豆包下滑手势 · 独立 LSPosed 模块 2.1.66

面向官方豆包输入法 1.5.10 / 1.5.11 / 1.5.13 的独立 LSPosed 模块，包名 `work.doubao.gesture`。不修改官方 APK，不依赖修改版输入法的 `libdbi.so` / `liblsplant.so`。

2.1.66 继续优化应用选择器与启动稳定性：普通列表先返回文字元数据，设置页只对当前显示的应用分批请求图标；Root 回退快照路径改由模块服务动态提供，不再写死 `/data/user/0`；应用启动队列限制为 8 个待执行请求，Root 或宿主启动阻塞时保留最新操作并淘汰最旧积压。详细变更见 [2.1.66 更新记录](docs/CHANGELOG-2.1.66.md)。

2.1.65 重点优化跨进程安全与稳定性：应用启动和应用列表请求改由逐事务校验调用方 UID 的 Binder 服务处理，列表回复绑定一次性随机令牌；应用目录统一缓存并按需解码图标，根目录快照只在回退时生成；选择器关闭后取消后台任务，备份结果可在 Activity 旋转重建后继续处理，更新检查改为并行源和全局 6 秒期限。详细变更见 [2.1.65 更新记录](docs/CHANGELOG-2.1.65.md)。

2.1.64 修复部分输入框的下滑全复制，等待实际剪贴板更新后再恢复选区，并在原生复制未写入剪贴板时执行快捷键与全文校验回退。详细变更见 [2.1.64 更新记录](docs/CHANGELOG-2.1.64.md)。

2.1.63 将全复制、全剪切改为优先调用应用原生操作。用户实测全剪切已恢复，全复制仍存在问题，2.1.64 补充处理复制完成时序与无效返回值。详细变更见 [2.1.63 更新记录](docs/CHANGELOG-2.1.63.md)。

2.1.62 修复上滑符号的两处英文输入问题：英文候选与符号一起提交，避免字母被覆盖；切到英文键盘后，已配置的中文标点在键帽显示和实际输入时自动使用英文形式（例如 `？` → `?`），切回中文后恢复原配置。无需重新设置按键，详细变更见 [2.1.62 更新记录](docs/CHANGELOG-2.1.62.md)。

## 功能

- 9 键上滑/下滑、26 键下滑、下滑标签、上滑符号
- 下滑动作「打开应用」，可选小窗启动
- 自定义下滑指令：`app:<包名>` 与裸 URI 同样支持小窗
- 滑选与光标移动提供精细、标准、快速、自适应四档速度，默认精细
- 手动开启的性能诊断，采样 60 秒后自动停止
- 配置备份与恢复
- 剪贴板 / 常用语自动关闭与剪贴板点击置顶
- 数字键盘顶部符号栏默认关闭（竖屏 / 横屏均可单独开启）
- 文字编辑面板（注入豆包原生工具栏 `<I>` 图标，支持光标移动 / 选择 / 全选 / 退格 / 空格 / 回车 / 复制 / 剪切 / 粘贴 / 剪贴板；也可在下滑动作中选择「文字编辑」）

2.1.61 继续优化应用选择器与设置页：应用列表推送改为每批 24 条的批量广播（兼容旧逐条广播），provider 回退不再传输图标，图标临时位图及时回收；备份导出/恢复移到后台线程并防止重入；主题/配色变化同时刷新 Monet 颜色缓存；常用语点击字段、版本比较正则等改为缓存/预编译；导出组件在 API 34+ 增加发送方校验，URI 指令清除 selector、sourceBounds 与 URI 授权标志。详细变更见 [2.1.61 更新记录](docs/CHANGELOG-2.1.61.md)。

2.1.60 在 2.1.59 基础上优化热路径反射缓存、配置快照一致性与若干稳定性问题：按键回调、宿主字段和 hook 锚点改为安装时解析缓存，配置快照整体替换，自定义 Shell 指令后台消费输出，应用列表缓存随包变化失效并校验调用方，应用选择器图标后台解码与行复用，构建时全量重编 `swipe.dex` 防止旧类残留。功能与配置格式不变，详细变更见 [2.1.60 更新记录](docs/CHANGELOG-2.1.60.md)。

2.1.59 已清理 Java 运行时中的旧美化、壁纸、字体、音效、触摸特效、增强侧栏、Web 管理、剪贴板搜索、词库导入和 AI 功能。自定义指令中的 `ai:` 已停止执行，其他现有文本、按键、打开应用、URI 和 Shell 指令继续保留。旧偏好和资源文件留在本机，便于回退历史版本。1.5.10 仍使用独立的兼容 dex，本轮 Java 功能和清理主要适用于 1.5.11 / 1.5.13。

当前 2.1.66 已完成签名构建，188 项单元测试通过，Release Lint 为 0 错误，v2/v3 签名与 zipalign 校验通过。安装包位于 `dist/DoubaoGestureLSP-2.1.66.apk`。验证结果见 [2.1.66 更新记录](docs/CHANGELOG-2.1.66.md)，按需图标加载、Root 多用户路径和启动队列仍需在设备上做一次覆盖安装回归。

## 安装

1. 安装官方豆包输入法 1.5.10 / 1.5.11 / 1.5.13，并启用 LSPosed。
2. 安装本模块 APK，在 LSPosed 中启用「豆包下滑手势」，作用域勾选豆包输入法。
3. 强制停止豆包输入法后重新打开。
4. 打开「豆包下滑手势」，进入设置页配置按键。

最新版下载见 [Releases](https://github.com/screaminrain/doubao-gesture-lsp/releases)。

## 维护文档

- 文字编辑面板维护与宿主适配说明：[`docs/TEXT_EDIT_MAINTENANCE.md`](docs/TEXT_EDIT_MAINTENANCE.md)
- 滑移 / 滑选手势、复制剪切与上滑兼容维护说明：[`docs/SELECTION_GESTURE_MAINTENANCE.md`](docs/SELECTION_GESTURE_MAINTENANCE.md)
- 各版本更新记录：`docs/CHANGELOG-*.md`

## 构建（Java 源码）

本项目 1.5.11+ 的 `swipe.*` 运行时已全部改为 Java 源码，
位于 `app/src/main/java/swipe/`（10 个源文件，其中 `NativeManager.java`
是模块侧 shim）。Gradle 的
`compileSwipeJava` / `dexSwipeClasses` 任务会把它编译成独立的
`swipe.dex` 资源，运行时通过原版 `DexClassLoader` 加载；该 dex 是构建产物，
不提交到源码目录。

- `app/src/main/java/work/doubao/gesture/runtime/RuntimeBootstrap.java` 的
  `createSwipeLoader()` 在 1.5.11+ 从 APK 资源释放 `swipe.dex`，再用
  `DexClassLoader` 加载，父加载器为 `DualClassLoader`。`swipe.NativeManager`
  是模块 `Bridge` 的 shim，保留在模块 `classes.dex`，由模块类加载器提供。
- `app/src/main/resources/swipe_1_5_10.dex` 仅保留给豆包输入法 1.5.10 的
  旧版兼容回退（`versionCode < 100511012`），1.5.11+ 不会加载它。
- `app/libs/host/` 下的 4 个宿主 jar 只用于编译（`compileOnly`），
  不会打进模块 APK。它们是从官方豆包输入法 1.5.11 APK 提取的类编译桩，
  属于宿主专有代码，**不随本仓库分发**；从源码自行构建前，请将官方 APK 的
  `classes*.dex` 用 dex2jar（`d2j-dex2jar`）转换为 jar 后放入 `app/libs/host/`
  （`classes.jar`、`classes2.jar`、`classes3.jar`、`classes4.jar`）。

验证命令（Windows PowerShell）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\verify.ps1
```

仓库包含 Gradle 9.3.0 Wrapper。验证脚本会自动查找 JDK、Android SDK 与 Wrapper；当源码位于中文路径时，会复制到临时 ASCII 目录执行，并在结束时清理，避免 Windows 测试工作进程的类路径编码问题。可用 `DOUBAO_ASCII_BUILD_ROOT` 指定临时构建根目录。

发布构建执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\rebuild.ps1
```

该命令一次完成单元测试、Release Lint、Release 构建、签名以及 `apksigner` / `zipalign` 校验。

仓库不再包含 smali 运行时源码与旧的 dex 重汇编脚本；所有 1.5.11+ 运行时修改都在
`app/src/main/java/swipe/` 的 Java 源码中完成。

## 横屏 9 键数字全宽

<img width="2780" height="1264" alt="横屏 9 键数字全宽" src="https://github.com/user-attachments/assets/39ac006e-dd57-4548-b36f-9625472e1158" />
