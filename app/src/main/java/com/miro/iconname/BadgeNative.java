package com.miro.iconname;

/**
 * 系统桌面进程里的 native 角标 Hook 控制面（libbadgenative.so）。
 * 真正的 AAssetManager Hook 在 app/src/main/cpp/badge_native.c。
 */
final class BadgeNative {
    private BadgeNative() {
    }

    /** 1 = 把桌面里的 ic_corp_icon_xspace*.png 替换成全透明，0 = 保持原样。 */
    static native void setEnabled(boolean enabled);
}
