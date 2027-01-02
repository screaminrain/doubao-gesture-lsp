# 豆包下滑手势「文字编辑」功能维护说明

> 当前实现基线为 `2.1.66`（`versionCode 20076`）。
>
> 项目位于 `C:\Users\Administrator\Desktop\豆包下滑LSP源码\DoubaoGestureLSP`。
>
> 2.1.66 继续优化应用图标按需加载、Root 多用户路径与启动队列；全复制设备回归状态沿用 2.1.64 记录。最新结果见 2.1.66 更新记录；§12 保留 2.1.59 的历史构建记录。
>
> 本文用于宿主升级后的锚点核对、面板故障排查与编辑行为维护。滑移、多指触摸和长文本通用动作另见 [滑选功能维护说明](SELECTION_GESTURE_MAINTENANCE.md)。

## 1. 功能目标与边界

- 复用豆包原生工具栏「说完即发」槽位 `btn_toolbar_voice_send` 显示「文字编辑」，保留原生「智能整理」。
- 面板进入豆包原生键盘子面板容器，顶部工具栏继续可见。
- 「剪贴板」按钮打开豆包原生剪贴板，历史记录由宿主管理。
- 支持方向移动、选择模式、逻辑行首尾、全选、删除、删除键上滑清空、空格、回车、复制、剪切和粘贴。
- 竖屏使用实心圆盘、底部四键与右侧 2×3 区域。横屏使用 3 行 × 6 列网格，底部空格跨两列。
- 面板打开后，第一次点击原生工具栏只关闭面板，第二次点击才执行目标功能。
- Java `swipe.dex` 运行时仅注入到官方豆包输入法 1.5.11.12 与 1.5.13.12（`versionCode` 分别为 `100511012` 和 `100513012`），其他版本（包括 1.5.10）不注入任何 hook（包含文字编辑面板）。

## 2. 关键文件与入口

| 文件 | 作用 |
| --- | --- |
| `app/src/main/java/swipe/TextEditPanel.java` | 工具栏配置和图标、面板布局、生命周期、触摸拦截和编辑动作 |
| `app/src/main/java/work/doubao/gesture/runtime/RuntimeBootstrap.java` | 安装工具栏、面板生命周期与配置变化 Hook |
| `app/src/main/java/swipe/FunctionManager.java` | 动作表、文字编辑入口及复制剪切等通用动作 |
| `app/src/main/java/swipe/SwipeSettingsUI.java` | 附加功能中的工具栏图标开关 |
| `app/src/main/java/swipe/Resolved.java` | 原生键盘根布局资源 ID 的动态映射 |
| `app/src/main/java/work/doubao/gesture/runtime/HostAnchors.java` | 1.5.11 / 1.5.13 双版本类、方法、字段和资源锚点 |
| `app/src/test/java/work/doubao/gesture/runtime/TextEditPanelTest.java` | 动作注册、原生入口与双版本锚点断言 |
| `app/src/test/java/work/doubao/gesture/runtime/TextEditPanelLayoutTest.java` | 布局、触摸与编辑状态回归 |
| `tools/sign-release.ps1` | 独立构建镜像、单测、Release Lint、Release、签名和对齐校验 |

`FunctionManager.ACTION_MAP` 中 `textedit` 的索引为 21，`DISPLAY_NAMES` 同位置显示「文字编辑」。`ACTION_COUNT` 来自 `ACTION_MAP.length`，当前为 22。`case 21` 调用 `TextEditPanel.toggle(context)`。

新增动作时同步动作数组、显示名称和分发索引。动作数量继续从数组取得。

图标开关的键为 `TextEditPanel.CFG_TOOLBAR_ICON = "text_edit_toolbar_icon"`。仅字符串 `"false"` 关闭图标，未设置时开启。

## 3. 调用链与双版本锚点

### 3.1 总体调用链

