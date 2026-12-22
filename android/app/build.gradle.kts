plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    namespace = "com.focuslock.app"
    compileSdk = 35
    // A maintained installation can use an external signing key without committing it.
    val keyPath = System.getenv("FOCUSLOCK_KEYSTORE")
    if (!keyPath.isNullOrBlank()) {
        val persistent = signingConfigs.create("persistent") {
            storeFile = file(keyPath)
            storePassword = requireNotNull(System.getenv("FOCUSLOCK_STORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("FOCUSLOCK_ALIAS"))
            keyPassword = requireNotNull(System.getenv("FOCUSLOCK_KEY_PASSWORD"))
        }
        buildTypes.getByName("release").signingConfig = persistent
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    defaultConfig {
        applicationId = "com.focuslock.app.preview72"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "7.2"
    }
}

dependencies {
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("junit:junit:4.13.2") }
