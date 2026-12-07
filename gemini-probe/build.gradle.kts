plugins {
    id("com.android.application") version "9.3.1"
}
android {
    namespace = "pl.wskakuj.geminiwake.probe"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.wskakuj.geminiwake.probe"
        minSdk = 32
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
}