下滑动作进入 `FunctionManager` 的索引 21，调用 `TextEditPanel.toggle`。`doOpen` 找到键盘根和主容器，构造面板，再通过原生子面板入口显示。

工具栏点击由 `CandidateIdleView.W` 或 `Z` 进入。面板已打开时优先关闭并消费本次点击，点击文字编辑槽位时打开或收起面板。

工具栏配置解析、按钮创建、拖拽移除、宫格名称和图标都由各自 Hook 同步处理，保证用户定制后名称、图标与显隐状态一致。

### 3.2 1.5.11 与 1.5.13 锚点对照

2.1.54 起统一通过 `HostAnchors` 和 `Resolved.remapResources` 处理混淆重打包与资源重排。升级宿主后先核对参数、返回类型和字段类型，再确认混淆名。

| 目标 | 1.5.11 | 1.5.13 | 解析方式 |
| --- | --- | --- | --- |
| 按钮模型类 | `fm.b` | `jm.c` | `loadFirst`，校验字段 `a/b/c/d` |
| 工具栏配置类与解析器 | `fm.d` / `fm.d$a` | `jm.e` / `jm.e$a` | `loadFirst`，校验列表和静态 Map |
| 拖拽与移除监听 | `y7.q` | `z7.n` | `a(List)` 返回 boolean，`b(String)` 返回 void |
| 按钮显隐 | `y7.u.f(String, boolean)` | `z7.s.f(String, boolean)` | `loadFirst` |
| 工具栏刷新、点击、图标与重建 | `l0/W/t/p0`，模式字段 `k` | `q0/Z/v/u0`，模式字段 `l` | `declaredMethodAny` 与 `declaredFieldAny` |
| 显示子面板 | `L0(ViewGroup, boolean)` | `Q0(ViewGroup, boolean)` | `showSubViewMethod` |
| 工具栏高度 | `E()` 返回 int | `H()` 返回 int | `toolbarHeightMethod` 校验返回类型 |
| 隐藏与显示共享面板 | `N0(boolean, int, boolean, iv0.a)` | `S0(boolean, int, boolean, nv0.a)` | `hidePanelMethod` 与回调 Proxy |
| 键盘 View 字段 | `o` | `p` | `ivrKeyboardView` 按 `KeyboardView` 类型校验 |
| 常用语容器字段 | `e1` | `g1` | `ivrCommonPhraseContainer` |
| 主输入根字段 | `InputView.d` | `InputView.h` | `mainInputViewRoot` 按版本优先顺序和类型校验 |
| 横屏 26 键全宽入口与板名 | `e0()` / `G()` | `i0()` / `J()` | `declaredMethodAny` |
| 剪贴板条目监听 | `ClipboardHistory.e0` | `ClipboardHistory.i0` | 校验 `a` 字段为 `ClipboardHistoryItemAdapter` |
| 常用语行监听 | `fragment.settings.m0` | `keyboard.commonphrase.k0` | 校验字段类型，并按 adapter 与 holder 实际类型识别 |

1.5.13 的 `InputViewRoot.E()` 返回 `LayoutParams`，因此高度入口仅按方法名匹配会取错方法。1.5.11 的 `ClipboardHistory.i0` 也是无关监听器，需要同时核对字段类型。

`mainInputViewRoot` 以版本号 `100512000` 决定候选字段顺序，再检查类型。`hidePanelCallback` 使用 JDK Proxy 回调 `setNativeCandidateBarVisible`。

### 3.3 资源与原生补丁历史

1.5.13 的资源曾整体偏移，例如 `keyboard_main_container_area` 从 `0x7f0a04b0` 变为 `0x7f0a04b7`，`keyboard_whole` 从 `0x7f0a04b9` 变为 `0x7f0a04c0`，`native_candidate_bar` 从 `0x7f0a058c` 变为 `0x7f0a0593`。

