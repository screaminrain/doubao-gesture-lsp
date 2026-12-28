# 豆包下滑手势「滑移 / 滑选」功能维护说明

> 适用基线：`2.1.56`（`versionCode 20066`）
>
> 项目目录：`C:\Users\Administrator\Desktop\豆包下滑LSP源码\DoubaoGestureLSP`
>
> 外层目录同步副本：`../滑选功能维护说明.md`（与项目文件夹根目录的《滑选功能维护说明.md》同步维护）。
> 本文记录滑移（`movecursor`）与滑选（`moveselect`）的实现结构、2.1.55 / 2.1.56 三轮手势 bug 的根因与修复约束、宿主兼容锚点，以及豆包输入法升级后的排查、构建、发布和真机回归流程。

## 1. 功能目标与边界

- 下滑手势配置为「滑移」时，手指按住该键横向拖动发送左右方向键移动光标；配置为「滑选」时，按住拖动发送 `Shift + 方向键` 扩展文字选区。
- 滑选结束后（松开进入悬浮选字层的触摸或结束滑选模式），后续普通滑动手势必须恢复可用：
  - 滑选选中文字后，**上滑数字键/符号键**必须正常上屏（例如 9 键 3 号滑选键上滑出 `3`，2 号滑移键上滑出 `2`），且上滑轨迹不能被误判为滑选/滑移。
  - 滑选选中文字后，**下滑复制 / 剪切 / 粘贴等动作**必须正常执行；向左、向上选出的反向选区同样可复制、可剪切。
  - 有普通文字选区时，上滑**按键气泡与原生上滑动画不能消失**。
- 支持豆包输入法 `1.5.11`（`versionCode >= 100511012`）与 `1.5.13` 的 Java `swipe.dex` 运行时。
- **明确边界**：`app/src/main/resources/swipe_1_5_10.dex` 是供 1.5.10 旧版使用的预编译回退二进制，**不要修改或重打包它**；本文涉及的源码修复只作用于 `swipe.dex`（1.5.11 / 1.5.13）。
- 特殊兼容状态：当拼音设置中预编辑文字「显示在输入框」（编辑器内存在 composing preedit）且同时存在文字选区时，为避免宿主输入法在 `DOWN` 阶段打断拼音，模块会临时扣留 `DOWN` 并在抬手时回放合成事件。这是唯一保留的回放路径，普通文字选区不走该路径。

## 2. 运行时架构与关键文件

### 2.1 类加载与 `swipe.dex` 约束

- `app/src/main/java/swipe/` 下的源码由 Gradle 任务 `compileSwipeJava` → `jarSwipeClasses` → `dexSwipeClasses` 编译为 `swipe.dex`（构建产物，不提交 git）。
- 运行时由子 `DexClassLoader` 加载 `swipe.dex`，父加载器为 `DualClassLoader`。
- 跨 `DexClassLoader` 被模块侧反射调用的类和方法**必须声明为 `public`**（包括仅供单测或模块侧调用的静态工具方法，如 `FunctionManager.normalizedSelectionRange`、`RuntimeBootstrap.shouldStartMoveDrag` 等包私有方法只能被同包/同源码集直接调用，跨 dex 调用须确认可见性）。
- `swipe/NativeManager.java` 是模块侧 shim，修改 native 桥接签名时需两侧同步。
- `app/src/main/resources/swipe_1_5_10.dex` 不参与上述编译，严禁用新版类覆盖它。

### 2.2 关键文件表

