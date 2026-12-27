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
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/**
 * IconName —— libxposed API 102 入口（LSPosed 2.2.x）。
 *
 * HyperOS 4 的 com.miui.home 由 hyos_spawner 拉起，没有 Art/Java 运行时，普通 Java Hook
 * 进不了桌面。因此：
 *   - 桌面名称：system_server 里改写 LauncherApps / PackageManager 返回的副本；
 *   - 桌面图标：由 App 用 Root 写入 /data/system/theme/icons（ThemeIcons.java）；
 *   - 通知、设置、手机管家等：安装到对应作用域进程，走通用 PackageManager / SystemUI Hook。
 *
 * App 的配置发布到 Settings.Global（iconname_config），图标文件放在
 * /data/system/iconname/icons/，system_server 可直接读取。不再使用旧版
 * XSharedPreferences / xposedsharedprefs。
 */
public final class ModernHook extends XposedModule {
    private static final String TAG = "IconName";
    private static final String SETTINGS_KEY = "iconname_config";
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
    private static android.os.FileObserver themeObserver;
    private static android.os.FileObserver themeDirObserver;

    // ---------------------------------------------------------------- 生命周期

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log("loaded process=" + param.getProcessName() + " system=" + param.isSystemServer());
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
            if (!frameworkHooked) {
                frameworkHooked = true;
                installFrameworkHooks(cl);
                log("framework hooks installed in " + pkg);
            }
            if ("com.android.systemui".equals(pkg) && !sysuiHooked) {
                sysuiHooked = true;
                installSystemUiHooks(cl);
                log("SystemUI hooks installed");
            }
        } catch (Throwable t) {
            log("onPackageReady failed", t);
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
                String json = Settings.Global.getString(ctx.getContentResolver(), SETTINGS_KEY);
                if (json == null) json = "";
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
        return key != null && currentConfig().icons.containsKey(key);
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
        return cn == null ? null : key(cn.getPackageName(), userOf(l.getApplicationInfo()));
    }

    private static int resolveUser(ApplicationInfo ai, int hintUser) {
        int u = userOf(ai);
        return (u <= 0 && hintUser > 0) ? hintUser : u;
    }

    // ---------------------------------------------------------------- 图标（系统内 Drawable）

    private static Drawable iconFor(String key) {
        if (key == null) return null;
        Config c = currentConfig();
        String spec = c.icons.get(key);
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
                        for (Object info : (List<?>) list) renameLauncherInfo(info, reqUser);
                    }
                } catch (Throwable t) {
                    log("getLauncherActivities rename failed", t);
                }
                return result;
            });
            hookAll(impl, "resolveLauncherActivityInternal", chain -> {
                Object result = chain.proceed();
                try {
                    renameLauncherInfo(result, userIdFromArgs(chain.getArgs()));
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
                        if (n != null) {
                            log("LauncherApps.getApplicationInfo " + ai.packageName + " -> " + n);
                            return renamedApplicationInfo(ai, n);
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
                    if (result instanceof ApplicationInfo && isLauncherCaller(chain.getThisObject())) {
                        ApplicationInfo ai = (ApplicationInfo) result;
                        int u = resolveUser(ai, userIdFromArgs(chain.getArgs()));
                        String n = nameFor(key(ai.packageName, u));
                        if (n != null) {
                            log("PM.getApplicationInfo " + ai.packageName + " -> " + n);
                            return renamedApplicationInfo(ai, n);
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
                    if (result instanceof ActivityInfo && isLauncherCaller(chain.getThisObject())) {
                        ActivityInfo ai = (ActivityInfo) result;
                        int u = resolveUser(ai.applicationInfo, userIdFromArgs(chain.getArgs()));
                        String n = nameFor(key(ai.packageName, u));
                        if (n != null) {
                            log("PM.getActivityInfo " + ai.packageName + " -> " + n);
                            return copyRenamedActivityInfo(ai, n);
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
                    if (result != null && isLauncherCaller(chain.getThisObject())) {
                        Object list = listOf(result);
                        if (list instanceof List) {
                            int reqUser = userIdFromArgs(chain.getArgs());
                            for (Object item : (List<?>) list) {
                                if (!(item instanceof ResolveInfo)) continue;
                                ResolveInfo ri = (ResolveInfo) item;
                                if (ri.activityInfo == null) continue;
                                int u = resolveUser(ri.activityInfo.applicationInfo, reqUser);
                                String n = nameFor(key(ri.activityInfo.packageName, u));
                                if (n == null) continue;
                                log("PM.queryIntentActivities " + ri.activityInfo.packageName + " -> " + n);
                                ri.nonLocalizedLabel = n;
                                ri.labelRes = 0;
                                ri.activityInfo = copyRenamedActivityInfo(ri.activityInfo, n);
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

    private static ApplicationInfo renamedApplicationInfo(ApplicationInfo ai, String n) {
        ApplicationInfo copy = new ApplicationInfo(ai);
        copy.nonLocalizedLabel = n;
        copy.labelRes = 0;
        return copy;
    }

    private static ActivityInfo copyRenamedActivityInfo(ActivityInfo ai, String n) {
        ActivityInfo copy = new ActivityInfo(ai);
        copy.nonLocalizedLabel = n;
        copy.labelRes = 0;
        if (ai.applicationInfo != null) {
            copy.applicationInfo = new ApplicationInfo(ai.applicationInfo);
            copy.applicationInfo.nonLocalizedLabel = n;
            copy.applicationInfo.labelRes = 0;
        }
        return copy;
    }

    private static void renameLauncherInfo(Object info, int hintUser) {
        if (info == null) return;
        try {
            Field f = findField(info.getClass(), "mActivityInfo");
            if (f == null) return;
            Object v = f.get(info);
            if (!(v instanceof ActivityInfo)) return;
            ActivityInfo ai = (ActivityInfo) v;
            int u = resolveUser(ai.applicationInfo, hintUser);
            String n = nameFor(key(ai.packageName, u));
            if (n == null) return;
            log("LauncherActivityInfo rename " + ai.packageName + " -> " + n);
            f.set(info, copyRenamedActivityInfo(ai, n));
        } catch (Throwable t) {
            log("renameLauncherInfo failed", t);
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
                            ApplicationInfo owner = ai != null ? ai : item instanceof ApplicationInfo
                                    ? (ApplicationInfo) item : item instanceof ComponentInfo
                                    ? ((ComponentInfo) item).applicationInfo : null;
                            String k = key(item.packageName, userOf(owner));
                            if (hasIcon(k)) {
                                boolean sameAsApp = item instanceof ApplicationInfo || item.icon == 0
                                        || (ai != null && item.icon == ai.icon);
                                if (sameAsApp) {
                                    Drawable d = iconFor(k);
                                    if (d != null) {
                                        if ("loadItemIcon".equals(chain.getExecutable().getName())
                                                && ai != null && chain.getThisObject() instanceof PackageManager) {
                                            d = ((PackageManager) chain.getThisObject())
                                                    .getUserBadgedIcon(d, UserHandle.getUserHandleForUid(ai.uid));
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
            hookAll(lai, "getIcon", chain -> {
                try {
                    Object obj = chain.getThisObject();
                    if (obj instanceof LauncherActivityInfo) {
                        String k = keyOf((LauncherActivityInfo) obj);
                        Drawable d = iconFor(k);
                        if (d != null) return d;
                    }
                } catch (Throwable t) {
                    log("LauncherActivityInfo.getIcon failed", t);
                }
                return chain.proceed();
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