`RuntimeBootstrap.resolveRuntime()` 调用 `Resolved.remapResources(appContext)` 按名称查询。`Resolved` 当前保留可变的 `RES_KEYBOARD_WHOLE`。`TextEditPanel` 通过 `HostAnchors.resId` 查询内部容器，旧资源值仅作回退。

原生 `IsLandscape26SplitEnabled` 的 `ldrb w0, [x8, #imm]` 在两个版本分别为 `0x397cc100` 与 `0x39702100`。函数首字是 `adrp`，早期三字精确匹配无法覆盖。`libdoubao_ime_patch.so` 已在虚拟地址 `0x4ec0` 对前八个 32 位字做掩码扫描，条件为 `(word & 0xffc003e0) == 0x39400100`，命中后跳到 `0x4fa0` 的校验逻辑。

`tools/check-target-anchors.py` 使用纯 Python 解析 ELF 与补丁字节。升级宿主时可用它核对静态锚点，设备行为仍需单独验证。本版保留既有旧运行时与原生补丁二进制。

## 4. 原生工具栏集成

### 4.1 配置注入与用户顺序

`NATIVE_TOOLBAR_BUTTON` 保持为 `btn_toolbar_voice_send`。此前占用「智能整理」槽位会导致原生功能消失，这是当前槽位选择的原因。

`RuntimeBootstrap.installTextEditPanelHooks()` 在配置默认值和持久化解析入口调用 `injectToolbarConfig`。1.5.11 使用 `fm.d$a.a()` 与 `b(String)`，1.5.13 使用对应的 `jm.e$a`。

| 模型 | 字段 | 含义 |
| --- | --- | --- |
| 配置类 | `a` | 工具栏按钮列表 |
| 配置类 | `b` | 对齐方式 |
| 按钮模型 | `a` | String 类型的按钮 key |
| 按钮模型 | `b` | int 类型的图标资源 ID |
| 按钮模型 | `c` | boolean 类型的显示状态 |
| 按钮模型 | `d` | Integer 类型的禁用图标资源 ID |

默认把文字编辑放在列表首位。用户拖拽后，`PREF_USER_ORDERED` 记录顺序已定制。用户移除后，`PREF_REMOVED` 阻止自动加回。从宫格添加时恢复显示并清除移除状态。

这些状态保存在 `doubao_text_edit_toolbar_state` 偏好文件中，使用 `button_key`、`removed` 和 `user_ordered` 等键。

### 4.2 图标、宫格与拖拽

按钮创建完成后，通过 `applyToolbarIcon(ImageView, String)` 替换原生 `ImageView` 的图标，保留原按钮的长按和拖拽包装。1.5.11 的入口为 `CandidateIdleView.t`，1.5.13 为 `v`。

图标由 `drawCursorIcon` 绘制，大小参考去除 5dp padding 后的可视区域，选中态仅图标变蓝。当前 Drawable 已是 `CursorIconDrawable` 时复用并刷新，避免每次移动光标都创建新图标而闪烁。绘制使用复用的 Paint 和 Path，缓存需要随尺寸和主题变化正确更新。

`OptionItemView.setIdKey`、`setLabel` 与 `setIcon` 分别进入 `onToolbarGridItem`、`onToolbarGridLabel` 和 `onToolbarGridIcon`，保证移除后从宫格加回仍显示「文字编辑」。

拖拽列表调用 `onToolbarReordered`，移除与显隐开关调用 `onToolbarButtonVisibilityChanged`。若顺序不保存、移除后自动回来或名称错误，优先核对这几处 Hook 及偏好状态。

## 5. 点击、退出与防误触

工具栏点击入口与 `dispatchTouchEvent` 共同处理第一次点击。

点击入口先检查 `consumeToolbarClickSuppression()`。面板已打开且点击其他按钮时，关闭面板并消费调用。普通模式下点击文字编辑槽位进入 `handleToolbarButtonClick`，其余路径保持宿主行为。

