package com.miro.iconname;

public final class Const {
    public static final String SELF = "com.miro.iconname";
    public static final String PREFS = "config";
    /** 自定义名称：n_<包名> */
    public static final String NAME = "n_";
    /** 自定义图标（PNG base64）：i_<包名> */
    public static final String ICON = "i_";
    /** 通知/设置等系统内图标是否套用主题形状：s_<包名>，默认 true */
    public static final String SHAPE = "s_";
    /** 仅当前分身应用是否隐藏角标：b_<包名>@<用户> */
    public static final String BADGE = "b_";

    private Const() {}
}
