import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.ema.musicprototype"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.ema.candy"
        // Galaxy Z Fold 8 ships Android 17. 31 is the oldest this app still runs.
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // These opt-in values are readable in the APK. Only allow public client keys.
        val local = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) }
        }
        val endpoint = local.getProperty("lyrics.server.url", "").trim().trimEnd('/')
        val caller = local.getProperty("lyrics.server.key", "").trim()
        require((endpoint.isEmpty() && caller.isEmpty()) ||
            (endpoint.matches(Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9._~-]+)*")) &&
             caller.matches(Regex("sb_publishable_[A-Za-z0-9_-]+")))) {
            "Set both a public HTTPS endpoint and a publishable key, or leave both empty."
        }
        buildConfigField("String", "LYRICS_SERVER_URL", "\"$endpoint\"")
        buildConfigField("String", "LYRICS_SERVER_KEY", "\"$caller\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("boolean", "USE_MOCK_CATALOG", providers.gradleProperty("candyMock")
                .map { it.toBooleanStrict().toString() }.getOrElse("false"))
        }
        release {
            buildConfigField("boolean", "USE_MOCK_CATALOG", "false")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Plain JVM tests (no Robolectric) may call android.util.Log; it returns instead of throwing.
        unitTests.isReturnDefaultValues = true
        // Robolectric on JDK 21 reaches into java.base for file descriptors.
        unitTests.all {
            it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED", "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
            // ScreenshotTest writes its images to app/build/screenshots on every run.
            it.systemProperty("roborazzi.test.record", "true")
        }
    }
}

kotlin {
    // AGP 9 compiles Kotlin itself; no toolchain download, 17 bytecode.
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.navigation3.ui)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.material.kolor)
    implementation(libs.androidx.palette)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui.compose)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.androidx.javascriptengine)
    implementation(libs.androidx.concurrent.futures.ktx)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

// Roborazzi writes PNGs outside the standard Gradle test-report directory.
// Make them real task outputs so a cache hit restores the visual evidence too.
val screenshotOutput = layout.buildDirectory.dir("screenshots")
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    if (name == "testDebugUnitTest") {
        outputs.dir(screenshotOutput).withPropertyName("roborazziScreenshots")
        doFirst { screenshotOutput.get().asFile.deleteRecursively() }
    }
}
