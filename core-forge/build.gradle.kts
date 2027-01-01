plugins {
    id("ru.astrainteractive.gradleplugin.dokka")
    id("net.minecraftforge.gradle")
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

repositories {
    minecraft.mavenizer(this)
    mavenCentral()
    maven("https://reposilite.astrainteractive.ru/releases") {
        content { includeGroupAndSubgroups("ru.astrainteractive") }
    }
    mavenLocal()
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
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

    api(projects.coreMinecraft)

    testImplementation(libs.kotlin.serialization.kaml)
    testImplementation(libs.tests.kotlin.test)
}

dependencies {
    compileOnly(minecraft.dependency(libs.minecraft.forgeversion.get()))
}
