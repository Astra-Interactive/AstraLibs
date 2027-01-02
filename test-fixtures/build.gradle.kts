plugins {
    id("ru.astrainteractive.gradleplugin.dokka")
    id("org.jetbrains.kotlin.jvm")
    id("ru.astrainteractive.gradleplugin.java.version")
    id("ru.astrainteractive.gradleplugin.publication")
    id("ru.astrainteractive.gradleplugin.rootinfo")
}

kotlin {
    explicitApi()
}

dependencies {
    api(projects.core)
    api(projects.command)
    compileOnly(libs.minecraft.brigadier)
    compileOnly(libs.minecraft.kyori.api)
    compileOnly(libs.minecraft.kyori.plain)
    compileOnly(libs.klibs.mikro.core)
    compileOnly(libs.kotlin.coroutines.core)

    testImplementation(libs.tests.kotlin.test)
    testImplementation(libs.minecraft.brigadier)
    testImplementation(libs.minecraft.kyori.api)
    testImplementation(libs.minecraft.kyori.plain)
    testImplementation(libs.minecraft.kyori.minimessage)
    testImplementation(libs.minecraft.kyori.legacy)
    testImplementation(libs.klibs.mikro.core)
    testImplementation(libs.kotlin.coroutines.core)
    testImplementation(libs.kotlin.coroutines.test)
    testImplementation(libs.kotlin.serialization.json)
}