| 文件 | 作用 |
| --- | --- |
| `app/src/main/java/swipe/FunctionManager.java` | 动作表 `ACTION_MAP`（index 7 = `movecursor` 滑移，index 8 = `moveselect` 滑选）、`MoveCursor()` / `MoveSelect()`、复制/剪切/全选复制/全选剪切与选区归一化方法 |
| `app/src/main/java/swipe/MoveSelectOverlay.java` | 滑移/滑选覆盖在键盘上的透明触摸层；触摸移动通过 `ic.sendKeyEvent` 发送 `Shift(59)` + 方向键，结束时 `endSelectMode()` 发送 `Shift` `ACTION_UP` |
| `app/src/main/java/swipe/SwipeManager.java` | 下滑手势执行入口 `handleSwipe`；仅对 `isCopyAction`（`copy` / `copyall`）跳过 `stopInputAndCommitPinyin` |
| `app/src/main/java/swipe/KeyMap.java` | 键码映射：26 键字母 `'A'..'Z'`；9 键数字与键码对应关系见 §3.2 |
| `app/src/main/java/work/doubao/gesture/runtime/RuntimeBootstrap.java` | `installTouchHook()` hook `KeyboardView.onTouchEvent`；`onKeyboardTouch` 处理方向判定、滑移/滑选直接拖动、上滑锁定、按住回放、`ACTION_UP` 上滑符号提交 |
| `app/src/main/java/work/doubao/gesture/runtime/Bridge.java` | `commitText` / `resolveInputConnection`（上滑符号上屏通道）、`hasTextSelection`、`hasComposingPreeditInEditor`、`stopInputAndCommitPinyin` |
| `app/src/main/java/work/doubao/gesture/runtime/HookPolicy.java` | Hook 过滤策略：只放行供体 tag `"KV.drawText"` |
| `app/src/test/java/work/doubao/gesture/runtime/SelectionCopyCutTest.java` | 正/反向选区、带 `startOffset` 选区、复制/剪切兜底等 16 项单测 |
| `app/src/test/java/work/doubao/gesture/runtime/BridgeCommitTextTest.java` | 包私有 `RemoteInputConnection` 场景下 `commitText` 可用性等 3 项单测 |
| `app/src/test/java/work/doubao/gesture/testsupport/HiddenInputConnection.java` | 模拟宿主包私有 `RemoteInputConnection` 的测试辅助类（包私有类本身不能被跨包直接引用） |
| `app/src/test/java/work/doubao/gesture/runtime/HeldGestureReplayTest.java` | 直接拖动方向限制、上滑锁定、扣留条件与 120ms 回放事件等 7 项单测 |
| `tools/sign-release.ps1` | 自动镜像到 ASCII 路径、单测、Release 构建、zipalign、签名、证书校验并回拷 `dist/` |

## 3. 调用链、键码与手势方向优先级

### 3.1 滑移 / 滑选调用链

```text
KeyboardView.onTouchEvent（Xposed beforeHookedMethod）
  └─ RuntimeBootstrap.onKeyboardTouch(view, event)
       ├─ ACTION_DOWN：记录 TouchState（startX/startY、配置动作、阈值）
       │    └─ 是否扣留 DOWN：shouldHoldDownForEditorState(hasSelection, hasPreeditInEditor)
       ├─ ACTION_MOVE：方向判定（详见 §3.3）
       │    ├─ 横向直接拖动：滑移 → 方向键移动光标；滑选 → Shift + 方向键
       │    └─ 纵向手势（上滑/下滑）：解除按住状态，进入方向分支
       └─ ACTION_UP：若触发上滑符号动作
            └─ shouldStopInputBeforeSymbolCommit(Bridge.hasTextSelection())
                 ├─ 无选区：先 stopInputAndCommitPinyin() 结束拼音，再 Bridge.commitText(symbol)
                 └─ 有选区：不停止输入，直接 Bridge.commitText(symbol) 替换选区

下滑动作执行（SwipeManager.handleSwipe）
  ├─ movecursor（case 7）→ MoveCursor() → MoveSelectOverlay（move 模式）
  └─ moveselect（case 8）→ MoveSelect() → MoveSelectOverlay（select 模式）
       ├─ 触摸移动 → ic.sendKeyEvent 发送 Shift(59) DOWN/UP + 方向键 DOWN/UP（带 meta）
       └─ 结束     → endSelectMode() 发送 Shift(59) ACTION_UP
```

注意：在 `DIRECTION_MOVE_SELECT` 分支中，若 `state.held` 为 `true`（说明后续事件已由悬浮层或回放接管），只做 `param.setResult(Boolean.TRUE)` 消费事件，**不要再向宿主发送 `ACTION_CANCEL`**，否则宿主按键状态机会被打断。

