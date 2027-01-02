package com.miro.iconname.data

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.UserHandle
import android.provider.Settings
import android.util.Base64
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import com.miro.iconname.Const
import com.miro.iconname.ThemeIcons
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.jvm.JvmStatic

data class AppEntry(
    val pkg: String,
    val key: String,
    val userId: Int,
    val label: String,
    val icon: Bitmap,
)

/** App 侧配置读写 + 把配置发布给 system_server / 各作用域进程。 */
object ConfigStore {
    private const val SETTINGS_KEY = "iconname_config"
    private const val BADGE_SETTINGS_KEY = "iconname_hide_dual_badge"
    private const val BADGE_HIDE_PREF = "badge_hide"
    private const val DATA_DIR = "/data/system/iconname"
    private const val ICON_DIR = "$DATA_DIR/icons"
    /** 可用的分身图标代理包数量；每个代理包对应一个设置了独立自定义图标的分身。 */
    private const val PROXY_COUNT = 16

    fun prefs(ctx: Context) = ctx.getSharedPreferences(Const.PREFS, Context.MODE_PRIVATE)

    fun customName(ctx: Context, key: String): String? =
        prefs(ctx).getString(Const.NAME + key, null)?.takeIf { it.isNotBlank() }

    fun customIconBase64(ctx: Context, key: String): String? =
        prefs(ctx).getString(Const.ICON + key, null)?.takeIf { it.isNotBlank() }

    fun customIconBitmap(ctx: Context, key: String): Bitmap? = decode(customIconBase64(ctx, key))

    fun shapeEnabled(ctx: Context, key: String): Boolean =
        prefs(ctx).getBoolean(Const.SHAPE + key, true)

    fun isCustomized(ctx: Context, key: String): Boolean {
        val p = prefs(ctx)
        return p.contains(Const.NAME + key) || p.contains(Const.ICON + key) ||
            (p.contains(Const.SHAPE + key) && !p.getBoolean(Const.SHAPE + key, true))
    }

    fun customizedCount(ctx: Context): Int {
        val p = prefs(ctx)
        val keys = HashSet<String>()
        for ((k, v) in p.all) {
            if (k.startsWith(Const.NAME) && v is String && v.isNotBlank()) keys += k.removePrefix(Const.NAME)
            if (k.startsWith(Const.ICON) && v is String && v.isNotBlank()) keys += k.removePrefix(Const.ICON)
            if (k.startsWith(Const.SHAPE) && v == false) keys += k.removePrefix(Const.SHAPE)
        }
        return keys.size
    }

    fun iconCount(ctx: Context): Int = prefs(ctx).all.count {
        it.key.startsWith(Const.ICON) && it.value is String && (it.value as String).isNotBlank()
    }

    /** 全局「隐藏双开应用左下角标识」开关，默认关闭。 */
    @JvmStatic
    fun badgeHide(ctx: Context): Boolean = prefs(ctx).getBoolean(BADGE_HIDE_PREF, false)

    fun setBadgeHide(ctx: Context, enabled: Boolean): Boolean =
        runCatching { prefs(ctx).edit().putBoolean(BADGE_HIDE_PREF, enabled).commit() }.getOrDefault(false)

    /** 单个分身应用的「隐藏角标」开关（仅克隆用户 key，例如 com.tencent.mm@999）。 */
    @JvmStatic
    fun badgeHidden(ctx: Context, key: String): Boolean =
        isCloneKey(key) && prefs(ctx).getBoolean(Const.BADGE + key, false)

    fun setBadgeHidden(ctx: Context, key: String, enabled: Boolean): Boolean {
        if (!isCloneKey(key)) return false
        return runCatching {
            val e = prefs(ctx).edit()
            if (enabled) e.putBoolean(Const.BADGE + key, true) else e.remove(Const.BADGE + key)
            e.commit()
        }.getOrDefault(false)
    }

