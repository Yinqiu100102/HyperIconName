package com.miro.iconname;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ComponentInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.PackageItemInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Binder;
import android.os.SystemClock;
import android.os.UserHandle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/**
 * IconName —— libxposed API 102 入口（LSPosed 2.2.x）。
 *
 * HyperOS 4 的 com.miui.home 由 hyos_spawner 拉起、本身没有 classes.dex；但桌面进程仍
 * 加载框架类，并通过 Rust/JNI 调用 LauncherActivityInfo.getLabel/getIcon 等 API。因此：
 *   - 桌面名称：system_server 改写 LauncherApps / PackageManager 返回的副本，同时在
 *     桌面进程 Hook LauncherActivityInfo.getLabel / PackageManager.getApplicationLabel；
 *   - 桌面图标：主应用仍写 /data/system/theme/icons；分身图标按用户由桌面进程的
 *     LauncherActivityInfo.getIcon Hook 与框架图标 Hook 提供；
 *   - 通知、设置、手机管家等：安装到对应作用域进程，走通用 PackageManager / SystemUI Hook；
 *   - 双开角标：桌面进程 native 库替换 xspace 角标素材（libbadgenative.so）。
 *
 * App 的配置发布到 Settings.Global（iconname_config），图标文件放在
 * /data/system/iconname/icons/，system_server 可直接读取。不再使用旧版
 * XSharedPreferences / xposedsharedprefs。
 */
public final class ModernHook extends XposedModule {
    private static final String TAG = "IconName";
    private static final String SETTINGS_KEY = "iconname_config";
    private static final String BADGE_SETTINGS_KEY = "iconname_hide_dual_badge";
    /** 角标隐藏功能暂时关闭；以后修好再把此开关改为 true 并重新构建。 */
    private static final boolean BADGE_HIDE_FEATURE = false;
    private static final String DATA_DIR = "/data/system/iconname";
    private static final String ACTIVE_FILE = DATA_DIR + "/active";
    private static final int CONFIG_TTL_MS = 1500;
    private static final int SYSUI_ICON_PX = 192;

    private static final Set<String> LAUNCHERS = new HashSet<>(Collections.singletonList("com.miui.home"));
    private static final Map<Integer, Boolean> launcherUids = new ConcurrentHashMap<>();

    private static volatile Config config = Config.EMPTY;
    private static volatile String lastJson = "\u0000";
    private static volatile long lastConfigReadAt;
    private static final Map<String, Bitmap> rawCache = new ConcurrentHashMap<>();
    private static final Map<String, Bitmap> styledCache = new ConcurrentHashMap<>();
    private static final Map<String, String> origLabels = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> bypass = new ThreadLocal<>();
    private static Boolean miuiIcons;
    private static volatile boolean frameworkHooked;
    private static volatile boolean systemHooked;
    private static volatile boolean sysuiHooked;
    private static volatile boolean launcherBadgeHooked;
    private static volatile boolean badgeNativeLoaded;
    private static volatile boolean launcherProcess;
    private static volatile boolean badgeHideSetting;
    private static volatile int hooksInstalled;
    private static volatile boolean badgeRetryScheduled;
    private static volatile android.database.ContentObserver configObserver;
    private static android.os.FileObserver themeObserver;
    private static android.os.FileObserver themeDirObserver;

    // ---------------------------------------------------------------- 生命周期

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        String process = param.getProcessName();
        log("loaded process=" + process + " system=" + param.isSystemServer());
        // 只在系统桌面进程加载 native 角标库；其他作用域进程保持纯 Java。
        if (process != null && (process.equals("com.miui.home") || process.startsWith("com.miui.home:"))) {
            try {
                initLauncherEarly(ModernHook.class.getClassLoader(), "onModuleLoaded");
            } catch (Throwable t) {
                log("launcher early init failed", t);
            }
        }
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        try {
            if ("com.miui.home".equals(param.getPackageName())) {
                ClassLoader cl = param.getDefaultClassLoader();
                if (cl == null) cl = ModernHook.class.getClassLoader();
                initLauncherEarly(cl, "onPackageLoaded");
            }
        } catch (Throwable t) {
            log("onPackageLoaded failed", t);
        }
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        if (systemHooked) return;
        systemHooked = true;
        try {
            ClassLoader cl = param.getClassLoader();
            installLauncherAppsHooks(cl);
            watchThemeIcons();
            markActive();
            log("system_server hooks installed");
        } catch (Throwable t) {
            log("system_server install failed", t);
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        try {
            String pkg = param.getPackageName();
            if ("android".equals(pkg) || "system".equals(pkg)) return;
            ClassLoader cl = param.getClassLoader();
            if ("com.miui.home".equals(pkg)) {
                initLauncherEarly(cl, "onPackageReady");
            }
            ensureFrameworkHooks(cl, pkg);
            if ("com.android.systemui".equals(pkg) && !sysuiHooked) {
                sysuiHooked = true;
                installSystemUiHooks(cl);
                log("SystemUI hooks installed");
            }
        } catch (Throwable t) {
            log("onPackageReady failed", t);
        }
    }

    /**
     * 桌面没有自己的 classes.dex，不同 LSPosed 版本对它的 PackageReady 时机不完全一致。
     * 这里在 onModuleLoaded / onPackageLoaded / onPackageReady 都尝试一次：先装框架 Hook
     * 和 Application.onCreate 角标 Hook，再尝试读取角标开关；失败时后续回调会重试。
     */
    private synchronized void initLauncherEarly(ClassLoader cl, String where) {
        launcherProcess = true;
        if (cl == null) cl = ModernHook.class.getClassLoader();
        ensureFrameworkHooks(cl, where + " com.miui.home");
        if (BADGE_HIDE_FEATURE) {
            loadBadgeNative();
            installLauncherBadgeHook(cl);
            if (!applyBadgeSettingEarly(where)) scheduleBadgeSettingRetry();
        } else {
            badgeHideSetting = false;
        }
    }

