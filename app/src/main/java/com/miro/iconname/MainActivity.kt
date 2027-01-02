package com.miro.iconname

import android.app.Activity
import android.content.Context
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.miro.iconname.data.AppEntry
import com.miro.iconname.data.ConfigStore
import com.miro.iconname.data.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_SCROLL_TOP = "com.miro.iconname.SCROLL_TOP"
        @Volatile
        var isForeground = false
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        // 每次回到前台清空旧的信号，避免下次打开时误触发回顶。
        ScrollTopBus.tick = 0L
    }

    override fun onPause() {
        isForeground = false
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            IconNameTheme {
                IconNameApp()
            }
        }
    }
}

@Composable
private fun IconNameTheme(content: @Composable () -> Unit) {
    val controller = remember {
        ThemeController(
            colorSchemeMode = ColorSchemeMode.MonetSystem,
            keyColor = Color(0xFF3482FF),
        )
    }
    val dark = isSystemInDarkTheme()
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = Color.Transparent.toArgb()
        window.navigationBarColor = Color.Transparent.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MiuixTheme(controller = controller) {
        content()
    }
}

private data class DialogSpec(
    val title: String,
    val message: String,
    val confirmText: String = "好的",
    val cancelText: String? = null,
    val onConfirm: (() -> Unit)? = null,
)

/** 双开角标隐藏已恢复；底层 ModernHook.BADGE_HIDE_FEATURE 同步开启。 */
private const val SHOW_BADGE_HIDE_UI = true

/** HyperOS 应用分身固定为 user 999；额外多开模块会使用 998..991，同样视为分身。 */
private fun isCloneProfile(userId: Int): Boolean = userId in 991..999