### 3.2 键码与配置键速查

| 按键 | 触摸 keyCode | 说明 |
| --- | --- | --- |
| 26 键字母 | `'A'..'Z'`（65–90） | 26 键默认滑移/滑选常见配置：`C`=67、`V`=86、`X`=88 |
| 9 键 `@#`（1 号） | 49 | `@#` 字符键码 |
| 9 键 `ABC` / 数字 `2`（2 号） | 50 | `'2'` 与 `ABC` 同为 50；2 号键设为滑移时，上滑 `2` 走 `swipe_symbol_50` |
| 9 键 `DEF` / 数字 `3`（3 号） | 51 | `'3'` 与 `DEF` 同为 51；3 号键设为滑选时，上滑 `3` 走 `swipe_symbol_51` |
| 9 键 `GHI`（4 号） | 52 | |
| 9 键 `JKL`（5 号） | 53 | |
| 9 键 `MNO`（6 号） | 54 | |
| 9 键 `PQRS`（7 号） | 55 | |
| 9 键 `TUV`（8 号） | 56 | |
| 9 键 `WXYZ`（9 号） | 57 | |
| 独立数字 `'0'..'9'` | ASCII 48–57 | 与上表 9 键字母键码不同，排查配置时先看实际触摸到的 keyCode |

SharedPreferences / 配置键：

- 下滑动作：`<code>` 或 `swipe_custom_command_<code>`（值为 `movecursor` / `moveselect` / `copy` / `cut` 等动作名）。
- 上滑符号：`swipe_symbol_<code>`（上滑输出的字符/字符串）。
- 上/下滑触发阈值：`swipe_down_threshold`（默认 `30dp`，**上下滑共用同一个阈值**）。
- 滑移/滑选横向直接拖动阈值：`move_threshold_lr`（默认 `15dp`）。
- 纵向移动阈值：`move_threshold_ud`（默认 `25dp`）。

### 3.3 `ACTION_MOVE` 方向判定优先级（2.1.56 起，严禁改回旧顺序）

`RuntimeBootstrap` 中 `ACTION_MOVE` 的判定顺序直接决定 9 键滑选/滑移键的上滑是否会被抢走：

1. **按住扣留分支**（仅 `shouldHoldDownForEditorState` 为 true 时）：未到抬手前继续跟踪位移；若位移超过 `touchSlop` 则标记为滑动而非点按。普通文字选区 `hasPreeditInEditor == false`，不进入此分支。
2. **横向直接拖动分支**：调用 `shouldStartMoveDrag(dx, dy, upwardLocked, moveThresholdLrPx, touchSlopPx)`，**只有同时满足**以下条件才进入滑移/滑选拖动：
   - `!upwardLocked`（本次触摸尚未被识别为上滑趋势）
   - `dy >= 0`（手指向下移动；`dy < 0` 向上移动一律禁止进入直接拖动）
   - `absDx >= absDy`（横向分量不小于纵向分量，斜向下也要求横向占优）
   - `absDx >= moveThresholdLrPx`（默认 15dp）
3. **上滑锁定**：当向上位移超过 `touchSlop`（即 `-dy > touchSlop` 或等价的向上判定）时，置 `state.upwardLocked = true`。一旦锁定，本次触摸后续即使中途向右横偏超过 15dp，也不会再跳回滑移/滑选。`upwardLocked` 在 `TouchState.reset()` 中重置。
4. **下滑分支**：`dy >= swipeDownThresholdPx`（默认 30dp）时判定为 `DIRECTION_DOWN`，执行该键配置的下滑动作。
5. **上滑分支**：向上位移超过上滑阈值时判定为 `DIRECTION_UP`，松开滑移/滑选按住状态，在 `ACTION_UP` 提交 `swipe_symbol_<code>`。

## 4. 历史故障复盘与修复约束（重点）

本节记录三个真实线上 bug 的根因。后续重构或适配新豆包版本时，**不要为了“简化代码”改回旧写法**。

### 4.1 滑选后下滑复制 / 剪切失效（修复于 2.1.55）