    private synchronized void ensureFrameworkHooks(ClassLoader cl, String where) {
        if (frameworkHooked) return;
        frameworkHooked = true;
        int before = hooksInstalled;
        try {
            installFrameworkHooks(cl);
        } catch (Throwable t) {
            frameworkHooked = false;
            log("framework hooks install failed in " + where, t);
            return;
        }
        if (hooksInstalled == before) {
            frameworkHooked = false;
            log("framework hooks not installed in " + where);
            return;
        }
        log("framework hooks installed in " + where);
    }

    private static boolean applyBadgeSettingEarly(String where) {
        if (!launcherProcess) return false;
        try {
            Context ctx = resolveContext();
            if (ctx == null) {
                log("badge setting (" + where + "): context not ready");
                return false;
            }
            int enabled = Settings.Global.getInt(ctx.getContentResolver(), BADGE_SETTINGS_KEY, 0);
            badgeHideSetting = enabled == 1;
            if (badgeNativeLoaded) BadgeNative.setEnabled(enabled == 1);
            log("badge setting (" + where + ")=" + enabled);
            return true;
        } catch (Throwable t) {
            log("badge setting (" + where + ") failed", t);
            return false;
        }
    }

    private static void scheduleBadgeSettingRetry() {
        if (badgeRetryScheduled) return;
        badgeRetryScheduled = true;
        try {
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(() -> {
                if (!applyBadgeSettingEarly("retry")) {
                    badgeRetryScheduled = false;
                }
            }, 1500L);
        } catch (Throwable t) {
            badgeRetryScheduled = false;
            log("badge setting retry schedule failed", t);
        }
    }

    // ---------------------------------------------------------------- 双开角标（桌面 native 资源和钩子）

    private static void loadBadgeNative() {
        if (badgeNativeLoaded) return;
        synchronized (ModernHook.class) {
            if (badgeNativeLoaded) return;
            try {
                System.loadLibrary("badgenative");
                badgeNativeLoaded = true;
                log("badgenative loaded");
            } catch (Throwable t) {
                log("badgenative load failed: " + t);
            }
        }
    }

    /**
     * HyperOS 4 的 com.miui.home 没有 classes.dex，双开角标由 Flutter/Rust 直接读取
     * APK 里的 ic_corp_icon_xspace*.png。这里只在桌面进程加载 native 库，并在
     * Application.onCreate 时把 App 发布的开关传给 native，决定是否替换该 PNG。
     */
    private synchronized void installLauncherBadgeHook(ClassLoader cl) {
        if (launcherBadgeHooked) return;
        loadBadgeNative();
        if (!badgeNativeLoaded) {
            log("launcher badge hook skipped: badgenative not loaded");
            return;
        }
        if (cl == null) cl = ModernHook.class.getClassLoader();
        try {
            Class<?> appCls = findClass("android.app.Application", cl);
            if (appCls == null) {
                log("launcher badge hook skipped: Application class missing");
                return;
            }
            Method onCreate = appCls.getDeclaredMethod("onCreate");
            onCreate.setAccessible(true);
            hook(onCreate).intercept(chain -> {
                Object self = chain.getThisObject();
                try {
                    if (self instanceof Context) {
                        int enabled = 0;
                        try {
                            enabled = Settings.Global.getInt(
                                    ((Context) self).getContentResolver(), BADGE_SETTINGS_KEY, 0);
                        } catch (Throwable t) {
                            log("read badge setting failed: " + t);
                        }
                        BadgeNative.setEnabled(enabled == 1);
                        badgeHideSetting = enabled == 1;
                        log("launcher badge setting=" + enabled);
                    }
                } catch (Throwable t) {
                    log("apply badge setting failed", t);
                }
                return chain.proceed();
            });
            launcherBadgeHooked = true;
            hooksInstalled++;
            log("launcher Application.onCreate badge hook installed");
        } catch (Throwable t) {
            log("launcher badge hook install failed", t);
        }
    }

    // ---------------------------------------------------------------- 配置（Settings.Global）

    private static final class Config {
        static final Config EMPTY = new Config(Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());
        final Map<String, String> names;
        /** key -> "path|stamp" */
        final Map<String, String> icons;
        final Map<String, Boolean> shapes;

        Config(Map<String, String> names, Map<String, String> icons, Map<String, Boolean> shapes) {
            this.names = names;
            this.icons = icons;
            this.shapes = shapes;
        }

        static Config parse(String json) {
            if (json == null || json.trim().isEmpty()) return EMPTY;
            try {
                JSONObject root = new JSONObject(json);
                Map<String, String> n = new HashMap<>();
                Map<String, String> i = new HashMap<>();
                Map<String, Boolean> s = new HashMap<>();
                JSONObject names = root.optJSONObject("names");
                if (names != null) {
                    for (java.util.Iterator<String> it = names.keys(); it.hasNext(); ) {
                        String k = it.next();
                        String v = names.optString(k, "");
                        if (!v.isEmpty()) n.put(k, v);
                    }
                }
                JSONObject icons = root.optJSONObject("icons");
                if (icons != null) {
                    for (java.util.Iterator<String> it = icons.keys(); it.hasNext(); ) {
                        String k = it.next();
                        String v = icons.optString(k, "");
                        if (!v.isEmpty()) i.put(k, v);
                    }
                }
                JSONObject shapes = root.optJSONObject("shapes");
                if (shapes != null) {
                    for (java.util.Iterator<String> it = shapes.keys(); it.hasNext(); ) {
                        String k = it.next();
                        s.put(k, shapes.optBoolean(k, true));
                    }
                }
                return new Config(n, i, s);
            } catch (Throwable t) {
                log("bad config json: " + t);
                return EMPTY;
            }
        }
    }

