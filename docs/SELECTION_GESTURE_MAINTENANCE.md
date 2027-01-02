# 豆包下滑手势「滑移 / 滑选」功能维护说明

> 当前实现基线为 `2.1.66`（`versionCode 20076`）。
>
> 项目位于 `C:\Users\Administrator\Desktop\豆包下滑LSP源码\DoubaoGestureLSP`。
>
> 2.1.63 的全剪切已获用户实测确认，2.1.64 的全复制修复仍待用户验证。2.1.66 的应用图标按需加载、Root 多用户路径和启动队列优化见 [2.1.66 更新记录](CHANGELOG-2.1.66.md)；§7.5 保留 2.1.64 的构建记录。
>
> 本文保留 2.1.55 / 2.1.56 的故障分析，并说明当前手势、多指回放、长文本选区与构建维护方式。

## 1. 功能目标与边界

- 下滑动作设为「滑移」时，按住该键横向拖动会移动光标。设为「滑选」时，会通过 `Shift + 方向键` 扩展选区。
- 滑选结束后，上滑数字和符号、下滑复制和剪切都应继续工作。向左或向上形成的反向选区也属于有效选区。
- 普通文字选区应保留宿主实时按键气泡与上滑动画。仅当选区与输入框内拼音预编辑同时存在时，才扣留触摸 `DOWN`，保护预编辑和选区。
- 当前 Java `swipe.dex` 覆盖豆包输入法 1.5.11（`versionCode >= 100511012`）与 1.5.13。1.5.10 继续加载 `app/src/main/resources/swipe_1_5_10.dex`，本文源码修复不进入该预编译回退文件。
- 普通多指触摸完整透传。已被模块消费的手势遇到第二指后结束模块动作，并消费剩余事件。扣留状态遇到第二指时，按 §3.4 回放完整原始事件流。

## 2. 运行时架构与关键文件

### 2.1 类加载

`app/src/main/java/swipe/` 通过 `compileSwipeJava` → `jarSwipeClasses` → `dexSwipeClasses` 生成独立 `swipe.dex`。运行时由子 `DexClassLoader` 加载，父加载器为 `DualClassLoader`。生成文件属于构建产物。

`swipe/NativeManager.java` 保留在模块侧，作为连接 `Bridge` 的 shim。模块侧跨加载器反射调用的方法需要公开可见，同一源码集内使用的包私有工具方法按原访问范围维护。

### 2.2 关键文件

| 文件 | 作用 |
| --- | --- |
| `swipe/FunctionManager.java` | `ACTION_MAP`、`DISPLAY_NAMES` 与动作分发，以及复制、剪切、选前、选后和段后 |
| `swipe/MoveSelectOverlay.java` | 透明拖动层、方向键发送、`Shift` 状态释放与拖动结束 |
| `swipe/MoveStepper.java` | 按位移余量和时间间隔步进，处理反向移动与积压上限 |
| `swipe/SwipeManager.java` | `executeConfirmedSwipe` 动作分发、配置快照、壁纸色板失效通知 |
| `swipe/ThemeManager.java` | 下滑标签样式与颜色缓存 |
| `runtime/RuntimeBootstrap.java` | 键盘绘制与触摸 Hook、方向判定、上滑提交、单指和多指回放 |
| `runtime/KeyboardConfig.java` | 每次配置变化生成快照，缓存各键动作、符号与样式 |
| `runtime/PaletteColors.java` | 解析静态颜色与 Monet 系统色，按壁纸通知和昼夜模式刷新 |
| `runtime/Bridge.java` | `InputConnection` 接口调用、选区和预编辑检测、宿主状态缓存 |
| `runtime/KeyMap.java` | 键盘类型、键位边界与键码映射 |
| `runtime/HostAnchors.java` | 1.5.11 / 1.5.13 的类、方法、字段与资源锚点 |
| `runtime/PerformanceDiagnostics.java` | 手动耗时与帧间隔采样，60 秒后自动停止 |
| `tools/sign-release.ps1` | 独立 ASCII 镜像、单测、Release Lint、Release、对齐、签名与校验 |

