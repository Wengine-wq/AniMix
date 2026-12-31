plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(21)

    jvm("desktop")

    android {
        namespace = "app.animix.shared"
        compileSdk = 37
        minSdk = 26
        androidResources { enable = true }
    }

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        all {
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
        commonMain.dependencies {
            implementation(libs.kotlinx.io.core)
            implementation(libs.kermit)
            implementation(libs.kermit.io)
            implementation(libs.datastore.preferences)
            implementation(libs.reorderable)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            implementation(libs.haze.blur)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        // Horizon Link's sockets and cryptography are plain JVM code, shared by both targets.
        androidMain { kotlin.srcDir("src/jvmShared/kotlin") }
        getByName("desktopMain") { kotlin.srcDir("src/jvmShared/kotlin") }
        androidMain.dependencies {
            implementation(libs.vitro)
            implementation(libs.zxing.core)
            implementation(libs.androidx.activity.compose)
            implementation(libs.media3.exoplayer)
            implementation(libs.media3.hls)
            implementation(libs.media3.ui)
            implementation(libs.media3.transformer)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.kotlinx.coroutines.android)
        }
        getByName("desktopMain").dependencies {
            implementation(libs.prismal.desktop)
            implementation(libs.zxing.core)
            implementation(libs.vlcj)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.kotlinx.coroutines.swing)
        }
        getByName("desktopTest").dependencies {
            runtimeOnly(compose.desktop.currentOs)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "app.animix.resources"
    generateResClass = always
}

tasks.withType<Test>().configureEach {
    dependsOn(":desktopApp:prepareWindowsVlc")
    // Tests never touch the person's real AniMix data or diagnostics log.
    environment("ANIMIX_HOME", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
    systemProperty("animix.vlc.dir", project(":desktopApp").layout.buildDirectory.dir("native-resources/windows/vlc").get().asFile.absolutePath)
}
