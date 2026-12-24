import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
}

compose.desktop {
    application {
        mainClass = "com.goldlist.eink.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Goldlist"
            packageVersion = "1.0.0"
            description = "Minimalist e-ink Goldlist Method language learning app"
            includeAllModules = true
        }
    }
}

tasks.register<Copy>("stageDesktopDist") {
    dependsOn("jar")
    val outDir = layout.buildDirectory.dir("staged")
    into(outDir)
    from(tasks.named("jar"))
    from(configurations.runtimeClasspath)
}