- **现象**：滑选选中文字后执行下滑复制或剪切没有反应。
- **根因**：`MoveSelectOverlay` 通过 `Shift + 方向键` 扩展选区。向左或向上扩展时，活动端位于锚点之前，宿主返回**反向选区**（`selectionStart > selectionEnd`）。`Editor.extractTextInternal` 将 `getSelectionStart()` / `getSelectionEnd()` 原样写入 `ExtractedText`（全量提取时 `startOffset = 0`）。旧版 `Copy()` / `Cut()` 用 `end > start` / `iMin > iMax` 做有效性判断且未交换 min/max，直接把有效选区当成“无选区”跳过。
- **2.1.55 修复方案**（`FunctionManager.java`）：
  - `normalizedSelectionRange(ExtractedText et)`：取 `min/max` 并归一化，结合 `startOffset` 计算绝对位置并做边界 clamp，返回绝对 `{min, max}`；选区为空或无效时返回 `null`。
  - `selectedTextFromExtracted(ExtractedText et)`：按归一化区间从 `text` 中截取字符串。
  - `readSelectedText(InputConnection ic)`：优先 `ic.getSelectedText(0)`，为空时回退到 `ic.getExtractedText(...)` 解析。
  - `deleteSelection(InputConnection ic)`：无有效选区返回 `false` 不删字；先 `setSelection(min, max)` 把反向选区规范化为正向选区，再 `commitText("", 1)` 删除；若 `commitText` 失败回退 `deleteSurroundingText`。
  - `Copy()` / `Cut()` / `CopyAll()`（含微信分支恢复选区）/ `CutAll()` 统一走上述归一化逻辑。
- **维护红线**：
  - 不要再用 `end - start` 直接做 `substring` 或比较大小而不交换 min/max。
  - `FunctionManager.isTranslateBoxVisible()` 方法名有误导性：它实际返回 `!HostAnchors.ivrTranslateVisible(inputViewRoot)`（普通编辑框返回 `true`，翻译框返回 `false`），现有调用方逻辑自洽，**不要改它的返回值语义**。
  - `SwipeManager.handleSwipe` 只对 `isCopyAction`（`copy` / `copyall`）跳过 `stopInputAndCommitPinyin`（原因见 `docs/MAINTENANCE-2.1.28.md` §6：避免复制前清空拼音/打断选区上下文），**不要盲目扩展到剪切/粘贴**。

### 4.2 滑选后上滑符号无法提交（修复于 2.1.55）

- **现象**：滑选选中文字后上滑输入数字/符号完全无输出。
- **根因**：旧 `Bridge.commitText(String)` 通过 `ic.getClass().getMethod("commitText", ...)` 反射调用 `service.getCurrentInputConnection()` 返回的对象。真机上该对象是**包私有类** `android.inputmethodservice.RemoteInputConnection` 的实例，跨包反射调用其 public 方法会抛 `IllegalAccessException`，且被外层 `catch` 静默吞掉，表现为“上滑没反应”。
- **修复方案**（`Bridge.java`）：
  - `resolveInputConnection(Object service)`：优先调用宿主公开的 `ImeService.M()` 获取 public 类 `com.bytedance.android.input.editor.InputConnectionWrapper`；不可用时回退到 `InputMethodService.class.getMethod("getCurrentInputConnection", ...)`。
  - `commitText(InputConnection ic, String text)`：直接通过接口调用 `ic.commitText(text, 1)`，**禁止再对 `ic.getClass()` 反射 `invoke`**。
  - `RuntimeBootstrap` 上滑符号 `ACTION_UP`：仅当 `shouldStopInputBeforeSymbolCommit(hasSelection)`（实现为 `!hasSelection`）时才调用 `stopInputAndCommitPinyin()`。有选区时直接 `commitText` 替换选区，避免先清空选区或结束输入导致提交丢失。
- **单测守护**：`BridgeCommitTextTest` + 包私有辅助类 `HiddenInputConnection` 专门模拟包私有 `RemoteInputConnection` 的访问限制。测试辅助类故意保持包私有，不要改成 `public` 导致测试失真。

### 4.3 9 键滑选/滑移键上滑无反应或出字错误、选中后上滑动画消失（最终修复于 2.1.56）

