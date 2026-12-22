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
    testImplementation(kotlin("test"))
}

// The tests use their own folders: never the songs, settings and cache of the Ensaia installed on this PC.
tasks.test {
    useJUnitPlatform()
    val home = layout.buildDirectory.dir("test-home").get().asFile
    doFirst { home.deleteRecursively(); File(home, "engine").mkdirs() }
    systemProperty("user.home", home.path)
    systemProperty("stemlab.engine", File(home, "engine").path)
    environment("LOCALAPPDATA", File(home, "cache").path)
    maxHeapSize = "1g"
    testLogging { events("passed", "failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// Files shipped inside the app: the engine scripts (Python itself and the models are downloaded on first use)
// and uv.exe, which downloads them. uv comes from .tools/uv (https://github.com/astral-sh/uv, MIT/Apache-2.0).
// The version shown in Settings and compared with GitHub's latest release: -PappVersion=x.y.z (the installer
// script passes it). Builds without it say "dev" and do not look for updates.
val appVersion = (findProperty("appVersion") as String?) ?: "dev"
val appResources = layout.buildDirectory.dir("app-resources")
val collectEngineFiles by tasks.registering(Sync::class) {
    into(appResources)
    inputs.property("appVersion", appVersion)
    doLast { appResources.get().file("common/version.txt").asFile.writeText(appVersion) }
    from(rootDir.resolve("../engine")) {
        include("engine.py", "card.py", "export.py", "requirements.txt", "requirements-lock.txt")
        into("common/engine")
    }
    from(rootDir.resolve("../.tools/uv")) {
        include("uv.exe")
        into("windows")
    }
}
// Compose's own task that copies appResourcesRootDir into the app.
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(collectEngineFiles) }

compose.desktop {
    application {
        mainClass = "app.stemlab.MainKt"
        // Where the separation engine is (-Dstemlab.engine) is added by the install script, so builds
        // never carry a path of the machine they were made on.
        jvmArgs += listOf("-Xmx2g", "-Dfile.encoding=UTF-8")
        nativeDistributions {
            appResourcesRootDir.set(appResources)
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Ensaia"
            packageVersion = appVersion.takeIf { Regex("""\d+\.\d+\.\d+""").matches(it) } ?: "1.0.0"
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