表中 `swipe/` 位于 `app/src/main/java/` 下，`runtime/` 位于 `app/src/main/java/work/doubao/gesture/` 下。

## 3. 调用链、键码与触摸处理

### 3.1 动作调用链

`KeyboardView.onTouchEvent` 的 Hook 进入 `RuntimeBootstrap.onKeyboardTouch`。`ACTION_DOWN` 记录当前键、配置快照和起点，首次移动时解析像素阈值。

识别下滑后，`ACTION_UP` 调用 `SwipeManager.executeConfirmedSwipe`。滑移和滑选分别使用动作索引 7 和 8，拖动期间交给 `MoveSelectOverlay` 与 `MoveStepper`。

识别上滑符号后，抬手时提交符号。有文字选区时通过 `Bridge.commitText(symbol)` 直接替换选区；无选区的英文键盘通过 `Bridge.commitSymbol(symbol)` 使用宿主符号流程，一起提交英文候选和符号。其他情况沿用先 `stopInputAndCommitPinyin()`、再 `commitText` 的流程。

2.1.62 起，`KeyboardConfig.Key.symbol(kbdType)` 与 `display(kbdType)` 在英文键盘（类型 2）返回缓存的英文标点变体。中文模式返回原配置，不覆盖偏好。键帽绘制和上滑识别必须使用同一套选择规则。

宿主已收到普通 `DOWN` 而模块接管手势时，使用对应的 `ACTION_CANCEL` 结束宿主触摸。原始 `DOWN` 仍在扣留时，直接消费后续事件。拖动层结束时发送 `Shift` 的 `ACTION_UP`，避免残留选择状态。

### 3.2 键码与配置

| 按键 | keyCode | 说明 |
| --- | --- | --- |
| 26 键字母 | ASCII 65–90 | `A` 至 `Z`，常见键位为 `C=67`、`V=86`、`X=88` |
| 9 键 `@#` | 49 | 1 号键 |
| 9 键 `ABC` | 50 | 2 号键，上滑 `2` 读取 `swipe_symbol_50` |
| 9 键 `DEF` | 51 | 3 号键，上滑 `3` 读取 `swipe_symbol_51` |
| 9 键 `GHI` 至 `WXYZ` | 52–57 | 4 至 9 号键 |
| 独立数字键 | ASCII 48–57 | 先确认当前键盘类型和实际触摸键码 |

| 配置键 | 含义与默认值 |
| --- | --- |
| `<code>`、`swipe_custom_command_<code>` | 下滑动作或自定义指令 |
| `swipe_symbol_<code>` | 上滑实际提交的字符串 |
| `swipe_symbol_display_<code>` | 上滑符号显示文本 |
| `swipe_down_threshold` | 上下滑共用触发阈值，默认 30dp |
| `move_threshold_lr` | 横向直接拖动阈值，默认 15dp |
| `move_threshold_ud` | 拖动层纵向步进阈值，默认 25dp |
| `move_speed` | `fine`、`normal`、`fast` 或 `adaptive`，未设置使用 `fine` |

四档速度的间隔依次为 60、40、25 和 25–60 毫秒。`fine` 每次最多一步，其他档每次最多两步，余量有积压上限。新备份包含速度，旧备份缺少该项时保留本机值。

新版浮层通过 `LastMoveReset` 和 `dragTo` 接收绝对坐标与像素阈值，统一处理位移和节流。1.5.10 继续使用离散方向入口。

### 3.3 单指方向规则

`ACTION_MOVE` 先处理已消费手势和拖动层，再检查当前键、键盘类型与配置。

直接滑移或滑选要求 `shouldStartMoveDrag` 同时满足以下条件。

- 本次触摸尚未设置 `upwardLocked`。
- `dy >= 0`，手指没有向上移动。
- `absDx >= absDy`，横向位移占优。
- `absDx >= moveThresholdLrPx`。

