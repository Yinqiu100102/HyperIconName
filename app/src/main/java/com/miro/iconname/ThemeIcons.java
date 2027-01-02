package com.miro.iconname;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;
import android.util.Base64;

import com.miro.iconname.data.ConfigStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * HyperOS 4 的原生桌面由 hyos_spawner 拉起，普通 LSPosed Java Hook 进不去，图标只能写进
 * 主题图标包 /data/system/theme/icons（一个 zip）。换主题会重新生成这个包，所以
 * system_server 中的 Hook 发现它变了，会通知 {@link ThemeReceiver} 再写一次。
 *
 * 我们另存了一份“未写入自定义图标前”的原始图标包。每次重写都从这份原始包出发，
 * 这样恢复原图标时不会留下旧的自定义图标，也不会动到主题自带的其它图标。
 */
public final class ThemeIcons {
    static final String THEME_DIR = "/data/system/theme";
    static final String THEME_ICONS = THEME_DIR + "/icons";
    static final String ACTION_CHANGED = "com.miro.iconname.THEME_ICONS_CHANGED";
    private static final String ICON_DIR = "res/drawable-xxhdpi/";
    private static final String STAMP = "iconname/stamp";
    private static final String STATE_PREFS = "theme_state";
    private static final String KEY_LAST_STAMP = "last_stamp";
    private static final String KEY_BASE_MISSING = "base_missing";
    private static final String DEFAULT_LABEL = "u:object_r:theme_data_file:s0";
    private static final String BADGE_ASSET = "badge/ic_corp_icon_xspace.png";
    /** /data/system/theme/icons 不存在时的系统默认图标包候选。 */
    private static final String[] FALLBACK_ICONS = {
            "/system/media/theme/default/icons",
            "/system/media/theme/default/icons.zip",
            "/product/media/theme/default/icons",
            "/product/media/theme/default/icons.zip",
    };

    private ThemeIcons() {}

