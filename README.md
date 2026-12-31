<p align="center"><img src="docs/icon.png" width="112" alt="HyperIconName"></p>

<h1 align="center">HyperIconName</h1>

<p align="center">面向 HyperOS 4 / Android 17 的 LSPosed 模块：给任意应用改桌面名称和图标，并尽量同步到通知、设置等系统界面。</p>

> **作者与仓库**：项目作者 / 开发者仍为酷安 **@l77333**；本仓库由 GitHub [@Yinqiu100102](https://github.com/Yinqiu100102) 整理上传，用于源码托管。
>
> 本仓库托管 v2.0.18 源码，未附带源代码压缩包和签名密钥；APK 请在 [Releases](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.0.18) 下载。

> **v2.0.18**：按要求暂时隐藏「隐藏双开应用角标」功能（设置入口与 Java 控制层关闭，相关代码与 native 库保留）；APK 仍包含 native 入口，默认不会启用角标替换。保留底栏渐隐/渐显、恢复默认留在编辑页、移除显示系统应用开关与桌面 Hook 早安装。
>
> **v2.0.17**：移除「显示系统应用」开关；底栏渐隐/渐显；恢复默认留在编辑页并显示「恢复完成」；桌面 Hook 提前到模块加载阶段安装，继续修分身名称/图标。
>
> **v2.0.16**：修复桌面重启两遍、取消预测性返回露边、分身名称/图标与部分系统应用不可改；新增「显示系统应用」与分身编辑页的全局角标开关；作用域改为固定包含系统桌面。
>
> **v2.0.15**：新增全局「隐藏双开应用角标」开关（设置页，仅设备有分身时显示、默认关；需要 LSPosed 作用域勾选「系统桌面」并完整重启）；桌面 native Hook 只替换 `ic_corp_icon_xspace*.png` 公共素材。
>
> **v2.0.14**：修复编辑页返回时一片白（不透明背景被固定在顶层，移入 graphicsLayer 内让它随页面滑走）；双开应用名称/图标继续修复（PM 全调用方改名、应用信息图标优先按分身用户取图）。
>
> **v2.0.13**：修复双开名称按用户区分（桌面不再用主应用名字）；参考视频重做编辑页进入/返回与预测性返回动画（顶栏随页面滑动、下层 1/4 视差 + 压暗、修正手势进度反向的 bug）。
>
> **v2.0.12**：修复编辑页叠层透明 bug；点击状态栏回顶改走 SystemUI StatusBarClickTool Hook → 广播；新增「模块已更新，请重启手机」提示。
>
> **v2.0.11（关键修复）**：修复 R8 把 `XposedInterface$Hooker` lambda 合并成空类导致 **所有 Hook 回调不触发** 的问题（桌面名称 / 应用设置 / 双开名称 / SystemUI 失效，而图标仍通过主题包生效）；另加编辑页过渡动画、预测性返回（带设置开关）、状态栏点击回顶、返回保留滚动位置、双开图标回退、设置拟物图标保护。**APK 约 4.65 MB**（仍比 43.9 MB 小约 90%）。
>
> **v2.0.10**：顶部与底部改回 **渐变到页面背景色（渐渐变白）** 的遮罩（之前试的 Haze 高斯模糊观感不对，已移除）；同时保留 HyperIconName 改名、48dp 紧凑可拖动底栏、点按滑动动画、页面切换动画、关于页使用说明、弹窗层级修复、动态图标提示。
>
> **v2.0.9**：底栏改为 48dp 紧凑悬浮胶囊、可拖动、点按有滑动动画；页面切换改为横向滑动动画；使用说明移到关于页；设置页删掉作用域和重启按钮；编辑页增加动态图标提示。
>
> **v2.0.5**：应用名改为英文 IconName；v2.0.4 底部导航换成 HyperOS 4 风格悬浮胶囊底栏（参考 HyperBarFollow v4.7.6），关于页重做为 HBF 风格，并加入「生成报告日志」；v2.0.2 把保存入口放到编辑页顶部并支持输入法「完成」直接保存；v2.0.1 修复弹窗崩溃、光标、桌面重启和配置发布。
>
> **v2.0.0**：界面改用 [Miuix](https://github.com/compose-miuix-ui/miuix) Compose 组件库重做，图标重新设计，Xposed 入口迁移到 **libxposed API 102**（LSPosed 里不再显示 legacy / 已废弃提示）。

## 文件

- **APK**：[下载 v2.0.18](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.0.18)（`HyperIconName-v2.0.18.apk`，作为 GitHub Release 附件发布，不提交进 Git 仓库）
- **源码**：`app/`（Miuix UI + ModernHook + ThemeIcons）、`xposed-stub/`（API 102 编译桩）
- **图标预览**：`docs/icon.png`
- **源码包**：`dist/HyperIconName-v2.0.18-source.zip`（本仓库未附带，源码已直接托管在本仓库）

## v2.0.18：暂时隐藏「隐藏双开应用角标」功能

- 按要求暂时关闭双开角标隐藏功能：
  - 设置页的「双开应用」开关和分身编辑页的「隐藏双开应用角标（全局）」开关都不再显示；
  - Java 层徽章 Hook 控制关闭，不再向 native 库下发启用状态；
  - 相关代码保留在仓库中，后续修好再重新开启。
- **上传核验**：本版 APK 仍包含 `META-INF/xposed/native_init.list` 和 `libbadgenative.so`，LSPosed 可能仍会自动加载 native 入口并安装 `AAssetManager` Hook；由于 Java 控制层关闭且 native 开关默认为 0，默认不会替换角标素材。详见 [v2.0.18 Release](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.0.18) 的上传核验备注。
- 其余 v2.0.17 的改动保留：移除「显示系统应用」开关、底栏 220ms 渐隐/渐显、恢复默认留在编辑页并显示「恢复完成」、桌面 Hook 在模块加载/包加载阶段提前安装（继续修分身名称/图标）。
- 覆盖安装 v2.0.18 后仍建议**完整重启手机一次**，确保桌面进程使用新模块。

## v2.0.17：移除「显示系统应用」开关；底栏渐隐/渐显；恢复默认留在编辑页；桌面 Hook 提前初始化

- **移除「显示系统应用」开关**：应用列表恢复为直接显示全部桌面应用（含系统应用），不再有筛选开关。系统应用的名称/图标 Hook 保留。
- **底栏渐隐/渐显**：打开编辑页、弹出对话框或执行保存时，底部悬浮导航栏用 220ms 透明度动画渐隐；退出编辑/关闭弹窗后再渐显，不再瞬间消失/出现。
- **「恢复默认」**：确认后清除该应用的自定义名称、图标和形状设置，停留在当前编辑页；后台会发布配置、恢复主题图标并重启桌面，完成后弹出「恢复完成」提示。编辑页里的名称输入框、图标和形状开关会同时重置。
- **应用分身名称/图标继续修**：
  - 桌面进程改为在 `onModuleLoaded`、`onPackageLoaded`、`onPackageReady` 三个阶段都尝试安装框架 Hook 和 `Application.onCreate` 角标 Hook（桌面没有 `classes.dex`，避免某个版本的 PackageReady 时机过晚/不触发）。启动后还会延迟重试一次角标开关读取。
  - 新增桌面客户端 `LauncherActivityInfo.getActivityInfo()/getApplicationInfo()` Hook：把返回副本的 `applicationInfo.uid` 对齐到 `getUser()`（分身 999），并写入按用户配置的名称。
  - 仍保留 `getLabel/getIcon/getBadgedIcon`、`PackageManager.getApplicationLabel/loadItemIcon` 与 `system_server` 侧按用户改名/对齐 UID 的链路。
- **使用前提**：覆盖安装 v2.0.17 后**完整重启手机一次**，并确认 LSPosed 模块已启用；作用域已固定声明（含系统桌面）。v2.0.16 引入的「显示系统应用」开关在本版已删除。
- 本轮只做了构建与静态检查，**没有真机验证**；分身问题仍需真机确认。

## v2.0.16：修复桌面重启两遍、分身名称/图标、取消返回露边；新增「显示系统应用」

- **桌面要重启两遍才生效**：
  - 根因：桌面通过 Rust/JNI 调用框架的 `LauncherActivityInfo.getLabel()/getIcon()`，而此前模块进入桌面进程只挂了角标 native 库，没有挂这些框架 Hook；同时 Hook 侧读取 `Settings.Global` 有 1.5 秒缓存，桌面重启太快时第一次可能读到旧配置。
  - 现在桌面进程也会安装框架 Hook；`Settings.Global` 变化通过 `ContentObserver` 立即让缓存失效，保存后重启一次桌面应读取新配置。
- **预测性返回取消后左侧露边**：
  - 根因：取消返回手势时，`PredictiveBackHandler` 回调所在的协程已经被取消，`catch` 里的 `editorProgress.animateTo(1f)` 会立即被取消，编辑页停在半开状态，左侧露出主页。
  - 现在回弹动画改在组合作用域的 `scope.launch` 中执行，取消手势后会完整回到不透明整页状态。
- **分身名称与图标**：
  - `system_server` 的 `LauncherActivityInfoInternal` 处理现在同时把副本的 `ApplicationInfo.uid` 对齐到记录用户（999）；客户端 `LauncherActivityInfo.getLabel/getIcon` 用 `getUser()` 读取 `包名@999` 配置。
  - 桌面进程安装框架 Hook 后，`LauncherActivityInfo.getLabel/getIcon`、`PackageManager.getApplicationLabel/loadItemIcon` 会按分身用户读取名称和图标。
  - 主题图标包 `/data/system/theme/icons` 只写用户 0 的图标；分身图标改由桌面/框架图标 Hook 按用户提供，不再把分身图标写到主应用包名上。
- **新增「显示系统应用」**：
  - 应用列表标题下方新增开关，默认关闭；开启后列表包含系统应用（含系统应用的分身）。
  - 系统应用的名称/图标走同一套桌面框架 Hook；之前部分系统应用改不了名字的问题也一起尝试修复。
- **双开角标开关**：
  - 入口除设置页外，分身编辑页也增加了同一个全局开关「隐藏双开应用角标（全局）」。仍仅在设备有分身时显示、默认关闭、全局生效。
  - 除了 native `AAssetManager` 替换 xspace 素材，桌面进程里的 Java `LauncherActivityInfo.getBadgedIcon` / `PackageManager.getUserBadgedIcon` 在开关打开时也会去掉分身角标；两条路径互为兜底。
  - `module.prop` 改为 `staticScope=true`，作用域固定包含系统桌面，避免忘记勾选导致桌面/角标 Hook 完全不生效。
- **重要使用**：
  1. 覆盖安装 v2.0.16 后**完整重启手机一次**（模块更新后 `system_server`、SystemUI、系统桌面都会重新加载）；
  2. 作用域由模块固定声明，包含系统框架、系统界面、设置、手机管家、通知管理、系统桌面；如果 LSPosed 仍显示作用域选择，请确认这些都勾选，尤其是系统桌面；
  3. 应用列表默认隐藏系统应用，打开「显示系统应用」后查看/修改；分身编辑页里有「隐藏双开应用角标（全局）」开关。
- 本轮只做了构建与静态检查，**没有真机验证**（按你的要求没有碰手机）；以上修复需要装上后确认。

## v2.0.15：新增全局「隐藏双开应用角标」

- **入口**：设置页 →「双开应用」→「隐藏双开应用角标」。**只有设备上检测到应用分身时才会显示**，默认关闭。
- **范围**：这是**全局开关**，不是每应用开关。开启后桌面所有双开应用的黄色分身角标一起隐藏，主应用不受影响；关闭后恢复显示。HyperOS 4 桌面的角标由 Flutter/Rust 从公共 PNG 素材绘制，目前无法按应用单独隐藏，因此按讨论结果做成全局开关。
- **实现**：新增 arm64-v8a native 库 `libbadgenative.so`（`app/src/main/cpp/badge_native.c`，源码随包提供）。LSPosed 把模块注入**系统桌面**后，在桌面进程里 Hook `AAssetManager_open/getBuffer/getLength/read/close`；开关打开时只把 xspace 角标素材（`ic_corp_icon_xspace*.png`）替换为透明 PNG，不动其他 badge / 工作资料角标。关闭时所有 Hook 都直接走原实现。
- **使用**：
  1. LSPosed → 模块 → HyperIconName → 作用域确认勾选**系统桌面**（`com.miui.home`），原有作用域保持不变；
  2. 覆盖安装本版后**完整重启手机一次**（`system_server`、SystemUI、系统桌面的新 Hook 都需要重新加载）；
  3. 打开 HyperIconName → 设置 → 双开应用 → 打开开关。App 会写入 `Settings.Global` 并自动重启桌面。
- **注意**：
  - 仅全局生效，不支持只隐藏某一个双开应用；
  - 需要 LSPosed 的 native 模块支持（本机 LSPosed 2.2.3 / API 102）；
  - 本轮只做了构建与静态检查，**没有真机验证**（按你的要求没有碰手机）；
  - 排查报告已加入 `iconname_hide_dual_badge` 当前值、桌面进程是否加载 `badgenative`、以及 `IconNameBadge` logcat。

## v2.0.14：修复返回时一片白 + 双开名称/图标继续修复

- **返回时只能看到一片白**：根因是编辑页浮层的 `background(pageBg)` 写在 `graphicsLayer` 之前。Compose 的绘制顺序让这层不透明背景留在外层，编辑页滑出后白底仍盖在最上面，看不到下层主页。现在把 `.background(pageBg)` 移到 `graphicsLayer` 之后：进入/编辑中整页不透明，返回或预测性返回时整页带着背景一起滑走，露出下层视差主页。
- **双开应用桌面名称/图标仍与主应用相同（继续修）**：
  - `IPackageManagerBase#getApplicationInfo/getActivityInfo/queryIntentActivities` 去掉了 `isLauncherCaller` 限制，桌面/系统框架等调用方都能拿到按用户改名的 `ApplicationInfo/ActivityInfo`，日志带 `u=用户`。
  - `ApplicationPackageManager` 的 item 图标 Hook 改为优先使用 item 自身携带的 `ApplicationInfo`（`ActivityInfo.applicationInfo`）的 uid 用户，而不是调用方传入的主应用 `ApplicationInfo`；这样应用信息里分身条目的图标能命中 `包名@999` 图标。
  - **仍需说明**：桌面主题图标包按包名索引，主应用和分身无法各存一张。主应用也设置了图标时，桌面上的分身会共用主应用图标；应用信息和通知里则按分身自己的图标设置显示。双开桌面名称已按 `包名@999` 单独处理。
  - 以上双开修复本轮**没有真机验证**（按你的要求没有碰手机），需要覆盖安装后完整重启手机再测试。

## v2.0.13：双开名称按用户区分 + 参考视频重做编辑页过渡/预测性返回

- **双开名称（桌面用了主应用名字、应用信息却是分身名字）**：
  - `LauncherActivityInfoInternal` 自带 `mUser`（分身 = 999）。原来 `renameLauncherInfo` 只看 `ApplicationInfo.uid` 或方法参数，桌面的分身记录有时只有主用户 uid，于是查到 `包名` 而不是 `包名@999`，显示主应用名称。
  - 现在优先读记录上的 `mUser`，并补上 `LauncherAppsImpl#queryIntentLauncherActivities`（应用抽屉/搜索走的另一条路径）的改名 Hook；`keyOf(LauncherActivityInfo)` 也改用公开的 `getUser()`，避免客户端拿到的 ApplicationInfo 是主用户 UID。
  - 双开**名称**可以分别设置并在桌面生效。**桌面图标**仍受 HyperOS 主题图标包按包名索引限制，无法按用户存两张：若主应用也设置了图标，分身桌面会共用主应用的图标（应用信息/通知里仍按分身设置显示）；只给分身设图标时两个仍会共用该图标。编辑页已把这个限制写清楚。
- **编辑页过渡 / 预测性返回动画（参考你给的视频）**：
  - **进度方向 bug**：原来把 `BackEventCompat.progress` 直接当成 `editorProgress`，手势往回滑时页面反而在往右「滑回来」；现在改成 `1 - progress`，跟随手势正确滑出。
  - **顶栏跟着页面走**：原来顶栏是屏幕顶层固定覆盖的，页面滑动时顶栏不动；现在主页层和编辑页层各自带自己的顶栏 + 渐变遮罩，整页（含顶栏）一起平移。
  - **下层视差 + 压暗**：被覆盖的主页层按 1/4 屏宽做视差，并叠 42% 黑色遮罩渐暗（参考视频里旧页面明显变灰的观感）；不再是之前微弱的 alpha。
  - 进入编辑页：编辑页整页从右侧滑入，主页向左 1/4 视差并压暗；返回/保存：反向滑出；预测性返回时整页跟手，取消回弹，松手完成。
- **未动手机**：本轮按你的要求没有连接/操作手机，仅本地改代码、构建与静态检查。

## v2.0.12：修复编辑页叠层透底 + 状态栏回顶改走 SystemUI Hook + 重启提示

- **编辑页叠层 bug（截图中主页列表透出来）**：v2.0.11 的编辑页浮层只做了位移/视差，没有不透明背景；编辑页内容卡片之间是页面背景，于是下面的 Pager 主页透出来。现在编辑浮层整屏加了不透明页面背景，进入/返回动画期间才露出下面页面，动画结束/编辑中不会叠影。
- **点击状态栏回顶**：确认 HyperOS「点击状态栏回顶」是 SystemUI 的 `StatusBarClickTool#invokeInputManager(boolean)` 触发 `MiuiInputManager.scrollToTop()`；这个系统行为对 Compose 列表不生效，而且状态栏触摸由 SystemUI 的窗口接管，App 里盖一层透明点击层收不到。改为：
  - 在 `com.android.systemui` 作用域 Hook `com.miui.systemui.statusbar.StatusBarClickTool#invokeInputManager`，点击后给 App 发 `com.miro.iconname.SCROLL_TOP` 广播；
  - App 的 `ScrollTopReceiver` 收到广播且 `MainActivity` 在前台时，`ScrollTopBus.tick` 自增，Compose 把当前页面（应用 / 设置 / 关于 / 编辑页）平滑滚回顶部；
  - 去掉了 App 内原来无效的透明状态栏点击层。
  - **需要重启后 SystemUI 里的新 Hook 才会生效。**
- **明确的重启提示**：启动/刷新状态时比较 APK `lastUpdateTime` 与本次开机时间；如果 APK 是在本次开机后更新的，主页状态显示「模块已更新，重启手机后生效」，设置页「系统框架 Hook」也会提示完整重启手机。`v2.0.6` 后每次覆盖安装都必须重启一次手机，`system_server` / SystemUI 才会加载新 Hook。
- **说明**：v2.0.11 的 R8 Hooker 修复已静态验证（每个 Hooker 的 `intercept` 都代理到真正的 `ModernHook` lambda 方法，而不是返回 null）；若 v2.0.11 上名称仍不生效，请确认**安装后是否完整重启过手机**。本版新增的启动更新检测就是为了避免这个误判。

## v2.0.11：修复 R8 把 Hooker 回调优化坏（名称/应用信息页全部不生效的真因）

- **根因（R8 Hooker bug）**：v2.0.6 开启 R8 后，`javac` 的 `invokedynamic` Hooker lambda 被 R8 合并成 **没有 `intercept` 方法、只实现 `XposedInterface$Hooker` 的空类**。Hook 仍然“安装成功”（hook.log 里有 `hooked ... x1`），但 LSPosed 调用回调时直接失败，所以：
  - 桌面图标能用（写 `/data/system/theme/icons` 不依赖 Hook）；
  - **桌面名称不生效**、**系统设置/手机管家「应用设置」里的名称图标不生效**、**双开名称不生效**、**SystemUI 通知不生效**——因为它们全走 Hook。
  - 修复：把 `tools/xposed-stub-102.jar` 通过 `-libraryjars` 提供给 R8（不进 APK），让 R8 能识别 `XposedInterface$Hooker`；并关闭 R8 优化（`-dontoptimize`）+ 显式 keep 所有 Hooker 实现。之后的 APK 可静态确认每个 Hooker 类都有真正的 `intercept(Chain)` 实现。
- **双开应用**：
  - 名称：配置 key 为 `包名@999`；Hook 修好后桌面/应用列表按分身用户 `999` 命中（`UserInfo{999:XSpace}` 的 `com.tencent.mm` 已验证存在）。
  - 图标：HyperOS 主题图标包按包名索引，无法为分身单独存图；现在如果只给分身设图标，会写入主应用包名条目，分身和主应用都会使用它；若主应用也有自己的图标，以主应用为准。编辑页对分身用户增加了说明。
- **设置的拟物图标变方形**：写主题图标包后，未在包里的系统拟物图标可能退回普通方形。现在在写入自定义图标时，若用户没有自定义「设置」，会自动把系统当前的「设置」原图标（优先 LauncherApps 的拟物/动态图标）补进主题包，尽量保持拟物外观；用户自定义了设置图标时仍以自己的为准。
- **进入编辑页动画**：参照 Miuix `NavTransitions.MiuixDefault`：编辑页整宽从右侧滑入，下层页面以 1/4 屏宽视差左移并轻微变淡；返回/保存时反向滑出。
- **返回后不再跳到主页顶部**：Pager 始终保留在编辑页下方组合中，不卸载主页列表；返回时保持原来的滚动位置。设置、关于、编辑页的滚动状态也已提升保存。
- **预测性返回动画**：接入 AndroidX `PredictiveBackHandler` 并打开 `android:enableOnBackInvokedCallback="true"`。在编辑页边缘返回时，页面跟随手势右滑、取消会回弹、松手完成返回；设置页新增「界面 → 预测性返回动画」开关（默认开启，持久保存）；关闭后使用普通返回动画。
- **点击状态栏返回顶部**：顶部状态栏区域加了透明点击层；点击后当前页面（应用 / 设置 / 关于 / 编辑页）平滑滚回顶部。
- **真机状态**：本轮反馈后手机不再连接；以上改动均通过静态检查（Hooker 类方法、Manifest、编译）与构建验证，但未做真机复测。重点请验证：改名/应用信息页/双开名称是否恢复，编辑页进入和返回动画、预测性返回开关、状态栏回顶、设置拟物图标是否正常。

## v2.0.6 – v2.0.10：紧凑底栏 / 渐变遮罩 / 拖动 / 页面动画 / R8 精简

- **安装包体积**：开启 R8 代码压缩 + 资源压缩（`isMinifyEnabled = true`、`isShrinkResources = true`），APK 从 **43.9 MB 降到约 3.0 MB**；`com.miro.iconname.ModernHook`、`ThemeReceiver`、`ThemeIcons` 全部保留，`META-INF/xposed/*`（java_init.list / module.prop / scope.list）保持原样，包名和签名不变，可覆盖安装。移除未使用的 `miuix-preference-android` / `lifecycle-runtime-ktx` 依赖。
- **底栏更矮更低**：胶囊高度 56dp → **48dp**，底部只留 4dp 间隙（贴近手势小白条）；左右仍 16dp；指示器 40dp 高、圆角 20dp；图标 20dp、文字 10sp。
- **底栏可拖动**：按住底栏左右拖动时，灰色指示器会跟手移动并按拖动距离拉伸（最多 1.18 倍），松手切到手指下的标签；点按时指示器会以弹簧动画滑到目标标签（不再瞬移）。
- **顶部/底部渐变淡出（v2.0.10 改回）**：顶部与底部都用渐变遮罩渐渐过渡到页面背景色（#FAF9FE，近白）。顶部渐变从页面背景色到透明，内容可以滚到顶栏下方渐渐淡出；底部渐变覆盖 160dp 并延伸到屏幕最底部（包含手势小白条区域）。v2.0.8 曾试用 Haze 高斯模糊，观感不对，v2.0.10 已移除 Haze 依赖并恢复成这种渐变遮罩。
- **页面切换动画**：改为 `HorizontalPager`。点底部标签时页面横向滑过（从「应用」到「关于」会滑过设置页）；也支持在页面空白处左右滑动切页；切页完成后顶栏、底栏、指示器同步。
- **顶栏结构**：从 Scaffold topBar 改为悬浮在内容之上；内容在各页面内部留出顶部 padding，因此可以滚到顶栏下方被渐变遮罩淡出。渐变的实测截图可参考 HyperBarFollow 的 TopBar。
- **设置页精简**：删掉「LSPosed 作用域」板块和「重启桌面 / 重启系统界面」两个按钮；设置页仅保留运行状态、「写入图标并重启桌面」和「重新检测状态」。
- **使用说明移到关于页**：关于页顺序为 模块 → 关于 → 使用说明 → 致谢。
- **弹窗层级修复**：对话框 / 加载弹窗显示时隐藏顶栏和底栏（Miuix 的弹窗宿主在 Scaffold 内容层内），「好的」按钮不会再被底栏盖住。
- **报告日志修复**：报告头改为 HyperIconName；配置直接由 App 进程读取后 base64 写入报告，绕开部分 HyperOS 上 root 子进程调用 `settings` 偶发 binder 失败；active 行补换行。
- **应用改名**：`app_name` / 顶栏 / 关于页 / 页脚 / Root 提示 / 报告头 / 模块名改为 **HyperIconName**（包名仍 `com.miro.iconname`）。
- **图标提示**：编辑应用页图标卡片增加「更换图标后会导致动态图标效果消失」提示。
- **真机状态**：v2.0.6 已在真机验证：R8 后正常启动、底栏 48dp 外观、关于页/使用说明、报告日志（app=2.0.6）、点 About 标签切页；v2.0.7 的点击滑动、v2.0.8 的拖拽/页面动画、v2.0.9 的动态图标提示以及 v2.0.10 的渐变遮罩回退尚未真机复测。若效果不对或闪退，请发截图 / logcat，我继续调。

## v2.0.2 / v2.0.3：改名为什么“没生效” & 修复

- **根因是名字根本没保存**：编辑名称时输入法把页面底部的「保存并应用」按钮盖住了，直接点屏幕下方实际点在键盘上，所以 `config` 里只有 `s_...` 没有 `n_...` / `i_...`。我用 ADB 复现：收起键盘、滚动到按钮再保存后，`config.xml` 出现 `n_com.deepseek.chat=TestName`，`Settings.Global` 同步到 `names`，`hook.log` 里出现 `LauncherActivityInfo rename` / `PM.getApplicationInfo` / `PM.getActivityInfo` / `PM.queryIntentActivities`，桌面也确实显示 `TestName`。
- **v2.0.2**：编辑页顶部新增「保存并应用 / 仅保存」按钮（键盘弹起时也能直接点到）；名称输入框的输入法右下角「完成/确定」直接保存并应用。
- **v2.0.3**：底部导航新增「关于」页，按 HyperBarFollow 的风格放：应用图标 + 名称 + 版本、模块（版本 / 开发者 / 适用系统 / 模块类型）、关于（反馈与建议、项目许可）、致谢（Miuix、LSPosed、libxposed、Facet、AndroidX / Compose、Kotlin、AOSP）；设置页里原来的「关于」小块移除。
- 真机验证状态：v2.0.1 的改名/换图标/主题写入/自动补写、v2.0.2 的顶部保存按钮布局已通过编译；**v2.0.3 的关于页和 v2.0.2 的输入法交互尚未在真机上复测**（最后测试时手机断开），如布局有偏差请发截图。

## v2.0.1 修复了什么

- **保存 / 应用 / 写入图标时闪退**：崩溃日志是 `IllegalStateException: No NavigationEventDispatcher was provided via LocalNavigationEventDispatcherOwner`，发生在 Miuix `OverlayDialog`。原因是旧依赖 `activity-compose 1.10.1` 太老（ComponentActivity 从 activity 1.12 起才实现 `NavigationEventDispatcherOwner`）。已升级到 `activity-compose 1.13.0`，弹窗与保存流程不再因缺少 owner 而崩。
- **输入框光标只能在最前面**：原来每次重组都把 `TextFieldValue(name)` 重新创建，selection 被重置到 0。现在名称和搜索框都用持久的 `TextFieldValue` 状态，光标可以随意移动、插入和修改。
- **点「写入图标并重启桌面」桌面不重启**：HyperOS 4 桌面的 exe 是 `hyos_spawner`，`killall com.miui.home` 在真机上出现过 `No such process`，进程实际没被杀。已改成 `pidof` + `pkill -x` / `kill -9`，并在真机上验证过 PID 会变化、桌面会重新拉起。
- **改完没效果**：因为 App 在打开结果弹窗时崩了，`publish()` 没来得及把名称/图标写进 `Settings.Global`（当时读到的是空配置）。现在发布后会读回校验；若第三方 App 写 `Settings.Global` 被限制，会自动回退到 root 的 `settings put`。保存弹窗不再崩之后，配置就能正常发布。
- **诊断与自动补写**：system_server 里新增 `/data/system/iconname/hook.log`（记录 hook 是否挂上、是否命中改名）；同时接入 `FileObserver`，换主题后 5 秒触发自动补写（此前只有文案）。

## 安装（请按顺序）

> **重要**：我用 ADB 验证保存流程时，把 DeepSeek 的显示名改成了 `TestName`（自定义图标保留）。你可以在编辑 DeepSeek 页面点名称右侧的 `×` 清空，再点顶部「保存并应用」恢复原名；清空名字不会动图标。

1. **安装 APK**。它和上一版 `v1.0.0` 同包名、同签名（`com.miro.iconname`），可以直接覆盖升级。
   - 手机点开 APK 安装；若 MIUI 阻止，可连 ADB 用 root 安装：

     ```sh
      adb push HyperIconName-v2.0.18.apk /data/local/tmp/
      adb shell su -c "pm install -r -g /data/local/tmp/HyperIconName-v2.0.18.apk"
     ```

2. **先打开一次「HyperIconName」**，允许 KernelSU 的 Root 授权。让它在后台把配置发布到系统（约 1 秒）；状态卡片应显示「Root 已授权」。

3. **LSPosed → 模块 → HyperIconName**：
   - 开启模块；
   - 作用域由模块固定声明（`staticScope=true`）：**系统框架**（`system`）、**系统界面**（`com.android.systemui`）、**设置**（`com.android.settings`）、**手机管家**（`com.miui.securitycenter`）、**通知管理**（`com.miui.notification`）、**系统桌面**（`com.miui.home`）。
   - 如果 LSPosed 仍显示作用域勾选，请确认以上都勾选，尤其是系统桌面；v2.0.16 起桌面进程里的框架 Hook 需要它（v2.0.18 起角标隐藏入口与 Java 控制层暂时关闭，native 入口仍在包内）。
   - HyperOS 4 桌面本身没有 `classes.dex`，但它通过 Rust/JNI 调用 `LauncherActivityInfo.getLabel/getIcon` 等框架 API；模块是在桌面进程里 Hook 这些框架方法，而不是 Hook 桌面自己的 Java 类。
   - 新版入口是 `libxposed API 102`，模块详情里应显示 modern / API 102，而不再是 legacy。若仍显示旧标记，重启一次手机。

4. **重启手机**。第一次启用/从旧版升级后必须重启，`system_server`、SystemUI 和系统桌面的新 Hook 才会加载。

5. 打开「HyperIconName」：
   - 顶部状态卡片应显示「**系统框架已就绪**」；
   - 在「应用」里选目标应用 → 填新名称 / 选图标（自动居中裁成 256×256）→ 点 **「保存并应用」**；
   - 只改名称时会直接重启桌面；改了图标会先写 `/data/system/theme/icons` 再重启桌面。

6. 应用生效后：桌面名称/图标变化；通知、设置、手机管家等处的变化依赖固定作用域，部分列表需要重新打开应用或重启系统界面才刷新。

## 特性

- **改名**：`system_server` 里改写 `LauncherAppsService$LauncherAppsImpl` / `IPackageManagerBase` 返回给桌面的副本（`nonLocalizedLabel`，并按记录用户对齐 UID）；同时在系统桌面进程 Hook `LauncherActivityInfo.getLabel` 和 `PackageManager.getApplicationLabel`，按用户读取名称。
- **桌面图标**：主用户图标由 App 写入 `/data/system/theme/icons`（HyperOS 4 原生桌面的主题图标层），按当前主题轮廓裁切；分身图标由桌面/框架进程的 `LauncherActivityInfo.getIcon` 等 Hook 按用户读取，不再写进主应用的主题包条目。
- **分身名称/图标**：`LauncherActivityInfoInternal` 记录用户 999 时，服务端副本、客户端 `LauncherActivityInfo.getLabel/getIcon` 和图标 Hook 全部按 `包名@999` 读取；主应用与分身可分别设置。
- **隐藏双开角标（v2.0.18 暂时关闭）**：v2.0.15/v2.0.16 提供的全局开关（仅设备有分身时显示、默认关闭）；原实现通过桌面进程 native `AAssetManager` 替换 xspace 角标素材，同时 Java `getBadgedIcon/getUserBadgedIcon` 在开关打开时去掉分身角标。v2.0.18 已隐藏设置入口并关闭 Java 控制层，相关代码保留。
- **系统内名称/图标**：通用 `PackageManager` / `PackageItemInfo` / `LauncherActivityInfo` 与 SystemUI `ExpandedNotification`、`AppIconsManager` Hook。
- **图标形状**：桌面图标始终按主题形状；「套用主题形状」开关控制通知/设置等处的图标。
- **恢复**：每个应用可点「恢复原图标」；模块另存了一份未写入前的原始主题底包，重置时不会残留旧的自定义 PNG。
- **现代 Xposed API**：全部配置通过 `Settings.Global` + `/data/system/iconname/` 共享，不再用 `XSharedPreferences` / `xposedsharedprefs`；不会触发 LSPosed 的 legacy 弃用提示。
- **关于页**：底部导航第三项「关于」，HBF 风格模块信息、可点击的反馈与建议（生成 `/sdcard/iconname_report.txt`）、使用说明，以及 Miuix / LSPosed / libxposed / Facet / hyperos-dual-badge-hider / AndroidX Compose / Kotlin / AOSP 的致谢。
- **悬浮底栏**：HyperOS 4 风格 48dp 紧凑胶囊底栏，带渐变遮罩（覆盖手势小白条）、渐变描边、阴影和弹簧指示器；可按住左右拖动切换标签；进入编辑页/弹窗时 220ms 渐隐，退出后渐显。
- **渐变遮罩**：顶部状态栏/顶栏与底部悬浮栏都渐渐过渡到页面背景色；内容可滚到顶栏下方渐渐淡出。
- **页面切换**：`HorizontalPager` 横向滑动；点标签或拖动底栏会平滑滑到对应页面，支持左右滑动内容切页。

## 注意与已知边界

- **改名/图标在 v2.0.1（未开 R8）上通过 ADB 实测生效**：`hook.log` 有 `LauncherActivityInfo rename` / `PM.*` 命中记录。v2.0.6 起开启 R8 后 Hooker 回调被优化坏（v2.0.11 已修复：Hooker 实现类均有真正的 `intercept` 方法，`xposed-stub` 未打进 APK）。v2.0.13 的预测性返回动画已由用户确认；**v2.0.16/v2.0.17 的桌面重启、取消返回、底栏渐隐渐显、恢复默认、分身名称/图标、桌面框架 Hook 早安装与角标双路径均尚未真机复测**（本轮手机只用于传数据，没有连接/操作手机）。请装上后先完整重启一次再验证。
- **自动补写已在 v2.0.1 接入 `FileObserver`**；`hook.log` 里已看到 `theme icons changed, asked app to rewrite`，但完整“换主题 → 自动补回”仍未做一轮实测，如果没回来先手动点一次「写入图标并重启桌面」。
- **分身应用**：v2.0.16 起名称与图标按分身用户分别处理（服务端记录用户 + 桌面/框架进程 `getLabel/getIcon` Hook）；v2.0.17 又把桌面框架 Hook 提前到 `onModuleLoaded`/`onPackageLoaded` 安装，并增加 `getActivityInfo/getApplicationInfo` 的 UID 对齐兜底。主题图标包仍只保存主用户（用户 0）的图标。此前版本桌面显示主应用名称/图标的问题仍在尝试修复，尚未真机验证。
- **双开角标隐藏（v2.0.18 暂时关闭）**：原功能是全局的，无法按应用区分；原设计包含 native `AAssetManager` 替换公共 `ic_corp_icon_xspace*.png` 素材，以及 Java `getBadgedIcon/getUserBadgedIcon` 去掉克隆用户角标两条路径。v2.0.18 已隐藏设置页与分身编辑页入口并关闭 Java 控制层；相关代码及 native 库仍保留，后续修复后再开放。当前 APK 的 `native_init.list` 仍可能被 LSPosed 自动加载，但默认不启用角标素材替换。
- **主题图标包本身不区分用户**：主用户图标写主题包，分身图标走按用户 Hook；图标必须是方形图片，建议满版。
- **不要同时用 Facet / HyperIconChanger / HyperChanger 改同一个应用**，避免两套图标写入互相覆盖。
- 系统桌面没有自己的 `classes.dex`，但 v2.0.16 起模块会在桌面进程 Hook 框架类（`LauncherActivityInfo`、`PackageManager`），v2.0.17 起在模块加载/包加载/包就绪三个阶段都尝试安装；v2.0.18 起角标隐藏功能关闭，但 APK 仍打包 `native_init.list` / `libbadgenative.so`，LSPosed 可能自动加载 native 入口。系统桌面作用域现在是必需的。也不要用 FabricatedOverlay / RRO 改 HyperOS 4 桌面图标。
- 不修改 APK、不写 `/system`、不刷 KSU 模块；停用 LSPosed 模块并重启可恢复。若图标被写坏，把主题切回默认再切回，或进入编辑页「恢复原图标 → 保存并应用」。
- `WRITE_SECURE_SETTINGS` 由 App 通过 Root 自动 `pm grant`；如果根授权弹窗没点允许，状态会显示 Root 未授权，保存也会失败，请重新打开应用授权。

## 排查

- 首页状态一直是「等待系统框架 Hook」：
  1. LSPosed 里确认已启用本模块，且**系统框架**在作用域内（v2.0.16 起为固定作用域声明）；
  2. 必须完整重启一次手机（不是只重启桌面）；
  3. 看 `adb logcat -s IconName`，正常应有 `loaded process=... system=true`、`system_server hooks installed`、`active marker written`；
  4. 看 LSPosed 日志是否有 `IconName` 的 Hook 报错。
- 保存报「写入系统配置失败」：先在 KernelSU 里给「HyperIconName」Root；或者手动执行一次
  `su -c "pm grant com.miro.iconname android.permission.WRITE_SECURE_SETTINGS"`。
- 图标已写入但桌面没变：执行 `su -c "p=$(pidof com.miui.home); [ -n \"$p\" ] && kill -9 $p"`，等桌面重启；仍不行发我 `/data/system/theme/icons` 的 `unzip -l` 输出。
- 改完名称/图标要重启两遍才生效，或分身仍不生效：
  1. 确认安装的是 v2.0.18，并在覆盖安装后**完整重启手机一次**；如果 LSPosed 里仍显示作用域选择，确认**系统桌面** `com.miui.home` 已勾选；
  2. 看 logcat 是否有 `framework hooks installed in onModuleLoaded com.miui.home` / `onPackageLoaded com.miui.home` / `onPackageReady com.miui.home`、`launcher Application.onCreate badge hook installed`；改名称后桌面进程应出现 `LauncherActivityInfo.getLabel` 日志，改图标后出现 `LauncherActivityInfo.getIcon` 日志；
  3. `hook.log` 里应有 `config loaded: names=...`；服务端改名应有 `LauncherActivityInfo rename ... u=999` 或 `PM.*` 命中记录；
  4. 若 `config loaded` 的 `names` 为 0，说明没点到保存（编辑页顶部与底部都有「保存并应用」，输入法「完成」也会保存）；若完全没有上述桌面框架 Hook 安装日志，说明桌面作用域/模块注入没生效。
## 构建（维护用）

需要 JDK 21、Android SDK Platform `android-37.2`、Build-Tools `37.0.0`、Gradle 9.6、AGP 9.5.3（AGP 9 内置 Kotlin；不要再用 `org.jetbrains.kotlin.android`）。

> 本仓库未包含 Gradle Wrapper，需要自行安装 Gradle 9.6.0；发布签名所需的 `keys/iconname.keystore` 也不入库（见 `.gitignore`），构建前请按 `app/build.gradle.kts` 自行准备。

```powershell
$env:JAVA_HOME = "<jdk21>"
$env:ANDROID_HOME = "<android-sdk>"
$env:ANDROID_USER_HOME = "<writable-android-home>"   # 不要同时设 ANDROID_PREFS_ROOT
$env:GRADLE_USER_HOME = "<gradle-home>"
gradle-9.6.0/bin/gradle.bat :app:assembleRelease --no-daemon
```

图标资源用 `tools/make_icon_miuix.py` 生成。旧版 v1.0.0 的纯 Java 实现与手工构建脚本在 `module/`、`tools/build.py`，仅作归档，不再参与 2.0 构建。

### 编译 native 角标库（维护用）

需要 Android NDK r27c（arm64-v8a）。在仓库根目录执行：

```powershell
$bin = "<ndk>\toolchains\llvm\prebuilt\windows-x86_64\bin"
& "$bin\aarch64-linux-android31-clang.cmd" -shared -fPIC -O2 -Wall -Wextra `
  '-Wl,-soname,libbadgenative.so' '-Wl,-z,max-page-size=16384' '-Wl,-z,common-page-size=16384' `
  -o app/src/main/jniLibs/arm64-v8a/libbadgenative.so app/src/main/cpp/badge_native.c `
  -landroid -llog -ldl
```

`libbadgenative.so` 已随仓库放在 `app/src/main/jniLibs/arm64-v8a/`，Gradle 构建 APK 时会打包进去。

## 许可

本项目代码：MIT（见 `LICENSE`）。界面使用 **Miuix**（Apache-2.0）；名称 Hook 与主题图标思路大量参考 **Facet**（MIT，Copyright (c) 2026 giuiu9527）；双开角标 native Hook 思路参考 **hyperos-dual-badge-hider**，详见 `THIRD_PARTY_NOTICES.md`。