其后按共用阈值识别下滑和上滑符号。尚未触发动作但向上超过 `touchSlop` 时，设置 `upwardLocked`，后续横向偏移不会转成直接滑选。`TouchState.reset()` 释放本次状态。

### 3.4 多指事件与扣留回放

普通多指触摸从第二指按下到最后一次抬手或取消都透传宿主。模块已经消费的滑动遇到第二指时，结束拖动层，停止本次动作并消费余流。

若第一指的 `DOWN` 因选区和输入框预编辑而被扣留，第二指按下后进入完整多指回放。

1. 固定本次使用的 `KeyboardView.replayHostPinyinTouch(MotionEvent, int)` 入口，第二参数传 0。
2. 经该入口补发保存的原始 `DOWN`，且只补发一次。
3. 继续经同一入口交付全部原始 `POINTER_DOWN`、`MOVE`、`POINTER_UP`、`UP` 或 `CANCEL`，保留 pointer ID、action index、时间戳和事件来源。
4. 模块消费原事件，避免原方法再次处理同一事件，也避免原方法的延迟单击队列丢弃多指流。
5. 入口抛异常时，以当前事件生成 `ACTION_CANCEL` 并通过同一入口尽力取消。随后停止回放并消费余流。取消本身失败也继续消费，直到终止事件重置状态。

该多指路径不使用 120 毫秒插值，也不在半途中切回原始 `onTouchEvent`。宿主回放入口缺失时消费扣留触摸的余流，避免交付不完整手势。模块创建并持有的事件副本在结束时回收，宿主传入的原始事件由原持有方管理。

单指扣留后未触发模块动作的点按和滑动仍使用 §4.3 的合成回放。

## 4. 历史故障与当前修复约束

### 4.1 滑选后复制与剪切失效，修复于 2.1.55

向左或向上滑选会形成 `selectionStart > selectionEnd` 的反向选区。旧代码用正向差值直接判断有效性，导致复制和剪切把它视为无选区。

修复引入 `normalizedSelectionRange`、`selectedTextFromExtracted` 与 `readSelectedText`。读取选中文字优先通过 `InputConnection.getSelectedText(0)`，必要时从提取窗口读取。截取字符串时先取两端最小值和最大值。

当前 `deleteSelection` 先确认待删除文字与当前选中文字一致，再通过 `commitText("", 1)` 替换选区。提交失败时停止，避免用周围删除操作误删相邻文字。

`isTranslateBoxVisible()` 保留既有语义，其实际结果为 `!HostAnchors.ivrTranslateVisible(inputViewRoot)`。普通编辑框返回真，翻译框返回假。维护调用方时需要同时核对这个历史命名。

`SwipeManager.executeConfirmedSwipe` 对 `isCopyAction` 识别的 `copy` 与 `copyall` 跳过停止拼音，避免复制前破坏选区上下文。剪切和粘贴继续遵循各自动作路径。

### 4.2 滑选后上滑符号无法提交，修复于 2.1.55

旧 `Bridge.commitText(String)` 对 `ic.getClass()` 反射调用 `commitText`。设备上的实现可能是包私有 `android.inputmethodservice.RemoteInputConnection`，跨包调用会抛出 `IllegalAccessException`。异常被捕获后表现为上滑无输出。

当前通过 `InputConnection` 接口直接调用 `commitText(text, 1)`。`resolveInputConnection` 优先使用宿主公开包装类，必要时通过 `InputMethodService` 的公开入口获取连接。

`BridgeCommitTextTest` 和包私有辅助类 `HiddenInputConnection` 覆盖该访问限制。保持辅助类的访问范围，才能继续复现原故障。

### 4.3 九键上滑被滑选抢占与动画消失，最终修复于 2.1.56

旧直接拖动分支仅判断位移大小，先于上下滑识别生效。九键 2 号滑移键或 3 号滑选键刚开始上滑就进入拖动层，宿主触摸被取消，后续数字上滑失效。

另一条旧路径只要发现文字选区就扣留 `DOWN`。宿主在移动过程中收不到实时触摸，因此无法显示按键气泡和上滑动画。

