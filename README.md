<p align="center"><img src="docs/icon.png" width="112" alt="HyperIconName"></p>

<h1 align="center">HyperIconName</h1>

<p align="center">面向 HyperOS 4 / Android 17 的 LSPosed 模块：给任意应用改桌面名称和图标，并尽量同步到通知、设置等系统界面。</p>

> **作者与仓库**：项目作者 / 开发者仍为酷安 **@l77333**；本仓库由 GitHub [@Yinqiu100102](https://github.com/Yinqiu100102) 整理上传，用于源码托管。
>
> 本仓库托管 v2.0.10 源码，未附带源代码压缩包和签名密钥；APK 请在 [Releases](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.0.10) 下载。

> **v2.0.10**：顶部与底部改回 **渐变到页面背景色（渐渐变白）** 的遮罩（之前试的 Haze 高斯模糊观感不对，已移除）；同时保留 HyperIconName 改名、R8 约 3 MB 小包体、48dp 紧凑可拖动底栏、点按滑动动画、页面切换动画、关于页使用说明、弹窗层级修复、动态图标提示。
>
> **v2.0.9**：底栏改为 48dp 紧凑悬浮胶囊、可拖动、点按有滑动动画；页面切换改为横向滑动动画；使用说明移到关于页；设置页删掉作用域和重启按钮；编辑页增加动态图标提示。
>
> **v2.0.5**：应用名改为英文 IconName；v2.0.4 底部导航换成 HyperOS 4 风格悬浮胶囊底栏（参考 HyperBarFollow v4.7.6），关于页重做为 HBF 风格，并加入「生成报告日志」；v2.0.2 把保存入口放到编辑页顶部并支持输入法「完成」直接保存；v2.0.1 修复弹窗崩溃、光标、桌面重启和配置发布。
>
> **v2.0.0**：界面改用 [Miuix](https://github.com/compose-miuix-ui/miuix) Compose 组件库重做，图标重新设计，Xposed 入口迁移到 **libxposed API 102**（LSPosed 里不再显示 legacy / 已废弃提示）。

## 文件

- **APK**：[下载 v2.0.10](https://github.com/Yinqiu100102/HyperIconName/releases/tag/v2.0.10)（`HyperIconName-v2.0.10.apk`，作为 GitHub Release 附件发布，不提交进 Git 仓库）
- **源码**：`app/`（Miuix UI + ModernHook + ThemeIcons）、`xposed-stub/`（API 102 编译桩）
- **图标预览**：`docs/icon.png`
- **源码包**：`dist/HyperIconName-v2.0.10-source.zip`（本仓库未附带，源码已直接托管在本仓库）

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
      adb push HyperIconName-v2.0.10.apk /data/local/tmp/
      adb shell su -c "pm install -r -g /data/local/tmp/HyperIconName-v2.0.10.apk"
     ```

2. **先打开一次「HyperIconName」**，允许 KernelSU 的 Root 授权。让它在后台把配置发布到系统（约 1 秒）；状态卡片应显示「Root 已授权」。

3. **LSPosed → 模块 → 图标与名称**：
   - 开启模块；
   - 作用域勾选：
     - **系统框架**（`system`）—— 桌面名称 & 桌面图标；
     - **系统界面**（`com.android.systemui`）—— 通知里的名称与图标；
     - **设置**（`com.android.settings`）—— 应用信息等列表；
     - **手机管家**（`com.miui.securitycenter`）；
     - **通知管理**（`com.miui.notification`）。
   - **不要勾 `com.miui.home`**：HyperOS 4 的桌面是 `hyos_spawner` 拉起的原生进程，普通 Java Hook 进不去，给桌面勾作用域没有用。
   - 新版入口是 `libxposed API 102`，模块详情里应显示 modern / API 102，而不再是 legacy。若仍显示旧标记，重启一次手机。

4. **重启手机**。第一次启用/从旧版升级后必须重启，`system_server` 里的 Hook 才会加载。

5. 打开「图标与名称」：
   - 顶部状态卡片应显示「**系统框架已就绪**」；
   - 在「应用」里选目标应用 → 填新名称 / 选图标（自动居中裁成 256×256）→ 点 **「保存并应用」**；
   - 只改名称时会直接重启桌面；改了图标会先写 `/data/system/theme/icons` 再重启桌面。

6. 应用生效后：桌面名称/图标变化；通知、设置、手机管家等处的变化取决于第 3 步勾选的作用域，部分列表需要重新打开应用或重启系统界面才刷新。

## 特性

- **改名**：`system_server` 里改写 `LauncherAppsService$LauncherAppsImpl` 和 `IPackageManagerBase` 返回给桌面的副本（`nonLocalizedLabel`），不改原缓存，不改 APK / 签名；支持主用户、分身名称。
- **桌面图标**：App 用 Root 把图标写入 `/data/system/theme/icons`（HyperOS 4 原生桌面的主题图标层），按当前主题轮廓裁切；`/data/system/theme/icons` 不存在时自动用系统默认主题包作底。
- **系统内名称/图标**：通用 `PackageManager` / `PackageItemInfo` / `LauncherActivityInfo` 与 SystemUI `ExpandedNotification`、`AppIconsManager` Hook。
- **图标形状**：桌面图标始终按主题形状；「套用主题形状」开关控制通知/设置等处的图标。
- **恢复**：每个应用可点「恢复原图标」；模块另存了一份未写入前的原始主题底包，重置时不会残留旧的自定义 PNG。
- **现代 Xposed API**：全部配置通过 `Settings.Global` + `/data/system/iconname/` 共享，不再用 `XSharedPreferences` / `xposedsharedprefs`；不会触发 LSPosed 的 legacy 弃用提示。
- **关于页**：底部导航第三项「关于」，HBF 风格模块信息、可点击的反馈与建议（生成 `/sdcard/iconname_report.txt`）、使用说明，以及 Miuix / LSPosed / libxposed / Facet / AndroidX Compose / Kotlin / AOSP 的致谢。
- **悬浮底栏**：HyperOS 4 风格 48dp 紧凑胶囊底栏，带渐变遮罩（覆盖手势小白条）、渐变描边、阴影和弹簧指示器；可按住左右拖动切换标签；编辑页隐藏。
- **渐变遮罩**：顶部状态栏/顶栏与底部悬浮栏都渐渐过渡到页面背景色；内容可滚到顶栏下方渐渐淡出。
- **页面切换**：`HorizontalPager` 横向滑动；点标签或拖动底栏会平滑滑到对应页面，支持左右滑动内容切页。

## 注意与已知边界

- **改名/图标已在 v2.0.1 上通过 ADB 实测生效**：`hook.log` 有 `LauncherActivityInfo rename` / `PM.*` 命中记录。v2.0.6 的 R8 构建、关于页/使用说明、报告日志、紧凑底栏已在真机验证；**v2.0.7 的点击滑动、v2.0.8 的拖拽/页面动画、v2.0.9 的动态图标提示与 v2.0.10 的渐变遮罩回退尚未真机复测**；若效果不对或闪退，请发截图 / logcat。
- **自动补写已在 v2.0.1 接入 `FileObserver`**；`hook.log` 里已看到 `theme icons changed, asked app to rewrite`，但完整“换主题 → 自动补回”仍未做一轮实测，如果没回来先手动点一次「写入图标并重启桌面」。
- **分身应用**：名称支持；桌面图标暂不支持独立设置（主题图标包按包名索引）。
- **桌面图标不区分用户**；图标必须是方形图片，建议满版。
- **不要同时用 Facet / HyperIconChanger / HyperChanger 改同一个应用**，避免两套图标写入互相覆盖。
- 不支持在 LSPosed 中给 `com.miui.home` 加作用域来 Hook 桌面（原生进程）；也不要用 FabricatedOverlay / RRO 改 HyperOS 4 桌面图标。
- 不修改 APK、不写 `/system`、不刷 KSU 模块；停用 LSPosed 模块并重启可恢复。若图标被写坏，把主题切回默认再切回，或进入编辑页「恢复原图标 → 保存并应用」。
- `WRITE_SECURE_SETTINGS` 由 App 通过 Root 自动 `pm grant`；如果根授权弹窗没点允许，状态会显示 Root 未授权，保存也会失败，请重新打开应用授权。

## 排查

- 首页状态一直是「等待系统框架 Hook」：
  1. LSPosed 里确认已启用本模块，且**系统框架**已勾选；
  2. 必须完整重启一次手机（不是只重启桌面）；
  3. 看 `adb logcat -s IconName`，正常应有 `loaded process=... system=true`、`system_server hooks installed`、`active marker written`；
  4. 看 LSPosed 日志是否有 `IconName` 的 Hook 报错。
- 保存报「写入系统配置失败」：先在 KernelSU 里给「HyperIconName」Root；或者手动执行一次
  `su -c "pm grant com.miro.iconname android.permission.WRITE_SECURE_SETTINGS"`。
- 图标已写入但桌面没变：执行 `su -c "p=$(pidof com.miui.home); [ -n \"$p\" ] && kill -9 $p"`，等桌面重启；仍不行发我 `/data/system/theme/icons` 的 `unzip -l` 输出。
- 改完名称桌面没变：先确认名称已真正保存——首页「已自定义」计数应增加，`hook.log` 里应有 `config loaded: names=1` 与 `LauncherActivityInfo rename`；若 `config loaded` 的 `names` 为 0，说明没点到保存（编辑页顶部与底部都有「保存并应用」，输入法「完成」也会保存）。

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

## 许可

本项目代码：MIT（见 `LICENSE`）。界面使用 **Miuix**（Apache-2.0）；名称 Hook 与主题图标思路大量参考 **Facet**（MIT，Copyright (c) 2026 giuiu9527），详见 `THIRD_PARTY_NOTICES.md`。