面板打开时，工具栏收到 `ACTION_DOWN` 会立即关闭面板并设置 `consumeToolbarTouch` 和 `suppressNextToolbarClick`。本次 `DOWN/MOVE/UP/CANCEL` 全部消费，随后产生的点击回调也会被抑制。下一次新触摸才执行目标按钮。

只保留其中一个入口会重新出现第一次点击误触其他功能的故障。核对时同时检查 1.5.11 的 `W/k` 与 1.5.13 的 `Z/l`。

面板也在进入工具栏定制模式、键盘隐藏、结束输入视图和切换输入框时关闭。对应入口包括 `setMode(int, boolean)`、`InputMethodService.onWindowHidden()` 与 `onFinishInputView(boolean)`。宿主重建候选栏或切换原生子面板时，相关生命周期负责关闭或重新定位。

## 6. 面板挂载与定位

`doOpen` 先查找 `keyboard_whole` 和 `InputViewRoot`，再按资源名查找 `keyboard_main_container_area` 与 `native_candidate_bar`。`ivrKeyboardView` 优先解析键盘 View 字段，必要时按 `KeyboardView` 类型查找。

面板加入主容器后，通过 `showSubView(inputRoot, content)` 调用原生 `L0` 或 `Q0`。关闭时 `restoreKeyboard()` 通过同一类原生入口恢复键盘。

`positionOverlay()` 让面板宽度跟随容器，顶部留出原生工具栏高度，面板高度等于容器高度减工具栏高度。小三角指示器按工具栏图标在窗口中的实际位置定位。指示器、方向盘和选择圆复用 Paint 与 Path，重复绘制和主题切换有原生位图测试覆盖。

面板遮住工具栏、底部露出键盘或只显示一半时，检查资源名解析、键盘 View、子面板切换入口和高度方法返回类型。面板直接加入 DecorView 会脱离该布局约束。

## 7. 布局与方向

### 7.1 竖屏

2.1.51 起使用 `PanelColumnLayout` 保持上方三行与底部一行等高、等间距。

| 区域 | 内容 |
| --- | --- |
| 左侧方向盘 | `PadDiscView` 实心圆盘、四个黑色圆角实心三角与中央 `SelectCircleView` |
| 右侧第一行 | 全选、白底删除图标 |
| 右侧第二行 | 复制、空格图标 |
| 右侧第三行 | 粘贴、回车图标 |
| 底部 | 圆盘下方的开头和结尾，以及与右侧网格对齐的剪切和剪贴板 |

方向盘使用 `ScaledSquareLayout`，设计尺寸为 170dp。可用高度不足时，整个 `padStage` 的子控件等比缩放。仅缩小外框会让箭头被裁掉或消失。

### 7.2 横屏

`buildLandscapePanelContent` 使用 `LandscapeRowLayout` 与 `addLandscapeRow` 组成三行六列。

| 行 | 从左到右 |
| --- | --- |
| 第一行 | 不可点空白、上、不可点空白、全选、复制、白底删除图标 |
| 第二行 | 左、选择、右、剪切、粘贴、回车文字 |
| 第三行 | 移到开头、下、移到末尾、跨两列的空格文字、剪贴板文字 |

2.1.53 调整了横屏回车和剪贴板的位置。空格与删除保留长按连发，删除也支持上滑清空。

### 7.3 方向判断的历史问题

`resolveOrientation` 优先通过 `WindowManager.getDefaultDisplay().getRealMetrics()` 查询实时显示宽高，再由 `contextForOrientation` 提供面板配置。

工具栏的 Context 可能由 `createConfigurationContext` 创建，保留旧的 `screenWidthDp/screenHeightDp`。宿主也可能仅手改 `Configuration.orientation`，或延迟服务的配置回调，因此只看工具栏 Context 或服务资源会短暂使用旧方向。

配置回退先比较 `screenWidthDp` 和 `screenHeightDp`，再看 `orientation`。键盘子面板在竖屏时也经常宽于高，容器宽高不适合判断屏幕方向。

