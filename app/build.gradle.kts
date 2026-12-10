
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.xpatch.build")
}

val releaseProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}


android {
    namespace = "io.xpatch"
    compileSdk = 37
    buildToolsVersion = "37.0.0"
    ndkVersion = "30.0.16248370"

    val appVersionCode = rootProject.extra["appVersionCode"] as Int
    val appVersionName = rootProject.extra["appVersionName"] as String

    defaultConfig {
        applicationId = "io.xpatch"
        minSdk = 29
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        create("release") {
            fun pick(propKey: String, envKey: String): String? =
                (findProperty(propKey) as String?)
                    ?: System.getenv(envKey)
                    ?: releaseProps.getProperty(propKey)

            val storePath = pick("xp.release.storeFile", "XP_RELEASE_STORE_FILE")
            val storePass = pick("xp.release.storePassword", "XP_RELEASE_STORE_PASSWORD")
            val alias = pick("xp.release.alias", "XP_RELEASE_KEY_ALIAS")
            val keyPass = pick("xp.release.keyPassword", "XP_RELEASE_KEY_PASSWORD") ?: storePass

            require(storePath != null && storePass != null && alias != null) {
                "缺少发布签名配置：需提供 xp.release.storeFile / xp.release.storePassword / xp.release.alias（local.properties 或环境变量 XP_RELEASE_*）"
            }
            val store = file(storePath)
            require(store.isFile) { "发布密钥不存在：${store.absolutePath}" }

            storeFile = store
            storePassword = storePass
            keyAlias = alias
            keyPassword = keyPass
            storeType = "PKCS12"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        dex {
            useLegacyPackaging = true
        }
    }
}

android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/xp-assets").get().asFile)

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")
    implementation("androidx.compose.ui:ui:1.12.1")
    implementation("androidx.compose.foundation:foundation:1.12.1")
    implementation("androidx.compose.runtime:runtime:1.12.1")
    implementation("androidx.compose.animation:animation:1.12.1")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation("com.android.tools.build:apksig:8.7.2")
    implementation("io.github.kyant0:backdrop:2.0.1")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc05")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.5-rc05")
    testImplementation("junit:junit:4.13.2")
}

configurations.all {
    exclude(group = "androidx.compose.material3", module = "material3")
    exclude(group = "androidx.compose.material3", module = "material3-window-size-class")
    exclude(group = "org.jetbrains.compose.material3", module = "material3-window-size-class")
}


