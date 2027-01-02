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
    compileOnly(libs.klibs.kstorage)
    compileOnly(libs.klibs.mikro.core)
    compileOnly(libs.kotlin.coroutines.core)
    compileOnly(libs.kotlin.serialization.json)
    compileOnly(libs.minecraft.essentialsx) {
        exclude("org.spigotmc", "spigot-api")
    }
    compileOnly(libs.minecraft.luckperms)
    compileOnly(libs.minecraft.papi)
    compileOnly(libs.minecraft.vaultapi)

    implementation(projects.core)

    testImplementation("com.github.seeseemelk:MockBukkit-v1.19:3.1.0")
    testImplementation(libs.klibs.kstorage)
    testImplementation(libs.kotlin.coroutines.core)
    testImplementation(libs.kotlin.serialization.json)
    testImplementation(libs.minecraft.papi)
    testImplementation(libs.tests.kotlin.test)
    testImplementation(libs.tests.mockito)
}