- **现象 A**：9 键把滑选设在 3 号键，滑选文字后上滑 3 号键没反应，仍然执行滑选，不出数字 `3`。
- **现象 B**：若滑移设在 2 号键，上滑数字 `2` 被识别成滑移手势。
- **根因 A/B**：`ACTION_MOVE` 中“按住直接拖动滑移/滑选”排在方向判断最前面，只判断 `absDx` 或 `absDy` 是否超过 15dp / 25dp 而不区分上下左右方向。上滑刚开始还没到 30dp 上滑阈值，就被抢先当成滑选/滑移并给宿主发 `ACTION_CANCEL`，后续上滑分支永远收不到有效轨迹。
- **现象 C**：滑选选中文字后，上滑的按键气泡和动画消失。
- **根因 C**：2.1.29–2.1.55 的 `shouldHoldForSelection` 只要检测到有选区就把 `DOWN` 扣留到抬手再补发。宿主在手指移动期间收不到实时 `DOWN/MOVE`，因此画不出按键气泡和上滑轨迹动画。
- **2.1.56 最终修复方案**（`RuntimeBootstrap.java`）：
  1. `shouldStartMoveDrag` 限定为横向向下/平移拖动（条件见 §3.3），向上永不进入直接滑移/滑选。
  2. `TouchState.upwardLocked` 一旦检测到上滑趋势即锁定，防止横偏后回跳；`reset()` 中必须重置。
  3. 扣留条件收敛为 `shouldHoldDownForEditorState(hasSelection, hasPreeditInEditor)` = `hasSelection && hasPreeditInEditor`：
     - 普通文字选区（预编辑不在输入框）：**不扣留**，实时透传 `DOWN / MOVE / UP`，原生气泡和上滑动画完整保留。
     - 拼音预编辑在输入框（`hasPreeditInEditor == true`）且有选区：临时扣留并走兜底回放（见下）。
  4. `Bridge.hasComposingPreeditInEditor()` 的判定：读取公开静态字段 `ImeService.P` → 调 `getInternalEditorIC() != null`（即「显示在输入框」模式）且 `KeyboardJni.hasPreedit()` 为 `true`；反射结果做缓存，任何异常返回 `false`。
  5. 兜底回放实现约束（仅在扣留状态下使用）：
     - `isTapGesture(dx, dy, slop)` 区分点按与滑动：点按回放 `DOWN + UP`；滑动回放 `DOWN + 5 个插值 MOVE + UP`。
     - 所有合成 `MotionEvent` 使用**新时间戳**，总时长固定 `HELD_REPLAY_DURATION_MS = 120ms`。不要拉长到 ≥240ms——宿主存在 240ms 延迟点按判定路径（混淆类 `w7/a` / `v7/a`），超时会走入延迟点按分支。
     - 通过宿主公开方法 `KeyboardView.replayHostPinyinTouch(MotionEvent, int)`（字段 `mReplayHostPinyinTouch`，1.5.11 和 1.5.13 均存在）调用，第二个参数传 `0`（普通非延迟路径）；反射失败回退 `mInvokeOriginalMethod`（`XposedBridge.invokeOriginalMethod`）。
     - 所有创建的合成 `MotionEvent` 使用后必须 `recycle()`，避免 native 层事件泄漏。

## 5. 宿主锚点与兼容检查表

豆包输入法更新后，若滑选/滑移或上滑符号失效，先按下表检查锚点是否仍然有效（解析集中在 `HostAnchors` 与 `Bridge`）：

