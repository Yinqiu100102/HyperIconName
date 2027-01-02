plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 把 libxposed API 102 编译桩作为 R8 的 library classpath 提供（不打包进 APK）。
// 否则 R8 看不到 XposedInterface$Hooker 接口，会把 Hooker lambda 合并成没有
// intercept 方法的空类——hook 安装成功但回调不触发。
val xposedStubR8Rules = layout.buildDirectory.file("xposed-stub-library.pro")
run {
    val f = xposedStubR8Rules.get().asFile
    f.parentFile.mkdirs()
    val jar = rootProject.file("tools/xposed-stub-102.jar").absolutePath.replace('\\', '/')
    f.writeText("-libraryjars $jar\n")
}

android {
    namespace = "com.miro.iconname"
    compileSdkVersion("android-37.2")
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.miro.iconname"
        minSdk = 31
        targetSdk = 37
        versionCode = 31
        versionName = "2.1.0-beta"
    }

    signingConfigs {
        create("release") {
            val passFile = rootProject.file("keys/keystore.pass")
            val pass = System.getenv("ICONNAME_STORE_PASSWORD")
                ?: (if (passFile.exists()) passFile.readText().trim() else "iconname")
            storeFile = rootProject.file("keys/iconname.keystore")
            storePassword = pass
            keyAlias = System.getenv("ICONNAME_KEY_ALIAS") ?: "iconname"
            keyPassword = System.getenv("ICONNAME_KEY_PASSWORD") ?: pass
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                xposedStubR8Rules.get().asFile,
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/LICENSE*",
            "META-INF/NOTICE*",
            "META-INF/*.kotlin_module"
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    // Miuix（澎湃 / HyperOS 风格 Compose 组件库，Maven Central）
    // https://github.com/compose-miuix-ui/miuix
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")

    implementation("androidx.compose.foundation:foundation:1.12.1")
    implementation("androidx.compose.ui:ui:1.12.1")
    implementation("androidx.compose.ui:ui-graphics:1.12.1")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

}

// libxposed API 102：只给 Java 编译任务加编译期桩。AGP 9 的内置 Kotlin 会把
// compileOnly 的 file dependency 带进 runtime classpath 并打进 APK，所以这里
// 不放进 dependencies，而是只挂到 javac 的 classpath。
tasks.withType<JavaCompile>().configureEach {
    doFirst {
        classpath = classpath + files(rootProject.file("tools/xposed-stub-102.jar"))
    }
}
