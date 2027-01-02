plugins {
    id("ru.astrainteractive.gradleplugin.dokka")
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("ru.astrainteractive.klibs.rules.gradle.linter")
    id("ru.astrainteractive.gradleplugin.java.version")
    id("ru.astrainteractive.gradleplugin.publication")
    id("ru.astrainteractive.gradleplugin.rootinfo")
}

kotlin {
    explicitApi()
}

linter {
    unit(ru.astrainteractive.klibs.rules.core.unit.model.UnitRole.Impl(platform = true))
    rootPackage.set("ru.astrainteractive.astralibs.skin")
}

dependencies {
    compileOnly(libs.klibs.mikro.core)
    compileOnly(libs.kotlin.coroutines.core)
    compileOnly(libs.minecraft.paper.api)
    compileOnly(libs.minecraft.skinsrestorer)
    compileOnly(projects.core)
    compileOnly(projects.menuBukkit)

    implementation(libs.cache4k)

    testImplementation(libs.klibs.mikro.core)
    testImplementation(libs.kotlin.coroutines.core)
    testImplementation(libs.kotlin.coroutines.test)
    testImplementation(libs.minecraft.paper.api)
    testImplementation(libs.minecraft.skinsrestorer)
    testImplementation(libs.tests.kotlin.test)
    testImplementation(projects.core)
    testImplementation(projects.menuBukkit)
}

dokka {
    dokkaSourceSets.configureEach {
        includes.from(layout.settingsDirectory.file("docs/skin-bukkit.md"))
    }
}