当前直接拖动遵循 §3.3。当前扣留入口为 `shouldHoldForSelection(state)`，内部通过 `shouldQuerySelection(preedit, Bridge::hasTextSelection)` 先检查输入框预编辑，再按需查询选区，仅在两者同时存在时扣留。`Bridge.hasComposingPreeditInEditor()` 同时检查 `getInternalEditorIC() != null` 与 `KeyboardJni.hasPreedit()`，异常时返回假。

单指扣留后需要归还宿主的触摸使用合成回放。

- 点按生成 `DOWN + UP`，滑动生成 `DOWN + 5 个插值 MOVE + UP`。
- 使用新的时间戳，总时长保持 `HELD_REPLAY_DURATION_MS = 120ms`。宿主 `w7/a` 或 `v7/a` 的延迟单击路径以约 240 毫秒为边界，这是保留该时长的历史原因。
- 优先调用 `replayHostPinyinTouch(event, 0)`，单指入口不可用时可走 `XposedBridge.invokeOriginalMethod` 回退。
- 创建的合成事件使用后回收。

多指采用 §3.4 的原始完整事件流，保持原事件时间戳。

### 4.4 长文本全复制、选前、选后和段后，修复于 2.1.59

编辑器返回的 `ExtractedText.text` 可能只是长文本窗口。把窗口长度当全文长度会导致全复制只复制局部，选后和段后停在窗口末尾，恢复选区时也可能移动到错误位置。

Android 标准规定 `selectionStart` 与 `selectionEnd` 相对提取窗口，绝对坐标需要加 `startOffset`。当前窗口内位置优先按该标准解释。对超出窗口范围且能减去偏移后落回窗口的值，保留既有非标准绝对坐标兼容。非标准编辑器若把绝对坐标放在两种解释重叠的区间，无法仅凭这些字段区分，仍按标准相对坐标处理。

`absoluteSelection` 保存原始两端及方向，使用严格窗口范围校验，不把越界值夹到窗口边缘。无法读取有效原范围时，相关动作在修改选区前返回。

全复制的 `readAllText` 按以下顺序确认全文。

1. 保存原始绝对选区并开始批量编辑，然后请求原生全选。
2. 用前后各一个字符的读取确认全选外没有可见文字，空指针或不可读取结果视为无法确认。
3. 优先读取 `getSelectedText(0)`。其不可用时，仅把从文首开始且选区覆盖整个提取窗口的内容作为候选。
4. 暂时收拢到候选长度对应的位置，重新读取绝对光标，确认两端都到达该长度，并确认 `getTextAfterCursor(1, 0)` 为空。
5. 在结束路径恢复原选区及方向，并结束已开启的批量编辑。恢复或批量结束失败时不向剪贴板写入候选。

候选尾部验证可以识别提取窗口前缀和被截断的选中文字。`copyAllToClipboard` 只在读取和还原成功、内容非空时更新剪贴板。失败路径保留原剪贴板，选区若曾改变则尽力还原。

`selectBefore` 使用原锚点的绝对位置设置从 0 到锚点的选区。`selectAfter` 与 `moveToTextEnd` 使用相同的全文尾部确认流程，分别选到文尾或收拢到文尾。最终范围被编辑器拒绝时尽力恢复原选区。

2.1.63 起，全复制与全剪切优先使用 §4.7 的原生操作通道；本节的全文读取与文尾验证仍用于兼容回退、选后和段后。普通 `Copy`、`Cut` 的操作路径不变。

### 4.5 绘制缓存与系统色

配置变化时由 `Bridge` 更换 `KeyboardConfig` 快照，各键样式按需解析并复用。普通点按复用键盘类型和键位，不在每次按下时重新枚举宿主状态。