    private fun isCloneKey(key: String): Boolean {
        val at = key.lastIndexOf('@')
        if (at <= 0) return false
        val user = key.substring(at + 1).toIntOrNull() ?: return false
        return user in 991..999
    }

    /**
     * 桌面进程（native 角标 Hook）启动早期就能读到的持久标记。
     * 桌面 uid 无法读取 Settings.Global 时序不稳定，也不能写 /data/system；
     * 由具有 Root 的 App 写到桌面自己的 DE 数据目录，文件是否存在才是最终开关。
     */
    fun syncBadgeFlag(ctx: Context, enabled: Boolean): Boolean {
        val dir = "/data/user_de/0/com.miui.home/files"
        val file = "$dir/iconname_badge_hidden"
        val script = if (enabled) {
            "mkdir -p $dir && echo 1 > $file && chmod 644 $file && " +
                "chown \$(stat -c %u:%g $dir) $file && cat $file"
        } else {
            "rm -f $file && (test ! -e $file && echo off)"
        }
        // App 的挂载命名空间里 /data/user_de 是私有 tmpfs，普通 su 会写进假目录、
        // 还因为 cat 读到 1 而误判成功；必须用 su -M 在全局命名空间写。
        var out = RootShell.execGlobal(script)
        var ok = if (enabled) out.trim().endsWith("1") else out.contains("off")
        if (!ok) {
            // 兜底：经 /proc/1/root 走全局视图里的真实路径。
            val alt = script.replace(dir, "/proc/1/root$dir")
            out = RootShell.exec(alt)
            ok = if (enabled) out.trim().endsWith("1") else out.contains("off")
        }
        // 再用全局视图回读，确保桌面进程真能读到（而不是又落在 App 的假目录里）。
        val realFile = "/proc/1/root$file"
        val verify = RootShell.exec(
            "if [ -f $realFile ]; then cat $realFile; else echo missing; fi",
        ).trim()
        val verified = if (enabled) verify == "1" else verify == "missing"
        Log.i("IconName", "syncBadgeFlag enabled=$enabled ok=$ok verified=$verified verify=$verify out=$out")
        return verified
    }

    /** 把全局角标开关发布给桌面进程（Settings.Global，供 ModernHook 在 Application.onCreate 读取）。 */
    fun publishBadgeHide(ctx: Context, enabled: Boolean): String {
        val value = if (enabled) 1 else 0
        var err = runCatching { Settings.Global.putInt(ctx.contentResolver, BADGE_SETTINGS_KEY, value) }
            .exceptionOrNull()
        var readBack = runCatching { Settings.Global.getInt(ctx.contentResolver, BADGE_SETTINGS_KEY, 0) }.getOrNull()
        if (err != null || readBack != value) {
            RootShell.exec("pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS")
            err = runCatching { Settings.Global.putInt(ctx.contentResolver, BADGE_SETTINGS_KEY, value) }
                .exceptionOrNull()
            readBack = runCatching { Settings.Global.getInt(ctx.contentResolver, BADGE_SETTINGS_KEY, 0) }.getOrNull()
        }
        if (err != null || readBack != value) {
            val fallback = RootShell.exec("settings put global $BADGE_SETTINGS_KEY $value")
            readBack = runCatching { Settings.Global.getInt(ctx.contentResolver, BADGE_SETTINGS_KEY, 0) }.getOrNull()
            if (readBack != value) {
                return "写入系统配置失败：${err?.message ?: fallback.ifBlank { "settings put 未生效" }}"
            }
        }
        // 桌面原生角标素材是否隐藏由 syncCloneProxyIcons()/syncBadgeFlag() 统一管理：
        // 有分身代理图标时需要始终隐藏原生素材，角标由代理图标烘焙并在应用信息里按开关补画。
        // 这里只发布全局开关，供各进程的 Java Hook 判断是否去掉角标。
        return "角标开关已写入系统"
    }