@Composable
private fun IconNameApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf<AppEntry?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var rootOk by remember { mutableStateOf(false) }
    var hookActive by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var busyTitle by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf<DialogSpec?>(null) }
    val homeListState = rememberLazyListState()
    val settingsScroll = rememberScrollState()
    val aboutScroll = rememberScrollState()
    val editorScroll = rememberScrollState()
    val editorProgress = remember { Animatable(0f) }
    var editorClosing by remember { mutableStateOf(false) }
    val uiPrefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var predictiveBack by rememberSaveable { mutableStateOf(uiPrefs.getBoolean("predictive_back", true)) }
    var needsReboot by remember { mutableStateOf(false) }
    var hideDualBadge by remember { mutableStateOf(ConfigStore.badgeHide(context)) }
    var editorResetTick by remember { mutableIntStateOf(0) }

    suspend fun refreshRuntime() {
        val runtime = withContext(Dispatchers.IO) {
            val root = RootShell.hasRoot()
            val bootAt = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()
            val updatedAfterBoot = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime > bootAt + 2000L
            }.getOrDefault(false)
            Triple(root, if (root) RootShell.hookActive() else false, updatedAfterBoot)
        }
        rootOk = runtime.first
        hookActive = runtime.second
        needsReboot = runtime.third
    }

    fun loadAppList() {
        scope.launch {
            loading = true
            val loaded = withContext(Dispatchers.IO) {
                runCatching { ConfigStore.loadApps(context) }.getOrElse { emptyList() }
            }
            apps = loaded
            loading = false
        }
    }

    fun reload() {
        scope.launch {
            loadAppList()
            refreshRuntime()
            revision++
        }
    }

    fun runBusy(title: String, successTitle: String = "操作完成", block: () -> String) {
        if (busy) return
        dialog = null
        busy = true
        busyTitle = title
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching { block() }.getOrElse { "失败：${it.message ?: it.javaClass.simpleName}" }
            }
            busy = false
            refreshRuntime()
            val failed = msg.contains("失败") || msg.contains("无法") || msg.contains("ERROR")
            dialog = DialogSpec(
                title = if (failed) "操作未完成" else successTitle,
                message = msg,
            )
        }
    }

    fun applyAll() = runBusy("正在写入图标并重启作用域…") {
        val pub = ConfigStore.publish(context)
        if (pub.startsWith("写入系统配置失败")) pub
        else pub + "\n" + ConfigStore.applyIconsAndRestart(context)
    }

    // 全局「隐藏双开应用角标」。修改后重写代理主题图标（全部不带角标）并重启桌面。
    fun applyHideDualBadge(enabled: Boolean) {
        if (busy) return
        val previous = hideDualBadge
        hideDualBadge = enabled
        dialog = null
        busy = true
        busyTitle = if (enabled) "正在隐藏所有分身角标并刷新桌面图标…" else "正在恢复分身角标并刷新桌面图标…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    if (!ConfigStore.setBadgeHide(context, enabled)) {
                        false to "保存角标设置失败"
                    } else {
                        val pub = ConfigStore.publishBadgeHide(context, enabled)
                        if (pub.startsWith("写入系统配置失败") || pub.startsWith("失败")) {
                            ConfigStore.setBadgeHide(context, previous)
                            false to pub
                        } else {
                            val sync = ConfigStore.syncCloneProxyIcons(context)
                            if (ConfigStore.syncFailed(sync)) {
                                ConfigStore.setBadgeHide(context, previous)
                                runCatching { ConfigStore.publishBadgeHide(context, previous) }
                                runCatching { ConfigStore.syncCloneProxyIcons(context) }
                                false to sync
                            } else {
                                val sidebar = ConfigStore.restartSidebarServices()
                                if (sync.startsWith("桌面图标已是最新")) ConfigStore.restartHome(context)
                                val note = if (enabled) {
                                    "已开启：桌面所有分身的黄色角标都会隐藏。"
                                } else {
                                    "已关闭：桌面分身的黄色角标会恢复显示；按分身单独开启隐藏的仍然隐藏。"
                                }
                                true to "$note\n$sync\n$sidebar"
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { ConfigStore.setBadgeHide(context, previous) }
                    runCatching { ConfigStore.publishBadgeHide(context, previous) }
                    runCatching { ConfigStore.syncCloneProxyIcons(context) }
                    false to "失败：${t.message ?: t.javaClass.simpleName}"
                }
            }
            if (!result.first) hideDualBadge = previous
            busy = false
            refreshRuntime()
            dialog = DialogSpec(
                title = if (result.first) "操作完成" else "操作未完成",
                message = result.second,
            )
        }
    }

    // 单个分身的「隐藏角标」开关；只重写这个分身的代理图标，不影响其他分身。
    fun applyHideCloneBadge(entry: AppEntry, enabled: Boolean) {
        if (busy || entry.userId !in 991..999) return
        val key = entry.key
        val previous = ConfigStore.badgeHidden(context, key)
        dialog = null
        busy = true
        busyTitle = if (enabled) "正在隐藏此分身的角标并重写桌面图标…" else "正在恢复此分身的角标并重写桌面图标…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    if (!ConfigStore.setBadgeHidden(context, key, enabled)) {
                        false to "保存角标设置失败"
                    } else {
                        val pub = ConfigStore.publish(context)
                        if (pub.startsWith("写入系统配置失败") || pub.startsWith("失败")) {
                            ConfigStore.setBadgeHidden(context, key, previous)
                            false to pub
                        } else {
                            val sync = ConfigStore.syncCloneProxyIcons(context)
                            if (ConfigStore.syncFailed(sync)) {
                                ConfigStore.setBadgeHidden(context, key, previous)
                                runCatching { ConfigStore.publish(context) }
                                runCatching { ConfigStore.syncCloneProxyIcons(context) }
                                false to sync
                            } else {
                                val sidebar = ConfigStore.restartSidebarServices()
                                if (sync.startsWith("桌面图标已是最新")) ConfigStore.restartHome(context)
                                val note = if (enabled) {
                                    "已开启：只隐藏「${entry.label}」这个分身的黄色角标。"
                                } else {
                                    "已关闭：「${entry.label}」这个分身的黄色角标会恢复显示。"
                                }
                                val globalNote = if (hideDualBadge) {
                                    "\n当前设置页的全局开关处于开启状态，所有分身角标都会被隐藏。"
                                } else ""
                                true to "$note$globalNote\n$sync\n$sidebar"
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { ConfigStore.setBadgeHidden(context, key, previous) }
                    runCatching { ConfigStore.publish(context) }
                    false to "失败：${t.message ?: t.javaClass.simpleName}"
                }
            }
            busy = false
            revision++
            refreshRuntime()
            dialog = DialogSpec(
                title = if (result.first) "操作完成" else "操作未完成",
                message = result.second,
            )
        }
    }

    fun openEditor(entry: AppEntry) {
        if (editing != null) return
        editorClosing = false
        editorResetTick = 0
        editing = entry
        scope.launch {
            editorProgress.snapTo(0f)
            editorProgress.animateTo(1f, tween(durationMillis = 330, easing = FastOutSlowInEasing))
        }
    }

    fun closeEditor(after: () -> Unit = {}) {
        if (editing == null) {
            after()
            return
        }
        if (editorClosing) return
        editorClosing = true
        scope.launch {
            editorProgress.animateTo(0f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
            editing = null
            editorClosing = false
            after()
        }
    }

    fun saveEntry(
        entry: AppEntry,
        name: String,
        iconBase64: String?,
        iconCleared: Boolean,
        shape: Boolean,
        applyNow: Boolean,
    ) {
        ConfigStore.save(context, entry.key, name, iconBase64, iconCleared, shape)
        revision++
        closeEditor {
            if (applyNow) {
                applyAll()
            } else {
                runBusy("正在保存配置…") {
                    ConfigStore.publish(context)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { ConfigStore.loadApps(context) }.getOrElse { emptyList() }
        }
        apps = loaded
        loading = false
        refreshRuntime()
        // 清理旧版 v2.0.21 发布过的“自定义分身快捷方式”，不再向桌面注入额外快捷方式。
        withContext(Dispatchers.IO) {
            runCatching { context.getSystemService(ShortcutManager::class.java)?.removeAllDynamicShortcuts() }
        }
        if (rootOk) {
            // 从旧版升级过来时，把旧的 SharedPreferences 配置发布给新 Hook。
            withContext(Dispatchers.IO) {
                runCatching { ConfigStore.publish(context) }
            }
            // 把分身图标代理包、桌面映射表、主题图标包与原生角标标记对齐
            // （升级后首次打开会自动迁移一次）。
            withContext(Dispatchers.IO) {
                runCatching { ConfigStore.syncCloneProxyIcons(context) }
            }
        }
    }

    val showingEditor = editing != null
    val navBarVisible = !showingEditor && dialog == null && !busy
    val navBarAlpha by animateFloatAsState(
        targetValue = if (navBarVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "navBarAlpha",
    )
    val pagerState = rememberPagerState(initialPage = tab, pageCount = { 3 })
    val density = LocalDensity.current
    val pageBg = MiuixTheme.colorScheme.surface
    var mainTopBarAreaPx by remember { mutableIntStateOf(0) }
    var editorTopBarAreaPx by remember { mutableIntStateOf(0) }
    val mainTopBarPadding = (with(density) { mainTopBarAreaPx.toDp() } - 16.dp).coerceAtLeast(0.dp)
    val editorTopBarPadding = if (editorTopBarAreaPx > 0) {
        (with(density) { editorTopBarAreaPx.toDp() } - 16.dp).coerceAtLeast(0.dp)
    } else mainTopBarPadding

    LaunchedEffect(tab) {
        if (!showingEditor && pagerState.currentPage != tab) {
            pagerState.animateScrollToPage(tab)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { if (pagerState.isScrollInProgress) null else pagerState.currentPage }
            .filterNotNull()
            .collect { settled ->
                if (settled != tab) tab = settled
            }
    }
    // SystemUI 的 StatusBarClickTool Hook 发来的「点击状态栏」信号。
    val scrollTick = ScrollTopBus.tick
    LaunchedEffect(scrollTick) {
        if (scrollTick == 0L || dialog != null || busy) return@LaunchedEffect
        if (editing != null) {
            editorScroll.animateScrollTo(0)
        } else {
            when (tab) {
                0 -> homeListState.animateScrollToItem(0)
                1 -> settingsScroll.animateScrollTo(0)
                else -> aboutScroll.animateScrollTo(0)
            }
        }
    }

    // 主页层自己的顶栏（随 Pager 一起做视差滑动，不再固定在屏幕上）。
    val mainTopBarContent: @Composable () -> Unit = {
        if (tab == 0) {
            SmallTopAppBar(
                title = "HyperIconName",
                subtitle = "HyperOS 4 · 桌面定制",
                color = Color.Transparent,
                actions = {
                    IconButton(onClick = { reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新", modifier = Modifier.size(24.dp))
                    }
                },
            )
        } else if (tab == 1) {
            SmallTopAppBar(
                title = "设置",
                subtitle = "状态与操作",
                color = Color.Transparent,
                actions = {
                    IconButton(onClick = { reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新", modifier = Modifier.size(24.dp))
                    }
                },
            )
        } else {
            SmallTopAppBar(title = "关于", color = Color.Transparent)
        }
    }

    // 编辑页层自己的顶栏（跟编辑页一起从右侧滑入、滑出）。
    val editorTopBarContent: @Composable () -> Unit = {
        val cloneUser = editing?.takeIf { it.userId != 0 }?.userId
        SmallTopAppBar(
            title = if (cloneUser != null) "编辑分身应用" else "编辑应用",
            subtitle = "名称、图标与主题形状",
            color = Color.Transparent,
            navigationIcon = {
                IconButton(onClick = { closeEditor() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", modifier = Modifier.size(24.dp))
                }
            },
        )
    }

    // 返回：编辑页支持 Android 预测性返回（跟随手势），关闭开关时退回普通返回。
    if (showingEditor && dialog == null && !busy) {
        if (predictiveBack) {
            PredictiveBackHandler { progress ->
                editorClosing = true
                try {
                    progress.collect { event ->
                        editorProgress.snapTo((1f - event.progress).coerceIn(0f, 1f))
                    }
                    editorProgress.animateTo(0f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
                    editing = null
                } catch (e: CancellationException) {
                    // 取消返回手势时，本回调所在的协程已被取消，直接在这里 animateTo 会立刻
                    // 被取消，编辑页停在半开状态，左侧露出一条主页。改在组合作用域里回弹。
                    scope.launch {
                        editorProgress.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
                    }
                    throw e
                } finally {
                    editorClosing = false
                }
            }
        } else {
            BackHandler { closeEditor() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                val editorEntry = editing

                // 主页层：Pager + 主页自己的顶栏；进入编辑/返回手势时整体做 1/4 视差。
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = -editorProgress.value * size.width * 0.25f
                        },
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = editorEntry == null && !busy && dialog == null,
                    ) { page ->
                        when (page) {
                            0 -> HomeScreen(
                                context = context,
                                apps = apps,
                                loading = loading,
                                revision = revision,
                                topPadding = mainTopBarPadding,
                                listState = homeListState,
                                rootOk = rootOk,
                                hookActive = hookActive,
                                needsReboot = needsReboot,
                                onOpen = { openEditor(it) },
                            )

                            1 -> SettingsScreen(
                                context = context,
                                rootOk = rootOk,
                                hookActive = hookActive,
                                needsReboot = needsReboot,
                                hasCloneApps = apps.any { isCloneProfile(it.userId) },
                                hideDualBadge = hideDualBadge,
                                onHideDualBadgeChange = { applyHideDualBadge(it) },
                                revision = revision,
                                topPadding = mainTopBarPadding,
                                scrollState = settingsScroll,
                                predictiveBack = predictiveBack,
                                onPredictiveBackChange = { enabled ->
                                    predictiveBack = enabled
                                    uiPrefs.edit().putBoolean("predictive_back", enabled).apply()
                                },
                                busy = busy,
                                onApply = { applyAll() },
                            )

                            else -> AboutScreen(
                                topPadding = mainTopBarPadding,
                                scrollState = aboutScroll,
                            )
                        }
                    }
                    // 主页的顶栏属于主页层，跟 Pager 一起平移。
                    TopBarFade(onHeight = { mainTopBarAreaPx = it }) { mainTopBarContent() }
                    // 被编辑页覆盖时压暗主页（参考 MiuixDefault 的轻微透明衰减）。
                    if (editorProgress.value > 0f) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.42f * editorProgress.value)),
                        )
                    }
                }

                // 编辑页层：整页 + 自己的顶栏一起滑动，不透明背景，避免主页透出。
                if (editorEntry != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = (1f - editorProgress.value) * size.width
                            }
                            .background(pageBg),
                    ) {
                        EditorScreen(
                            context = context,
                            entry = editorEntry,
                            revision = revision,
                            topPadding = editorTopBarPadding,
                            scrollState = editorScroll,
                            resetTick = editorResetTick,
                            onBadgeHideChange = { applyHideCloneBadge(editorEntry, it) },
                            onSave = { name, b64, cleared, shape, applyNow ->
                                saveEntry(editorEntry, name, b64, cleared, shape, applyNow)
                            },
                            onReset = {
                                dialog = DialogSpec(
                                    title = "恢复默认",
                                    message = "将清除「${editorEntry.label}」的自定义名称、图标、形状与角标隐藏设置，并恢复桌面默认显示。\n完成后仍会停留在此编辑页。",
                                    confirmText = "恢复默认",
                                    cancelText = "取消",
                                    onConfirm = {
                                        ConfigStore.reset(context, editorEntry.key)
                                        revision++
                                        editorResetTick++
                                        runBusy("正在恢复默认并刷新桌面…", successTitle = "恢复完成") {
                                            val pub = ConfigStore.publish(context)
                                            if (pub.startsWith("写入系统配置失败")) pub
                                            else pub + "\n" + ConfigStore.applyIconsAndRestart(context)
                                        }
                                    },
                                )
                            },
                        )
                        TopBarFade(onHeight = { editorTopBarAreaPx = it }) { editorTopBarContent() }
                    }
                }

                val currentDialog = dialog

            OverlayDialog(
                show = currentDialog != null,
                title = currentDialog?.title,
                summary = currentDialog?.message,
                onDismissRequest = { dialog = null },
            ) {
                Row(
                    Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val cancel = currentDialog?.cancelText
                    if (cancel != null) {
                        TextButton(
                            text = cancel,
                            onClick = { dialog = null },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = {
                            val d = currentDialog
                            dialog = null
                            d?.onConfirm?.invoke()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(currentDialog?.confirmText ?: "好的")
                    }
                }
            }
            OverlayDialog(
                show = busy,
                title = busyTitle,
                summary = "请稍候，正在处理…",
                onDismissRequest = null,
            ) {}
        }
        }

        if (navBarVisible || navBarAlpha > 0.001f) {
            FloatingNavBar(
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = navBarAlpha },
            )
        }
    }
}