系统 Monet 色支持 `accent1/2/3`、`neutral1/2` 五组和 13 个色阶，色阶索引 3 对应 100。上滑符号通过 `Key.color(dark)` 取色，全局颜色在配置快照内共享。壁纸通知调用 `PaletteColors.invalidate()` 与 `ThemeManager.invalidateSwipeLabels()`，昼夜切换也刷新相应颜色缓存。稳定绘制期间不重复读取偏好、解析颜色或查询系统色资源。

### 4.6 英文候选被上滑符号覆盖、标点不随语言切换，修复于 2.1.62

宿主 `stopInputAndCommitPinyin()` 在英文模式下直接返回，因此不能用它结束英文候选。随后直接 `commitText` 会覆盖预编辑。无选区的英文上滑改用 `KeyboardJni.commitSymbol(String, boolean)`，让宿主处理候选与符号，第二参数为 `false`，不加入最近符号历史。有选区时禁止走该流程，以免刷新预编辑后丢失选区。

`SwipeSymbols` 仅转换标点，`KeyboardConfig.Key` 按配置快照缓存英文提交值与显示值。检查标点切换时应同时覆盖 `replaceSwipeSymbol` 与上滑 `ACTION_MOVE` 对符号的读取，并确认切回中文仍使用原配置。

详见 [2.1.62 更新记录](CHANGELOG-2.1.62.md)。

### 4.7 部分应用全剪切只全选、全复制无效，修复于 2.1.63

`performAllTextClipboardAction` 保存可读取的原始绝对选区，然后在批量编辑之外按顺序发出原生全选与复制/剪切。全文读取接口不可用不再阻止原生操作；可用的原选区在复制后或失败时尽力恢复，保留方向。成功剪切使用应用自身收拢后的光标。

原生全选返回假时，仅当前后文字均可读且为空、并能读取非空完整选区时继续。全选抛异常或无法确认已全选时停止。原生复制不支持时回退到既有 `copyAllToClipboard`；原生剪切只有明确返回假且操作前后的完整选区相同，才允许经 `readAllText` 校验全文并重新全选、复制和替换。抛异常或内容已经变化时不重复剪切。

不向消息队列安排延迟删除，避免离开输入框后仍执行旧操作；原生路径不使用 `beginBatchEdit`，避免编辑器将全选更新延迟到批量结束。提取窗口和截断文本仍不能用于未经确认的手动删除。

本修复属于 1.5.11+ 的 Java 运行时，1.5.10 兼容 dex 未修改。真机重点验证问题应用的短文本、多行长文本与正反选区，并回归微信等原来正常的输入框。

### 4.8 全复制完成确认与异步恢复，补充于 2.1.64

用户实测 2.1.63 的全剪切已恢复，全复制仍无效。旧原生复制路径把接口返回真视为完成，随即恢复选区；对于仅确认接收或异步执行的编辑器，可能没有剪贴板写入，或稍后只复制到已恢复的局部选区。新增回归测试可分别复现这两个缺口。

`PendingCopyAll` 在发出复制指令前记录剪贴板快照并注册变化监听。检测到剪贴板更新后再恢复尚未变化的原选区。无更新时先等待 80 毫秒，补发一次 Ctrl+C，再等 160 毫秒；仍无结果且当前选区与快照一致时，经既有全文和文尾校验后手动写入。明确拒绝原生复制时允许提前尝试快捷键及校验读取。以上等待通过主线程任务完成，不阻塞线程。

输入生命周期通过 `clearPasteUndo` 一并清理待处理复制；`RuntimeBootstrap` 在下一次键盘 `ACTION_DOWN` 经缓存方法调用取消入口。普通复制/剪切和新的全文动作也取消前一任务。选区或可读文本已改变时停止回退，不强行恢复旧光标。结束和取消均移除监听及排队任务。模块无法撤销应用内部已经排队的原生复制，但不会再向其发送旧的快捷键、全文读取或选区恢复。

全剪切继续使用 §4.7 的原生剪切和校验回退，不进入异步复制任务。

## 5. 宿主锚点与排查