面板打开期间，服务与 `InputViewRoot.onConfigurationChanged` 的 Hook 通知面板。方向变化时延迟 100 毫秒重建，并保留选择模式。方向未变则复用现有布局。

## 8. 编辑动作与长文本范围

### 8.1 面板编辑动作

编辑操作通过 `KeyboardJni.getService()` 获取当前 `InputConnection`。`readEditorState` 读取提取窗口与选区，空文本或不可用范围直接返回。

方向移动通过 `setSelection` 修改选区。早期使用 DPAD、HOME 或 END 键时，边界上未消费的键会冒泡到应用窗口，导致空输入框中方向盘操作选中了相机、图片等控件。当前光标移动保留接口范围操作。

`ExtractedText.selectionStart/selectionEnd` 按 Android 标准相对窗口解释。写回选区时加 `startOffset`，选择模式的锚点以绝对坐标保存。窗口移动后再转换回当前窗口范围。越界或无法读取的状态不通过边界夹取生成猜测位置。

| 动作 | 实现 |
| --- | --- |
| 左右 | 普通模式遇选区先折叠到对应边界，选择模式保留锚点，字符边界用 `TextUtils.getOffsetBefore/After` |
| 上下 | 按换行符划分逻辑行并尽量保持列位置，空文本与无可移动位置时返回 |
| 开头与结尾 | 移到当前逻辑行首尾，选择模式保留锚点 |
| 全选 | 原生 `performContextMenuAction(selectAll)` |
| 删除 | 有选区时 `commitText("", 1)`，否则发送删除键 |
| 上滑清空 | 先原生全选和删除，再执行既有周围文本清理 |
| 复制 | 读取选区写系统剪贴板，无选区时交给原生复制 |
| 剪切与粘贴 | 分别调用 `FunctionManager.Cut()` 与 `Paste()` |
| 空格 | `commitText(" ", 1)`，支持连发 |
| 回车 | 发送回车键，失败时回退提交换行字符 |
| 剪贴板 | `closeNow()` 后调用 `FunctionManager.Clipboard()` |

`bindAction` 在按下时立即执行，320 毫秒后开始每 55 毫秒重复，抬起或取消时停止。删除键按下后记录原始 Y，上滑达到 28dp 时停止连发并标记清空，抬手执行 `deleteAll()`。

### 8.2 通用全复制、选前、选后和段后

这些下滑动作位于 `FunctionManager`。2.1.59 修复了把长文本提取窗口当作全文的误判。

`absoluteSelection` 先按标准窗口相对坐标保存绝对两端及方向。对于超出窗口且减去偏移后有效的值，保留有限的非标准绝对坐标兼容。非标准编辑器若在两种解释重叠的区间返回绝对值，仍按标准解释。

2.1.63 起，全复制与全剪切优先请求原生全选和复制/剪切，不再要求应用回传完整文本。原生路径在批量编辑之外执行，复制后和失败时尽力恢复可读取的原选区；成功剪切保留应用处理后的光标。

2.1.64 的全复制通过剪贴板变化确认原生操作完成，再恢复原选区；无更新时补上一次复制快捷键及全文校验回退，避免把指令接收误认为完成。下一次键盘按下、输入生命周期重置或其他复制剪切动作会取消待处理任务；选区或文本已经改变时不再恢复旧位置。

原生操作不支持时，读取回退仍要求原范围可读、前后文为空、候选文尾位置与尾后空文本经过确认，并成功恢复原选区，才写入剪贴板。手动剪切还要求原生剪切明确失败且完整选区未变化，防止重复删除。无法确认全文时拒绝用局部提取窗口作为全部内容。

选前设置从 0 到原锚点的范围。选后与段后通过同一全文尾部确认流程，分别扩展到文尾或收拢到文尾。面板「开头 / 结尾」继续处理当前逻辑行边界。

