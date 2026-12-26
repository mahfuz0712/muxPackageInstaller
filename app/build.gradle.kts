plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.mux.packageinstaller"
    compileSdk = 37
    ndkVersion = "28.2.13676358"
    defaultConfig {
        applicationId = "com.mux.packageinstaller"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        externalNativeBuild { cmake { cppFlags += "-std=c++17 -O2" } }
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
    // One fixed key lets new builds update old ones. CI provides it from repository secrets.
    val keystore = System.getenv("MUX_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (keystore != null) create("mux") {
            storeFile = file(keystore)
            storePassword = System.getenv("MUX_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("MUX_KEY_ALIAS")
            keyPassword = System.getenv("MUX_KEY_PASSWORD")
        }
    }
    // Two editions from one code base. The version above applies to both.
    flavorDimensions += "edition"
    productFlavors {
        create("standard") { dimension = "edition" }
        create("tbx505x") { dimension = "edition" }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            signingConfigs.findByName("mux")?.let { signingConfig = it }
        }
        release {
            signingConfig = signingConfigs.findByName("mux")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
                // Let Gradle fetch Robolectric's Android image (retried and cached) instead of the test JVM.
                it.dependsOn("robolectricRuntime")
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
            }
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { jniLibs { useLegacyPackaging = false }; resources { excludes += setOf("/META-INF/AL2.0", "/META-INF/LGPL2.1") } }
}
val robolectricImage: Configuration by configurations.creating

tasks.register<Copy>("robolectricRuntime") {
    from(robolectricImage)
    into(layout.buildDirectory.dir("robolectric"))
}

dependencies {
    robolectricImage("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7") { isTransitive = false }
    implementation("androidx.core:core-ktx:1.17.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
}