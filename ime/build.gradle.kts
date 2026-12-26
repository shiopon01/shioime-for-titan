plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.titanime.ime"
    compileSdk = 35
    defaultConfig {
        ndk { abiFilters += "arm64-v8a" }
        applicationId = "dev.titanime.ime"
        minSdk = 28
        targetSdk = 35
        versionCode = 12
        versionName = "0.9.1"
    }
    packaging.jniLibs.keepDebugSymbols.add("**/libmozc.so")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":mozc"))
    testImplementation("junit:junit:4.13.2")
}