/** 顶栏 + 向下 24dp 渐变遮罩；属于它所在的页面层，会跟着页面一起滑动。 */
@Composable
private fun TopBarFade(onHeight: (Int) -> Unit, content: @Composable () -> Unit) {
    val bg = MiuixTheme.colorScheme.surface
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        bg,
                        bg.copy(alpha = 0.97f),
                        bg.copy(alpha = 0.80f),
                        bg.copy(alpha = 0f),
                    ),
                ),
            )
            .onSizeChanged { onHeight(it.height) }
            .padding(bottom = 24.dp),
    ) {
        content()
    }
}

// ---------------------------------------------------------------- 首页

@Composable
private fun HomeScreen(
    context: Context,
    apps: List<AppEntry>,
    loading: Boolean,
    revision: Int,
    topPadding: Dp,
    listState: LazyListState,
    rootOk: Boolean,
    hookActive: Boolean,
    needsReboot: Boolean,
    onOpen: (AppEntry) -> Unit,
) {
    var search by remember { mutableStateOf(TextFieldValue("")) }
    val q = search.text.trim().lowercase()
    val customized = remember(revision, apps) { apps.count { ConfigStore.isCustomized(context, it.key) } }
    val cloneCount = remember(apps) { apps.count { it.userId != 0 } }
    val filtered = remember(apps, search.text, revision) {
        apps.asSequence()
            .filter { e ->
                q.isEmpty() || e.label.lowercase().contains(q) || e.pkg.lowercase().contains(q) ||
                    e.key.lowercase().contains(q) ||
                    (ConfigStore.customName(context, e.key)?.lowercase()?.contains(q) == true) ||
                    (e.userId != 0 && q.contains("分身"))
            }
            .sortedWith(
                compareByDescending<AppEntry> { ConfigStore.isCustomized(context, it.key) }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.userId }
                    .thenBy { it.pkg },
            )
            .toList()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp + topPadding, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            HeroCard(
                hookActive = hookActive,
                rootOk = rootOk,
                customized = customized,
                needsReboot = needsReboot,
            )
        }
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.62f),
                                MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                            ),
                        ),
                    )
                    .border(
                        1.dp,
                        MiuixTheme.colorScheme.primary.copy(alpha = 0.20f),
                        RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (search.text.isEmpty()) {
                            Text(
                                text = "搜索应用名、包名或「分身」",
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = MiuixTheme.textStyles.body1.copy(
                                color = MiuixTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 9.dp),
                        )
                    }
                    if (search.text.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                .clickable { search = TextFieldValue("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除搜索",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (q.isEmpty()) "全部应用" else "搜索结果",
                    style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${filtered.size} 个应用" +
                        (if (cloneCount > 0) " · $cloneCount 个分身" else "") +
                        (if (customized > 0) " · $customized 个已修改" else ""),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        when {
            loading -> item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "正在读取应用列表…",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            filtered.isEmpty() -> item {
                EmptyApps(search.text.isNotBlank())
            }

            else -> items(filtered, key = { it.key }) { entry ->
                AppCard(
                    context = context,
                    entry = entry,
                    revision = revision,
                    onClick = { onOpen(entry) },
                )
            }
        }
        item {
            Text(
                text = "不修改 APK，不写系统分区；停用模块并重启即可恢复。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun HeroCard(hookActive: Boolean, rootOk: Boolean, customized: Int, needsReboot: Boolean) {
    val shape = RoundedCornerShape(28.dp)
    val dotColor = when {
        needsReboot -> Color(0xFFFFD166)
        hookActive -> Color(0xFF8CFFD9)
        rootOk -> Color(0xFFFFD166)
        else -> Color(0xFFFF9F9F)
    }
    val statusText = when {
        needsReboot -> "模块已更新，重启手机后生效"
        hookActive -> "系统框架已就绪"
        rootOk -> "等待系统框架 Hook"
        else -> "Root 未授权"
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(172.dp)
            .shadow(12.dp, shape, clip = false)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1745F5), Color(0xFF3E8CFF), Color(0xFF6CC4FF)),
                ),
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.075f),
                radius = size.minDimension * 0.66f,
                center = Offset(size.width * 0.94f, size.height * 0.08f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.055f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.70f, size.height * 1.08f),
            )
        }
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "HYPEROS 4  ·  ICON & LABEL",
                    color = Color.White.copy(alpha = 0.62f),
                    style = MiuixTheme.textStyles.footnote2,
                    letterSpacing = 1.4.sp,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    text = "改个名字，换个样子",
                    color = Color.White,
                    style = MiuixTheme.textStyles.title2,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = statusText,
                        color = Color.White.copy(alpha = 0.94f),
                        style = MiuixTheme.textStyles.footnote2,
                    )
                    Text(
                        text = "   ·   已自定义 $customized 个",
                        color = Color.White.copy(alpha = 0.70f),
                        style = MiuixTheme.textStyles.footnote2,
                    )
                }
            }
            Image(
                painter = painterResource(R.drawable.brand_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(86.dp)
                    .shadow(10.dp, RoundedCornerShape(26.dp), clip = false),
            )
        }
    }
}