微信与其他应用共用原生全复制/全剪切通道，普通复制和剪切保持原路径。全文读取细节见 [滑选维护说明 §4.4](SELECTION_GESTURE_MAINTENANCE.md#44-长文本全复制选前选后和段后修复于-2159)，原生兼容及失败恢复见该文 §4.7。

### 8.3 与键盘触摸的配合

普通多指触摸完整透传。输入框预编辑与选区导致第一指 `DOWN` 被扣留时，第二指到来会固定 `replayHostPinyinTouch(event, 0)` 入口，补发原始 `DOWN` 一次，并继续交付全部 pointer、move、up 和 cancel 事件。时间戳、pointer ID 与 action index 保持原值，模块消费原事件。

异常时通过同一入口尽力发送 `CANCEL`，停止后续回放并消费剩余事件，避免宿主收到不完整手势。普通单指扣留结束后的合成回放继续采用 120 毫秒方案。详见 [滑选维护说明 §3.4](SELECTION_GESTURE_MAINTENANCE.md#34-多指事件与扣留回放)。

## 9. 故障对照

可先清理并读取模块日志。

```powershell
adb logcat -c
adb logcat -s DoubaoGesture
```

| 现象 | 优先核对 |
| --- | --- |
| 完全没有图标 | 宿主是否走 1.5.10 回退、配置与按钮类锚点、`PREF_REMOVED`、图标创建 Hook |
| 有图标但点击无反应 | 双版本 `W/Z` 点击方法、`k/l` 模式字段、`doOpen` 的根容器 |
| 第一次点击直接进入其他功能 | `dispatchTouchEvent` 与点击入口是否都安装，触摸消费与点击抑制标记是否成对处理 |
| 面板遮住工具栏或底部露出键盘 | 资源名解析、子面板方法、高度方法返回类型和 `positionOverlay` |
| 打开了错误剪贴板 | `toggleClipboardPanel` 是否先关闭面板再调用 `FunctionManager.Clipboard` |
| 智能整理消失 | 槽位是否仍为 `btn_toolbar_voice_send` |
| 拖拽不保存或移除后自动回来 | 重排和显隐监听、`PREF_USER_ORDERED`、`PREF_REMOVED` |
| 宫格名称与图标不一致 | `OptionItemView` 的 key、label、icon 三个入口 |
| 箭头消失或横屏错位 | 整体等比缩放、实时方向与横屏三行六列布局 |
| 上滑清空无效 | 两种布局是否传入 `deleteAll`，28dp 标记与抬手处理是否仍在 |
| 移动光标时图标闪烁 | 现有 `CursorIconDrawable`、Paint、Path 与绘制缓存是否复用 |
| 空输入框操作选中应用控件 | 方向移动是否仍用 `setSelection`，空文本是否提前返回 |
| 长文本全复制或段后只到局部窗口 | 全文候选尾部验证、`startOffset` 转换与原选区恢复 |
| 扣留触摸后多指卡键 | 完整流回放、原始 DOWN 次数、同入口异常取消和余流消费 |

日志关键词包括 `text edit config hook skipped`、`text edit inject config`、`text edit icon hook skipped`、`text edit toolbar click`、`text edit show sub view`、`text edit toolbar reorder` 与 `text edit grid hook skipped`。

## 10. 宿主升级后的适配

1. 确认模块启用和作用域，强停重启宿主，保留版本号与完整模块日志。
2. 使用 jadx 对照新版 Java 结构，用 apktool 查看资源名与 ID。重点查找 `CandidateIdleView`、`btn_toolbar_voice_send`、`OptionItemView`、`InputViewRoot` 与 `keyboard_main_container_area`。
3. 按 §3 表格逐项核对类、签名、字段类型与资源名。动态解析入口集中在 `HostAnchors`，面板只使用解析结果。
4. 如子面板方法变化，检查 `showSubView` 和 `restoreKeyboard`。如模型或宫格结构变化，同步相应配置和图标回调。
5. 修改相关测试，核对动作索引 21、`DISPLAY_NAMES`、双版本候选和资源映射。行为测试同时覆盖窗口偏移与反向选区。
6. 执行构建、签名验证和设备回归，再记录实际结果。

## 11. 构建、版本同步与备份

### 11.1 构建

在项目根目录执行以下命令。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\sign-release.ps1
```

脚本从 `app/build.gradle` 读取版本。中文工作区每次复制到新的 `D:\DSH-gongzuo\DoubaoGestureLSP-<GUID>` ASCII 镜像，使用 `robocopy /E` 并排除缓存、`.git`、`dist` 与私钥目录。构建不复用固定镜像中的旧产物。

随后运行单元测试、`lintRelease` 与 Release 构建，把 APK 复制回原项目 `dist/`，使用原工作区私钥签名，再校验证书和 zipalign。脚本末尾输出 `Get-FileHash` 结果，不自动写出 `SHA256SUMS` 文本。单独保存发行校验文件时，以最终签名 APK 的哈希为准。

### 11.2 版本同步

版本升级同步 `app/build.gradle` 的 `versionName` 与 `versionCode`、`UpdateChecker.CURRENT_VERSION`、README 标题、更新日志和维护文档。当前为 `2.1.66 / 20076`。`sign-release.ps1` 自动读取 Gradle，无需另设手写版本号。

### 11.3 本地备份

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\local-backup.ps1
```

脚本在 `../backups/<版本>/` 生成精简源码快照、签名 APK、`SHA256SUMS-<版本>.txt` 和备份说明。源码快照排除 `keystore/`、`app/libs/host/` 与缓存。

共享私钥与宿主编译桩在 `../backups/_shared/` 保存。还原历史源码后复制回对应目录即可恢复构建环境，依赖缓存齐全时可离线构建。共享资产有变化时使用 `-SyncShared` 更新。

## 12. 当前本地产物与验证状态

| 项目 | 记录 |
| --- | --- |
| 版本 | `2.1.59 / 20069` |
| 签名 APK | `dist/DoubaoGestureLSP-2.1.59.apk` |
| 测试通过数量 | `144` |
| Release Lint | 0 错误，46 条警告 |
| APK 字节数 | `336726` |
| APK SHA-256 | `29e09b76535eefcdd3dea1f8817b5e14c749ab1057b0fcb1cf79201f2278894d` |
| 发布记录 | [GitHub v2.1.59](https://github.com/screaminrain/doubao-gesture-lsp/releases/tag/v2.1.59) |
| 设备实测 | 未进行 |

正式发布时核对源码提交、标签、APK 与校验文件一致，再创建 Release 并上传附件。正式发布后可从[项目发布页](https://github.com/screaminrain/doubao-gesture-lsp/releases)查询。

本地关键资产包括签名私钥与密码配置 `keystore/`，以及从宿主提取的四个 `app/libs/host/classes*.jar` 编译桩。它们不随公开源码分发，含私钥的共享备份也保持本地保存。

## 13. 待做的设备回归

本版尚未进行设备实测。构建与单元测试通过后，还需验证以下行为。

1. 工具栏默认显示文字编辑，并与智能整理同时存在。
2. 打开面板后工具栏完整可见，关闭后恢复原键盘。
3. 拖拽换位、移除、宫格加回及重启后的顺序和显隐状态。
4. 第一次点击其他工具栏图标只退出，第二次执行原生功能。
5. 竖屏圆盘与横屏三行六列布局，方向切换后选择模式保持。
6. 空输入框、字符边界和多行文本的移动、选择、全选与逻辑行首尾。
7. 删除连发、上滑清空、空格连发、回车、复制、剪切、粘贴及原生剪贴板。
8. 长文本窗口中的全复制、选前、选后和段后，以及复制后的反向选区恢复。
9. 深浅主题、图标尺寸变化和连续光标移动时的绘制缓存与闪烁。
10. 切换输入框、隐藏键盘、定制工具栏和预编辑状态下的多指触摸结束。