    /**
     * 桌面 native 标题补丁（libtitlenative.so）读取的名称表：
     * 每行 "包名<TAB>分身用户<TAB>自定义名称"，写在桌面进程自己的 files 目录。
     * App 的挂载命名空间里 /data/user_de 是私有 tmpfs，必须经 su -M 写全局视图。
     */
    fun publishCloneNames(ctx: Context): Boolean {
        val p = prefs(ctx)
        val sb = StringBuilder()
        for ((k, v) in p.all) {
            if (!k.startsWith(Const.NAME) || v !is String || v.isBlank()) continue
            val key = k.removePrefix(Const.NAME)
            val at = key.lastIndexOf('@')
            if (at <= 0) continue
            val user = key.substring(at + 1).toIntOrNull() ?: continue
            if (user !in 991..999) continue
            val pkg = key.substring(0, at)
            if (pkg.isBlank()) continue
            val name = v.trim().replace('\t', ' ').replace('\r', ' ').replace('\n', ' ')
            if (name.isEmpty()) continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(pkg).append('\t').append(user).append('\t').append(name)
        }
        val b64 = Base64.encodeToString(sb.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val dir = "/data/user_de/0/com.miui.home/files"
        val file = "$dir/iconname-clone-names.tsv"
        val cmd = "mkdir -p $dir && echo '$b64' | base64 -d > '$file' && chmod 644 '$file' && " +
            "chown \$(stat -c %u:%g $dir) '$file'"
        val out = RootShell.execGlobal(cmd)
        // 用全局视图回读确认，避免再写进 App 的私有 tmpfs；同时校验内容长度。
        val size = RootShell.exec("stat -c %s /proc/1/root$file 2>/dev/null").trim().toIntOrNull()
        val expected = sb.toString().toByteArray(Charsets.UTF_8).size
        val ok = out.startsWith("ERROR:") == false && size == expected
        Log.i("IconName", "publishCloneNames expected=$expected size=$size out=$out")
        return ok
    }

    /** 当前所有可启动的分身应用 key（包名@用户，按字典序）。 */
    @JvmStatic
    fun cloneKeys(ctx: Context): List<String> {
        val la = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: return emptyList()
        val out = sortedSetOf<String>()
        for (u in runCatching { la.profiles }.getOrElse { emptyList() }) {
            val uid = userIdOf(u)
            if (uid !in 991..999) continue
            val list = runCatching { la.getActivityList(null, u) }.getOrElse { continue }
            for (info in list) {
                val pkg = info.componentName.packageName
                if (pkg == Const.SELF) continue
                out.add("$pkg@$uid")
            }
        }
        return out.toList()
    }

    /**
     * 分身独立图标：HyperOS 4 桌面按 icon_package 加载主题图标，无法区分主应用和分身。
     * 给每个可启动分身分配一个已安装的占位包（com.miro.iconname.cloneiconN），由 native
     * 只替换 DTO 的 icon_package，启动 intent 保持不变；ThemeIcons 再把分身图或该分身
     * 自己的应用图标写进主题包中占位包对应的条目，并按开关决定是否烘焙双开角标。
     * 按 key 排序后依次分配，保证 App 与 ThemeIcons 使用同一套映射。
     */
    @JvmStatic
    fun cloneProxyAssignments(ctx: Context): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((index, key) in cloneKeys(ctx).withIndex()) {
            if (index >= PROXY_COUNT) break
            out[key] = "com.miro.iconname.cloneicon${index + 1}"
        }
        return out
    }

    private fun writeHomeFile(fileName: String, content: String): Boolean {
        val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val dir = "/data/user_de/0/com.miui.home/files"
        val file = "$dir/$fileName"
        val cmd = "mkdir -p $dir && echo '$b64' | base64 -d > '$file' && chmod 644 '$file' && " +
            "chown \$(stat -c %u:%g $dir) '$file'"
        val out = RootShell.execGlobal(cmd)
        val size = RootShell.exec("stat -c %s /proc/1/root$file 2>/dev/null").trim().toIntOrNull()
        val expected = content.toByteArray(Charsets.UTF_8).size
        val ok = out.startsWith("ERROR:") == false && size == expected
        Log.i("IconName", "writeHomeFile $fileName expected=$expected size=$size ok=$ok")
        return ok
    }

