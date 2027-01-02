# 豆包下滑手势 · 独立 LSPosed 模块 2.1.71

面向官方豆包输入法 **1.5.11.12（`versionCode 100511012`）** 和 **1.5.13.12（`versionCode 100513012`）** 的独立 LSPosed 模块，包名 `work.doubao.gesture`。不支持 1.5.10 及其他未列出的版本，也不支持修改版输入法。不修改官方 APK，不依赖修改版输入法的 `libdbi.so` / `liblsplant.so`。

2.1.71 首页新增「适配豆包输入法」卡片，标明精确支持的 `1.5.11.12` 与 `1.5.13.12`（含 `versionCode` 与本机已安装版本检测），取消对 1.5.10 的支持（非支持版本不注入任何 hook），并清理 1.5.10 专属兼容 dex 与旧分支。同时修复：更新检查不再把 README 中的「Gradle 9.3.0」误报为新版本（只认 GitHub 正式 Release 标签）；设置项全部原地展开；单键设置改为弹窗，软键盘弹起时底部按钮仍完整可见；九键面板改为真实生效的 3×3 键位；调色器手动输入色值后拖动滑杆不再跳回旧色；大字体下键帽标签不再折行。详见 [2.1.71 更新记录](docs/CHANGELOG-2.1.71.md)。

2.1.70 记住了设置页「按键配置」中 9 键或 26 键的选择，退出后再次进入会自动恢复上次选中的布局。详见 [2.1.70 更新记录](docs/CHANGELOG-2.1.70.md)。

2.1.69 将单键编辑改为弹窗。按键配置保留统一的折叠入口，9 键和 26 键仍在同一张卡片里切换。输入法设置页底部新增「结束豆包输入法」，单击即可同时请求结束输入法与手势模块。详见 [2.1.69 更新记录](docs/CHANGELOG-2.1.69.md)。

更早版本（2.1.6–2.1.68）完成了滑动手势、上滑符号、文字编辑面板、应用选择器、原地展开式设置页与底部按钮排版优化。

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

## 安装

1. 安装官方豆包输入法 **1.5.11.12** 或 **1.5.13.12**（`versionCode` 分别为 `100511012`、`100513012`），并启用 LSPosed。
2. 安装本模块 APK，在 LSPosed 中启用「豆包下滑手势」，作用域勾选豆包输入法。
3. 强制停止豆包输入法后重新打开。
4. 打开「豆包下滑手势」，进入设置页配置按键。

最新版下载见 [Releases](https://github.com/screaminrain/doubao-gesture-lsp/releases)。

## 维护文档

- 文字编辑面板维护与宿主适配说明：[`docs/TEXT_EDIT_MAINTENANCE.md`](docs/TEXT_EDIT_MAINTENANCE.md)
- 滑移 / 滑选手势、复制剪切与上滑兼容维护说明：[`docs/SELECTION_GESTURE_MAINTENANCE.md`](docs/SELECTION_GESTURE_MAINTENANCE.md)
- 各版本更新记录：`docs/CHANGELOG-*.md`

## 构建（Java 源码）

本项目的 `swipe.*` 运行时已全部改为 Java 源码，
位于 `app/src/main/java/swipe/`（其中 `NativeManager.java`
是模块侧 shim）。Gradle 的
`compileSwipeJava` / `dexSwipeClasses` 任务会把它编译成独立的
`swipe.dex` 资源，运行时通过原版 `DexClassLoader` 加载；该 dex 是构建产物，
不提交到源码目录。

- `app/src/main/java/work/doubao/gesture/runtime/RuntimeBootstrap.java` 的
  `createSwipeLoader()` 从模块 APK 资源释放 `swipe.dex`，再用
  `DexClassLoader` 加载，父加载器为 `DualClassLoader`。`swipe.NativeManager`
  是模块 `Bridge` 的 shim，保留在模块 `classes.dex`，由模块类加载器提供。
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

仓库不再包含 smali 运行时源码与旧的 dex 重汇编脚本；所有运行时修改都在
`app/src/main/java/swipe/` 的 Java 源码中完成。

## 横屏 9 键数字全宽

<img width="2780" height="1264" alt="横屏 9 键数字全宽" src="https://github.com/user-attachments/assets/39ac006e-dd57-4548-b36f-9625472e1158" />
