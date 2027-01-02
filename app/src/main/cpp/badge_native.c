/*
 * HyperIconName 双开角标隐藏（只作用于系统桌面进程）。
 *
 * HyperOS 4 的 com.miui.home 没有 classes.dex，桌面由 Flutter/Rust 实现，双开角标
 * 直接由 native 的 AAssetManager 从 APK assets 读取：
 *   assets/flutter_assets/packages/hyper_theme/assets/default/ic_corp_icon_xspace.png
 *   assets/flutter_assets/packages/rust_maml_sdk/assets/badges/ic_corp_icon_xspace_1x1.png
 *   assets/flutter_assets/packages/rust_maml_sdk/assets/badges/ic_corp_icon_xspace_single.png
 *
 * 本库在桌面进程里 hook AAssetManager_open / AAsset_getBuffer / AAsset_getLength /
 * AAsset_read / AAsset_close，仅当 App 的全局开关打开时，把这几个 xspace 角标资源
 * 换成内置的 192x192 全透明 PNG。其他 badge / work profile 资源不受影响。
 *
 * JNI 入口（com.miro.iconname.BadgeNative#setEnabled）只做开关；LSPosed native
 * 入口 native_init 安装 Hook。未开启时所有函数都直接走原实现，不改变行为。
 */
#include <jni.h>
#include <android/asset_manager.h>
#include <android/log.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <time.h>
#include <unistd.h>

#define LOG_TAG "IconNameBadge"
#define BADGE_FLAG_PATH "/data/user_de/0/com.miui.home/files/iconname_badge_hidden"
#define BADGE_LOG_PATH "/data/user_de/0/com.miui.home/files/iconname_badge_native.log"

static pthread_mutex_t g_log_lock = PTHREAD_MUTEX_INITIALIZER;

/* logcat 在 HyperOS 4 上开机后不再进主缓冲，所以同时写桌面自己的 DE 数据目录。 */
static void badge_log(const char *fmt, ...) {
    char msg[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(msg, sizeof(msg), fmt, ap);
    va_end(ap);
    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "%s", msg);
    pthread_mutex_lock(&g_log_lock);
    FILE *f = fopen(BADGE_LOG_PATH, "a");
    if (f) {
        time_t now = time(NULL);
        struct tm tmv;
        localtime_r(&now, &tmv);
        char ts[32];
        strftime(ts, sizeof(ts), "%Y-%m-%d %H:%M:%S", &tmv);
        fprintf(f, "%s [%d] %s\n", ts, (int) getpid(), msg);
        fclose(f);
        chmod(BADGE_LOG_PATH, 0644);
    }
    pthread_mutex_unlock(&g_log_lock);
}

#define LOGI(...) badge_log(__VA_ARGS__)

/* LSPosed native API（api 102）的入口结构，与 reference native_init.list 机制配套。 */
typedef int (*HookFunType)(void *func, void *replace, void **backup);
typedef int (*UnhookFunType)(void *func);
typedef void (*NativeOnModuleLoaded)(const char *name, void *handle);
typedef struct {
    uint32_t version;
    HookFunType hookFunc;
    UnhookFunType unhookFunc;
} NativeAPIEntries;
typedef NativeOnModuleLoaded (*NativeInit)(const NativeAPIEntries *entries);

static HookFunType g_hook = NULL;
static volatile int g_enabled = 0;

