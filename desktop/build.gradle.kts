import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("org.json:json:20240303")
    implementation("org.jflac:jflac-codec:1.5.2")
    implementation("net.java.dev.jna:jna-platform:5.14.0")
}

compose.desktop {
    application {
        mainClass = "app.stemlab.MainKt"
        // The separation engine (Python + models) stays in the project folder for now.
        val engine = rootProject.projectDir.parentFile.invariantSeparatorsPath
        jvmArgs += listOf("-Xmx2g", "-Dfile.encoding=UTF-8", "-Dstemlab.engine=$engine")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Ensaia"
            packageVersion = "1.0.0"
            description = "Ensaia"
            vendor = "Ensaia"
            modules("java.naming", "jdk.httpserver", "java.desktop", "jdk.unsupported")
            windows {
                menuGroup = "Ensaia"
                upgradeUuid = "6f2b9a4e-3c1d-4b7a-9e55-0d8f2c41a7b3"
                iconFile.set(project.file("icon/out/icon.ico"))
            }
        }
    }
}
