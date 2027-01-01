plugins {
    id("ru.astrainteractive.gradleplugin.dokka")
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    // id("ru.astrainteractive.klibs.rules.gradle.linter")
    id("ru.astrainteractive.gradleplugin.java.version")
    id("ru.astrainteractive.gradleplugin.publication")
    id("ru.astrainteractive.gradleplugin.rootinfo")
}

kotlin {
    explicitApi()
}

dependencies {
    compileOnly(libs.checkerfraemwork.qual)
    compileOnly(libs.klibs.kstorage)
    compileOnly(libs.klibs.mikro.core)
    compileOnly(libs.klibs.mikro.extensions)
    compileOnly(libs.kotlin.coroutines.core)
    compileOnly(libs.kotlin.serialization.kaml)
    compileOnly(libs.kotlin.serialization.protobuf)
    compileOnly(libs.minecraft.kyori.api)
    compileOnly(libs.minecraft.luckperms)

    api(projects.localization)

    testImplementation(libs.klibs.kstorage)
    testImplementation(libs.klibs.mikro.core)
    testImplementation(libs.kotlin.coroutines.core)
    testImplementation(libs.kotlin.coroutines.test)
    testImplementation(libs.kotlin.serialization.kaml)
    testImplementation(libs.minecraft.kyori.api)
    testImplementation(libs.minecraft.kyori.legacy)
    testImplementation(libs.minecraft.kyori.minimessage)
    testImplementation(libs.minecraft.kyori.plain)
    testImplementation(libs.minecraft.luckperms)
    testImplementation(libs.tests.kotlin.test)
}
