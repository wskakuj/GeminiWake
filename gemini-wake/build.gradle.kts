plugins {
    id("com.android.application") version "9.3.1"
}

val prepareWakeAssets by tasks.registering(Sync::class) {
    into(layout.buildDirectory.dir("generated/wakeAssets"))
    from("../app/src/main/assets/kws") {
        include("*.onnx", "tokens.txt", "empty_keywords.txt")
        into("kws")
    }
    from("LICENSE") { into("licenses"); rename { "GeminiWake-GPL-3.0.txt" } }
    from("NOTICE.md") { into("licenses") }
    from("../third_party/sherpa-onnx/v1.13.4/LICENSE") {
        into("licenses"); rename { "sherpa-onnx-Apache-2.0.txt" }
    }
    from("../third_party/sherpa-onnx/v1.13.4/VERSION") { into("licenses") }
}
android {
    namespace = "pl.wskakuj.geminiwake"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.wskakuj.geminiwake"
        minSdk = 32
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
    }
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/wakeAssets"))
    sourceSets.getByName("main").jniLibs.srcDir("../app/src/main/jniLibs")
    androidResources { noCompress += listOf("onnx", "txt") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        jniLibs { useLegacyPackaging = false }
        resources.merges += listOf("META-INF/LICENSE.md", "META-INF/CONTRIBUTORS.md")
    }
}
tasks.named("preBuild").configure { dependsOn(prepareWakeAssets) }
dependencies {
    implementation(files("../app/libs/sherpa-onnx-1.13.4-classes.jar"))
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.10")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
}
