plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes from the environment (CI secrets); without it, a release build is
// signed with the debug key so it still installs.
val ks = System.getenv("SHAON_KEYSTORE")

android {
    namespace = "io.github.pelmeniboiler.shaon"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.pelmeniboiler.shaon"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("SHAON_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("SHAON_VERSION_NAME") ?: "0.1.0"
    }

    signingConfigs {
        if (ks != null) create("release") {
            storeFile = file(ks)
            storePassword = System.getenv("SHAON_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("SHAON_KEY_ALIAS")
            keyPassword = System.getenv("SHAON_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = if (ks != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    // github: updates itself from the repository's releases. store: for F-Droid, IzzyOnDroid and Play,
    // which update apps themselves (and forbid apps that do).
    flavorDimensions += "dist"
    productFlavors {
        create("github") { dimension = "dist" }
        create("store") { dimension = "dist" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isReturnDefaultValues = true; unitTests.isIncludeAndroidResources = true
        // The close-ups bake the dial at twice a phone's size.
        unitTests.all { it.maxHeapSize = "4g" }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