    public static synchronized String sync(Context ctx, boolean force) {
        File current = new File(ctx.getCacheDir(), "theme_icons_current");
        File out = new File(ctx.getCacheDir(), "theme_icons_new");
        File baseCache = new File(ctx.getFilesDir(), "base_icons.zip");
        try {
            SharedPreferences state = ctx.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
            Map<String, Bitmap> custom = customIcons(ctx);
            Set<String> badged = badgedProxies(ctx);
            // 写主题图标包后，未在包内的系统“拟物”图标可能退回普通形状。
            // 为用户未自定义的「设置」补一张当前原图标，保持它的拟物外观。
            if (!custom.isEmpty() && !custom.containsKey("com.android.settings")) {
                Bitmap settingsIcon = originalIcon(ctx, "com.android.settings");
                if (settingsIcon != null) custom.put("com.android.settings", settingsIcon);
            }
            String stamp = stampOf(ctx);
            String lastStamp = state.getString(KEY_LAST_STAMP, "");
            String base = baseIcons();
            boolean baseIsTheme = THEME_ICONS.equals(base);
            boolean haveCurrent = false;
            if (baseIsTheme) {
                su("cp " + THEME_ICONS + " " + current.getAbsolutePath()
                        + " && chmod 644 " + current.getAbsolutePath());
                haveCurrent = current.isFile() && current.length() > 0;
            }
            String currentStamp = haveCurrent ? readStamp(current) : "";
            boolean currentIsOurs = baseIsTheme && !lastStamp.isEmpty() && lastStamp.equals(currentStamp);

            if (custom.isEmpty() && !currentIsOurs) return "还没有设置自定义图标";
            if (!force && currentIsOurs && stamp.equals(lastStamp)) return "桌面图标已是最新";

            File pristine;
            if (currentIsOurs && baseCache.isFile() && baseCache.length() > 0) {
                // 当前图标包是上一次由本模块生成的；使用写入前保存的原始包。
                pristine = baseCache;
            } else {
                // 当前图标包不是本模块生成的：它（或系统默认包）是新的原始底包。
                if (base == null) {
                    pristine = null;
                    //noinspection ResultOfMethodCallIgnored
                    baseCache.delete();
                    state.edit().putBoolean(KEY_BASE_MISSING, true).apply();
                } else {
                    if (!haveCurrent) {
                        su("cp " + base + " " + current.getAbsolutePath()
                                + " && chmod 644 " + current.getAbsolutePath());
                        haveCurrent = current.isFile() && current.length() > 0;
                    }
                    if (!haveCurrent) throw new IOException("无法读取系统默认图标包：" + base);
                    su("cp " + current.getAbsolutePath() + " " + baseCache.getAbsolutePath()
                            + " && chmod 644 " + baseCache.getAbsolutePath());
                    pristine = baseCache;
                    state.edit().putBoolean(KEY_BASE_MISSING, !baseIsTheme).apply();
                }
            }

            if (custom.isEmpty()) {
                if (state.getBoolean(KEY_BASE_MISSING, false) || pristine == null) {
                    su("rm -f " + THEME_ICONS + " && " + killCommand(homePackage(ctx)));
                } else {
                    writeTheme(pristine, ctx);
                }
                state.edit().putString(KEY_LAST_STAMP, "").apply();
                return "已恢复原桌面图标并重启桌面";
            }

            Bitmap badge = badged.isEmpty() ? null : loadBadgeAsset(ctx);
            if (!badged.isEmpty() && badge == null) return "写入失败：缺少双开角标素材";
            int written = rewrite(pristine, out, custom, badged, badge, stamp);
            writeTheme(out, ctx);
            state.edit().putString(KEY_LAST_STAMP, stamp).apply();
            return "已写入 " + written + " 个图标并重启桌面";
        } catch (IOException e) {
            return "无法获取 Root（" + e.getMessage() + "）";
        } catch (Exception e) {
            return "写入失败：" + e.getMessage();
        } finally {
            //noinspection ResultOfMethodCallIgnored
            current.delete();
            //noinspection ResultOfMethodCallIgnored
            out.delete();
        }
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(Const.PREFS, Context.MODE_PRIVATE);
    }

    /** 当前主题图标包；不存在就找系统默认图标包；都没有返回 null（从零生成）。 */
    private static String baseIcons() throws Exception {
        StringBuilder cmd = new StringBuilder("for f in ").append(THEME_ICONS);
        for (String f : FALLBACK_ICONS) cmd.append(' ').append(f);
        cmd.append("; do if [ -s \"$f\" ]; then echo \"$f\"; break; fi; done; true");
        String r = su(cmd.toString()).trim();
        return r.isEmpty() ? null : r;
    }