| 锚点 | 用途 | 失效表现 | 排查位置 |
| --- | --- | --- | --- |
| `KeyboardView.onTouchEvent` | 手势总入口（`HookPolicy` 供体 tag `"KV.drawText"`） | 所有滑动手势、上滑符号失效 | `RuntimeBootstrap.installTouchHook()` |
| `ImeService.M()` → `InputConnectionWrapper` | 获取公开 `InputConnection` 用于上屏 | 上滑数字/符号不上屏 | `Bridge.resolveInputConnection` |
| `ImeService.P` + `getInternalEditorIC()` + `KeyboardJni.hasPreedit()` | 判断拼音预编辑是否在输入框内 | 误判为需要扣留（动画消失）或漏判扣留 | `Bridge.hasComposingPreeditInEditor()` |
| `KeyboardView.replayHostPinyinTouch(MotionEvent, int)` | 扣留状态下回放拼音触摸事件 | 仅「显示在输入框」模式下扣留回放失败 | `RuntimeBootstrap` `mReplayHostPinyinTouch` |
| `ImeService` / `Editor` 的 `getCurrentInputConnection`、`ExtractedText` | 读取选区、复制剪切 | 反向选区或特定输入框复制剪切失败 | `FunctionManager.readSelectedText` |
| 宿主延迟点按窗口（`w7/a` / `v7/a`，240ms） | 影响回放事件时间戳设计 | 回放被识别为长按/延迟点按 | `HELD_REPLAY_DURATION_MS` 必须保持 120ms |
| 微信包名特殊分支（`preferAppClipboard`） | 微信内剪贴板权限/读取限制兼容 | 仅微信内复制/剪切表现异常 | `FunctionManager.Copy()` / `Cut()` 内 `preferAppClipboard` 分支 |

## 6. 故障排查速查表

| 用户反馈 | 优先怀疑点 | 快速定位与处理 |
| --- | --- | --- |
| 滑选后上滑 3 号键仍滑选、不出 `3` | `shouldStartMoveDrag` 放开了 `dy < 0`，或 `upwardLocked` 未生效 | 检查 `RuntimeBootstrap.java:949` 附近条件及 `upwardLocked` 赋值/重置；跑 `HeldGestureReplayTest` |
| 2 号滑移键上滑变成滑移 | 同上，或用户配置的是纵向阈值而非横向 | 核对 `move_threshold_lr`（默认 15dp）与 `swipe_down_threshold`（默认 30dp）；确认 `absDx >= absDy` |
| 有选区时上滑没有气泡/动画 | `shouldHoldDownForEditorState` 退化成只看 `hasSelection`，或 `hasComposingPreeditInEditor` 在普通文字选区误返回 `true` | 检查 `Bridge.hasComposingPreeditInEditor()` 是否同时要求 `getInternalEditorIC() != null` 与 `KeyboardJni.hasPreedit()` |
| 上滑数字完全不上屏 | `Bridge.commitText` 又对 `ic.getClass()` 做了反射 invoke，或包私有 `RemoteInputConnection` 抛 `IllegalAccessException` 被吞 | 查 `Bridge.java:447` 直接 `ic.commitText(text, 1)`；看 LSPosed 日志中 `Bridge` 相关 `logError` |
| 滑选后下滑复制/剪切无效 | 反向选区未归一化，或微信剪贴板分支未命中 | 检查 `FunctionManager.normalizedSelectionRange` 是否在 `Copy`/`Cut`/`CopyAll`/`CutAll` 全链路生效；测试向左/向上选区 |
| 仅「显示在输入框」模式手势异常 | 扣留回放分支事件时间戳/参数错误，或未 `recycle()` | 检查 `buildHeldReplayEvents` 总时长 120ms、`replayHostPinyinTouch` 第二参数为 `0` |
| 1.5.10 用户反馈上述功能没有修复 | 旧版加载的是 `swipe_1_5_10.dex` 预编译产物 | 属于预期边界，引导升级豆包输入法至 1.5.11+，不要改 `swipe_1_5_10.dex` |

## 7. 构建、单测、签名与本地备份

### 7.1 环境路径

- JDK 21：`D:\tools\jdk\jdk-21.0.13.1+2`
- Gradle：`D:\tools\gradle\gradle-9.3.0\bin\gradle.bat`（参数加 `--no-daemon --console=plain`）
- Android SDK build-tools：`$env:LOCALAPPDATA\Android\Sdk\build-tools\37.0.0`（含 `zipalign.exe`、`apksigner.bat`、`aapt.exe`）

### 7.2 中文路径限制（必须遵守）