@Composable
private fun EmptyApps(searching: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(210.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (searching) "没有找到匹配的应用" else "没有读取到桌面应用",
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (searching) "换个关键词试试" else "请确认已授予应用列表权限",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun AppCard(
    context: Context,
    entry: AppEntry,
    revision: Int,
    onClick: () -> Unit,
) {
    val alias = remember(revision, entry.key) { ConfigStore.customName(context, entry.key) }
    val custom = remember(revision, entry.key) { ConfigStore.customIconBitmap(context, entry.key) }
    val shape = remember(revision, entry.key) { ConfigStore.shapeEnabled(context, entry.key) }
    val customized = alias != null || custom != null || !shape
    Card(
        onClick = onClick,
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(custom ?: entry.icon, 50.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = alias ?: entry.label,
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (customized) {
                        Spacer(Modifier.width(6.dp))
                        ModifiedBadge()
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        if (alias != null) append("原名 ${entry.label} · ")
                        append(entry.pkg)
                    },
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AppIcon(bitmap: Bitmap, size: Dp) {
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.29f)),
    )
}

@Composable
private fun ModifiedBadge() {
    Box(
        Modifier
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = "已修改",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onPrimaryContainer,
        )
    }
}

// ---------------------------------------------------------------- 编辑页

@Composable
private fun EditorScreen(
    context: Context,
    entry: AppEntry,
    revision: Int,
    topPadding: Dp,
    scrollState: ScrollState,
    resetTick: Int,
    onBadgeHideChange: (Boolean) -> Unit,
    onSave: (name: String, iconBase64: String?, iconCleared: Boolean, shape: Boolean, applyNow: Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var nameField by remember(entry.key) {
        mutableStateOf(TextFieldValue(ConfigStore.customName(context, entry.key) ?: ""))
    }
    var shape by remember(entry.key) { mutableStateOf(ConfigStore.shapeEnabled(context, entry.key)) }
    val existingCustom = remember(entry.key, revision) { ConfigStore.customIconBitmap(context, entry.key) }
    var newIconBitmap by remember(entry.key) { mutableStateOf<Bitmap?>(null) }
    var newIconBase64 by remember(entry.key) { mutableStateOf<String?>(null) }
    var iconCleared by remember(entry.key) { mutableStateOf(false) }
    val cloneBadgeHidden = remember(entry.key, revision) { ConfigStore.badgeHidden(context, entry.key) }

    LaunchedEffect(resetTick) {
        if (resetTick == 0) return@LaunchedEffect
        nameField = TextFieldValue("")
        shape = true
        newIconBitmap = null
        newIconBase64 = null
        iconCleared = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { encodeSquareIcon(context, uri, 256) }.getOrNull()
                }
                if (result != null) {
                    newIconBitmap = result.second
                    newIconBase64 = result.first
                    iconCleared = false
                } else {
                    Toast.makeText(context, "读取图片失败", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp + topPadding, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(entry.icon, 58.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = entry.label,
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = entry.pkg,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (entry.userId != 0) {
            Text(
                text = "名称、图标与主题形状可以按分身单独保存；分身名称会显示在桌面、应用信息与后台任务卡片。桌面、应用信息与侧边栏里的分身图标和角标会按分身设置显示（需在 LSPosed 中启用本模块）。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            if (SHOW_BADGE_HIDE_UI) {
            Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onBadgeHideChange(!cloneBadgeHidden) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "隐藏此分身角标",
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "按分身保存隐藏设置；只隐藏这个分身应用自己的黄色角标，不影响其他分身。设置页的「隐藏双开应用角标（Beta 版）」才是一次隐藏所有分身角标。切换后会重写桌面图标并重启桌面。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            lineHeight = 19.sp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = cloneBadgeHidden, onCheckedChange = { onBadgeHideChange(it) })
                }
            }
            }
        }

        SectionLabel("显示名称")
        Card(
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextField(
                value = nameField,
                onValueChange = { nameField = it },
                label = "新名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
                trailingIcon = if (nameField.text.isNotEmpty()) {
                    {
                        IconButton(onClick = { nameField = TextFieldValue("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清空名称",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        onSave(nameField.text, newIconBase64, iconCleared, shape, true)
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            text = "留空保存 = 恢复原名；名称不改包名，也不影响应用签名。",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )

        SectionLabel("图标")
        Card(
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val preview: Bitmap = when {
                        iconCleared -> entry.icon
                        newIconBitmap != null -> newIconBitmap!!
                        existingCustom != null -> existingCustom
                        else -> entry.icon
                    }
                    Box(
                        Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(27.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(preview, 96.dp)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(
                            onClick = {
                                picker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text("选择图片")
                        }
                        TextButton(
                            text = "恢复原图标",
                            onClick = {
                                newIconBitmap = null
                                newIconBase64 = null
                                iconCleared = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Text(
                    text = "建议使用方形满版图片，自动居中裁成 256×256；桌面图标会按当前主题轮廓裁切。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "更换图标后会导致动态图标效果消失",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "套用主题形状",
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "仅影响通知、设置等系统界面；桌面图标始终按主题形状裁切。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = shape, onCheckedChange = { shape = it })
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Button(
            onClick = {
                onSave(nameField.text, newIconBase64, iconCleared, shape, true)
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text("保存并应用")
        }
        TextButton(
            text = "仅保存配置",
            onClick = { onSave(nameField.text, newIconBase64, iconCleared, shape, false) },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            text = "恢复默认",
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "输入法右下角「完成/确定」也可直接保存。保存后会写入配置，再写入桌面图标并重启桌面、智能助理与安全服务（刷新侧边栏图标）；仅改名称时则直接重启这些进程。",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
}

// ---------------------------------------------------------------- 设置页

@Composable
private fun SettingsScreen(
    context: Context,
    rootOk: Boolean,
    hookActive: Boolean,
    needsReboot: Boolean,
    hasCloneApps: Boolean,
    hideDualBadge: Boolean,
    onHideDualBadgeChange: (Boolean) -> Unit,
    revision: Int,
    topPadding: Dp,
    scrollState: ScrollState,
    predictiveBack: Boolean,
    onPredictiveBackChange: (Boolean) -> Unit,
    busy: Boolean,
    onApply: () -> Unit,
) {
    val customized = remember(revision) { ConfigStore.customizedCount(context) }
    val icons = remember(revision) { ConfigStore.iconCount(context) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp + topPadding, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("运行状态")
        Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                if (needsReboot) {
                    Text(
                        text = "模块已更新：请完整重启手机后，名称、应用信息与桌面图标的更改才会生效。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color(0xFFB26A00),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
                BasicComponent(
                    title = "系统框架 Hook",
                    summary = if (needsReboot) "模块刚更新；完整重启手机后新 Hook 才会生效"
                    else if (hookActive) "已就绪；保存名称后重启桌面即可生效"
                    else "未检测到；请确认作用域含「系统框架」并重启手机",
                    startAction = { StatusDot(if (hookActive && !needsReboot) Color(0xFF34C77B) else Color(0xFFF0A33A)) },
                )
                BasicComponent(
                    title = "Root 权限",
                    summary = if (rootOk) "KernelSU 已授权，可写入主题图标并重启桌面"
                    else "未授权；请在 KernelSU 里允许「HyperIconName」使用 root",
                    startAction = { StatusDot(if (rootOk) Color(0xFF34C77B) else Color(0xFFF0A33A)) },
                )
                BasicComponent(
                    title = "已自定义",
                    summary = "$customized 个应用 · $icons 个自定义图标",
                    startAction = {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .padding(top = 4.dp, end = 10.dp)
                                .size(20.dp),
                        )
                    },
                )
            }
        }

        SectionLabel("应用更改")
        Card(
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "配置保存后先发布给系统框架，再写入主题图标并重启桌面、智能助理与安全服务（刷新侧边栏图标）。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Button(
                    onClick = onApply,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text("写入图标并重启作用域")
                }
            }
        }

        if (SHOW_BADGE_HIDE_UI && hasCloneApps) {
            SectionLabel("双开应用")
            Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { if (!busy) onHideDualBadgeChange(!hideDualBadge) }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "隐藏双开应用角标（Beta 版）",
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "隐藏所有分身角标",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                lineHeight = 19.sp,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = hideDualBadge,
                            onCheckedChange = { if (!busy) onHideDualBadgeChange(it) },
                        )
                    }
                    Text(
                        text = "切换后会重写桌面图标并重启桌面；按应用单独隐藏在分身编辑页设置。需要 LSPosed 启用模块。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                    )
                }
            }
        }

        SectionLabel("界面")
        Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPredictiveBackChange(!predictiveBack) }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "预测性返回动画",
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "从编辑页返回时跟随返回手势滑动；关闭后使用普通返回动画。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 19.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = predictiveBack, onCheckedChange = onPredictiveBackChange)
            }
        }

        Text(
            text = "HyperIconName · HyperOS 4 / Android 17",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}

// ---------------------------------------------------------------- 关于页

@Composable
private fun AboutScreen(topPadding: Dp, scrollState: ScrollState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp + topPadding, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 6.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.brand_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "HyperIconName",
                    style = MiuixTheme.textStyles.title2,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                text = "V2.1.0 Beta 版 · 应用名称与图标定制 · LSPosed 模块",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    lineHeight = 18.sp,
                )
            }
        }

        SectionLabel("模块")
        Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column {
                AboutValueRow("版本", "V2.1.0 Beta 版")
                ThinDivider()
                AboutValueRow("开发者", "l77333")
            }
        }

        SectionLabel("关于")
        Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                AboutLinkRow(
                    title = "反馈与建议",
                    summary = "生成报告日志：/sdcard/iconname_report.txt",
                    onClick = {
                        Toast.makeText(context, "正在生成报告…", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            val msg = withContext(Dispatchers.IO) { ConfigStore.exportReport(context) }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
        }

        SectionLabel("使用说明")
        Card(
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoBullet(1, "在「应用」里选一个应用，填新名称、选新图标，点「保存并应用」。")
                InfoBullet(2, "桌面名称由系统框架 Hook 提供；桌面图标写入 /data/system/theme/icons，按当前主题轮廓裁切。分身自定义图标通过每个分身独立的图标代理包显示，点击仍启动原分身。")
                InfoBullet(3, "通知、设置、手机管家等处的名称与图标，需要在 LSPosed 中为对应应用勾选作用域。")
                InfoBullet(4, "换主题或主题被系统重置后，模块会自动补写图标；10 分钟内最多自动重试 3 次。")
                InfoBullet(5, "恢复原图标：进入应用 → 点「恢复原图标」→「保存并应用」。桌面图标会从原始主题包重新生成。")
                InfoBullet(6, "应用分身可单独改名称与桌面图标；应用信息页与侧边栏里的分身图标尚未适配，仍可能显示主应用图。")
                InfoBullet(7, "隐藏双开应用左下角角标：设置页 →「双开应用」的「隐藏所有分身角标」一次隐藏全部分身；分身编辑页的「隐藏此分身角标」只隐藏这个分身应用自己的角标。切换后会重写桌面图标并重启桌面。")
            }
        }

        SectionLabel("致谢")
        Card(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                ThanksItem("Miuix", "界面组件库 · https://github.com/compose-miuix-ui/miuix") {
                    uriHandler.openUri("https://github.com/compose-miuix-ui/miuix")
                }
                ThanksItem("LSPosed", "https://github.com/LSPosed/LSPosed") {
                    uriHandler.openUri("https://github.com/LSPosed/LSPosed")
                }
                ThanksItem("libxposed", "Modern Xposed API 102 · https://github.com/libxposed/api") {
                    uriHandler.openUri("https://github.com/libxposed/api")
                }
                ThanksItem("Facet", "改名与主题图标方案参考 · https://github.com/giuiu9527/Facet") {
                    uriHandler.openUri("https://github.com/giuiu9527/Facet")
                }
                ThanksItem("hyperos-dual-badge-hider", "双开角标 native Hook 思路参考 · https://github.com/China-BlueFat/hyperos-dual-badge-hider") {
                    uriHandler.openUri("https://github.com/China-BlueFat/hyperos-dual-badge-hider")
                }
                ThanksItem("MiAppXSpace-Magisk", "桌面标题 native 补丁思路与指令特征 · https://github.com/L0NE-6/MiAppXSpace-Magisk") {
                    uriHandler.openUri("https://github.com/L0NE-6/MiAppXSpace-Magisk")
                }
                ThanksItem("Jetpack Compose / AndroidX", "https://developer.android.com/jetpack/androidx") {
                    uriHandler.openUri("https://developer.android.com/jetpack/androidx")
                }
                ThanksItem("Kotlin", "https://kotlinlang.org") {
                    uriHandler.openUri("https://kotlinlang.org")
                }
                ThanksItem("Android Open Source Project", "https://source.android.com") {
                    uriHandler.openUri("https://source.android.com")
                }
            }
        }

        Text(
            text = "本项目以 MIT 许可开源。\n感谢所有开源作者与贡献者。",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun AboutValueRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun ThinDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

@Composable
private fun AboutLinkRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = summary,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun ThanksItem(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = summary,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            lineHeight = 19.sp,
        )
    }
}

// ---------------------------------------------------------------- 悬浮底栏（参考 HyperBarFollow v4.7.6）

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
private fun FloatingNavBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val pageBg = MiuixTheme.colorScheme.surface
    val capsuleColor = if (dark) MiuixTheme.colorScheme.surfaceContainerHigh else Color.White
    val selectedColor = MiuixTheme.colorScheme.onSurface
    val unselectedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val indicatorColor = if (dark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.07f)
    val indicatorPressedColor = if (dark) Color.White.copy(alpha = 0.23f) else Color.Black.copy(alpha = 0.14f)
    val shape = RoundedCornerShape(24.dp)
    val tabs = remember {
        listOf(
            NavTab("应用", Icons.Rounded.Home),
            NavTab("设置", Icons.Rounded.Tune),
            NavTab("关于", Icons.Rounded.Info),
        )
    }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }
    var dragCenterPx by remember { mutableStateOf<Float?>(null) }
    var dragStretch by remember { mutableFloatStateOf(1f) }
    // 选择完成后清掉按下态，让指示器继续以 selected 为最终目标落位。
    LaunchedEffect(selected) { pressedIndex = -1 }

    // 紧凑悬浮底栏：48dp 胶囊 + 4dp 间隙，只比小白条高一点。
    // 底部用渐变遮罩渐渐过渡到页面背景（覆盖到屏幕最底部，包括手势小白条区域）。
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            pageBg.copy(alpha = 0f),
                            pageBg.copy(alpha = 0.42f),
                            pageBg.copy(alpha = 0.84f),
                            pageBg.copy(alpha = 0.95f),
                        ),
                    ),
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                .height(48.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.45f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.55f else 0.18f),
                )
                .clip(shape)
                .background(capsuleColor)
                .border(
                    width = 0.9.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            if (dark) Color.White.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.95f),
                            Color.White.copy(alpha = 0.08f),
                        ),
                    ),
                    shape = shape,
                ),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val itemWidth = maxWidth / tabs.size
                val itemWidthPx = constraints.maxWidth / tabs.size.toFloat()
                val capsuleWidthPx = constraints.maxWidth.toFloat()
                val restWidthDp = itemWidth - 8.dp

                val indicatorWidth by animateDpAsState(
                    targetValue = restWidthDp * dragStretch,
                    animationSpec = if (dragging && dragCenterPx != null) snap() else spring(dampingRatio = 0.72f, stiffness = 480f),
                    label = "navIndicatorWidth",
                )
                val visualIndex = if (pressedIndex >= 0) pressedIndex else selected
                val restOffset = itemWidth * visualIndex.toFloat() + 4.dp
                val dragOffset = if (dragging) dragCenterPx?.let { centerPx ->
                    val centerDp = with(density) { centerPx.toDp() }
                    (centerDp - indicatorWidth / 2f).coerceIn(
                        0.dp,
                        (maxWidth - indicatorWidth).coerceAtLeast(0.dp),
                    )
                } else null
                val indicatorOffset by animateDpAsState(
                    targetValue = dragOffset ?: restOffset,
                    animationSpec = if (dragging && dragCenterPx != null) snap() else spring(dampingRatio = 0.72f, stiffness = 480f),
                    label = "navIndicatorOffset",
                )
                val indicatorScale by animateFloatAsState(
                    targetValue = if (pressedIndex >= 0) 0.92f else 1f,
                    label = "navIndicatorScale",
                )

                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = indicatorOffset)
                        .width(indicatorWidth)
                        .height(40.dp)
                        .graphicsLayer {
                            scaleX = indicatorScale
                            scaleY = indicatorScale
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (pressedIndex >= 0) indicatorPressedColor else indicatorColor),
                )

                Row(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(selected, tabs.size, capsuleWidthPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startX = down.position.x
                                val downIndex = ((startX / itemWidthPx).toInt()).coerceIn(0, tabs.size - 1)
                                pressedIndex = downIndex
                                dragging = false
                                dragCenterPx = null
                                dragStretch = 1f
                                var targetIndex = downIndex
                                var released = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            targetIndex = ((change.position.x / itemWidthPx).toInt())
                                                .coerceIn(0, tabs.size - 1)
                                            released = true
                                            change.consume()
                                            break
                                        }
                                        val x = change.position.x.coerceIn(0f, capsuleWidthPx)
                                        targetIndex = ((x / itemWidthPx).toInt()).coerceIn(0, tabs.size - 1)
                                        pressedIndex = targetIndex
                                        val dx = kotlin.math.abs(x - startX)
                                        if (dragging || dx > with(density) { 4.dp.toPx() }) {
                                            dragging = true
                                            dragCenterPx = x
                                            dragStretch = 1f + 0.18f * kotlin.math.min(1f, dx / itemWidthPx)
                                        }
                                        change.consume()
                                    }
                                } catch (t: Throwable) {
                                    dragging = false
                                    dragCenterPx = null
                                    dragStretch = 1f
                                    pressedIndex = -1
                                    throw t
                                }
                                dragging = false
                                dragCenterPx = null
                                dragStretch = 1f
                                if (released && targetIndex != selected && targetIndex in tabs.indices) {
                                    // 保持按下态直到 selected 更新，指示器会从当前位置滑到新标签。
                                    pressedIndex = targetIndex
                                    onSelect(targetIndex)
                                } else {
                                    pressedIndex = -1
                                }
                            }
                        },
                ) {
                    tabs.forEachIndexed { index, item ->
                        val active = if (pressedIndex >= 0) pressedIndex == index else selected == index
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    this.selected = active
                                    role = Role.Tab
                                    onClick(label = "切换到${item.label}") {
                                        if (selected != index) onSelect(index)
                                        true
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = if (active) selectedColor else unselectedColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = item.label,
                                style = MiuixTheme.textStyles.footnote2.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 11.sp,
                                ),
                                color = if (active) selectedColor else unselectedColor,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.subtitle,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 1.dp),
    )
}

@Composable
private fun StatusDot(color: Color) {
    Box(
        Modifier
            .padding(top = 5.dp, end = 10.dp)
            .size(10.dp)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun ScopeLine(title: String, desc: String, primary: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (primary) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (primary) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = desc,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InfoBullet(index: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$index",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            lineHeight = 21.sp,
        )
    }
}

// ---------------------------------------------------------------- 图片处理

private fun encodeSquareIcon(context: Context, uri: Uri, px: Int): Pair<String, Bitmap> {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val b = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
        val min = minOf(info.size.width, info.size.height)
        var sample = 1
        while (min / (sample * 2) >= px) sample *= 2
        decoder.setTargetSampleSize(sample)
    }
    val size = minOf(b.width, b.height)
    val square = Bitmap.createBitmap(b, (b.width - size) / 2, (b.height - size) / 2, size, size)
    val scaled = Bitmap.createScaledBitmap(square, px, px, true)
    val out = java.io.ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    return b64 to scaled
}