    /** 发布桌面 native 读取的分身图标代理表：包名、分身用户、代理包名。 */
    fun publishCloneProxyIcons(ctx: Context, empty: Boolean = false): Boolean {
        val sb = StringBuilder()
        if (!empty) {
            for ((key, proxy) in cloneProxyAssignments(ctx)) {
                val at = key.lastIndexOf('@')
                if (at <= 0) continue
                val user = key.substring(at + 1).toIntOrNull() ?: continue
                val pkg = key.substring(0, at)
                if (pkg.isBlank() || pkg.contains('\t') || pkg.contains('\n')) continue
                sb.append(pkg).append('\t').append(user).append('\t').append(proxy).append('\n')
            }
        }
        return writeHomeFile("iconname-clone-icons.tsv", sb.toString())
    }

    /** 确保当前分配到的占位包都已安装；占位包没有启动入口，不会出现在桌面/应用列表。 */
    private fun ensureCloneProxies(ctx: Context): Boolean {
        var ok = true
        for (proxy in cloneProxyAssignments(ctx).values) {
            val slot = Regex("cloneicon(\\d+)$").find(proxy)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: continue
            val installed = RootShell.exec("pm path $proxy 2>/dev/null").contains("package:")
            if (installed) continue
            val assetPath = "cloneicon/proxy$slot.apk"
            val dest = File(ctx.cacheDir, "cloneicon-proxy-$slot.apk")
            val copied = runCatching {
                ctx.assets.open(assetPath).use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
            }.isSuccess
            if (!copied) {
                Log.w("IconName", "ensureCloneProxies copy failed: $assetPath")
                ok = false
                continue
            }
            val out = RootShell.exec("pm install -r -g '${dest.absolutePath}' 2>&1")
            Log.i("IconName", "ensureCloneProxies install $proxy -> $out")
            if (!out.contains("Success")) ok = false
        }
        return ok
    }

    /** 判断主题/代理同步结果是否为失败（供界面提示与回滚使用）。 */
    fun syncFailed(msg: String): Boolean =
        msg.startsWith("失败") || msg.startsWith("无法") || msg.startsWith("写入失败")

    private fun readNativeBadgeFlag(): Boolean {
        val out = RootShell.exec(
            "cat /proc/1/root/data/user_de/0/com.miui.home/files/iconname_badge_hidden 2>/dev/null",
        ).trim()
        return out == "1"
    }

    /**
     * 写桌面原生角标素材的隐藏标记。标记变化时桌面已打开的素材不会重新读取，
     * 所以变化后立即重启桌面。
     */
    private fun setNativeBadgeSuppression(ctx: Context, enabled: Boolean): Boolean {
        val was = readNativeBadgeFlag()
        val ok = syncBadgeFlag(ctx, enabled)
        if (ok && was != enabled) restartHome(ctx)
        return ok
    }