- 本机项目路径含中文（`豆包下滑LSP源码`），**Robolectric 单测和 AGP 构建必须复制到 ASCII 镜像目录** `D:\DSH-gongzuo\DoubaoGestureLSP` 下执行，否则会出现资源路径/测试加载异常。
- `aapt.exe` 在中文路径下也可能打不开 APK 查 `badging`，请对镜像目录中的 APK 执行查询。
- 镜像命令（在 PowerShell 中执行；退出码 0–7 均代表成功）：

```powershell
$project = 'C:\Users\Administrator\Desktop\豆包下滑LSP源码\DoubaoGestureLSP'
$mirror  = 'D:\DSH-gongzuo\DoubaoGestureLSP'
robocopy $project $mirror /MIR /XD build .gradle dist __pycache__ /NFL /NDL /NJH /NJS /NP
```

注意：`robocopy /MIR` 会删除镜像目录中主工作区没有的文件。临时调试用的 Probe 测试文件验证完要删除，不要遗留在主工作区或镜像里。

### 7.3 一键签名发布脚本（推荐）

在 `DoubaoGestureLSP` 目录（或镜像目录）执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\sign-release.ps1
```

该脚本自动完成：中文路径镜像同步 → `testDebugUnitTest`（当前基线 **61/61 通过**）→ `assembleRelease` → zipalign → 签名 → `apksigner verify --verbose --print-certs` → 将 APK 与 `SHA256SUMS-<version>.txt` 回拷到主项目 `dist/`。

### 7.4 版本号升级位置（发布新版本时 5 处同步）

1. `app/build.gradle`：`versionCode`（当前 `20066`）与 `versionName`（当前 `'2.1.56'`）。
2. `tools/sign-release.ps1`：`$version`。
3. `app/src/main/java/work/doubao/gesture/runtime/UpdateChecker.java`：`CURRENT_VERSION`（应用内更新检查依赖它对比最新 Release）。
4. `README.md` 第 1 行标题中的版本号。
5. 新增 `docs/CHANGELOG-X.Y.Z.md` 更新日志。

### 7.5 本地备份

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\local-backup.ps1
```

执行后在 `../backups/<version>/`（即外层目录 `backups/`）生成 APK、源码 zip、`SHA256SUMS-*.txt` 与 `备份说明.txt`。

### 7.6 签名与 `2.1.56` 基线产物信息

- 发布证书 SHA-256：`53e7b4c9a76b4fa767c8d1596aadab54b3d5d276ecf2e14596b98d105c25a7e8`（升级签名时必须核对一致，否则用户无法覆盖安装）。
- `2.1.56` Release APK：`DoubaoGestureLSP-2.1.56.apk`，大小 484,182 字节，SHA-256 `1e9cc8807e11e3c6a3fb5d6cc602cba77afeccf324ab075bbf34ec018badaf58`。

## 8. GitHub 发布与更新检查

- 仓库：`https://github.com/screaminrain/doubao-gesture-lsp`（远端名 `origin`，主分支 `main`）。
- 本机**未安装 `gh` CLI**，不要依赖 `gh release create`。
- 环境变量 `GH_TOKEN` 已配置（GitHub 账号 `screaminrain`），可用 Python `urllib.request` 直接调 GitHub REST API：
  1. `POST https://api.github.com/repos/screaminrain/doubao-gesture-lsp/releases`：请求头带 `Authorization: token <GH_TOKEN>` 与 `Accept: application/vnd.github+json`，JSON 体包含 `tag_name`、`name`、`body`、`draft: false`、`prerelease: false`（如标签不存在会先按目标提交创建轻量标签；正式发版建议本地先 `git tag -a vX.Y.Z` 并 `git push origin vX.Y.Z`）。
  2. 上传附件到返回的 `upload_url`（去掉 `{?name,label}` 后拼接 `?name=<文件名>`，请求头 `Content-Type` 分别为）：
     - APK：`application/vnd.android.package-archive`
     - `SHA256SUMS-X.Y.Z.txt`：`text/plain`
  - 可参考临时脚本 `%TEMP%\gh_release_2138.py`（若已被系统清理，按上面两步重写即可）。