| 锚点或状态 | 用途 | 主要排查位置 |
| --- | --- | --- |
| `KeyboardView.onTouchEvent` | 普通手势入口 | `RuntimeBootstrap.installTouchHook` |
| `KeyboardView.replayHostPinyinTouch(MotionEvent, int)` | 扣留触摸回放 | 单指合成回放、多指完整流与异常取消 |
| `ImeService.M()` 与公开连接包装类 | 上屏与编辑操作 | `Bridge.resolveInputConnection` |
| `ImeService.P`、`getInternalEditorIC()`、`KeyboardJni.hasPreedit()` | 输入框预编辑检测 | `Bridge.hasComposingPreeditInEditor` |
| `ExtractedText` 与 `InputConnection` | 反向选区、长文本窗口和全文确认 | `FunctionManager` 的读取与范围方法 |
| `performAllTextClipboardAction`、`PendingCopyAll` | 原生全复制/全剪切、复制完成确认与校验回退 | `CopyAll`、`CutAll` 分支 |
| `KV.drawText` Hook 标签 | 下滑标签和上滑符号绘制 | `HookPolicy` 与绘制 Hook |

上滑数字变成滑选时先检查直接拖动方向条件和 `upwardLocked`。有选区时气泡消失，检查扣留条件是否仍同时要求输入框预编辑。完全不上屏时检查是否又对连接实现类反射调用 `commitText`。

多指卡键时检查原始 `DOWN` 是否只补发一次、后续事件是否经过同一回放入口，以及异常后是否尝试取消并消费余流。长文本复制不完整时检查候选尾部确认与原始绝对选区恢复。

## 6. 自动化测试

已记录的本地构建通过 179 项测试，失败、错误和跳过均为 0。测试数量与 §7.5 产物对应，后续重新构建时同步更新。

| 测试类 | 覆盖重点 |
| --- | --- |
| `SelectionCopyCutTest` | 正反选区、窗口偏移、截断候选、全文确认、原生全复制/全剪切、不可读接口、批量延迟、复制异步完成、无效真返回、快捷键回退、取消与失败恢复，共 56 项 |
| `BridgeCommitTextTest` | 包私有连接实现、接口提交与连接回退 |
| `SwipeSymbolTest` | 英文候选与符号一起提交、输入框预编辑、中文回退、正反选区、取消与点按、标点转换、键帽显示和切回中文 |
| `HeldGestureReplayTest` | 方向限制、上滑锁定、扣留条件、单指回放事件和 120 毫秒时长 |
| `KeyboardHotPathTest` | 普通点按与多指透传、扣留多指完整回放、缺失入口、异常取消和剩余事件消费 |
| `HostAnchorsCompatibilityTest` | Android 8 版本号读取、Android 9 长版本号与缺失宿主回退 |
| `KeyMapTest` | 键位归属、键盘类型与横竖屏相关映射 |
| `MoveStepperTest` | 步进间隔、反向余量与积压上限 |
| `PaletteColorsTest`、`ThemeManagerTest`、`ExtraOptionsTest` | 系统色解析、缓存、样式和配置 UI |
| `TextEditPanelTest` 与布局测试 | 原生工具栏入口、动作表和面板编辑行为 |

文字编辑动作当前为 `case 21`，动作总数由 `ACTION_MAP.length` 取得，显示名称数组为 `DISPLAY_NAMES`。相关源码断言需要与实际动作索引和宿主锚点一起维护。

## 7. 构建、签名与本地备份

### 7.1 本机工具链

| 工具 | 路径 |
| --- | --- |
| JDK 21 | `D:\tools\jdk\jdk-21.0.13.1+2` |
| Gradle 9.3 | `D:\tools\gradle\gradle-9.3.0\bin\gradle.bat` |
| Android build-tools | `$env:LOCALAPPDATA\Android\Sdk\build-tools\37.0.0` |

### 7.2 构建脚本