    /**
     * 把分身代理包、桌面映射表、主题图标包和原生角标抑制标记对齐。
     * 只要存在可代理的分身，桌面原生角标素材就整体隐藏；角标是否显示由全局开关和
     * 每个分身的 badgeHidden 写到代理主题图标里，这样按应用隐藏不会影响其他分身，
     * 启动 intent / 用户仍然是 user 999。
     */
    private fun syncProxyRuntime(ctx: Context, force: Boolean): String {
        val keys = cloneKeys(ctx)
        val tooMany = keys.size > PROXY_COUNT
        val bakeCapable = keys.isNotEmpty() && !tooMany

        if (!ensureCloneProxies(ctx)) {
            publishCloneProxyIcons(ctx, empty = true)
            setNativeBadgeSuppression(ctx, badgeHide(ctx))
            return "失败：分身图标代理包不可用，桌面图标保持原样"
        }
        val mapOk = if (tooMany) publishCloneProxyIcons(ctx, empty = true) else publishCloneProxyIcons(ctx)
        if (!mapOk) {
            publishCloneProxyIcons(ctx, empty = true)
            setNativeBadgeSuppression(ctx, badgeHide(ctx))
            return "失败：分身图标映射表写入失败"
        }

        val suppress = bakeCapable || badgeHide(ctx)
        val wasSuppressed = readNativeBadgeFlag()
        if (!syncBadgeFlag(ctx, suppress)) {
            return "失败：无法写入桌面角标标记（请确认已授予 Root 权限）"
        }

        val msg = ThemeIcons.sync(ctx, force)
        val failed = syncFailed(msg) ||
            (keys.isNotEmpty() && msg.startsWith("还没有设置自定义图标"))
        if (failed) {
            publishCloneProxyIcons(ctx, empty = true)
            syncBadgeFlag(ctx, badgeHide(ctx))
            if (readNativeBadgeFlag() != wasSuppressed) restartHome(ctx)
            return if (syncFailed(msg)) msg else "失败：无法读取分身应用图标（$msg）"
        }
        // ThemeIcons 重写主题包时会自己重启桌面；只有它没有重写（已是最新/无图标）时，
        // 标记变化才需要在这里补一次重启。
        if (suppress != wasSuppressed &&
            (msg.startsWith("桌面图标已是最新") || msg.startsWith("还没有设置自定义图标"))) {
            restartHome(ctx)
        }
        if (tooMany) {
            return "$msg\n分身应用超过 $PROXY_COUNT 个，按分身代理角标仅对前 $PROXY_COUNT 个生效"
        }
        return msg
    }

    /**
     * 启动时/升级后把分身代理包、桌面映射表和主题图标包对齐。
     * 只有主题包也成功写入（或已是最新）时，桌面映射表才会保留；否则清空映射表，
     * 避免桌面拿到不存在的代理包名而回退扳手图标。
     */
    fun syncCloneProxyIcons(ctx: Context): String = syncProxyRuntime(ctx, force = false)

    fun save(
        ctx: Context,
        key: String,
        name: String,
        iconBase64: String?,
        iconCleared: Boolean,
        shape: Boolean,
    ) {
        val e = prefs(ctx).edit()
        val n = name.trim()
        if (n.isEmpty()) e.remove(Const.NAME + key) else e.putString(Const.NAME + key, n)
        if (iconBase64 != null) e.putString(Const.ICON + key, iconBase64)
        else if (iconCleared) e.remove(Const.ICON + key)
        e.putBoolean(Const.SHAPE + key, shape)
        e.commit()
    }

    fun reset(ctx: Context, key: String) {
        prefs(ctx).edit()
            .remove(Const.NAME + key)
            .remove(Const.ICON + key)
            .remove(Const.SHAPE + key)
            .remove(Const.BADGE + key)
            .commit()
    }

