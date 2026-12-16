plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Optional host-side Android 15 tests. Keep the normal local build independent
// of Robolectric's Android runtime download.
val visualQa = providers.gradleProperty("visualQa").orNull.toBoolean()
val androidQa = visualQa || providers.gradleProperty("androidQa").orNull.toBoolean()
val previewsDir = layout.buildDirectory.dir("reports/focus-previews")

android {
    if (androidQa) {
        sourceSets.getByName("test").java.srcDir("src/androidQa/java")
        if (visualQa) sourceSets.getByName("test").java.srcDir("src/visualQa/java")
        testOptions.unitTests.isIncludeAndroidResources = true
        testOptions.unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            if (visualQa) {
                it.maxHeapSize = "1800m"
                it.systemProperty("sixth.previewDir", previewsDir.get().asFile.absolutePath)
                it.outputs.dir(previewsDir)
            }
        }
    }

    namespace = "com.sixthos.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sixthos.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "3.6"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // Preserve the original workstation signing identity (.sdk-cache/android-user/debug.keystore)
    // without committing signing material or imposing Windows paths on CI.
    val legacyKey = sequenceOf(
        providers.gradleProperty("signingKeystorePath").orNull,
        ".sdk-cache/android-user/debug.keystore",
        ".sdk-cache/user-home/.android/debug.keystore",
    ).filterNotNull().map(rootProject::file).firstOrNull { it.isFile }
    if (legacyKey != null) {
        signingConfigs.getByName("debug").storeFile = legacyKey
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    testImplementation(libs.junit)
    if (androidQa) testImplementation(libs.robolectric)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
}
