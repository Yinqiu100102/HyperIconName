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
import androidx.core.graphics.drawable.toBitmap
import com.miro.iconname.Const
import com.miro.iconname.ThemeIcons
import org.json.JSONObject
import java.io.File
import java.util.Locale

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
    fun badgeHide(ctx: Context): Boolean = prefs(ctx).getBoolean(BADGE_HIDE_PREF, false)

    fun setBadgeHide(ctx: Context, enabled: Boolean): Boolean =
        runCatching { prefs(ctx).edit().putBoolean(BADGE_HIDE_PREF, enabled).commit() }.getOrDefault(false)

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
        return "角标开关已写入系统"
    }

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
        val script = StringBuilder()
        script.append("mkdir -p '$ICON_DIR' && chmod 777 '$DATA_DIR' '$ICON_DIR' 2>/dev/null; ")

        for ((k, v) in p.all) {
            when {
                k.startsWith(Const.NAME) && v is String && v.isNotBlank() ->
                    names.put(k.removePrefix(Const.NAME), v)
                k.startsWith(Const.SHAPE) && v is Boolean ->
                    if (!(v as Boolean)) shapes.put(k.removePrefix(Const.SHAPE), false)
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
        return "配置已发布（${names.length()} 个名称，${icons.length()} 个图标）"
    }

    /** 读取当前系统里生效的配置，用于排查是否发布成功。 */
    fun readPublished(ctx: Context): String? =
        runCatching { Settings.Global.getString(ctx.contentResolver, SETTINGS_KEY) }.getOrNull()

    /** 写入主题图标包并重启桌面；没有自定义图标时只重启桌面（用于刷新生效名称）。 */
    fun applyIconsAndRestart(ctx: Context): String {
        val msg = ThemeIcons.sync(ctx, true)
        if (msg.startsWith("还没有设置自定义图标")) {
            return RootShell.kill(ThemeIcons.homePackage(ctx))
        }
        return msg
    }

    fun restartHome(ctx: Context): String = RootShell.kill(ThemeIcons.homePackage(ctx))

    fun restartSystemUi(): String = RootShell.kill("com.android.systemui")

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
            "echo 'app=2.0.18'; " +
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
            "for p in \$(pidof com.miui.home); do grep badgenative /proc/\$p/maps 2>&1 | head -3; done; " +
            "echo '-- logcat IconName (last 400) --'; " +
            "logcat -d -t 400 -s IconName 2>&1; " +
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
                val label = runCatching { pm.getUserBadgedLabel(info.label, u).toString() }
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