/* App 用 root 写入/删除的持久标记；桌面进程启动早期就能读到，不依赖 Settings 时序。 */
static int flag_enabled(void) {
    int fd = open(BADGE_FLAG_PATH, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return 0;
    char b[8] = {0};
    ssize_t n = read(fd, b, sizeof(b) - 1);
    close(fd);
    return n > 0 && b[0] == '1';
}

static int badge_hidden_now(void) {
    return g_enabled || flag_enabled();
}

/* 192x192 RGBA 全透明 PNG（自己生成，仅 223 字节）。 */
static const unsigned char TRANSPARENT_PNG[] = {
    0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a,0x00,0x00,0x00,0x0d,0x49,0x48,0x44,0x52,
    0x00,0x00,0x00,0xc0,0x00,0x00,0x00,0xc0,0x08,0x06,0x00,0x00,0x00,0x52,0xdc,0x6c,
    0x07,0x00,0x00,0x00,0xa6,0x49,0x44,0x41,0x54,0x78,0xda,0xed,0xc1,0x31,0x01,0x00,
    0x00,0x00,0xc2,0xa0,0xf5,0x4f,0x6d,0x09,0x4f,0xa0,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,
    0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x00,0x3e,0x06,0x40,0xde,0x00,0x01,0x16,
    0xb4,0x81,0xac,0x00,0x00,0x00,0x00,0x49,0x45,0x4e,0x44,0xae,0x42,0x60,0x82,
};
static const size_t TRANSPARENT_PNG_LEN = sizeof(TRANSPARENT_PNG);

#define MAX_TRACKED 64
static AAsset *g_tracked[MAX_TRACKED];
static off_t g_read_pos[MAX_TRACKED];
static int g_tracked_count = 0;
static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;

static int is_xspace_badge(const char *name) {
    if (!name) return 0;
    return strstr(name, "ic_corp_icon_xspace") != NULL
            || strstr(name, "xspace") != NULL
            || strstr(name, "XSpace") != NULL;
}

static int tracked_index_locked(AAsset *asset) {
    for (int i = 0; i < g_tracked_count; i++) {
        if (g_tracked[i] == asset) return i;
    }
    return -1;
}

static int is_tracked(AAsset *asset) {
    pthread_mutex_lock(&g_lock);
    int index = tracked_index_locked(asset);
    pthread_mutex_unlock(&g_lock);
    return index >= 0;
}

static void track(AAsset *asset) {
    pthread_mutex_lock(&g_lock);
    int index = tracked_index_locked(asset);
    if (index >= 0) {
        g_read_pos[index] = 0;
    } else if (g_tracked_count < MAX_TRACKED) {
        g_tracked[g_tracked_count] = asset;
        g_read_pos[g_tracked_count] = 0;
        g_tracked_count++;
    }
    pthread_mutex_unlock(&g_lock);
}

static void untrack(AAsset *asset) {
    pthread_mutex_lock(&g_lock);
    int index = tracked_index_locked(asset);
    if (index >= 0) {
        int last = g_tracked_count - 1;
        g_tracked[index] = g_tracked[last];
        g_read_pos[index] = g_read_pos[last];
        g_tracked_count--;
    }
    pthread_mutex_unlock(&g_lock);
}

static AAsset *(*orig_open)(AAssetManager *, const char *, int) = NULL;
static const void *(*orig_getBuffer)(AAsset *) = NULL;
static off_t (*orig_getLength)(AAsset *) = NULL;
static ssize_t (*orig_read)(AAsset *, void *, size_t) = NULL;
static void (*orig_close)(AAsset *) = NULL;

static AAsset *proxy_open(AAssetManager *mgr, const char *filename, int mode) {
    AAsset *asset = orig_open ? orig_open(mgr, filename, mode) : NULL;
    if (asset && is_xspace_badge(filename)) {
        int hidden = badge_hidden_now();
        if (filename && strstr(filename, "ic_corp_icon_xspace") != NULL) {
            LOGI("open xspace asset: %s hidden=%d", filename, hidden);
        }
        if (hidden) {
            track(asset);
            LOGI("hide xspace asset: %s", filename);
        }
    }
    return asset;
}

static const void *proxy_getBuffer(AAsset *asset) {
    if (badge_hidden_now() && is_tracked(asset)) {
        return TRANSPARENT_PNG;
    }
    return orig_getBuffer ? orig_getBuffer(asset) : NULL;
}

static off_t proxy_getLength(AAsset *asset) {
    if (badge_hidden_now() && is_tracked(asset)) {
        return (off_t) TRANSPARENT_PNG_LEN;
    }
    return orig_getLength ? orig_getLength(asset) : 0;
}

static ssize_t proxy_read(AAsset *asset, void *buf, size_t count) {
    if (badge_hidden_now()) {
        pthread_mutex_lock(&g_lock);
        int index = tracked_index_locked(asset);
        if (index >= 0) {
            off_t pos = g_read_pos[index];
            if (pos >= (off_t) TRANSPARENT_PNG_LEN) {
                pthread_mutex_unlock(&g_lock);
                return 0;
            }
            size_t remain = TRANSPARENT_PNG_LEN - (size_t) pos;
            size_t n = count < remain ? count : remain;
            memcpy(buf, TRANSPARENT_PNG + pos, n);
            g_read_pos[index] = pos + (off_t) n;
            pthread_mutex_unlock(&g_lock);
            return (ssize_t) n;
        }
        pthread_mutex_unlock(&g_lock);
    }
    return orig_read ? orig_read(asset, buf, count) : -1;
}

static void proxy_close(AAsset *asset) {
    untrack(asset);
    if (orig_close) orig_close(asset);
}

static int do_hook(void *target, void *replace, void **backup, const char *name) {
    if (!g_hook || !target) {
        LOGI("hook %s skipped (hook=%p target=%p)", name, (void *) g_hook, target);
        return -1;
    }
    int rc = g_hook(target, replace, backup);
    LOGI("hook %s rc=%d", name, rc);
    return rc;
}

static int g_installed = 0;

static void install_asset_hooks(void) {
    if (g_installed) return;
    if (!g_hook) {
        LOGI("install_asset_hooks: g_hook is null");
        return;
    }

    void *handle = dlopen("libandroid.so", RTLD_NOW | RTLD_NOLOAD);
    if (!handle) handle = dlopen("libandroid.so", RTLD_NOW);
    if (!handle) {
        LOGI("libandroid.so dlopen failed: %s", dlerror());
        return;
    }
    void *p_open = dlsym(handle, "AAssetManager_open");
    void *p_getBuffer = dlsym(handle, "AAsset_getBuffer");
    void *p_getLength = dlsym(handle, "AAsset_getLength");
    void *p_read = dlsym(handle, "AAsset_read");
    void *p_close = dlsym(handle, "AAsset_close");

    int rc_open = do_hook(p_open, (void *) proxy_open, (void **) &orig_open, "AAssetManager_open");
    if (rc_open != 0 || !orig_open) {
        LOGI("AAssetManager_open hook failed rc=%d; will retry on setEnabled", rc_open);
        return;
    }
    g_installed = 1;
    do_hook(p_getBuffer, (void *) proxy_getBuffer, (void **) &orig_getBuffer, "AAsset_getBuffer");
    do_hook(p_getLength, (void *) proxy_getLength, (void **) &orig_getLength, "AAsset_getLength");
    do_hook(p_read, (void *) proxy_read, (void **) &orig_read, "AAsset_read");
    do_hook(p_close, (void *) proxy_close, (void **) &orig_close, "AAsset_close");
    LOGI("asset hooks installed (enabled=%d flag=%d)", g_enabled, flag_enabled());
}

__attribute__((visibility("default"))) __attribute__((used))
NativeOnModuleLoaded native_init(const NativeAPIEntries *entries) {
    if (entries) {
        g_hook = entries->hookFunc;
        LOGI("native_init version=%u hook=%p", entries->version, (void *) g_hook);
    } else {
        LOGI("native_init: entries is null");
    }
    if (g_hook) {
        install_asset_hooks();
    } else {
        LOGI("native_init: no hookFunc from LSPosed");
    }
    return NULL;
}

JNIEXPORT void JNICALL
Java_com_miro_iconname_BadgeNative_setEnabled(JNIEnv *env, jclass clazz, jboolean enabled) {
    (void) env;
    (void) clazz;
    g_enabled = enabled ? 1 : 0;
    if (!g_installed) install_asset_hooks();
    LOGI("setEnabled=%d flag=%d installed=%d", g_enabled, flag_enabled(), g_installed);
}