在项目根目录运行以下命令。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\sign-release.ps1
```

脚本从 `app/build.gradle` 读取 `versionName`。工作区含中文时，每次创建 `D:\DSH-gongzuo\DoubaoGestureLSP-<GUID>` 独立 ASCII 镜像，以 `robocopy /E` 复制源码，排除 `.git`、构建缓存、`dist`、`keystore` 等目录。

随后执行 `testDebugUnitTest`、`lintRelease` 与 `assembleRelease`，将未签名包复制回项目 `dist/`，完成 zipalign、正式签名、证书检查和对齐校验，并输出签名包 SHA-256。脚本末尾仅输出哈希结果，不自动生成校验文本，发行校验文件另行保存。签名读取原工作区的私钥，构建镜像不复制私钥。新的 GUID 镜像避免沿用旧测试和构建产物。

### 7.3 版本同步

升级版本时同步 `app/build.gradle` 的 `versionCode` 和 `versionName`、`UpdateChecker.CURRENT_VERSION`、README 标题、更新日志及维护文档。当前为 `20076` 与 `2.1.66`。`sign-release.ps1` 自动读取 Gradle 版本，无需手写脚本中的版本值。

### 7.4 本地备份

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\local-backup.ps1
```

脚本在 `../backups/<version>/` 生成签名 APK、精简源码 zip、`SHA256SUMS-<version>.txt` 与备份说明。源码 zip 排除私钥和宿主编译桩，共享资产保存在 `../backups/_shared/`。签名私钥与含私钥的备份保持本地保存。

### 7.5 当前发布产物记录

| 项目 | 记录 |
| --- | --- |
| 版本 | `2.1.64 / 20074`（上一版构建记录） |
| 签名 APK | `dist/DoubaoGestureLSP-2.1.64.apk` |
| 测试通过数量 | `179` |
| Release Lint | 0 错误，44 条警告 |
| APK 字节数 | `344918` |
| APK SHA-256 | `5d32d8bbea6a8d0fcbc02d3c95e369c6b100559e682b360d25fb0cceb0fea7fa` |
| 构建记录 | [2.1.64 本地构建](CHANGELOG-2.1.64.md) |
| 设备实测 | 2.1.63 全剪切已由用户确认；2.1.64 全复制待验证 |

历史记录中的签名证书 SHA-256 为 `53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`。最终签名验证时核对证书一致性，覆盖安装依赖相同签名。

## 8. 发布与更新检查

项目仓库为 [screaminrain/doubao-gesture-lsp](https://github.com/screaminrain/doubao-gesture-lsp)。当前 2.1.59 的源码与签名安装包由 [GitHub 发布记录](https://github.com/screaminrain/doubao-gesture-lsp/releases/tag/v2.1.59) 关联。

后续实际发布时，核对源码提交、标签与签名 APK 对应，再创建 Release 并上传 APK 和校验文件。已经发布的标签保持原指向。应用内更新检查读取 [GitHub 最新发布接口](https://api.github.com/repos/screaminrain/doubao-gesture-lsp/releases/latest)，发布后核对返回版本与 APK 附件。

## 9. 待做的设备回归

本版没有完成以下设备实测，单元测试也无法代替宿主渲染、IME 窗口和真实触摸验证。

1. 安装后确认 LSPosed 模块和作用域，强停豆包输入法再打开键盘。
2. 九键 3 号设为滑选并配置上滑 `3`，四个方向选字后上滑仍应提交数字，普通选区保留气泡与动画。
3. 九键 2 号设为滑移并配置上滑 `2`，滑移后上滑不被拖动层抢占。
4. 对正向和反向选区分别执行复制、剪切、上滑替换，检查选中文字和相邻文字。
5. 在长文本中滚动提取窗口，测试全复制、选前、选后和段后，并检查复制后原选区方向。
6. 分别使用候选栏预编辑与输入框预编辑，检查单指扣留回放和结束后的 Shift 释放。
7. 测试普通双指透传，以及扣留第一指后插入第二指的按下、移动、交错抬手和取消，确认没有卡键或额外动作。
8. 回归 26 键常用键位、横竖屏切换、微信原生复制分支和原生剪贴板。
9. 更换壁纸并切换深浅主题，检查下滑标签和上滑符号的 Monet 颜色。