- **应用内更新检查地址**：`UpdateChecker` 读取 `https://api.github.com/repos/screaminrain/doubao-gesture-lsp/releases/latest`。发布后务必请求该 URL（不带鉴权，模拟未登录客户端），确认返回的 `tag_name` 指向新版本且 assets 列表包含 APK。
- **已发布标签红线**：绝不强移（re-tag / force push）已经发布出去的 tag（如 `v2.1.56`）。纯文档补充直接提交到 `main` 即可，不需要移动标签、不需要 bump 版本号、不需要重新打包 APK；代码修复则必须走 §7.4 升级版本号后发新版本。

## 9. 真机回归清单（发版前必做）

构建/单元测试无法覆盖宿主真实渲染与 IME 窗口交互，安装新 APK 后必须完成：

1. **安装与生效**：`adb install -r dist/DoubaoGestureLSP-<version>.apk`；在 LSPosed 中确认模块已启用且勾选豆包输入法作用域；**强制停止豆包输入法**（`adb shell am force-stop <包名>`）后重新弹出键盘。
2. **9 键 3 号键设为滑选（keyCode 51，上滑设为 `3`）**：
   - 在滑选层上向左/向右/向上/向下滑选出文字，松开后上滑 3 号键 → 必须上屏 `3`，且不得进入滑选。
   - 同样操作后观察上滑轨迹 → 按键气泡和上滑动画正常显示。
   - 上滑轨迹中途先向上再略向右偏 → 不得中途跳成滑移/滑选（`upwardLocked` 生效）。
3. **9 键 2 号键设为滑移（keyCode 50，上滑设为 `2`）**：执行滑移后上滑 → 上屏 `2`，不触发滑移。
4. **滑选后下滑动作**：滑选文字后下滑执行复制、剪切 → 剪贴板内容与原文一致，剪切后选区被正确删除且不多删字。
5. **反向选区**：分别向左滑选、向上跨行滑选产生 `selectionStart > selectionEnd` 的选区 → 下滑复制、剪切、上滑符号替换均正常。
6. **26 键默认键位回归**：确认 `C`(67)、`X`(88)、`V`(86) 及九键 52/53/54 等键的滑选、下滑复制/剪切与上滑符号互不冲突。
7. **拼音预编辑两种模式切换**：
   - 「显示在候选栏」：有选区上滑时动画正常。
   - 「显示在输入框」（输入拼音出现预编辑文字后再选中文字上滑）：走 120ms 扣留回放路径，手势功能仍可用且不卡键、不残留 Shift 状态（若 Shift 卡住，检查 `MoveSelectOverlay.endSelectMode()` 是否发送了 keyCode 59 的 `ACTION_UP`）。
8. **微信场景**：在微信输入框内测试滑选后的复制、剪切、粘贴及全选复制（覆盖 `preferAppClipboard` 分支）。

## 10. 自动化测试基线

当前基线共 **61 个 Robolectric 单元测试**全部通过。与滑选/滑移直接相关的测试：

- `SelectionCopyCutTest`（16 个）：覆盖正/反向选区、带非零 `startOffset` 的全量提取选区、`getSelectedText` 与 `ExtractedText` 回退、`deleteSelection` 空选区保护等。
- `BridgeCommitTextTest`（3 个）：验证包私有 `InputConnection` 实现类通过接口直接调用 `commitText` 不再抛 `IllegalAccessException`，以及 `resolveInputConnection` 回退链。
- `HeldGestureReplayTest`（7 个）：覆盖 `shouldStartMoveDrag` 拒绝向上拖动、`upwardLocked` 阻断回跳、`shouldHoldDownForEditorState` 仅在选区+输入框预编辑同时为真时扣留、`isTapGesture` 与 `buildHeldReplayEvents` 的时间戳/事件数量/总时长 120ms。

重构相关源码时若改动上述方法签名或行为，先同步更新对应单测；另外注意 `TextEditPanelTest` 对 `FunctionManager.java` / `RuntimeBootstrap.java` 源码中的 `HostAnchors`、`"Q0"`、`remapResources`、`case 22:`、`TextEditPanel.toggle(` 等子串有字面断言，清理无关代码时不要误删这些字符串。