    private static Config currentConfig() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastConfigReadAt < CONFIG_TTL_MS) return config;
        synchronized (ModernHook.class) {
            if (now - lastConfigReadAt < CONFIG_TTL_MS) return config;
            lastConfigReadAt = now;
            try {
                Context ctx = resolveContext();
                if (ctx == null) return config;
                ensureConfigObserver(ctx);
                String json = Settings.Global.getString(ctx.getContentResolver(), SETTINGS_KEY);
                if (json == null) json = "";
                badgeHideSetting = Settings.Global.getInt(
                        ctx.getContentResolver(), BADGE_SETTINGS_KEY, 0) == 1;
                if (!json.equals(lastJson)) {
                    config = Config.parse(json);
                    lastJson = json;
                    rawCache.clear();
                    styledCache.clear();
                    log("config loaded: names=" + config.names.size() + " icons=" + config.icons.size());
                }
            } catch (Throwable t) {
                log("read config failed: " + t);
            }
        }
        return config;
    }

    /** 配置发布后立刻失效缓存，避免桌面重启后的第一次读取仍拿到 1.5 秒内的旧配置。 */
    private static void ensureConfigObserver(Context ctx) {
        if (configObserver != null) return;
        try {
            android.os.Looper looper = android.os.Looper.getMainLooper();
            if (looper == null) return;
            android.database.ContentObserver observer = new android.database.ContentObserver(
                    new android.os.Handler(looper)) {
                @Override
                public void onChange(boolean selfChange) {
                    synchronized (ModernHook.class) {
                        lastConfigReadAt = 0L;
                    }
                }
            };
            ctx.getContentResolver().registerContentObserver(
                    Settings.Global.getUriFor(SETTINGS_KEY), false, observer);
            ctx.getContentResolver().registerContentObserver(
                    Settings.Global.getUriFor(BADGE_SETTINGS_KEY), false, observer);
            configObserver = observer;
            log("config observer installed");
        } catch (Throwable t) {
            log("config observer failed", t);
        }
    }

    private static boolean isCloneUser(int userId) {
        return userId >= 991 && userId <= 999;
    }

    private static int userOfHandle(UserHandle user) {
        if (user == null) return 0;
        try {
            Object id = user.getClass().getMethod("getIdentifier").invoke(user);
            if (id instanceof Integer) return (Integer) id;
        } catch (Throwable ignored) {
        }
        return userFromObject(user);
    }

    /** 读取当前全局角标开关（同时触发配置缓存刷新）。 */
    private static boolean badgeHideEnabled() {
        currentConfig();
        return BADGE_HIDE_FEATURE && badgeHideSetting;
    }

    private static Context resolveContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                try {
                    Context c = (Context) at.getMethod("getSystemContext").invoke(thread);
                    if (c != null) return c;
                } catch (Throwable ignored) {
                }
                try {
                    Context c = (Context) at.getMethod("getApplication").invoke(thread);
                    if (c != null) return c;
                } catch (Throwable ignored) {
                }
            }
            Class<?> ag = Class.forName("android.app.AppGlobals");
            return (Context) ag.getMethod("getInitialApplication").invoke(null);
        } catch (Throwable t) {
            log("resolveContext failed: " + t);
            return null;
        }
    }

    private static String nameFor(String key) {
        if (key == null) return null;
        return currentConfig().names.get(key);
    }

    private static boolean hasIcon(String key) {
        return iconSpecForKey(key) != null;
    }

    /** 分身没有单独设置图标时沿用主应用图标；设置了自己的图标后以分身为准。 */
    private static String iconSpecForKey(String key) {
        if (key == null) return null;
        Config c = currentConfig();
        String spec = c.icons.get(key);
        if (spec != null) return spec;
        int at = key.lastIndexOf('@');
        if (at > 0) return c.icons.get(key.substring(0, at));
        return null;
    }

    private static String key(String pkg, int userId) {
        return userId <= 0 ? pkg : pkg + "@" + userId;
    }

    private static int userOf(ApplicationInfo ai) {
        return ai == null ? 0 : ai.uid / 100000;
    }

    private static String keyOf(PackageItemInfo pi) {
        ApplicationInfo ai = pi instanceof ApplicationInfo ? (ApplicationInfo) pi
                : pi instanceof ComponentInfo ? ((ComponentInfo) pi).applicationInfo : null;
        return key(pi.packageName, userOf(ai));
    }

    private static String keyOf(LauncherActivityInfo l) {
        android.content.ComponentName cn = l.getComponentName();
        if (cn == null) return null;
        int u = 0;
        try {
            UserHandle uh = l.getUser();
            if (uh != null) {
                Object id = uh.getClass().getMethod("getIdentifier").invoke(uh);
                if (id instanceof Integer) u = (Integer) id;
            }
        } catch (Throwable ignored) {
        }
        if (u <= 0) u = userOf(l.getApplicationInfo());
        return key(cn.getPackageName(), u);
    }

    private static int resolveUser(ApplicationInfo ai, int hintUser) {
        int u = userOf(ai);
        return (u <= 0 && hintUser > 0) ? hintUser : u;
    }

    // ---------------------------------------------------------------- 图标（系统内 Drawable）

    private static Drawable iconFor(String key) {
        if (key == null) return null;
        Config c = currentConfig();
        String spec = iconSpecForKey(key);
        if (spec == null) return null;
        Bitmap raw = rawBitmap(spec);
        if (raw == null) return null;
        Boolean shape = c.shapes.get(key);
        Bitmap b;
        if (shape != null && !shape) {
            b = raw;
        } else {
            b = styledCache.get(spec);
            if (b == null) {
                b = themeStyled(raw);
                if (b == null) b = roundRect(raw);
                styledCache.put(spec, b);
            }
        }
        return new BitmapDrawable(Resources.getSystem(), b);
    }

    private static Bitmap styledBitmapFor(String key) {
        Drawable d = iconFor(key);
        return d instanceof BitmapDrawable ? ((BitmapDrawable) d).getBitmap() : null;
    }

    private static Bitmap rawBitmap(String spec) {
        Bitmap b = rawCache.get(spec);
        if (b != null) return b;
        try {
            int sep = spec.lastIndexOf('|');
            String path = sep > 0 ? spec.substring(0, sep) : spec;
            b = BitmapFactory.decodeFile(path);
            if (b != null) rawCache.put(spec, b);
            else log("icon decode failed: " + path);
        } catch (Throwable t) {
            log("icon read failed", t);
        }
        return b;
    }

    private static boolean hasMiuiIconEngine() {
        if (miuiIcons == null) {
            try {
                Class.forName("miui.content.res.IconCustomizer");
                miuiIcons = Boolean.TRUE;
            } catch (Throwable t) {
                miuiIcons = Boolean.FALSE;
            }
        }
        return miuiIcons;
    }

    private static Bitmap themeStyled(Bitmap raw) {
        if (!hasMiuiIconEngine()) return null;
        try {
            Class<?> ic = Class.forName("miui.content.res.IconCustomizer");
            Method m = ic.getMethod("generateIconStyleDrawable", Drawable.class);
            Object r = m.invoke(null, new BitmapDrawable(Resources.getSystem(), raw));
            if (r instanceof BitmapDrawable) return ((BitmapDrawable) r).getBitmap();
        } catch (Throwable t) {
            log("IconCustomizer unavailable: " + t);
        }
        return null;
    }

    private static Bitmap roundRect(Bitmap raw) {
        int s = SYSUI_ICON_PX;
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Path p = new Path();
        p.addRoundRect(new RectF(0, 0, s, s), s * 0.225f, s * 0.225f, Path.Direction.CW);
        c.clipPath(p);
        c.drawBitmap(raw, null, new Rect(0, 0, s, s), new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    // ---------------------------------------------------------------- system_server：桌面名称

    private void installLauncherAppsHooks(ClassLoader cl) {
        Class<?> impl = findClass("com.android.server.pm.LauncherAppsService$LauncherAppsImpl", cl);
        if (impl != null) {
            hookAll(impl, "getLauncherActivities", chain -> {
                Object result = chain.proceed();
                try {
                    Object list = listOf(result);
                    if (list instanceof List) {
                        int reqUser = userIdFromArgs(chain.getArgs());
                        for (Object info : (List<?>) list) prepareLauncherInfo(info, reqUser);
                    }
                } catch (Throwable t) {
                    log("getLauncherActivities rename failed", t);
                }
                return result;
            });
            // 应用抽屉 / 搜索走 queryIntentLauncherActivities，和 getLauncherActivities 是两条路径。
            hookAll(impl, "queryIntentLauncherActivities", chain -> {
                Object result = chain.proceed();
                try {
                    if (result instanceof List) {
                        int reqUser = userIdFromArgs(chain.getArgs());
                        for (Object info : (List<?>) result) prepareLauncherInfo(info, reqUser);
                    }
                } catch (Throwable t) {
                    log("queryIntentLauncherActivities rename failed", t);
                }
                return result;
            });
            hookAll(impl, "resolveLauncherActivityInternal", chain -> {
                Object result = chain.proceed();
                try {
                    prepareLauncherInfo(result, userIdFromArgs(chain.getArgs()));
                } catch (Throwable t) {
                    log("resolveLauncherActivityInternal rename failed", t);
                }
                return result;
            });
            hookAll(impl, "getApplicationInfo", chain -> {
                Object result = chain.proceed();
                try {
                    if (result instanceof ApplicationInfo) {
                        ApplicationInfo ai = (ApplicationInfo) result;
                        int u = resolveUser(ai, userIdFromArgs(chain.getArgs()));
                        String n = nameFor(key(ai.packageName, u));
                        boolean fixUser = u > 0 && userOf(ai) != u;
                        if (n != null || fixUser) {
                            if (n != null) {
                                log("LauncherApps.getApplicationInfo " + ai.packageName + " -> " + n);
                            }
                            return prepareApplicationInfo(ai, n, u);
                        }
                    }
                } catch (Throwable t) {
                    log("LauncherApps.getApplicationInfo rename failed", t);
                }
                return result;
            });
        }

        Class<?> pmBase = findClass("com.android.server.pm.IPackageManagerBase", cl);
        if (pmBase != null) {
            hookAll(pmBase, "getApplicationInfo", chain -> {
                Object result = chain.proceed();
                try {
                    if (result instanceof ApplicationInfo) {
                        ApplicationInfo ai = (ApplicationInfo) result;
                        int u = resolveUser(ai, userIdFromArgs(chain.getArgs()));
                        String n = nameFor(key(ai.packageName, u));
                        boolean fixUser = u > 0 && userOf(ai) != u;
                        if (n != null || fixUser) {
                            if (n != null) {
                                log("PM.getApplicationInfo " + ai.packageName + " u=" + u + " -> " + n);
                            }
                            return prepareApplicationInfo(ai, n, u);
                        }
                    }
                } catch (Throwable t) {
                    log("getApplicationInfo rename failed", t);
                }
                return result;
            });
            hookAll(pmBase, "getActivityInfo", chain -> {
                Object result = chain.proceed();
                try {
                    if (result instanceof ActivityInfo) {
                        ActivityInfo ai = (ActivityInfo) result;
                        int u = resolveUser(ai.applicationInfo, userIdFromArgs(chain.getArgs()));
                        String n = nameFor(key(ai.packageName, u));
                        boolean fixUser = u > 0 && ai.applicationInfo != null && userOf(ai.applicationInfo) != u;
                        if (n != null || fixUser) {
                            if (n != null) {
                                log("PM.getActivityInfo " + ai.packageName + " u=" + u + " -> " + n);
                            }
                            return copyPreparedActivityInfo(ai, n, u);
                        }
                    }
                } catch (Throwable t) {
                    log("getActivityInfo rename failed", t);
                }
                return result;
            });
            hookAll(pmBase, "queryIntentActivities", chain -> {
                Object result = chain.proceed();
                try {
                    if (result != null) {
                        Object list = listOf(result);
                        if (list instanceof List) {
                            int reqUser = userIdFromArgs(chain.getArgs());
                            for (Object item : (List<?>) list) {
                                if (!(item instanceof ResolveInfo)) continue;
                                ResolveInfo ri = (ResolveInfo) item;
                                if (ri.activityInfo == null) continue;
                                int u = resolveUser(ri.activityInfo.applicationInfo, reqUser);
                                String n = nameFor(key(ri.activityInfo.packageName, u));
                                boolean fixUser = u > 0 && ri.activityInfo.applicationInfo != null
                                        && userOf(ri.activityInfo.applicationInfo) != u;
                                if (n == null && !fixUser) continue;
                                if (n != null) {
                                    log("PM.queryIntentActivities " + ri.activityInfo.packageName + " u=" + u + " -> " + n);
                                    ri.nonLocalizedLabel = n;
                                    ri.labelRes = 0;
                                }
                                ri.activityInfo = copyPreparedActivityInfo(ri.activityInfo, n, u);
                            }
                        }
                    }
                } catch (Throwable t) {
                    log("queryIntentActivities rename failed", t);
                }
                return result;
            });
        }
    }

    private static ApplicationInfo prepareApplicationInfo(ApplicationInfo ai, String n, int user) {
        ApplicationInfo copy = new ApplicationInfo(ai);
        if (n != null) {
            copy.nonLocalizedLabel = n;
            copy.labelRes = 0;
        }
        if (user > 0 && userOf(copy) != user) {
            int appId = copy.uid % 100000;
            copy.uid = user * 100000 + appId;
        }
        return copy;
    }

    private static ActivityInfo copyPreparedActivityInfo(ActivityInfo ai, String n, int user) {
        ActivityInfo copy = new ActivityInfo(ai);
        if (n != null) {
            copy.nonLocalizedLabel = n;
            copy.labelRes = 0;
        }
        if (ai.applicationInfo != null) {
            // 分身记录只带 mUser=999、applicationInfo.uid 却可能是主用户 uid 时，
            // 客户端 Hook 会按主用户取图；把副本的 uid 对齐到记录所属用户，不改原对象。
            copy.applicationInfo = prepareApplicationInfo(ai.applicationInfo, n, user);
        }
        return copy;
    }

    private static void prepareLauncherInfo(Object info, int hintUser) {
        if (info == null) return;
        try {
            Field f = findField(info.getClass(), "mActivityInfo");
            if (f == null) return;
            Object v = f.get(info);
            if (!(v instanceof ActivityInfo)) return;
            ActivityInfo ai = (ActivityInfo) v;
            // LauncherActivityInfoInternal 自己带 mUser（分身用户 999）。应用信息里
            // ApplicationInfo.uid 可能是分身 UID，但桌面的记录有时只拿主用户 uid，
            // 所以优先用记录上的 mUser，避免分身套用主应用的名字。
            int recordUser = userFromObject(info);
            int u = recordUser > 0 ? recordUser : resolveUser(ai.applicationInfo, hintUser);
            String n = nameFor(key(ai.packageName, u));
            boolean fixUid = u > 0 && ai.applicationInfo != null && userOf(ai.applicationInfo) != u;
            if (n == null && !fixUid) return;
            if (n != null) {
                log("LauncherActivityInfo rename " + ai.packageName + " u=" + u + " -> " + n);
            }
            f.set(info, copyPreparedActivityInfo(ai, n, u));
        } catch (Throwable t) {
            log("prepareLauncherInfo failed", t);
        }
    }

    private static Object listOf(Object result) {
        if (result instanceof List) return result;
        if (result == null) return null;
        try {
            Method getList = result.getClass().getMethod("getList");
            return getList.invoke(result);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isLauncherCaller(Object pm) {
        if (pm == null) return false;
        int uid = Binder.getCallingUid();
        Boolean known = launcherUids.get(uid);
        if (known != null) return known;
        boolean is = false;
        try {
            Method m = findMethod(pm.getClass(), "getNameForUid", int.class);
            if (m != null) {
                m.setAccessible(true);
                Object name = m.invoke(pm, uid);
                is = name instanceof String && LAUNCHERS.contains(name);
                log("caller uid=" + uid + " name=" + name + " launcher=" + is);
            }
        } catch (Throwable ignored) {
        }
        launcherUids.put(uid, is);
        return is;
    }

    private static int userIdFromArgs(List<Object> args) {
        if (args == null) return 0;
        for (int i = args.size() - 1; i >= 0; i--) {
            Object a = args.get(i);
            if (a instanceof UserHandle) {
                try {
                    Object id = a.getClass().getMethod("getIdentifier").invoke(a);
                    if (id instanceof Integer) return (Integer) id;
                } catch (Throwable ignored) {
                }
            }
        }
        if (!args.isEmpty() && args.get(args.size() - 1) instanceof Integer) {
            int v = (Integer) args.get(args.size() - 1);
            if (v >= 0 && v < 10000) return v;
        }
        return 0;
    }

    /** 从 LauncherActivityInfoInternal 的 mUser 等字段读取记录所属用户（分身 = 999）。 */
    private static int userFromObject(Object obj) {
        if (obj == null) return 0;
        try {
            for (Field f : obj.getClass().getDeclaredFields()) {
                String n = f.getName().toLowerCase();
                Class<?> t = f.getType();
                if (t == UserHandle.class) {
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v instanceof UserHandle) {
                        Object id = v.getClass().getMethod("getIdentifier").invoke(v);
                        if (id instanceof Integer) return (Integer) id;
                    }
                } else if ((n.equals("muserid") || n.equals("userid")) && (t == int.class || t == Integer.class)) {
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v instanceof Integer) return (Integer) v;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    // ---------------------------------------------------------------- 通用应用/SystemUI 进程

    private void installFrameworkHooks(ClassLoader cl) {
        Class<?> apm = findClass("android.app.ApplicationPackageManager", cl);
        if (apm != null) {
            hookAll(apm, "getApplicationLabel", chain -> {
                Object result = chain.proceed();
                if (bypass.get() != null) return result;
                try {
                    List<Object> args = chain.getArgs();
                    if (!args.isEmpty() && args.get(0) instanceof ApplicationInfo) {
                        String n = nameFor(keyOf((ApplicationInfo) args.get(0)));
                        if (n != null) return n;
                    }
                } catch (Throwable t) {
                    log("getApplicationLabel failed", t);
                }
                return result;
            });
            XposedInterface.Hooker itemIconHook = chain -> {
                try {
                    if (bypass.get() == null) {
                        List<Object> args = chain.getArgs();
                        if (args.size() >= 2 && args.get(0) instanceof PackageItemInfo) {
                            PackageItemInfo item = (PackageItemInfo) args.get(0);
                            ApplicationInfo ai = args.get(1) instanceof ApplicationInfo
                                    ? (ApplicationInfo) args.get(1) : null;
                            // 分身时调用方传入的 ai 可能还是主应用的 ApplicationInfo；
                            // 优先用 item 自己携带的应用信息（ActivityInfo.applicationInfo），
                            // 才能拿到分身 uid / 999，命中分身图标。
                            ApplicationInfo own = item instanceof ApplicationInfo
                                    ? (ApplicationInfo) item : item instanceof ComponentInfo
                                    ? ((ComponentInfo) item).applicationInfo : null;
                            int ownUser = userOf(own);
                            int argUser = userOf(ai);
                            int iconUser = ownUser > 0 ? ownUser : argUser;
                            ApplicationInfo owner = own != null ? own : ai;
                            String k = key(item.packageName, iconUser);
                            if (hasIcon(k)) {
                                boolean sameAsApp = item instanceof ApplicationInfo || item.icon == 0
                                        || (ai != null && item.icon == ai.icon);
                                if (sameAsApp) {
                                    Drawable d = iconFor(k);
                                    if (d != null) {
                                        if ("loadItemIcon".equals(chain.getExecutable().getName())
                                                && ai != null && chain.getThisObject() instanceof PackageManager) {
                                            d = ((PackageManager) chain.getThisObject())
                                                    .getUserBadgedIcon(d, UserHandle.getUserHandleForUid(
                                                            owner != null ? owner.uid : ai.uid));
                                        }
                                        return d;
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable t) {
                    log("item icon failed", t);
                }
                return chain.proceed();
            };
            hookAll(apm, "loadItemIcon", itemIconHook);
            hookAll(apm, "loadUnbadgedItemIcon", itemIconHook);
            // 桌面如果走 getBadgedIcon / getUserBadgedIcon 的 Java 路径，也要在开关
            // 打开时去掉分身角标；native 素材 Hook 负责 Flutter 层，两者互为兜底。
            hookAll(apm, "getUserBadgedIcon", chain -> {
                try {
                    if (launcherProcess && bypass.get() == null && badgeHideEnabled()) {
                        List<Object> args = chain.getArgs();
                        if (args.size() >= 2 && args.get(0) instanceof Drawable
                                && args.get(1) instanceof UserHandle
                                && isCloneUser(userOfHandle((UserHandle) args.get(1)))) {
                            return args.get(0);
                        }
                    }
                } catch (Throwable t) {
                    log("getUserBadgedIcon hide failed", t);
                }
                return chain.proceed();
            });
        }

        XposedInterface.Hooker labelHook = chain -> {
            Object result = chain.proceed();
            if (bypass.get() != null) return result;
            try {
                Object obj = chain.getThisObject();
                if (!(obj instanceof PackageItemInfo)) return result;
                PackageItemInfo pi = (PackageItemInfo) obj;
                String n = nameFor(keyOf(pi));
                if (n == null) return result;
                if (pi instanceof ApplicationInfo) return n;
                if (pi instanceof ComponentInfo) {
                    ComponentInfo ci = (ComponentInfo) pi;
                    ApplicationInfo ai = ci.applicationInfo;
                    boolean sameAsApp = ci.nonLocalizedLabel == null
                            && (ci.labelRes == 0 || (ai != null && ci.labelRes == ai.labelRes));
                    List<Object> args = chain.getArgs();
                    if (!sameAsApp && ai != null && result != null && !args.isEmpty()
                            && args.get(0) instanceof PackageManager) {
                        String orig = origLabel(ai, (PackageManager) args.get(0));
                        sameAsApp = orig != null && orig.contentEquals(result.toString());
                    }
                    if (sameAsApp) return n;
                }
            } catch (Throwable t) {
                log("loadLabel failed", t);
            }
            return result;
        };
        for (String clsName : new String[]{"android.content.pm.PackageItemInfo", "android.content.pm.ComponentInfo"}) {
            Class<?> cls = findClass(clsName, cl);
            if (cls == null) continue;
            for (String m : new String[]{"loadLabel", "loadUnsafeLabel", "loadSafeLabel"}) {
                hookAll(cls, m, labelHook);
            }
        }

        Class<?> lai = findClass("android.content.pm.LauncherActivityInfo", cl);
        if (lai != null) {
            // 桌面 Rust/JNI 直接调用 LauncherActivityInfo.getLabel()；只在 loadLabel
            // 里改名不够可靠，这里按 getUser()（分身 999）直接返回配置名称。
            hookAll(lai, "getLabel", chain -> {
                try {
                    Object obj = chain.getThisObject();
                    if (obj instanceof LauncherActivityInfo) {
                        String k = keyOf((LauncherActivityInfo) obj);
                        String n = nameFor(k);
                        if (n != null) {
                            log("LauncherActivityInfo.getLabel " + k + " -> " + n);
                            return n;
                        }
                    }
                } catch (Throwable t) {
                    log("LauncherActivityInfo.getLabel failed", t);
                }
                return chain.proceed();
            });
            hookAll(lai, "getIcon", chain -> {
                try {
                    Object obj = chain.getThisObject();
                    if (obj instanceof LauncherActivityInfo) {
                        String k = keyOf((LauncherActivityInfo) obj);
                        Drawable d = iconFor(k);
                        if (d != null) {
                            log("LauncherActivityInfo.getIcon " + k);
                            return d;
                        }
                    }
                } catch (Throwable t) {
                    log("LauncherActivityInfo.getIcon failed", t);
                }
                return chain.proceed();
            });
            hookAll(lai, "getBadgedIcon", chain -> {
                try {
                    if (launcherProcess && bypass.get() == null && badgeHideEnabled()) {
                        Object obj = chain.getThisObject();
                        if (obj instanceof LauncherActivityInfo) {
                            LauncherActivityInfo l = (LauncherActivityInfo) obj;
                            if (isCloneUser(userOfHandle(l.getUser()))) {
                                List<Object> args = chain.getArgs();
                                int density = (!args.isEmpty() && args.get(0) instanceof Integer)
                                        ? (Integer) args.get(0) : 0;
                                return l.getIcon(density);
                            }
                        }
                    }
                } catch (Throwable t) {
                    log("LauncherActivityInfo.getBadgedIcon hide failed", t);
                }
                return chain.proceed();
            });
            // 桌面 Rust 代码可能直接拿 LauncherActivityInfo.getActivityInfo()/getApplicationInfo()
            // 去 loadLabel/loadIcon 或查资源；这里把副本的 uid 对齐到 getUser()，并写入自定义名称。
            hookAll(lai, "getActivityInfo", chain -> {
                Object result = chain.proceed();
                try {
                    Object obj = chain.getThisObject();
                    if (obj instanceof LauncherActivityInfo && result instanceof ActivityInfo) {
                        LauncherActivityInfo l = (LauncherActivityInfo) obj;
                        int u = userOfHandle(l.getUser());
                        ActivityInfo ai = (ActivityInfo) result;
                        String n = nameFor(key(ai.packageName, u));
                        boolean fix = u > 0 && ai.applicationInfo != null && userOf(ai.applicationInfo) != u;
                        if (n != null || fix) return copyPreparedActivityInfo(ai, n, u);
                    }
                } catch (Throwable t) {
                    log("LauncherActivityInfo.getActivityInfo failed", t);
                }
                return result;
            });
            hookAll(lai, "getApplicationInfo", chain -> {
                Object result = chain.proceed();
                try {
                    Object obj = chain.getThisObject();
                    if (obj instanceof LauncherActivityInfo && result instanceof ApplicationInfo) {
                        LauncherActivityInfo l = (LauncherActivityInfo) obj;
                        int u = userOfHandle(l.getUser());
                        ApplicationInfo ai = (ApplicationInfo) result;
                        String n = nameFor(key(ai.packageName, u));
                        boolean fix = u > 0 && userOf(ai) != u;
                        if (n != null || fix) return prepareApplicationInfo(ai, n, u);
                    }
                } catch (Throwable t) {
                    log("LauncherActivityInfo.getApplicationInfo failed", t);
                }
                return result;
            });
        }
    }

    private static String origLabel(ApplicationInfo ai, PackageManager pm) {
        String cached = origLabels.get(ai.packageName);
        if (cached != null) return cached;
        bypass.set(Boolean.TRUE);
        try {
            CharSequence l = ai.loadLabel(pm);
            String s = l == null ? "" : l.toString();
            origLabels.put(ai.packageName, s);
            return s;
        } catch (Throwable t) {
            return null;
        } finally {
            bypass.remove();
        }
    }

    private void installSystemUiHooks(ClassLoader cl) {
        Class<?> expanded = findClass(
                "com.android.systemui.statusbar.notification.ExpandedNotification", cl);
        hookAll(expanded, "getAppName", chain -> {
            Object result = chain.proceed();
            try {
                Object obj = chain.getThisObject();
                String pkg = null;
                Field f = findField(obj.getClass(), "mPkgName");
                if (f != null) {
                    Object v = f.get(obj);
                    if (v instanceof String) pkg = (String) v;
                }
                if (pkg == null) {
                    Method m = findMethod(obj.getClass(), "getPackageName");
                    if (m != null) {
                        Object v = m.invoke(obj);
                        if (v instanceof String) pkg = (String) v;
                    }
                }
                int user = obj instanceof StatusBarNotification
                        ? ((StatusBarNotification) obj).getUserId() : 0;
                String n = nameFor(key(pkg, user));
                if (n != null) return n;
            } catch (Throwable t) {
                log("ExpandedNotification.getAppName failed", t);
            }
            return result;
        });

        Class<?> appIcons = findClass("com.miui.systemui.graphics.AppIconsManager", cl);
        XposedInterface.Hooker drawableHook = chain -> {
            try {
                List<Object> args = chain.getArgs();
                if (args.size() >= 2 && args.get(0) instanceof String && args.get(1) instanceof Integer) {
                    Bitmap b = styledBitmapFor(key((String) args.get(0), (Integer) args.get(1)));
                    if (b != null) return new BitmapDrawable(Resources.getSystem(), b);
                }
            } catch (Throwable t) {
                log("AppIconsManager drawable failed", t);
            }
            return chain.proceed();
        };
        hookAll(appIcons, "getAppIconInner", drawableHook);
        hookAll(appIcons, "loadAppIcon", drawableHook);
        hookAll(appIcons, "getAppIconBitmap", chain -> {
            try {
                List<Object> args = chain.getArgs();
                if (args.size() >= 2 && args.get(1) instanceof String && args.get(0) instanceof Integer) {
                    Bitmap b = styledBitmapFor(key((String) args.get(1), (Integer) args.get(0)));
                    if (b != null) return b;
                }
            } catch (Throwable t) {
                log("AppIconsManager bitmap failed", t);
            }
            return chain.proceed();
        });

        // HyperOS 的「点击状态栏回到顶部」由 SystemUI 的 StatusBarClickTool 触发。
        // MiuiInputManager.scrollToTop() 对 Compose 列表不起作用，所以这里在点击后
        // 转发一个广播给 App（只有 App 在前台才会滚动当前页面）。
        Class<?> clickTool = findClass("com.miui.systemui.statusbar.StatusBarClickTool", cl);
        if (clickTool != null) {
            hookAll(clickTool, "invokeInputManager", chain -> {
                Object result = chain.proceed();
                try {
                    Context c = resolveContext();
                    if (c != null) {
                        android.content.Intent i = new android.content.Intent("com.miro.iconname.SCROLL_TOP")
                                .setPackage("com.miro.iconname");
                        c.sendBroadcast(i);
                        log("statusbar tap -> SCROLL_TOP");
                    }
                } catch (Throwable t) {
                    log("statusbar tap broadcast failed", t);
                }
                return result;
            });
            log("statusbar click hook installed");
        } else {
            log("StatusBarClickTool class missing");
        }
    }

    // ---------------------------------------------------------------- 反射 / 工具

    private static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            try {
                return Class.forName(name);
            } catch (Throwable t2) {
                return null;
            }
        }
    }

    private void hookAll(Class<?> cls, String methodName, XposedInterface.Hooker hooker) {
        if (cls == null) {
            log("class missing for " + methodName);
            return;
        }
        int count = 0;
        for (Method m : cls.getDeclaredMethods()) {
            if (!methodName.equals(m.getName()) || m.isBridge() || m.isSynthetic()) continue;
            try {
                m.setAccessible(true);
                hook(m).intercept(hooker);
                hooksInstalled++;
                count++;
            } catch (Throwable t) {
                log("hook " + cls.getName() + "#" + methodName + " failed: " + t);
            }
        }
        if (count == 0) log("no method " + cls.getName() + "#" + methodName);
        else log("hooked " + cls.getName() + "#" + methodName + " x" + count);
    }

    /**
     * 换主题时系统会重建 /data/system/theme/icons。system_server 里监听该文件，
     * 变化稳定 5 秒后通知 App 的 ThemeReceiver 把自定义图标补写回去。
     */
    private static void watchThemeIcons() {
        try {
            android.os.HandlerThread ht = new android.os.HandlerThread("IconNameTheme");
            ht.start();
            final android.os.Handler h = new android.os.Handler(ht.getLooper());
            final Runnable notify = () -> {
                try {
                    if (currentConfig().icons.isEmpty()) return;
                    Context ctx = resolveContext();
                    if (ctx == null) return;
                    android.content.Intent i = new android.content.Intent(ThemeIcons.ACTION_CHANGED)
                            .setClassName(Const.SELF, ThemeReceiver.class.getName())
                            .addFlags(android.content.Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                    ctx.sendBroadcastAsUser(i, UserHandle.getUserHandleForUid(0));
                    log("theme icons changed, asked app to rewrite");
                } catch (Throwable t) {
                    log("theme notify failed", t);
                }
            };
            final Runnable[] arm = new Runnable[1];
            arm[0] = () -> {
                if (themeObserver != null) themeObserver.stopWatching();
                themeObserver = new android.os.FileObserver(new File(ThemeIcons.THEME_DIR),
                        android.os.FileObserver.CLOSE_WRITE | android.os.FileObserver.MOVED_TO
                                | android.os.FileObserver.CREATE | android.os.FileObserver.DELETE
                                | android.os.FileObserver.MOVED_FROM) {
                    @Override
                    public void onEvent(int event, String path) {
                        if (!"icons".equals(path)) return;
                        h.removeCallbacks(notify);
                        h.postDelayed(notify, 5000);
                    }
                };
                themeObserver.startWatching();
            };
            arm[0].run();
            themeDirObserver = new android.os.FileObserver(new File("/data/system"),
                    android.os.FileObserver.CREATE | android.os.FileObserver.MOVED_TO
                            | android.os.FileObserver.DELETE | android.os.FileObserver.MOVED_FROM) {
                @Override
                public void onEvent(int event, String path) {
                    if (!"theme".equals(path)) return;
                    h.post(arm[0]);
                    h.removeCallbacks(notify);
                    h.postDelayed(notify, 5000);
                }
            };
            themeDirObserver.startWatching();
            h.postDelayed(notify, 120_000);
            log("watching " + ThemeIcons.THEME_ICONS);
        } catch (Throwable t) {
            log("theme watch failed", t);
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getMethod(name, params);
        } catch (Throwable ignored) {
        }
        Class<?> c = cls;
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static void markActive() {
        try {
            File dir = new File(DATA_DIR);
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            File f = new File(ACTIVE_FILE);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(String.valueOf(System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
            }
            //noinspection ResultOfMethodCallIgnored
            f.setReadable(true, false);
            log("active marker written");
        } catch (Throwable t) {
            log("active marker failed", t);
        }
    }

    private static void log(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
        appendDiag(msg, null);
    }

    private static void log(String msg, Throwable t) {
        try {
            Log.w(TAG, msg, t);
        } catch (Throwable ignored) {
        }
        appendDiag(msg, t);
    }

    private static synchronized void appendDiag(String msg, Throwable t) {
        try {
            File dir = new File(DATA_DIR);
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            File f = new File(dir, "hook.log");
            if (f.length() > 512 * 1024) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            StringBuilder sb = new StringBuilder();
            sb.append(System.currentTimeMillis()).append(" [").append(android.os.Process.myPid()).append("] ").append(msg);
            if (t != null) {
                sb.append('\n').append(Log.getStackTraceString(t));
            }
            sb.append('\n');
            try (FileOutputStream out = new FileOutputStream(f, true)) {
                out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
            //noinspection ResultOfMethodCallIgnored
            f.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }
}
