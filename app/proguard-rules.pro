# IconName 的模块入口、主题广播接收器和 Hook 工具类会被 LSPosed / 系统按类名加载，
# 或通过 Class.forName / 反射访问，不能被 R8 重命名或移除。
-keep class com.miro.iconname.** { *; }

# libxposed API 102 的桩只在 Java 编译期使用，运行时由 LSPosed 提供；
# 不要因为 R8 找不到这些类而报错或裁剪 ModernHook 对它们的引用。
-keep class io.github.libxposed.** { *; }
-keep interface io.github.libxposed.** { *; }
-dontwarn io.github.libxposed.**

# Compose / Kotlin / 调试所需属性（保留异常栈、行号与注解）。
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod,Signature,Exceptions,SourceFile,LineNumberTable

# 某些库通过反射读取 Kotlin Metadata / 协程调试信息；保留元数据，避免 R8 误删。
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**
