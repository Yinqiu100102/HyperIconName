<p align="center"><img src="docs/icon.png" width="112" alt="HyperIconName"></p>

<h1 align="center">HyperIconName</h1>

<p align="center">面向 HyperOS 4 / Android 17 的 LSPosed 模块：给任意应用改桌面名称和图标，并尽量同步到通知、设置等系统界面。</p>

> **作者与仓库**：项目作者 / 开发者仍为酷安 **@l77333**；本仓库由 GitHub [@Yinqiu100102](https://github.com/Yinqiu100102) 整理上传，用于源码托管。
>
> **当前发布：V2.1.0 Beta**（`versionName 2.1.0-beta`，`versionCode 31`）。这是测试版、非稳定版，请先备份再安装；APK 与校验信息见 [v2.1.0-beta Release](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.1.0-beta)。上一稳定版为 [v2.0.18](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.0.18)。
>
> **Beta 安装要点**：需要 HyperOS 4、Root 与 LSPosed（libxposed API 102）；固定作用域包含 `system`、`android`、`com.android.systemui`、`com.android.settings`、`com.miui.securitycenter`、`com.miui.notification`、`com.miui.home`。安装后打开一次 App 授权 Root，再完整重启手机。
>
> **仓库说明**：源码已直接托管在本仓库。上传的源码包不包含作者的 `dist/`（APK、源码压缩包、`CHANGELOG-V2.1.0-beta.md`、`SHA256SUMS.txt`）与 `research/`；当前 APK 由本仓库 Release 提供。更新日志从 v2.0.24 起的更早记录为历史资料，与 V2.1.0 Beta 冲突之处以本页顶部 Beta 说明和 [Release 说明](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.1.0-beta) 为准。

> **V2.1.0 Beta 版（2027-01-02）**：⚠️ 测试版（Beta），非稳定版；请先备份、谨慎安装。完整更新日志与测试提醒见 [v2.1.0-beta Release](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.1.0-beta)。
>
> **V2.1.0 Beta 版更新**：真机确认修复桌面按分身应用独立隐藏角标、应用信息页分身图标与角标。桌面端改为「每个分身一个代理包 + 代理主题图标烘焙角标」：所有可启动分身都由 `libtitlenative.so` 把 `icon_package` 指向已安装的无入口占位包，`ThemeIcons` 用分身自己的自定义图或该分身用户下的应用图标生成主题图标，并在图标上按「全局开关 / 该分身 badgeHidden」决定是否烘焙 `ic_corp_icon_xspace.png` 角标；桌面原生 xspace 角标素材整体隐藏，因此不会再出现“只隐藏一个分身却影响其他分身”，启动 intent 与用户仍保持 999。安全服务（`com.miui.securitycenter`）已能稳定加载模块并作用于应用信息与侧边栏：`w0.c~k`（ImageView 加载）、`w0.r`（侧边栏预加载位图）、`w0.s`（拖拽/顶部 Activity 同步位图）都按 `pkg_icon_xspace://` 返回模块的分身图标，并按全局/按分身开关决定补上或去掉角标；`scope.list` 固定包含 `android`、安全服务、桌面等。按用户要求移除了“短时间内反复写入就暂停写入”的自动节流：反复开关角标隐藏时每次都重写主题图标并重启桌面，绝不自动暂停。同步优化：按钮改为「写入图标并重启作用域」、首页搜索框改为渐变胶囊样式、关于页显示「V2.1.0 Beta 版」、设置页开关标注「隐藏双开应用角标（Beta 版）」。版本号 `versionCode 31 / versionName 2.1.0-beta`（显示为 V2.1.0 Beta 版）。最终 V2.1.0 Beta 版包只做了静态校验，侧边栏 `w0.r/w0.s` 与移除节流尚未在最终包上真机复测。
>
> **v2.0.26**：合并回收包：删除 user=0 实验代码与测试标记；补齐最近任务卡片标题/图标、桌面分身代理图标、应用信息 `w0` 图标 URL 钩子、安全服务/侧边栏客户端日志。
>
> **v2.0.25**：最近任务卡片按分身显示自定义标题与 128px 图标（system_server `getRecentTasks` → `TaskDescription`），真机验证 `source=TASK_DESCRIPTION`。
>
> **以下 v2.0.24 及更早内容为历史记录，其中“已知限制/未实现”等描述已被 V2.1.0 Beta 版取代。**
>
> **v2.0.24（本地候选，未做真机验证）**：针对用户反馈的三个遗留问题做未经验证的适配：system_server 的 `ActivityTaskManagerService.getRecentTasks` 为克隆任务填写 `TaskDescription.label` 与 128px 图标（后台任务卡片标题/图标）；桌面 `libtitlenative.so` 通过 `iconname-clone-icons.tsv` 把有独立图标的分身的 `icon_package` 指向合成包名 `包名@用户`，`ThemeIcons` 同步把分身图写入主题图标包；另 hook `ThemeManagerStub.getDrawable` 尝试修复应用信息图标。桌面按分身隐藏角标仍未实现（仅保留测试开关）。**手机未连接，以上修复均未在真机验证，不要当作已修复发布。**
>
> **v2.0.23（本地候选，未做最终真机验证）**：修复桌面标题 native 库在模块更新/桌面进程重载时直接读取失效内存映射导致的桌面进程崩溃；删除编辑页顶部重复的“保存并应用/仅保存”按钮；删除设置页“重新检测状态”按钮；全局“隐藏双开应用角标”只保留在设置页，分身编辑页改为按分身的“隐藏此分身角标”设置。已知限制：HyperOS 4 桌面按包名加载主题图标，分身自定义图标、后台任务卡片标题/图标仍显示主应用；桌面按应用隐藏角标尚未适配（全局开关有效）。手机未连接，本候选包未做最终真机验证。
>
> **v2.0.22（内部测试包，未发布）**：修复「隐藏双开角标」开关无效（`/data/user_de` 挂载命名空间问题，改用 `su -M` 全局写入并回读校验）；修复桌面原有分身快捷方式被写回主应用名称（新增 `libtitlenative.so`：运行时扫描桌面 AArch64 指令特征，为 Dart 标签解析、item serializer 与 Activity label bridge 打补丁）；移除无效的自定义快捷方式「添加到桌面」入口并清理旧动态快捷方式；移除列表/编辑页的「分身 999」「分身用户 999」字样。在 Redmi K80 Pro / HyperOS 4 / Android 17 实测：主应用 777、分身 888，重启后保持，分身角标隐藏。后续因发现 native 扫描崩溃和界面调整，未发布到 dist。
>
> **v2.0.21**：真机日志确认桌面启动时会把分身快捷方式标题/图标写回主应用、且桌面进程未加载模块 Java 部分；改为由模块 App 发布「自定义分身快捷方式」（显示分身名称与图标，点击经透明入口 + Root 直接启动分身）。保存并应用/恢复默认后同时重启系统桌面、智能助理与安全服务，刷新侧边栏图标。**（v2.0.22 已移除自定义快捷方式方案，此节仅作历史记录。）**
>
> **v2.0.20**：恢复并重做「隐藏双开应用角标」开关（桌面数据目录标记 + native 素材 Hook）；桌面刷新改为真正的 LauncherApps 包变更回调（主用户 + 分身 999）；桌面进程新增独立日志。**真机验证表明该回调仍改变不了桌面自己快捷方式的标题同步，分身快捷方式改由 v2.0.21 解决。**
>
> **v2.0.19**：继续优化分身：配置变化后通知系统桌面刷新受影响应用，列表增加「分身 999」标签/副标题/搜索/排序，编辑页顶栏显示分身用户；角标隐藏继续关闭。
>
> **v2.0.18**：按要求暂时隐藏「隐藏双开应用角标」功能（入口与后台角标 Hook 均关闭，代码保留）；保留底栏渐隐/渐显、恢复默认留在编辑页、移除显示系统应用开关与桌面 Hook 早安装。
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

- **APK**：[下载 V2.1.0 Beta](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.1.0-beta)（`HyperIconName-v2.1.0-beta.apk`，作为 GitHub Pre-release 附件发布，不提交进 Git 仓库；校验和见 Release 说明）
- **源码**：`app/`（Miuix UI + ModernHook + ThemeIcons）、`xposed-stub/`（API 102 编译桩）
- **native 库**：`app/src/main/cpp/badge_native.c`（角标素材隐藏）、`app/src/main/cpp/titles_native.cpp` + `titles_patterns.h`（桌面分身标题/图标补丁）
- **图标预览**：`docs/icon.png`
- **源码包**：`dist/HyperIconName-V2.1.0-source.zip`（本仓库未附带，源码已直接托管在本仓库）
- **更新日志（Beta 版）**：[v2.1.0-beta Release 说明](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.1.0-beta)

## v2.0.24：后台任务卡片标题/图标、桌面分身图标、应用信息图标的未验证适配（本地候选）

> **状态**：本地构建与静态校验全部通过；**手机未连接（`adb devices` 为空），本候选包没有安装到手机，也没有做任何真机验证**。下面标记“待验证”的修复是依据已有真机日志、设备 framework/launcher 反汇编和参考实现做出的改动，效果必须等真机确认，不能当作已修复结论。版本号 `versionCode 26 / versionName 2.0.24`。

### 1. 后台任务（最近任务）卡片标题/图标（待真机验证）

- 已有真机证据：桌面 `RecentsTaskLoader` 在 `taskDescription.label` 非空时记录 `source=TASK_DESCRIPTION`；`TaskDescription` 带内存图标时记录 `decodeTaskDescriptionIcon invoked, size=...`。v2.0.23 中克隆任务（`userId=999`）的 `taskDescription` 没有 label/icon，桌面只能回退到按包名的主应用信息，于是两张微信卡片都显示 777/主应用图标。
- 新增：`ModernHook` 在 system_server hook `ActivityTaskManagerService.getRecentTasks(III)`；返回 `ParceledListSlice` 后遍历 `RecentTaskInfo`（`TaskInfo.userId` 为 991..999），按 `key(pkg,user)` 读取自定义名称与图标，写入 `taskDescription` 的 label 与 `Icon.createWithBitmap` 内存图标。只改返回对象，不改任务本身、不改包身份、不改启动路径。
- 图标在 system_server 内从上架的自定义位图裁切/缩放为 128×128（避免多分身时 Binder 事务过大），不使用 MIUI `IconCustomizer`。
- 真机验证点：打开最近任务，两张微信卡片应分别显示 777/888 与各自图标；桌面日志应出现 `source=TASK_DESCRIPTION title=888` 和 `decodeTaskDescriptionIcon invoked`；`/data/system/iconname/hook.log` 应出现 `recents task user=999 pkg=com.tencent.mm label=888 icon=true`。如果桌面仍回退 `RES_ACTIVITY_LABEL`，说明 recents 还有按包名覆盖的路径，需要继续查 Rust `task_description.rs`。

### 2. 桌面分身自定义图标（待真机验证）

- 已确认：桌面图标缓存 key 是 `<icon_package>_<component_class>_<user>_icon`（日志可见 `com.tencent.mm_com.tencent.mm.ui.LauncherUI_999_icon`），桌面是分用户的；图标被主应用主题图覆盖发生在“按包名取主题图标”的层。对 `libapp_launcher.so` ItemInfo 调试格式代码的逆向确认：DTO `0x60` 是 `icon_package`（`0x30` 是 title，`0x200/0x204` 是 `user_handle`）。
- 新增：App 发布 `iconname-clone-icons.tsv`（每行 `包名<TAB>用户`，仅包含有独立自定义图标的分身）；`libtitlenative.so` 在 item serializer 中对表内克隆项把 `icon_package` 槽替换为 `包名@用户`（不释放旧字符串）；`ThemeIcons` 不再跳过分身 key，把分身自定义图写入 `/data/system/theme/icons` 的 `res/drawable-xxhdpi/包名@用户.png`。
- 升级路径：主题包 stamp 增加 `v2:` 前缀；v2.0.24 首次打开 App 时先发布 icon TSV，再触发一次主题包重写（会重启桌面），保证旧用户已有的两张自定义图都能补进新包。之后仍按 stamp 跳过。
- 安全/回滚：若主题包写入失败，`applyIconsAndRestart` 会写空 icon TSV 收回 `icon_package` 映射。真机若发现桌面图标缺失或点击异常，可删除 `/data/user_de/0/com.miui.home/files/iconname-clone-icons.tsv` 并重启桌面，恢复 v2.0.23 的按包名行为（主题包里的 `@用户` 条目不再被引用）。
- 真机验证点：桌面 888 应显示分身自己的图、主应用 777 不变；桌面日志 `IconCacheV2 ... com.tencent.mm@999_com.tencent.mm.ui.LauncherUI_999_icon`、`IconDrawableWidget initState pkg=com.tencent.mm@999`；`iconname_titles_native.log` 出现 `item icon_package user=999 pkg=com.tencent.mm icon_pkg=com.tencent.mm@999`；点击分身 888 仍应进入 user 999 的分身实例（`dumpsys activity recents` 新任务 `userId=999`），不能落到主微信。若主题图标解析要求已安装包列表，合成包名可能取不到图，需要改用 native 图标 Hook。

### 3. 应用信息页分身图标（待真机验证）

- `ApplicationPackageManager.loadUnbadgedItemIcon` 会先调用 `ThemeManagerStub.getDrawable(pm, packageName, itemName, iconRes, appInfo)` 按包名套主题图标，返回非空就不再走 `PackageItemInfo` 图标；这会让分身 appInfo 复用主应用的 `com.tencent.mm.png`。
- 真机 `activities_titles.txt` 显示分身「应用信息」页是 `com.miui.securitycenter/com.miui.appmanager.ApplicationsDetailsActivity`（不是 AOSP Settings 的 `InstalledAppDetails`）。模块作用域包含 `com.miui.securitycenter`，所以新增的客户端 Hook 有机会在安全服务进程生效；若仍不生效，需要抓安全服务进程的 `hook.log`/`logcat` 判断它实际走的是 `LauncherActivityInfo`、`PackageItemInfo`、`ThemeManagerStub` 还是别的图标 API。
- 新增：`ModernHook` 在客户端进程 hook `ThemeManagerStub.getDrawable`；仅当第 5 个参数 `appInfo.uid/100000` 是克隆用户且该 `包名@用户` 自己保存了图标时，直接返回分身自定义图；否则走原实现。`LauncherActivityInfo.getBadgedIcon`、`LauncherActivityInfo.getIcon` 等原有按用户 Hook 保留。
- 真机验证点：从桌面长按分身 888 → 应用信息，头像/图标应为分身自己的图；`hook.log` 出现 `ThemeManagerStub.getDrawable com.tencent.mm@999`。如果仍显示主应用图，需要在真机抓 Settings/安全服务实际调用的图标 API（可能 appInfo 不是克隆用户或走了另一条主题路径）。

### 4. 桌面按分身隐藏角标（仍未实现）

- 编辑页「隐藏此分身角标」仍只对加载模块 Java 的界面（`LauncherActivityInfo.getBadgedIcon` 等）生效；桌面 native 角标素材是全局的 `AAssetManager` 替换，目前仍只受设置页全局开关控制。
- `titles_native.cpp` 重新保留了**仅测试用**的 `iconname-test-user-zero` 开关（文件存在时把 `com.tencent.mm` user 999 的 DTO `user_handle` 清零，用于验证是否能让桌面去掉角标、以及是否破坏分身启动）。正常使用不会触发；它不是正式功能，验证结果出来前不要把正式包建立在它上面。测试后必须删除该文件。

### 5. 构建与静态校验

- 构建：`:app:assembleRelease` BUILD SUCCESSFUL（`tools/gradle-build63.log`，6m41s）。
- APK：`dist/HyperIconName-v2.0.24.apk`（5,439,058 字节，SHA256 `94796e91f0fee867d6bb85971917f985e48e31361872f8bd8fac9d344f0e391d`）。
- 静态校验：`research/verify_v2024.py` 全部通过（versionCode 26 / 2.0.24；21 个原有 Hooker + recents + ThemeManagerStub = 23 个 Hooker；`libtitlenative.so` 712,008 字节、LOAD 16KB 对齐；`libbadgenative.so` 13,488 字节；v2 签名；`zipalign -c -P 16 -v 4`）。输出见 `research/v2024/verify_v2024_output.txt`。
- 未做真机验证的项目：以上全部。手机连接后请先覆盖安装 `dist/HyperIconName-v2.0.24.apk`，完整重启一次，打开一次 App，再按 `HANDOFF.md` 的验证清单逐项检查。

## v2.0.23：修复桌面标题库扫描崩溃；整理角标开关与编辑页（本地候选，未做最终真机验证）

> **状态**：代码和本地构建已完成，静态校验通过；用户选择暂不连接手机，因此 v2.0.23 包尚未在手机上做最终安装验证。下面的真机结论来自 v2.0.22 内部测试包和 19:15 的修复构建（与 v2.0.23 使用同一套安全读取实现）。

### 1. 修复桌面进程在 native 扫描时崩溃

- 真机 tombstone（2027-01-01 18:58:10，桌面进程 5980）显示 `SIGSEGV (SEGV_MAPERR) fault addr 0x7bd60db000`，调用栈 `libtitlenative.so scan_layout+508`。对应指令是读取候选映射起始地址的 ELF 魔数（`ldr w8,[x19]`，地址 `0x...b000` 为页边界）。
- 根因：模块安装后桌面进程重载时，`/proc/self/maps` 中的 APK/库映射会变化；扫描线程直接解引用映射起始地址，映射被移除时整个桌面进程崩溃。旧版还把“发现多个 launcher 库映射”直接当致命错误。
- 修复：候选 ELF 魔数和运行时指令校验改用 `process_vm_readv`（失败返回错误而不是崩溃）；映射被替换、读取失败或出现多个候选时不再继续解引用，而是跳过并重试，最多约 20 秒，只在一个稳定映射上安装补丁。ABI/特征不匹配仍安全拒绝（`scan refused: ...`），不会乱打补丁。
- 验证：修复构建（含相同安全读取逻辑）安装后重启桌面，19:15 新进程 6202 成功记录 `clone labels resolve through LauncherApps with actual users`、`runtime titles installed`，随后进程保持存活，无新 tombstone。最终 v2.0.23 包未在手机上安装验证。

### 2. 界面调整

- 删除分身编辑页顶部重复的「保存并应用 / 仅保存」按钮，只保留底部「保存并应用」「仅保存配置」和输入法「完成」保存。
- 删除设置页「应用更改」卡片里的「重新检测状态」按钮（顶栏刷新图标仍保留）。
- 全局「隐藏双开应用角标」只放在设置页「双开应用」；分身编辑页不再出现全局开关，改为按分身的「隐藏此分身角标」。
- 按分身的隐藏开关保存在 App 的 `b_<包名>@<用户>` 偏好中，并随配置发布为 `Settings.Global/iconname_config` 的 `badgeHidden` 数组；「恢复默认」会同时清除该分身的隐藏设置。Java `LauncherActivityInfo.getBadgedIcon` 会按该数组对分身去掉角标。
- **限制**：HyperOS 4 桌面角标由 native `AAssetManager` 拦截公共 xspace 素材实现，目前只能全局隐藏（设置页开关）；编辑页的按分身开关尚不能在桌面生效（桌面按应用隐藏待后续 native 适配）。当前 App 界面文案已标注这一点。

### 3. 已知限制（来自真机反馈，本轮未修复）

- **桌面/应用信息/后台任务的分身图标仍显示主应用图标**：真机截图确认桌面分身 888 的图标与主应用 777 使用同一张主应用自定义图标；应用信息与后台任务同理。HyperOS 4 桌面进程 `com.miui.home` 不加载模块 Java 部分（没有 `iconname_hook.log`），且桌面按包名缓存/加载主题图标包；模块的 Java `getIcon` 等 Hook 无法在桌面进程生效。要按分身独立图标，需要桌面 native 图标补丁（类似 `libtitlenative.so`）。
- **后台任务（最近任务）里分身卡片仍显示主应用标题和图标**：`dumpsys activity recents` 确认有 `userId=999` 的微信任务（#698）和 `userId=0` 的微信任务（#696），但桌面 recents 日志显示 `IconDrawableWidget ... pkg=com.tencent.mm cacheHit=true`，两张卡片都显示 777 和主应用图标；后台任务用的是按包名的主应用信息，尚未按任务用户区分。分身名称在桌面图标和应用信息内已生效（用户实测）。
- **给桌面的 native 标题补丁仍然是特征匹配**：当前只适配 HyperOS 4 桌面 8.01.02.9262（`libapp_launcher.so` / `libapp.so`）的指令特征。桌面更新后若不匹配，会记录 `scan refused: ...` 并安全跳过，需要重新适配。当前匹配成功日志见 `iconname_titles_native.log`。

本轮没有修改源码去硬套未经验证的桌面图标/后台任务 Hook，以免引入闪退或错误显示。

## v2.0.22（内部测试包，未发布）：真机修复双开角标开关与分身标题；移除自定义快捷方式和「分身 999」

真机验证环境：Redmi K80 Pro（miro），HyperOS 4 / Android 17，系统桌面 8.01.02.9262（versionCode 801029262），KernelSU + LSPosed。2027-01-01 多轮真机测试。v2.0.22 曾作为内部测试包安装验证；后续发现 native 扫描崩溃并追加界面调整，因此没有发布，最终候选见上方 v2.0.23。

### 1. 隐藏双开角标开关无效（已修复）

- **根因**：Android 17 的 App 挂载命名空间里 `/data/user_de` 是私有 tmpfs。App 用普通 `su` 写 `/data/user_de/0/com.miui.home/files/iconname_badge_hidden` 时写进了假目录；`cat` 读到的也是假目录里的 `1`，所以 App 误判成功。桌面进程看到的是全局 `/data/user_de`，读不到标记，native 日志一直是 `enabled=0 flag=0`，角标仍在。
- **修复**：新增 `RootShell.execGlobal()`，使用 KernelSU 支持的 `su -M -c` 在全局挂载命名空间执行；`syncBadgeFlag` 改用它写/删标记，并通过 `/proc/1/root/data/user_de/...` 在全局视图回读校验（失败会重试兜底并写日志）。`exportReport` 也改用 `execGlobal`，排查报告新增 `-- sidebar services --` 等段。
- **验证**：重启手机后标记文件真实存在（内容 `1`，owner `u0_a150`，22 字节），`iconname_badge_native.log` 出现 `enabled=0 flag=1`、`hide xspace asset`，桌面分身黄色角标消失。设置页/分身编辑页切换开关会同步写/删该标记。

### 2. 桌面原有分身快捷方式被写回主应用名称（已修复）

- **根因**：桌面 `warmUpDualAppIcon` 期间会调用 `getActivityInfo(com.tencent.mm/.ui.LauncherUI, flags=269221888, user=0)`，随后用**主用户**的标签覆盖分身快捷方式标题。主应用和分身的调用参数、调用者完全相同，系统框架层无法区分；按 uid 或参数在 `system_server` 改会把主应用也改错。直接改桌面数据库（标题/图标/`profileId` 等）也会在几毫秒内被桌面重写或删除重建，均已在真机验证无效并还原。
- **修复（v2.0.22 最终方案）**：新增 native 库 `libtitlenative.so`，由 LSPosed `native_init` 加载进桌面进程；运行时读取桌面 `libapp_launcher.so` / `libapp.so` 的 AArch64 指令特征（不依赖固定地址），匹配成功才安装：
  1. **Dart `_resolveActivityLabel` 补丁**（`libapp.so`）：让用户 991..999 的分身改走 `LauncherApps(实际用户)` 路径，不再走“主用户/owner 资源”路径；由系统 Hook 按真实用户返回分身自定义名称。这是根治点，`warmUpDualAppIcon` 不再把标题覆盖成主应用名；
  2. **item serializer 补丁**（`libapp_launcher.so`）：把克隆用户 item 的 title/label 槽位替换为自定义名称；
  3. **Activity label bridge**（`libapp_launcher.so`）：对克隆用户的 label 结果再按名称表替换。
- **名称表**：App 每次发布配置（保存、启动同步、恢复默认）都会把分身自定义名称经 `su -M` 写到桌面真实 files 目录的 `/data/user_de/0/com.miui.home/files/iconname-clone-names.tsv`，每行 `包名<TAB>用户<TAB>名称`（当前为 `com.tencent.mm<TAB>999<TAB>888`），并回读校验长度。native 按文件状态刷新缓存；没有名称表时 title 钩子直接放行，但 Dart 标签补丁仍会安装，因此清空自定义名后分身也会解析回自己的标签。
- **验证**：`iconname_titles_native.log` 出现 `clone labels resolve through LauncherApps with actual users`、`runtime titles installed`、`item title user=999 pkg=com.tencent.mm title=888`、`activity title user=999 pkg=com.tencent.mm title=888`；桌面重启后 `updateItem id=311 title=777` 不再出现；桌面截图主微信仍为 **777**、分身显示 **888**，多次重启保持。
- **限制**：补丁绑定当前桌面版本的指令特征。HyperOS 桌面更新后若特征不匹配，日志会记录 `scan refused: ...` 并安全跳过（不安装、不崩溃），此时分身会回到系统默认标题，需要更新特征表适配；请生成报告反馈。该补丁只处理 991..999 克隆用户且有名称表条目的应用。

### 3. 移除无效的「添加到桌面」自定义快捷方式（已移除）

- 删除 `CloneShortcutHelper.kt`、`CloneShortcutActivity.kt` 和 Manifest 中的透明入口 Activity；编辑页「添加到桌面」卡片、`requestCloneShortcut` / `onAddToHome` 等入口全部移除。
- App 启动时调用 `ShortcutManager.removeAllDynamicShortcuts()` 清理 v2.0.21 遗留的动态快捷方式；此后不再向桌面注入额外快捷方式，用户直接使用桌面原有的分身图标即可。
- 桌面 native 库仍为 `libbadgenative.so` 与新增的 `libtitlenative.so`，`native_init.list` 只有这两个库。

### 4. 移除列表/编辑页的「分身 999」字样（已移除）

- 移除 `CloneBadge`：“分身 999”标签、“分身用户 999”副标题、编辑页顶栏“分身用户 999”前缀与信息行均已删除。
- 应用列表的“原名”改用 `getPackageInfo(pkg, 0).applicationInfo` 取真实应用名（`getApplicationInfo` 会被模块改名 Hook 影响），再 `getApplicationLabel`。当前列表显示：主微信 **777**、分身 **888**，副标题均为 `原名 微信 · com.tencent.mm`，无“分身 999”字样（顶部统计“1 个分身”和搜索提示“分身”属于功能文案，保留）。
- “添加到桌面”卡片已从代码移除；列表“分身 999”移除已由真机截图确认。编辑页的最终样式在 v2.0.23 中继续调整（顶部重复保存按钮、全局角标开关已移除）。

使用步骤（当前候选 v2.0.23）：

1. 覆盖安装 `dist/HyperIconName-v2.0.23.apk`，完整重启手机一次（`system_server`/桌面的新 Hook 与 native 库需要重启加载）。
2. 打开一次 HyperIconName：会同步角标标记与分身名称表，并清理旧动态快捷方式；在应用列表点开分身（显示自定义名称的那一行，如 888）编辑名称/图标，点「保存并应用」。
3. 桌面会自动重启；等桌面加载完成后，原分身图标即显示自定义名称。如果桌面日志出现 `scan refused`，说明桌面版本特征暂未适配，请生成报告。
4. 隐藏双开角标：全局开关在设置页「双开应用」切换，桌面会重启；分身编辑页的按分身开关只保存设置，桌面按应用隐藏尚待适配。

## v2.0.21（已废弃）：用「自定义分身快捷方式」绕开桌面名称同步；保存后重启智能助理与安全服务刷新侧边栏

> **v2.0.22 已移除**：`CloneShortcutHelper.kt`、`CloneShortcutActivity.kt`、Manifest 入口与编辑页「添加到桌面」卡片均已删除；App 启动时会清理 v2.0.21 留下的动态快捷方式。以下仅保留作定位过程记录。

本轮把 v2.0.20 装到真机（Redmi K80 Pro / HyperOS 4 / Android 17）后，依据真机日志把分身快捷方式问题定位清楚：**系统侧改名是生效的，但 HyperOS 桌面在启动/重建快捷方式时会把应用分身快捷方式的标题和图标强制同步成主应用**，直接改桌面数据库字段也会在几毫秒内被桌面写回。因此不再和桌面自己的应用快捷方式硬碰，改为由模块 App 自己发布分身快捷方式。

真机日志证据（均为桌面自己的 `debug_log/launcher.log`）：

- 配置里主应用是 `999`、分身是 `666`；`system_server` Hook 正常命中：`LauncherActivityInfo rename com.tencent.mm u=0 -> 999`、`u=999 -> 666`。
- 桌面 `load_apps` 对分身用户 999 也能拿到 `666`，但桌面 `favorites` 里原有的分身快捷方式（`id=303`，`intent ... i.profile=999`）在启动时被桌面自己改写：`processItem ... id=303 title=666` 后 8ms，紧接着 `updateItem id=303 title=999`。
- 桌面新建分身快捷方式（`id=310`）时也出现过 `title=666`，6ms 后立即被 `updateItem id=310 title=999` 覆盖——这就是“名称短暂生效又变回去”的来源。
- 桌面进程没有加载模块的 Java 部分（没有桌面侧 `iconname_hook.log`），只加载了 native 角标库；LSPosed 作用域已确认包含 `system`、`com.android.systemui`、`com.android.settings`、`com.miui.securitycenter`、`com.miui.notification`、`com.miui.home`，**不是漏选作用域**。
- 直接改桌面数据库的 `title`/`label`/`profileId`/`iconPackage`/组件等字段，都会被桌面启动时覆盖或删除重建（测试已完整备份并全部还原）。

本版改动：

- **新增「自定义分身快捷方式」**（`CloneShortcutHelper.kt` + `CloneShortcutActivity.kt`，Manifest 注册透明入口）：
  - 模块 App 用 `ShortcutManager.setDynamicShortcuts` 为每个分身发布动态快捷方式。标题取“已保存的分身名称”（没有设置则用分身应用自身名称），图标取“已保存的分身图标”（没有设置则用 LauncherApps 提供的分身图标）。
  - 分身编辑页底部新增「添加到桌面」卡片：先保存当前名称/图标，再点「添加到桌面（分身名称和图标）」，会调 `requestPinShortcut` 让桌面弹出“添加”确认。
  - 如果桌面不支持/没有弹窗，可长按桌面上的 **HyperIconName** 图标，在快捷方式菜单里把分身快捷方式拖到桌面（应用启动时也会重新发布动态快捷方式）。
  - 点击快捷方式 → 透明 `CloneShortcutActivity` → 用 Root 执行 `am start --user 999 -n <LauncherApps 返回的启动组件>` 直接启动分身用户里的应用；失败会 Toast 提示确认 Root 授权。该 Activity 只接受 LauncherApps 校验过的启动组件，不能用来指定任意组件。
  - 新快捷方式不经过桌面“应用快捷方式”的名称同步路径，因此可以稳定显示分身名称和图标；桌面原来的分身图标仍会被系统显示成主应用名称，**请在添加新快捷方式后长按移除原来的分身图标**。
  - 快捷方式使用保存时的名称和图标；之后改名/换图标，请先保存并应用，再重新点「添加到桌面」（或从长按菜单重新拖入）。
- **保存后刷新侧边栏图标**：修改名称/图标后点「保存并应用」或「恢复默认」，除写入主题图标并重启系统桌面外，还会结束并让系统自动重启「智能助理」(`com.miui.personalassistant`) 与「安全服务」(`com.miui.securitycenter`，含 `:ui`、`.remote`、`.power` 等进程)。它们缓存的全局侧边栏图标会随进程重启刷新，不重启就仍显示旧图标。“仅保存配置/仅保存”只写配置，不会重启这些进程。
- 排查报告：`app=2.0.21`，新增 `sidebar services` 进程列表。

使用步骤：

1. 覆盖安装 `dist/HyperIconName-v2.0.21.apk` 后完整重启手机一次；确认 KernelSU 已给 HyperIconName Root 授权（点击新快捷方式启动分身需要 Root）。
2. 在 HyperIconName 里进入分身应用的编辑页，设置分身名称/图标，点「保存并应用」。
3. 在同一编辑页的「添加到桌面」卡片点「添加到桌面（分身名称和图标）」；系统弹窗点「添加」。
4. 若没弹窗或没添加上：长按桌面上的 HyperIconName 图标 → 在快捷方式菜单里选择分身名称 → 拖到桌面。
5. 长按移除桌面原来由系统创建的分身图标。
6. 之后用新的分身快捷方式启动分身；主应用图标不变。

限制：原来由系统为分身自动生成的图标（应用列表里的“分身 999”）依然无法稳定改名，v2.0.21 用新的自定义分身快捷方式替代它。本轮只做了构建与静态校验，没有真机验证。

## v2.0.20：恢复并重做隐藏分身左下角角标；用真正的 LauncherApps 回调修分身桌面快捷方式

> 后续验证（v2.0.22）：本节“用真正的 LauncherApps 回调修分身桌面快捷方式”在真机上仍未成功——桌面确实收到了包变更回调并刷新了应用列表，但它启动时仍会把自己的分身快捷方式标题/图标写回主应用。该方案已由 v2.0.22 的桌面 native 标题补丁取代（v2.0.21 的自定义快捷方式方案也已在 v2.0.22 移除）。

本轮在真机（Redmi K80 Pro / HyperOS 4 / Android 17，v2.0.19）上只读读取了 `hook.log`、LSPosed 配置库、桌面 `debug_log/launcher.log`、桌面布局数据库与桌面截图，确认了两个事实：

- 系统侧改名/图标其实已经正确：`system_server` 的 `LauncherActivityInfo` Hook 对 `u=0` 返回 `999`、对 `u=999` 返回 `777`；桌面 `load_apps` 日志也显示 `user_id 999 ... get_label 777`。
- 但桌面把快捷方式写成了主应用的样式：`favorites` 里分身的 `id=303`（`intent ... i.profile=999`，`userHandle=999`）标题被写回 `999`，桌面图标也显示主应用的图标。桌面只处理了一条系统对 `com.mi.health` 的 `PACKAGE_CHANGED`，我们之前发的 6 条定向广播没有进入桌面的 `LauncherApps` 回调。

本版改动：

- **隐藏分身左下角角标开关恢复**：设置页 →「双开应用」和分身编辑页里的「隐藏双开应用角标」开关重新显示（全局开关，默认关闭）。
- **角标 Hook 不再依赖启动时序**：
  - App 切换开关时用 Root 写入/删除桌面数据目录标记文件 `/data/user_de/0/com.miui.home/files/iconname_badge_hidden`；每次打开 App 也会把本地设置同步到这个标记文件，升级/重启后状态保持。
  - 桌面进程的 native `libbadgenative.so` 在每次打开 `ic_corp_icon_xspace*` 素材时读取该标记文件，不再等 `Application.onCreate` 才拿到开关；同时保留 Java 设置作为兜底。
  - native `AAssetManager` Hook 在 `native_init` 或首次 `setEnabled` 时安装，失败可重试；不再出现“安装了 Hook 但拿到的是旧开关”的情况。
  - 新增 native 日志 `/data/user_de/0/com.miui.home/files/iconname_badge_native.log`，记录 `native_init`、Hook 安装、素材打开与替换。
- **桌面快捷方式刷新改走真正的 LauncherApps 回调**：
  - `system_server` 侧保存 `LauncherAppsImpl` 实例，直接调用它自己的 `MyPackageMonitor#onPackageChanged(pkg)`（临时设置 `mChangingUserId`），触发桌面注册的 `IOnAppsChangedListener.onPackageChanged(user, pkg)`；对主用户 0 和分身用户 999 分别发送。
  - 如果 Android 17 里 `MyPackageMonitor` 的私有方法/字段改名或 profile 过滤没命中，则直接遍历 `LauncherAppsImpl.mListeners`，对每个 `IOnAppsChangedListener` 调用 `onPackageChanged(user, pkg)`；分身 999 还会额外直发一次。旧定向广播保留为最后兜底。
  - 配置变化后在约 1.2s、4.0s、8.0s、12.0s 各发送一次，覆盖“保存后重启桌面”的窗口。
  - 目标包名/用户从配置 key（`包名`、`包名@999`）以及恢复默认前出现过的旧 key 中收集，恢复默认也会通知到分身用户。
- **桌面进程框架 Hook 多次重试**：除了 `onModuleLoaded`，桌面进程在 `onPackageLoaded`/`onPackageReady` 收到 `android`、`system`、`com.miui.home` 时也会再次尝试安装框架 Hook；避免 onModuleLoaded 太早或桌面包没有 classes.dex 时整条 Hook 链静默失效。
- **桌面进程诊断日志**：桌面 uid 无法写 `/data/system/iconname/hook.log`（root:system 0644），现在桌面进程把模块日志写到 `/data/user_de/0/com.miui.home/files/iconname_hook.log`；报告新增桌面 Hook 日志、native 角标日志、标记文件、桌面 `launcher.log` 关键片段。
- **排查报告**：`app=2.0.20`，包含 `badge flag`、桌面 `badgenative`/`com.miro.iconname` 的 maps、桌面 Hook 日志与桌面自己的 `launcher.log` 过滤段。

使用前提：覆盖安装 v2.0.20 后**完整重启手机一次**；隐藏角标需要 KernelSU 授予 Root（用于写桌面数据目录标记文件），切换后会自动重启桌面。若分身桌面快捷方式仍显示主应用名称/图标，请在「关于 → 反馈与建议」生成报告；报告里的 `launcher hook log` 与 `launcher debug log (filtered)` 可以直接看出桌面是否收到 `onPackageChanged(user=999, com.tencent.mm)` 以及是否命中 `LauncherActivityInfo.getLabel/getIcon`。

## v2.0.19：继续优化应用分身（桌面刷新通知 + 列表/编辑页区分）

- **桌面刷新通知**：配置发布后，`system_server` 里的内容观察器会在约 1.2 秒后向系统桌面（`com.miui.home`）发送受影响包的 `ACTION_PACKAGE_CHANGED` 广播，并在约 3.5 秒后再补发一次，覆盖“保存后重启桌面”的时机，促使桌面重新读取应用名称/图标、清理缓存（同时纳入被删除/恢复默认的旧包名）。
- **列表区分分身**：应用列表里分身条目会显示「分身 999」标签，副标题增加「分身用户 999」；主应用与分身同名时排序稳定地把主应用放在前面。
- **搜索与编辑页**：搜索支持关键词「分身」和 `包名@999`；进入分身编辑页时顶栏标题为「编辑分身应用」，副标题显示分身用户。
- **排查报告**：新增 `launcher IconName logcat` 段，汇总桌面进程的框架 Hook、`LauncherActivityInfo` 命中与刷新广播日志。
- 双开角标隐藏功能保持关闭（v2.0.18 已隐藏入口并关闭后台 Hook）；「显示系统应用」开关保持删除。
- 覆盖安装 v2.0.19 后建议**完整重启手机一次**；本轮只做本地构建和静态检查，没有真机验证。
## v2.0.18：暂时隐藏「隐藏双开应用角标」功能

- 按要求把双开角标隐藏功能整体关掉：
  - 设置页的「双开应用」开关和分身编辑页的「隐藏双开应用角标（全局）」开关都不再显示；
  - 后台角标 Hook（native 素材替换与 Java 徽章 Hook）也关闭，不再加载 `libbadgenative.so`；
  - 相关代码保留在仓库中，后续修好再重新开启。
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

> **V2.1.0 Beta 提示**：覆盖安装不会重置已保存的名称/图标。安装后请打开一次 App 授予 Root，再完整重启手机。最终 Beta 包只做了静态校验，侧边栏 `w0.r/w0.s` 与移除自动节流尚未在最终包真机复测。

1. **安装 APK**。它和旧版同包名、同签名（`com.miro.iconname`），可以直接覆盖升级。
   - 手机点开 APK 安装；若 MIUI 阻止，可连 ADB 用 root 安装：

     ```sh
      adb push HyperIconName-v2.1.0-beta.apk /data/local/tmp/
      adb shell su -c "pm install -r -g /data/local/tmp/HyperIconName-v2.1.0-beta.apk"
     ```

2. **先打开一次「HyperIconName」**，允许 KernelSU 的 Root 授权。让它在后台把配置发布到系统（约 1 秒）；状态卡片应显示「Root 已授权」。

3. **LSPosed → 模块 → HyperIconName**：
   - 开启模块；
   - 作用域由模块固定声明（`staticScope=true`）：**系统框架**（`system`）、**android**（`android`）、**系统界面**（`com.android.systemui`）、**设置**（`com.android.settings`）、**手机管家**（`com.miui.securitycenter`）、**通知管理**（`com.miui.notification`）、**系统桌面**（`com.miui.home`）。
   - 如果 LSPosed 仍显示作用域勾选，请确认以上都勾选，尤其是系统桌面；桌面进程会加载 `libbadgenative.so`（角标）和 `libtitlenative.so`（分身标题/图标代理与名称），所以系统桌面必须在作用域内。
   - HyperOS 4 桌面本身没有 `classes.dex`，也不加载模块 Java 部分；桌面名称由 system_server 的名称副本 + native 标题库修复，角标由 native 角标库处理。设置、SystemUI 等普通进程仍走 Java Hook。
   - 新版入口是 `libxposed API 102`，模块详情里应显示 modern / API 102，而不再是 legacy。若仍显示旧标记，重启一次手机。

4. **重启手机**。第一次启用/从旧版升级后必须重启，`system_server`、SystemUI 和系统桌面的新 Hook 才会加载；桌面还会加载 `libtitlenative.so` 与 `libbadgenative.so`。

5. 打开「HyperIconName」：
   - 顶部状态卡片应显示「**系统框架已就绪**」；
   - 在「应用」里选目标应用 → 填新名称 / 选图标（自动居中裁成 256×256）→ 点 **「保存并应用」**；
   - 保存后会发布配置并同步主题图标；同一个可启动分身最多会分配一个无入口的代理包（固定 16 个代理包），App 会从内置资源安装尚未安装的代理包，并写入 `/data/user_de/0/com.miui.home/files/` 下的名称/图标映射表。
   - 分身编辑页的「隐藏此分身角标」会按分身保存；设置页的「隐藏双开应用角标（Beta 版）」是全局开关。切换后会重写桌面图标并重启桌面，不自动节流。
   - 「恢复默认」会清除名称、图标和形状等设置；恢复操作留在编辑页并使用当前的「写入图标并重启作用域」流程。

6. 应用生效后：桌面名称、主应用图标和分身名称/图标由主题图标包与 native Hook 生效；通知、设置、手机管家等处的变化依赖固定作用域，部分列表需要重新打开应用或重启系统界面才刷新。Beta 的功能、测试范围与限制见顶部更新说明、下方「注意与已知边界」和 Release 说明。

## 特性

- **改名**：`system_server` 里改写 `LauncherAppsService$LauncherAppsImpl` / `IPackageManagerBase` 返回给桌面的副本（`nonLocalizedLabel`，并按记录用户对齐 UID）；HyperOS 4 桌面进程不加载模块 Java Hook，桌面名称由服务端副本 + native `libtitlenative.so`（Dart 标签解析 + item serializer + Activity label bridge）提供；其它加载模块的进程由 Java `LauncherActivityInfo.getLabel` / `PackageManager.getApplicationLabel` 等 Hook 按用户读取名称。
- **桌面图标**：主用户图标由 App 写入 `/data/system/theme/icons`，按当前主题轮廓裁切。V2.1.0 Beta 为每个可启动分身分配无入口代理包（最多 16 个）：`libtitlenative.so` 把分身 item 的 `icon_package` 指向代理包，`ThemeIcons` 使用分身自己的自定义图或该分身用户下的应用图标生成主题图标，并按全局/该分身的 `badgeHidden` 决定是否烘焙 `ic_corp_icon_xspace.png` 角标；启动 intent 与用户仍保持 999。见顶部 Beta 真机确认说明与下方测试范围。
- **分身名称/图标/最近任务**：`LauncherActivityInfoInternal` 记录用户 999 时，服务端副本和按用户名称查询使用 `包名@999`；桌面 native `libtitlenative.so` 配合 `/data/user_de/0/com.miui.home/files/iconname-clone-names.tsv` 修复标题。分身图标走代理包，应用信息/侧边栏由安全服务中的 `w0.c~k`、`w0.r`、`w0.s` Hook 按 `pkg_icon_xspace://` 返回，最近任务由 `system_server` 的 `getRecentTasks` 写入 `TaskDescription` 标题与 128px 图标；作者更新说明称最近任务标题/图标已在真机确认。
- **隐藏双开角标**：设置页「隐藏双开应用角标（Beta 版）」为全局开关，分身编辑页「隐藏此分身角标」为按分身开关；桌面公共 xspace 角标素材整体隐藏后，由代理主题图标按全局/分身的 `badgeHidden` 决定是否烘焙角标。V2.1.0 Beta 移除了反复写入自动节流：每次切换都会重写主题图标并重启桌面。App 通过 `su -M` 在全局挂载命名空间写入标记并回读校验；最终 Beta 包对侧边栏 `w0.r/w0.s` 与移除节流仅做了静态校验。
- **系统内名称/图标**：通用 `PackageManager` / `PackageItemInfo` / `LauncherActivityInfo` 与 SystemUI `ExpandedNotification`、`AppIconsManager` Hook。
- **图标形状**：桌面图标始终按主题形状；「套用主题形状」开关控制通知/设置等处的图标。
- **恢复**：每个应用可点「恢复原图标」；模块另存了一份未写入前的原始主题底包，重置时不会残留旧的自定义 PNG。
- **现代 Xposed API**：全部配置通过 `Settings.Global` + `/data/system/iconname/` 共享，不再用 `XSharedPreferences` / `xposedsharedprefs`；不会触发 LSPosed 的 legacy 弃用提示。
- **关于页**：底部导航第三项「关于」，HBF 风格模块信息、可点击的反馈与建议（生成 `/sdcard/iconname_report.txt`）、使用说明，以及 Miuix / LSPosed / libxposed / Facet / hyperos-dual-badge-hider / MiAppXSpace-Magisk / AndroidX Compose / Kotlin / AOSP 的致谢。
- **悬浮底栏**：HyperOS 4 风格 48dp 紧凑胶囊底栏，带渐变遮罩（覆盖手势小白条）、渐变描边、阴影和弹簧指示器；可按住左右拖动切换标签；进入编辑页/弹窗时 220ms 渐隐，退出后渐显。
- **渐变遮罩**：顶部状态栏/顶栏与底部悬浮栏都渐渐过渡到页面背景色；内容可滚到顶栏下方渐渐淡出。
- **页面切换**：`HorizontalPager` 横向滑动；点标签或拖动底栏会平滑滑到对应页面，支持左右滑动内容切页。

## 注意与已知边界

- **V2.1.0 Beta 测试范围**：作者更新说明称桌面按分身独立隐藏角标、应用信息页分身图标与角标已真机确认；v2.0.25 的最近任务标题/图标也已在真机确认。**最终 V2.1.0 Beta 包只做了静态校验，侧边栏 `w0.r/w0.s` 与移除自动节流尚未在最终包真机复测**，请先备份再安装。
- **改名/图标在 v2.0.1（未开 R8）上通过 ADB 实测生效**：`hook.log` 有 `LauncherActivityInfo rename` / `PM.*` 命中记录。v2.0.6 起开启 R8 后 Hooker 回调被优化坏（v2.0.11 已修复：Hooker 实现类均有真正的 `intercept` 方法，`xposed-stub` 未打进 APK）。v2.0.13 的预测性返回动画已由用户确认；**2027-01-01 通过 ADB 只读日志确认 v2.0.19 主应用名称/图标已生效**。v2.0.20 改用真正的 LauncherApps 回调与桌面数据目录日志，真机验证表明桌面仍会把分身快捷方式写回主应用；v2.0.21 的自定义快捷方式方案已废弃。**v2.0.22 内部测试包验证（2027-01-01）**：重启手机后角标标记被桌面进程读到（native 日志 `enabled=0 flag=1`、`hide xspace asset`），桌面分身黄色角标消失；主微信 777、分身 888 在多次重启桌面后保持显示；列表“分身 999”字样清理已由真机截图确认，“添加到桌面”入口已从代码移除。**v2.0.22 内部测试期间还发现桌面标题库在重载时会崩溃，已在 v2.0.23 修复（修复构建真机加载成功，最终包尚未真机验证）。**
- **自动补写已在 v2.0.1 接入 `FileObserver`**；`hook.log` 里已看到 `theme icons changed, asked app to rewrite`，但完整“换主题 → 自动补回”仍未做一轮实测，如果没回来先手动点一次「写入图标并重启桌面」。
- **分身名称/图标**：名称通过服务端按用户副本 + 桌面 native `libtitlenative.so`（Dart 标签解析、item serializer、Activity label bridge）配合 `/data/user_de/0/com.miui.home/files/iconname-clone-names.tsv` 修复。图标通过最多 16 个无入口代理包和主题图标修复，应用信息/侧边栏由安全服务中的 `w0.*` Hook 返回，最近任务由 `TaskDescription` 修复。该 native 补丁依赖当前 HyperOS 4 桌面 `libapp_launcher.so` / `libapp.so` 的 AArch64 指令特征；桌面更新后若不匹配会记录 `scan refused: ...` 并安全跳过，需要重新适配。
- **双开角标隐藏（Beta）**：设置页全局开关为「隐藏双开应用角标（Beta 版）」，分身编辑页「隐藏此分身角标」为按分身开关。桌面公共 xspace 角标素材整体隐藏，角标是否显示由代理主题图标按全局/该分身的 `badgeHidden` 烘焙决定。App 通过 `su -M` 写入标记并回读校验；切换后会重写主题图标并重启桌面，不自动节流。更新模块后需完整重启手机。
- **主题图标与代理包**：主用户图标仍按包名写入主题包；分身图标通过代理包条目实现，最多支持 16 个可启动分身。图标必须是方形图片，建议满版；若主题包写入失败，App 会清空代理映射避免桌面显示错误图标。
- **不要同时用 Facet / HyperIconChanger / HyperChanger 改同一个应用**，避免两套图标写入互相覆盖。
- 系统桌面没有自己的 `classes.dex`，HyperOS 4 桌面进程不加载模块 Java 部分；v2.0.20 起桌面加载 `libbadgenative.so`（角标），v2.0.22 起加载 `libtitlenative.so`（分身标题/图标代理），因此系统桌面作用域必需。V2.1.0 Beta 的固定作用域还包含 `android` 与 `com.miui.securitycenter`，用于应用信息/侧边栏等 Hook。其它设置、SystemUI 等进程仍使用模块 Java Hook。也不要用 FabricatedOverlay / RRO 改 HyperOS 4 桌面图标。
- 不修改 APK、不写 `/system`、不刷 KSU 模块；停用 LSPosed 模块并重启可恢复。若图标被写坏，把主题切回默认再切回，或进入编辑页「恢复原图标 → 保存并应用」。
- `WRITE_SECURE_SETTINGS` 由 App 通过 Root 自动 `pm grant`；如果根授权弹窗没点允许，状态会显示 Root 未授权，保存也会失败，请重新打开应用授权。

## 排查

- 首页状态一直是「等待系统框架 Hook」：
  1. LSPosed 里确认已启用本模块，且**系统框架**、**android**、**手机管家**、**系统桌面**在作用域内（v2.0.16 起为固定作用域声明）；
  2. 必须完整重启一次手机（不是只重启桌面）；
  3. 看 `adb logcat -s IconName`，正常应有 `loaded process=... system=true`、`system_server hooks installed`、`active marker written`；
  4. 看 LSPosed 日志是否有 `IconName` 的 Hook 报错。
- 保存报「写入系统配置失败」：先在 KernelSU 里给「HyperIconName」Root；或者手动执行一次
  `su -c "pm grant com.miro.iconname android.permission.WRITE_SECURE_SETTINGS"`。
- 图标已写入但桌面没变：执行 `su -c "p=$(pidof com.miui.home); [ -n \"$p\" ] && kill -9 $p"`，等桌面重启；仍不行发我 `/data/system/theme/icons` 的 `unzip -l` 输出。
- 改完名称/图标要重启两遍才生效，或分身仍不生效：
  1. 确认安装的是 V2.1.0 Beta（`versionName 2.1.0-beta` / `versionCode 31`），并在覆盖安装后**完整重启手机一次**；如果 LSPosed 里仍显示作用域选择，确认**系统桌面** `com.miui.home`、**android** 与 **手机管家** `com.miui.securitycenter` 已勾选；
  2. HyperOS 4 桌面进程不加载模块 Java Hook，`/data/user_de/0/com.miui.home/files/iconname_hook.log` 不会生成；请用 Root 看 `/data/user_de/0/com.miui.home/files/iconname_titles_native.log`：正常应有 `clone labels resolve through LauncherApps with actual users`、`runtime titles installed`、`item title user=999 pkg=... title=...`。`scan refused: ...` 表示桌面版本特征未匹配；`timed out waiting for launcher libraries: ...` 表示没有找到稳定的库映射；两种情况都需要生成报告反馈；
  3. `/data/system/iconname/hook.log` 应有 `LauncherActivityInfo rename ... u=999`、`LauncherApps.getApplicationInfo ... -> ...` 或 `PM.*` 命中记录；`config loaded` 应包含 `names=... icons=... badgeHidden=...`；
  4. 若 `config loaded` 的 `names` 为 0，说明没点到保存（编辑页底部有「保存并应用」，输入法「完成」也会保存）；若没有服务端改名记录，确认作用域和重启；
  5. 分身名称表在 `/data/user_de/0/com.miui.home/files/iconname-clone-names.tsv`，每行 `包名<TAB>999<TAB>自定义名称`；没有就回 App 点一次「保存并应用」。表中的当前自定义名称若为空或没有该分身，native 不会替换名称，但 Dart 标签补丁仍会安装；
  6. 分身图标/角标仍异常时：确认代理包已安装（例如 `pm path com.miro.iconname.cloneicon1`），查看 `/data/user_de/0/com.miui.home/files/iconname-clone-icons.tsv`、`iconname-clone-names.tsv` 和 `/data/user_de/0/com.miui.home/files/iconname_badge_native.log`；重新打开 App 或点「写入图标并重启作用域」，再完整重启手机后复测。超过 16 个可启动分身时，代理图标/角标不保证覆盖全部。
## 构建（维护用）

需要 JDK 21、Android SDK Platform `android-37.2`、Build-Tools `37.0.0`、Gradle 9.6、AGP 9.5.3（AGP 9 内置 Kotlin；不要再用 `org.jetbrains.kotlin.android`）。

> 本仓库未包含 Gradle Wrapper、发布签名密钥、`dist/` 与 `research/`，需要自行安装 Gradle 9.6.0 并准备 `keys/iconname.keystore`；`tools/make_clone_proxies.py` 还会读取该签名密钥生成本地代理 APK。下方旧版命令中引用 `research/` 的生成、校验与发版步骤不在本源码包内。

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

### 编译 native 标题库（维护用）

需要同一套 NDK r27c（arm64-v8a）。`app/src/main/cpp/titles_patterns.h` 由 `research/gen_titles_patterns.py` 从 `research/miappxspace/NativePatterns.java`（MiAppXSpace-Magisk，MIT）生成，已随仓库提供。修改 `titles_native.cpp` 后在仓库根目录执行：

```powershell
$bin = "<ndk>\toolchains\llvm\prebuilt\windows-x86_64\bin"
& "$bin\aarch64-linux-android31-clang++.cmd" -shared -fPIC -std=c++17 -O2 -Wall -Wextra `
  '-Wl,-soname,libtitlenative.so' '-Wl,-z,max-page-size=16384' '-Wl,-z,common-page-size=16384' `
  -o app/src/main/jniLibs/arm64-v8a/libtitlenative.so app/src/main/cpp/titles_native.cpp `
  -static-libstdc++ -landroid -llog -pthread
```

`libbadgenative.so` 与 `libtitlenative.so` 都已随仓库放在 `app/src/main/jniLibs/arm64-v8a/`，`app/src/main/resources/META-INF/xposed/native_init.list` 同时列出两个库名；Gradle 构建 APK 时会打包进去，LSPosed 在桌面进程加载它们。

发布时用 `research/make_source_zip.py 2.0.23` 生成源码包，用 `research/verify_v2023.py` 做静态校验（版本、native 库、DEX 字符串、Hooker 数量、签名与 zipalign）。

## 许可

本项目代码：MIT（见 `LICENSE`）。界面使用 **Miuix**（Apache-2.0）；名称 Hook 与主题图标思路大量参考 **Facet**（MIT，Copyright (c) 2026 giuiu9527）；双开角标 native Hook 思路参考 **hyperos-dual-badge-hider**；桌面标题 native 补丁的 ELF 扫描、AArch64 指令特征与 Dart 标签补丁改编自 **MiAppXSpace-Magisk**（MIT，Copyright (c) 2026 Xiao Lan / 单走一个6，上游 isxlan0/MiAppRepeatedlyPass）；详见 `THIRD_PARTY_NOTICES.md`。
