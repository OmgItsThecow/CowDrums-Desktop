import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
}

val appVersion: String = (findProperty("appVersion") as? String)?.takeIf { it.isNotBlank() } ?: "1.1.0"

group = "com.cowdrums"
version = appVersion

kotlin {
    jvmToolchain(21)
}

val generatedVersionDir = layout.buildDirectory.dir("generated-version-resources")
val generateVersionProperties by tasks.registering {
    val outDir = generatedVersionDir
    val ver = appVersion
    outputs.dir(outDir)
    doLast {
        val file = outDir.get().file("cowdrums-version.properties").asFile
        file.parentFile.mkdirs()
        file.writeText("version=$ver\n")
    }
}

sourceSets {
    main {
        resources.srcDir(generatedVersionDir)
    }
}

tasks.named("processResources") {
    dependsOn(generateVersionProperties)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.cowdrums.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Exe)
            packageName = "CowDrums Desktop"
            packageVersion = appVersion
            description = "CowDrums Desktop — SoundFont (.sf2) Drum Machine, Bass & VST3 Plugin"
            vendor = "CowDrums"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources-bundle"))

            linux {
                menuGroup = "AudioVideo"
                shortcut = true
                iconFile.set(project.file("src/main/resources/icon/cowdrums_icon.png"))
            }
            windows {
                menuGroup = "CowDrums"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "7e5b4f1a-8c3d-4b2e-9a1f-4d6e8c2b1a90"
                iconFile.set(project.file("src/main/resources/icon/cowdrums_icon.ico"))
            }
        }
    }
}