    private static Map<String, Bitmap> customIcons(Context ctx) {
        Map<String, Bitmap> m = new HashMap<>();
        for (Map.Entry<String, ?> e : prefs(ctx).getAll().entrySet()) {
            String k = e.getKey();
            if (!k.startsWith(Const.ICON) || !(e.getValue() instanceof String)) continue;
            String key = k.substring(Const.ICON.length());
            // 主题图标包按包名索引，无法区分主应用和分身。分身（key 带 @999）图标
            // 不直接按原包名写入，避免覆盖主应用；它们会在下面写入各自的代理包条目。
            if (key.indexOf('@') > 0) continue;
            byte[] d = Base64.decode((String) e.getValue(), Base64.DEFAULT);
            Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length);
            if (b != null) m.put(key, b);
        }
        // 分身图标：主题包按 icon_package 取图标且没有用户维度，所以给每个可启动分身
        // 分配一个占位包名，把分身图（自定义图或该分身自己的应用图标）写到占位包对应的
        // 主题条目下。桌面 native 只把该分身的 icon_package 换成占位包，启动 intent
        // 保持不变。没有自定义图标的分身也必须走代理，否则无法按应用控制角标。
        for (Map.Entry<String, String> e : ConfigStore.cloneProxyAssignments(ctx).entrySet()) {
            String encoded = prefs(ctx).getString(Const.ICON + e.getKey(), null);
            Bitmap b = null;
            if (encoded != null && !encoded.isEmpty()) {
                byte[] d = Base64.decode(encoded, Base64.DEFAULT);
                b = BitmapFactory.decodeByteArray(d, 0, d.length);
            }
            if (b == null) b = cloneBaseIcon(ctx, e.getKey());
            if (b != null) m.put(e.getValue(), b);
        }
        return m;
    }

    /** 当前需要显示双开角标的分身代理包名（全局隐藏打开时返回空）。 */
    private static Set<String> badgedProxies(Context ctx) {
        Set<String> out = new HashSet<>();
        if (ConfigStore.badgeHide(ctx)) return out;
        for (Map.Entry<String, String> e : ConfigStore.cloneProxyAssignments(ctx).entrySet()) {
            if (!ConfigStore.badgeHidden(ctx, e.getKey())) out.add(e.getValue());
        }
        return out;
    }

    /** 读取要烘焙进代理图标的双开角标（与桌面原生角标同一张素材，按整张图标等比叠加）。 */
    private static Bitmap loadBadgeAsset(Context ctx) {
        try (InputStream in = ctx.getAssets().open(BADGE_ASSET)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 分身没有自定义图标时，使用该分身用户下 LauncherActivityInfo 的无角标图标。 */
    private static Bitmap cloneBaseIcon(Context ctx, String key) {
        int at = key.lastIndexOf('@');
        if (at <= 0) return null;
        String pkg = key.substring(0, at);
        int uid;
        try {
            uid = Integer.parseInt(key.substring(at + 1));
        } catch (NumberFormatException e) {
            return null;
        }
        Drawable d = null;
        try {
            LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la != null) {
                UserHandle uh = UserHandle.getUserHandleForUid(uid * 100000);
                List<LauncherActivityInfo> list = la.getActivityList(pkg, uh);
                if (list != null && !list.isEmpty()) d = list.get(0).getIcon(0);
            }
        } catch (Throwable ignored) {
        }
        if (d == null) {
            try {
                d = ctx.getPackageManager().getApplicationIcon(pkg);
            } catch (Throwable ignored) {
            }
        }
        return drawableToBitmap(d, 256);
    }

    /** 读取系统当前对外的应用图标（优先 LauncherApps，能拿到 launcher 使用的拟物/动态图标）。 */
    private static Bitmap originalIcon(Context ctx, String pkg) {
        Drawable d = null;
        try {
            LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la != null) {
                List<LauncherActivityInfo> list = la.getActivityList(pkg, android.os.Process.myUserHandle());
                if (list != null && !list.isEmpty()) d = list.get(0).getBadgedIcon(0);
            }
        } catch (Throwable ignored) {
        }
        if (d == null) {
            try {
                d = ctx.getPackageManager().getApplicationIcon(pkg);
            } catch (Throwable ignored) {
            }
        }
        return drawableToBitmap(d, 256);
    }

    private static Bitmap drawableToBitmap(Drawable d, int size) {
        if (d == null) return null;
        try {
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, size, size);
            d.draw(c);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 当前图标配置的摘要，写进包里当标记。 */
    private static String stampOf(Context ctx) {
        Map<String, Object> sorted = new TreeMap<>();
        for (Map.Entry<String, ?> e : prefs(ctx).getAll().entrySet()) {
            if (e.getKey().startsWith(Const.ICON) || e.getKey().startsWith(Const.BADGE)) {
                sorted.put(e.getKey(), e.getValue());
            }
        }
        // 全局开关、按分身角标开关以及分身列表都会改变代理图标（是否烘焙角标），
        // 必须进入摘要，切换后才会触发主题包重写。
        sorted.put("__badge_hide", ConfigStore.badgeHide(ctx));
        sorted.put("__clones", ConfigStore.cloneProxyAssignments(ctx).toString());
        // v4 起给每个分身代理图标烘焙双开角标（全局隐藏原生素材）；带版本前缀让
        // 升级后第一次同步必定重写旧包。
        return "v4:" + Integer.toHexString(sorted.hashCode());
    }

    private static String readStamp(File zip) {
        try (ZipFile zf = new ZipFile(zip)) {
            ZipEntry e = zf.getEntry(STAMP);
            return e == null ? "" : new String(readFully(zf.getInputStream(e)), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 复制原始主题 zip（pristine 为 null 时从零生成），替换/新增自定义图标，其余条目原样保留
     * （含 STORED/DEFLATED 方式）。因为从原始包出发，已删除的自定义图标不会残留。
     */
    private static int rewrite(File pristine, File out, Map<String, Bitmap> custom,
                               Set<String> badged, Bitmap badge, String stamp) throws Exception {
        int written = 0;
        Set<String> done = new HashSet<>();
        int size = 256;
        try (ZipFile zf = pristine == null ? null : new ZipFile(pristine);
             ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            Enumeration<? extends ZipEntry> en = zf == null
                    ? java.util.Collections.<ZipEntry>emptyEnumeration() : zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                if (STAMP.equals(name)) continue;
                byte[] data = readFully(zf.getInputStream(e));
                if (name.startsWith(ICON_DIR) && name.endsWith(".png")) {
                    String pkg = name.substring(ICON_DIR.length(), name.length() - 4);
                    Bitmap mask = BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (mask != null) size = mask.getWidth();
                    if (custom.containsKey(pkg) && mask != null) {
                        Bitmap icon = themed(custom.get(pkg), mask);
                        if (badge != null && badged.contains(pkg)) icon = withBadge(icon, badge);
                        data = png(icon);
                        done.add(pkg);
                        written++;
                    }
                }
                put(zos, name, data, e.getMethod());
            }
            for (Map.Entry<String, Bitmap> c : custom.entrySet()) {
                if (done.contains(c.getKey())) continue;
                Bitmap icon = themed(c.getValue(), hyperMask(size));
                if (badge != null && badged.contains(c.getKey())) icon = withBadge(icon, badge);
                put(zos, ICON_DIR + c.getKey() + ".png", png(icon), ZipEntry.STORED);
                written++;
            }
            put(zos, STAMP, stamp.getBytes("UTF-8"), ZipEntry.STORED);
        }
        return written;
    }

    private static void writeTheme(File localZip, Context ctx) throws Exception {
        String ctxLabel = su("ls -Z " + THEME_ICONS + " 2>/dev/null | awk '{print $1}' || true").trim();
        if (!ctxLabel.startsWith("u:")) {
            ctxLabel = su("ls -Zd " + THEME_DIR + " 2>/dev/null | awk '{print $1}' || true").trim();
        }
        if (!ctxLabel.startsWith("u:")) ctxLabel = DEFAULT_LABEL;
        su("mkdir -p " + THEME_DIR + " && cp " + localZip.getAbsolutePath() + " " + THEME_ICONS
                + " && chown system_theme:system_theme " + THEME_ICONS
                + " && chmod 755 " + THEME_ICONS
                + " && (chcon " + ctxLabel + " " + THEME_ICONS + " || true)"
                + " && " + killCommand(homePackage(ctx)));
    }

    /** HyperOS 4 桌面由 hyos_spawner 拉起，killall 有时找不到进程；按 pidof 发 SIGKILL 更稳。 */
    private static String killCommand(String pkg) {
        return "p=$(pidof " + pkg + "); if [ -n \"$p\" ]; then kill -9 $p 2>/dev/null; fi; true";
    }

    private static void put(ZipOutputStream zos, String name, byte[] data, int method) throws IOException {
        ZipEntry ne = new ZipEntry(name);
        if (method == ZipEntry.STORED) {
            CRC32 crc = new CRC32();
            crc.update(data);
            ne.setMethod(ZipEntry.STORED);
            ne.setSize(data.length);
            ne.setCompressedSize(data.length);
            ne.setCrc(crc.getValue());
        } else {
            ne.setMethod(ZipEntry.DEFLATED);
        }
        zos.putNextEntry(ne);
        zos.write(data);
        zos.closeEntry();
    }

    /** 白色底板 + 自定义图标，再按 mask 的透明度裁成主题形状。 */
    private static Bitmap themed(Bitmap icon, Bitmap mask) {
        int w = mask.getWidth(), h = mask.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(Color.WHITE);
        c.drawBitmap(icon, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
        Paint p = new Paint();
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawBitmap(mask, 0, 0, p);
        return out;
    }

    /** 在已经套好形状的主题图标上叠加双开角标（整张画布等比，与桌面原生的位置一致）。 */
    private static Bitmap withBadge(Bitmap base, Bitmap badge) {
        int w = base.getWidth(), h = base.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawBitmap(base, 0, 0, null);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        c.drawBitmap(badge, null, new Rect(0, 0, w, h), p);
        return out;
    }

    /**
     * 默认主题下没有现成的图标 png 可借形状，按系统默认主题的 ConfigIconMask 路径
     * （连续圆角方）在本地画一个遮罩，尽量和系统图标轮廓一致。
     */
    private static Bitmap hyperMask(int s) {
        float k = s / 100f;
        Path p = new Path();
        p.moveTo(0, 42.7f * k);
        p.cubicTo(0, 27.7f * k, 0, 20.3f * k, 2.9f * k, 14.6f * k);
        p.cubicTo(5.5f * k, 9.5f * k, 9.5f * k, 5.5f * k, 14.6f * k, 2.9f * k);
        p.cubicTo(20.3f * k, 0, 27.7f * k, 0, 42.7f * k, 0);
        p.lineTo(57.3f * k, 0);
        p.cubicTo(72.3f * k, 0, 79.7f * k, 0, 85.4f * k, 2.9f * k);
        p.cubicTo(90.5f * k, 5.5f * k, 94.5f * k, 9.5f * k, 97.1f * k, 14.6f * k);
        p.cubicTo(100 * k, 20.3f * k, 100 * k, 27.7f * k, 100 * k, 42.7f * k);
        p.lineTo(100 * k, 57.3f * k);
        p.cubicTo(100 * k, 72.3f * k, 100 * k, 79.7f * k, 97.1f * k, 85.4f * k);
        p.cubicTo(94.5f * k, 90.5f * k, 90.5f * k, 94.5f * k, 85.4f * k, 97.1f * k);
        p.cubicTo(79.7f * k, 100 * k, 72.3f * k, 100 * k, 57.3f * k, 100 * k);
        p.lineTo(42.7f * k, 100 * k);
        p.cubicTo(27.7f * k, 100 * k, 20.3f * k, 100 * k, 14.6f * k, 97.1f * k);
        p.cubicTo(9.5f * k, 94.5f * k, 5.5f * k, 90.5f * k, 2.9f * k, 85.4f * k);
        p.cubicTo(0, 79.7f * k, 0, 72.3f * k, 0, 57.3f * k);
        p.close();
        Bitmap m = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(m);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        c.drawPath(p, paint);
        return m;
    }

    private static byte[] png(Bitmap b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return o.toByteArray();
    }

    public static String homePackage(Context ctx) {
        ResolveInfo ri = ctx.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName)) {
            return ri.activityInfo.packageName;
        }
        return "com.miui.home";
    }

    /** 以 root 执行，失败（退出码非 0）抛异常，返回标准输出。 */
    static String su(String cmd) throws Exception {
        Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
        String outText = new String(readFully(p.getInputStream()));
        String err = new String(readFully(p.getErrorStream())).trim();
        if (p.waitFor() != 0) throw new Exception(err.isEmpty() ? "命令失败：" + cmd : err);
        return outText;
    }

    static byte[] readFully(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }
}
