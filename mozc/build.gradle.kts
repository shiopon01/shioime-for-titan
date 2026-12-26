import com.google.protobuf.gradle.proto

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.protobuf") version "0.9.5"
}

val nativeDir = rootProject.file(".local/mozc-android")
val stageProtos by tasks.registering(Sync::class) {
    from(rootProject.file("third_party/mozc/src/protocol")) {
        include("commands.proto", "config.proto", "engine_builder.proto", "candidate_window.proto")
        into("protocol")
    }
    into(layout.buildDirectory.dir("inputs/mozc"))
}
android {
    namespace = "dev.titanime.mozc"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main") {
        jniLibs.srcDir(nativeDir.resolve("jniLibs"))
        assets.srcDir(nativeDir.resolve("assets"))
        proto { srcDir(stageProtos) }
    }
}

val protobufVersion = "4.37.0"
protobuf {
    protoc { artifact = "com.google.protobuf:protoc:$protobufVersion" }
    generateProtoTasks {
        all().configureEach {
            builtins { create("java") { option("lite") } }
        }
    }
}

dependencies {
    implementation("com.google.protobuf:protobuf-javalite:$protobufVersion")
}

val sourceRevision = providers.exec {
    workingDir(rootProject.file("third_party/mozc"))
    commandLine("git", "rev-parse", "HEAD")
}.standardOutput.asText

val verifyMozc by tasks.registering {
    doLast {
        for (file in listOf("jniLibs/arm64-v8a/libmozc.so", "assets/mozc.data", "assets/mozc-revision")) {
            check(nativeDir.resolve(file).length() > 0) {
                "Missing $file. Run scripts/build-mozc.sh before building the IME."
            }
        }
        check(nativeDir.resolve("assets/mozc-revision").readText().trim() == sourceRevision.get().trim()) {
            "Mozc revision changed. Run scripts/build-mozc.sh again."
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyMozc) }
