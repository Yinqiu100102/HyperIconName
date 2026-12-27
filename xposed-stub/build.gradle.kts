// libxposed API 102 编译桩：仅编译期使用，运行时由 LSPosed 提供，不打包进 APK。
plugins {
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    // The compile-time stub interfaces reference Android framework types.
    compileOnly(
        files(
            System.getenv("ANDROID_JAR")
                ?: rootProject.file("tools/android-sdk/platforms/android-37.2/android.jar").absolutePath,
        ),
    )
}
