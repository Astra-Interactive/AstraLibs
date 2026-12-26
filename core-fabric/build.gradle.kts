plugins {
    id("fabric-api")
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("ru.astrainteractive.gradleplugin.publication")
    id("ru.astrainteractive.gradleplugin.rootinfo")
}

kotlin {
    explicitApi()
    sourceSets.main {
        minecraft.addSources(kotlin)
    }
}

mavenPublishing {
    coordinates(artifactId = minecraft.artifactId)
}

dependencies {
    compileOnly(fabricApi)
    compileOnly(libs.klibs.mikro.core)
    compileOnly(libs.kotlin.coroutines.core)
    compileOnly(minecraft.server)

    implementation(projects.command)
    implementation(projects.core)

    api(project(minecraft.corePath))
}
