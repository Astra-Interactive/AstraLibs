plugins {
    id("minecraft-version")
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("ru.astrainteractive.gradleplugin.java.version")
    id("ru.astrainteractive.gradleplugin.publication")
    id("ru.astrainteractive.gradleplugin.rootinfo")
}

kotlin {
    explicitApi()
    sourceSets.main {
        kotlin.srcDirs(minecraft.sourceDirectories)
    }
}

mavenPublishing {
    coordinates(artifactId = minecraft.artifactId)
}

dependencies {
    compileOnly(libs.klibs.mikro.core)
    compileOnly(libs.kotlin.coroutines.core)
    compileOnly(libs.minecraft.kyori.api)
    compileOnly(libs.minecraft.kyori.gson)
    compileOnly(libs.minecraft.kyori.legacy)
    compileOnly(libs.minecraft.kyori.minimessage)
    compileOnly(libs.minecraft.kyori.plain)
    compileOnly(libs.minecraft.luckperms)

    implementation(projects.command)
    implementation(projects.core)

    api(project(minecraft.corePath))

    testImplementation(libs.kotlin.serialization.kaml)
    testImplementation(libs.tests.kotlin.test)
}

dependencies {
    val version = minecraft.version
    compileOnly(minecraft.server)
    compileOnly("net.minecraftforge:forge:${version.id}-${version.forge}:universal") { isTransitive = false }
    compileOnly("net.minecraftforge:eventbus:${version.eventbus}") { isTransitive = false }
}
