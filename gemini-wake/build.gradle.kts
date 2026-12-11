import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import javax.inject.Inject

plugins {
    id("com.android.application") version "9.3.1"
}

abstract class PrepareWakeAssets : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val kwsDirectory: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sherpaDirectory: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val licenseFile: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val noticeFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:Inject
    abstract val fileOperations: FileSystemOperations

    @TaskAction
    fun prepare() {
        fileOperations.sync {
            into(outputDirectory.get().asFile)
            from(kwsDirectory.get().asFile) {
                include("*.onnx", "tokens.txt", "empty_keywords.txt")
                into("kws")
            }
            from(licenseFile.get().asFile) {
                into("licenses")
                rename { "GeminiWake-GPL-3.0.txt" }
            }
            from(noticeFile.get().asFile) { into("licenses") }
            from(sherpaDirectory.get().file("LICENSE").asFile) {
                into("licenses")
                rename { "sherpa-onnx-Apache-2.0.txt" }
            }
            from(sherpaDirectory.get().file("VERSION").asFile) { into("licenses") }
        }
    }
}

val prepareWakeAssets = tasks.register<PrepareWakeAssets>("prepareWakeAssets") {
    kwsDirectory.set(layout.projectDirectory.dir("../app/src/main/assets/kws"))
    sherpaDirectory.set(layout.projectDirectory.dir("../third_party/sherpa-onnx/v1.13.4"))
    licenseFile.set(layout.projectDirectory.file("LICENSE"))
    noticeFile.set(layout.projectDirectory.file("NOTICE.md"))
    outputDirectory.set(layout.buildDirectory.dir("generated/wakeAssets"))
}
android {
    namespace = "pl.wskakuj.geminiwake"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.wskakuj.geminiwake"
        minSdk = 32
        targetSdk = 36
        versionCode = 12
        versionName = "0.4.0"
        ndk { abiFilters += "arm64-v8a" }
    }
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
androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(
        prepareWakeAssets, PrepareWakeAssets::outputDirectory
    )
}
dependencies {
    implementation(files("../app/libs/sherpa-onnx-1.13.4-classes.jar"))
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.10")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
}