    fun decode(b64: String?): Bitmap? {
        if (b64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun safeKey(key: String): String = key.map { c ->
        if (c.isLetterOrDigit() || c == '.' || c == '_' || c == '@' || c == '-') c else '_'
    }.joinToString("")

    /**
     * 把 SharedPreferences 里的配置发布为：
     *  - Settings.Global: iconname_config（名称、图标路径、形状开关）
     *  - /data/system/iconname/icons/<key>.png（供 system_server / SystemUI 读取）
     *
     * 返回给 UI 展示的结果文案。
     */
    fun publish(ctx: Context): String {
        val p = prefs(ctx)
        val names = JSONObject()
        val icons = JSONObject()
        val shapes = JSONObject()
        val badgeHidden = JSONArray()
        val script = StringBuilder()
        script.append("mkdir -p '$ICON_DIR' && chmod 777 '$DATA_DIR' '$ICON_DIR' 2>/dev/null; ")

        for ((k, v) in p.all) {
            when {
                k.startsWith(Const.NAME) && v is String && v.isNotBlank() ->
                    names.put(k.removePrefix(Const.NAME), v)
                k.startsWith(Const.SHAPE) && v is Boolean ->
                    if (!(v as Boolean)) shapes.put(k.removePrefix(Const.SHAPE), false)
                k.startsWith(Const.BADGE) && v is Boolean -> {
                    val key = k.removePrefix(Const.BADGE)
                    if (v && isCloneKey(key)) badgeHidden.put(key)
                }
                k.startsWith(Const.ICON) && v is String && v.isNotBlank() -> {
                    val key = k.removePrefix(Const.ICON)
                    val bytes = runCatching { Base64.decode(v, Base64.DEFAULT) }.getOrNull() ?: continue
                    val safe = safeKey(key)
                    val tmp = File(ctx.cacheDir, "publish_$safe.png")
                    tmp.writeBytes(bytes)
                    val target = "$ICON_DIR/$safe.png"
                    val stamp = "${System.currentTimeMillis()}_${bytes.contentHashCode()}"
                    icons.put(key, "$target|$stamp")
                    script.append("cp '${tmp.absolutePath}' '$target' && chmod 644 '$target' && ")
                }
            }
        }
        script.append("true")
        RootShell.exec(script.toString())
        // 清理临时发布文件
        runCatching { ctx.cacheDir.listFiles()?.filter { it.name.startsWith("publish_") }?.forEach { it.delete() } }

        val json = JSONObject()
            .put("names", names)
            .put("icons", icons)
            .put("shapes", shapes)
            .put("badgeHidden", badgeHidden)
            .toString()

        // 让 App 能写 Settings.Global（HyperOS 下 root 执行 pm grant 可用）
        RootShell.exec("pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS")
        var err = runCatching {
            Settings.Global.putString(ctx.contentResolver, SETTINGS_KEY, json)
        }.exceptionOrNull()
        // 有些 HyperOS 版本对第三方 App 直接写 Settings.Global 有额外限制；失败时用 root 的
        // `settings put` 兜底（命令替换会把整段 JSON 作为单个参数，不经过二次解析）。
        val readBack = runCatching { Settings.Global.getString(ctx.contentResolver, SETTINGS_KEY) }.getOrNull()
        if (err != null || readBack != json) {
            val tmp = File(ctx.cacheDir, "iconname_config.json")
            tmp.writeText(json, Charsets.UTF_8)
            val fallback = RootShell.exec("settings put global $SETTINGS_KEY \"\$(cat '${tmp.absolutePath}')\"")
            val again = runCatching { Settings.Global.getString(ctx.contentResolver, SETTINGS_KEY) }.getOrNull()
            if (again != json) {
                return "写入系统配置失败：${err?.message ?: fallback.ifBlank { "settings put 未生效" }}"
            }
            err = null
        }
        val badgeMsg = publishBadgeHide(ctx, badgeHide(ctx))
        if (badgeMsg.startsWith("写入系统配置失败")) return badgeMsg
        val namesOk = runCatching { publishCloneNames(ctx) }.getOrDefault(false)
        return "配置已发布（${names.length()} 个名称，${icons.length()} 个图标）" +
            (if (namesOk) "" else "\n分身桌面名称表写入失败")
    }

    /** 读取当前系统里生效的配置，用于排查是否发布成功。 */
    fun readPublished(ctx: Context): String? =
        runCatching { Settings.Global.getString(ctx.contentResolver, SETTINGS_KEY) }.getOrNull()

    /** 写入主题图标包并重启桌面；没有自定义图标时只重启桌面（用于刷新生效名称）。 */
    fun applyIconsAndRestart(ctx: Context): String {
        // 先把代理包装好、映射表写好，再由 ThemeIcons 写主题包并重启桌面；
        // 这样桌面重启时 icon_package 与主题包里的代理图标条目已同时就绪。
        val msg = syncProxyRuntime(ctx, force = true)
        val sidebar = restartSidebarServices()
        if (msg.startsWith("还没有设置自定义图标")) {
            return RootShell.kill(ThemeIcons.homePackage(ctx)) + "\n" + sidebar
        }
        return "$msg\n$sidebar"
    }

    fun restartHome(ctx: Context): String = RootShell.kill(ThemeIcons.homePackage(ctx))

    fun restartSystemUi(): String = RootShell.kill("com.android.systemui")

    /**
     * 「安全服务」(com.miui.securitycenter) 的全局侧边栏和「智能助理」(com.miui.personalassistant)
     * 会缓存应用图标；只重启桌面时侧边栏仍是旧图标，所以改完名称/图标后一并重启它们。
     * 安全服务有 :ui、.remote、.power 等多个进程，按进程名匹配全部结束，由系统自动拉起。
     */
    fun restartSidebarServices(): String {
        val cmd = "for p in \$(ps -A -o PID,NAME | grep -E 'com\\.miui\\.(securitycenter|personalassistant)' | " +
            "awk '{print \$1}'); do kill -9 \$p 2>/dev/null; done; true"
        // 报告要读桌面的 /data/user_de 数据（badge flag、launcher 日志），必须在全局命名空间执行。
        val out = RootShell.execGlobal(cmd)
        return if (out.startsWith("ERROR:")) {
            "重启智能助理/安全服务失败（${out.removePrefix("ERROR: ")}）"
        } else {
            "已重启智能助理与安全服务（侧边栏图标会刷新）"
        }
    }

    /**
     * 生成排查报告到 /sdcard/iconname_report.txt（参考 HyperBarFollow 的报告日志）。
     * 内容：设备/系统信息、当前发布的配置、图标与 Hook 状态、hook.log 以及最近的 IconName logcat。
     */
    fun exportReport(ctx: Context): String {
        // settings 命令在部分 HyperOS 上从 root 子进程调用会偶发 binder 失败，
        // 所以配置值直接在 App 进程读好，再用 base64 塞进报告。
        val cfg = runCatching { Settings.Global.getString(ctx.contentResolver, SETTINGS_KEY) }
            .getOrNull() ?: "(null)"
        val cfgB64 = Base64.encodeToString(cfg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val cmd = "{ " +
            "echo '=== HyperIconName report ==='; " +
            "date '+%Y-%m-%d %H:%M:%S'; " +
            "echo 'app=2.1.0-beta'; " +
            "echo '-- device --'; " +
            "getprop ro.product.model; getprop ro.build.display.id; getprop ro.build.version.release; " +
            "getprop ro.mi.os.version.name; " +
            "dumpsys package com.miro.iconname | grep -E 'versionCode=|versionName=' | head -4; " +
            "echo '-- config --'; " +
            "echo '$cfgB64' | base64 -d; echo; " +
            "echo '-- active --'; " +
            "cat /data/system/iconname/active 2>&1; echo; date +%s; echo; " +
            "echo '-- files --'; " +
            "ls -lZ /data/system/iconname /data/system/theme 2>&1; " +
            "echo '-- hook.log (tail 1200) --'; " +
            "tail -n 1200 /data/system/iconname/hook.log 2>&1; " +
            "echo '-- badge hide --'; " +
            "settings get global iconname_hide_dual_badge; " +
            "pidof com.miui.home; " +
            "echo '-- sidebar services --'; " +
            "ps -A -o PID,NAME | grep -E 'com\\.miui\\.(securitycenter|personalassistant)' | head -12; " +
            "echo '-- badge flag --'; " +
            "ls -l /data/user_de/0/com.miui.home/files/iconname_badge_hidden 2>&1; " +
            "cat /data/user_de/0/com.miui.home/files/iconname_badge_hidden 2>&1; echo; " +
            "for p in \$(pidof com.miui.home); do grep -E 'badgenative|titlenative|com.miro.iconname' /proc/\$p/maps 2>&1 | head -6; done; " +
            "echo '-- clone names map --'; " +
            "cat /data/user_de/0/com.miui.home/files/iconname-clone-names.tsv 2>&1; echo; " +
            "echo '-- titles native log (tail 120) --'; " +
            "tail -n 120 /data/user_de/0/com.miui.home/files/iconname_titles_native.log 2>&1; " +
            "echo '-- launcher hook log (tail 800) --'; " +
            "tail -n 800 /data/user_de/0/com.miui.home/files/iconname_hook.log 2>&1; " +
            "echo '-- launcher badge native log (tail 300) --'; " +
            "tail -n 300 /data/user_de/0/com.miui.home/files/iconname_badge_native.log 2>&1; " +
            "echo '-- launcher debug log (filtered) --'; " +
            "tail -n 8000 /data/user_de/0/com.miui.home/files/debug_log/launcher.log 2>/dev/null | " +
            "grep -E 'com.tencent.mm|handle_apps_callback|refreshAppName|user_id 999|get_label' | tail -120; " +
            "echo '-- logcat IconName (last 400) --'; " +
            "logcat -d -t 400 -s IconName 2>&1; " +
            "echo '-- launcher IconName logcat --'; " +
            "logcat -d -s IconName | grep -E 'com.miui.home|LauncherActivityInfo|launcher refresh|badge setting' | tail -80; " +
            "echo '-- logcat IconNameBadge (last 160) --'; " +
            "logcat -d -t 160 -s IconNameBadge 2>&1; " +
            "} > /sdcard/iconname_report.txt 2>&1; " +
            "if [ -s /sdcard/iconname_report.txt ]; then echo DONE; else echo FAILED; fi"
        val out = RootShell.exec(cmd)
        return if (out.contains("DONE")) {
            "报告已生成：/sdcard/iconname_report.txt"
        } else if (out.startsWith("ERROR:")) {
            "生成失败：无法获取 Root（${out.removePrefix("ERROR: ")}）"
        } else {
            "生成失败，请确认已授予 Root 权限"
        }
    }

    fun loadApps(ctx: Context): List<AppEntry> {
        val la = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val pm = ctx.packageManager
        val seen = HashSet<String>()
        val out = ArrayList<AppEntry>()
        for (u in la.profiles) {
            val uid = userIdOf(u)
            val list: List<LauncherActivityInfo> = runCatching { la.getActivityList(null, u) }.getOrElse { continue }
            for (info in list) {
                val pkg = info.componentName.packageName
                val key = if (uid == 0) pkg else "$pkg@$uid"
                if (pkg == Const.SELF || !seen.add(key)) continue
                // 显示“原名”时要用真实的应用原名；LauncherActivityInfo.label 会被模块
                // 按用户改名（自定义名称），getUserBadgedLabel 还会给分身追加“克隆”。
                val label = runCatching {
                    // getApplicationInfo 会被 system_server 里的名称 Hook 改写（拿到用户自定义名），
                    // getPackageInfo 不在 Hook 列表里，用它取真实的应用原名。
                    val appInfo = pm.getPackageInfo(pkg, 0).applicationInfo ?: error("no app info")
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: runCatching { pm.getUserBadgedLabel(info.label, u).toString() }
                        .getOrElse { info.label?.toString() ?: pkg }
                val icon = runCatching { info.getBadgedIcon(0).toBitmap(128, 128) }.getOrNull()
                    ?: runCatching { info.getIcon(0).toBitmap(128, 128) }.getOrNull()
                    ?: runCatching { pm.getApplicationIcon(pkg).toBitmap(128, 128) }.getOrNull()
                    ?: continue
                out += AppEntry(pkg, key, uid, label, icon)
            }
        }
        return out.sortedWith(compareBy({ it.label.lowercase(Locale.ROOT) }, { it.pkg }))
    }

    private fun userIdOf(u: UserHandle): Int = runCatching {
        UserHandle::class.java.getMethod("getIdentifier").invoke(u) as Int
    }.getOrDefault(u.hashCode())
}
