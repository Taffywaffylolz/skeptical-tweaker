import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

group = "com.skeptical"
version = "1.0.0"

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    implementation("com.github.oshi:oshi-core:7.9.0")
    implementation("org.xerial:sqlite-jdbc:3.51.3.0")
    testImplementation(kotlin("test"))
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.add("-Xjdk-release=21")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.test {
    useJUnitPlatform()
    environment("SKEPTICAL_HOME", layout.buildDirectory.dir("tmp/test-home").get().asFile.absolutePath)
    testLogging { events("passed", "failed", "skipped"); showStandardStreams = true }
}

compose.desktop {
    application {
        mainClass = "com.skeptical.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8", "-Xmx1g")
        buildTypes.release {
            proguard {
                isEnabled = false
            }
        }
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            includeAllModules = true
            packageName = "Skeptical"
            packageVersion = "1.0.0"
            description = "Skeptical - Windows PC optimization and tweaking suite"
            vendor = "Skeptical"
            copyright = "Copyright (c) 2026 Skeptical"
            windows {
                iconFile.set(project.file("src/main/resources/icon.ico"))
                menuGroup = "Skeptical"
                shortcut = true
                dirChooser = true
                perUserInstall = false
                upgradeUuid = "d6f9e2c4-6b47-4f1a-9a2e-2f8a5e6d7c11"
            }
        }
    }
}
