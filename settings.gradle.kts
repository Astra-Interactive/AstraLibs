import groovy.json.JsonSlurper

pluginManagement {
    includeBuild("build-logic")
    repositories {
        mavenLocal()
        mavenCentral()
        maven("https://reposilite.astrainteractive.ru/releases") {
            content { includeGroupAndSubgroups("ru.astrainteractive") }
        }
        gradlePluginPortal()
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        maven("https://papermc.io/repo/repository/maven-public/")
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://oss.sonatype.org/content/groups/public/")
        maven("https://nexus.scarsz.me/content/groups/public/")
        maven("https://repo.dmulloy2.net/repository/public/")
        maven("https://repo.essentialsx.net/snapshots/")
        maven("https://files.minecraftforge.net/maven")
        maven("https://repo.maven.apache.org/maven2/")
        maven("https://maven.neoforged.net/releases")
        maven("https://maven.enginehub.org/repo/")
        maven("https://maven.minecraftforge.net")
        maven("https://repo1.maven.org/maven2/")
        maven("https://maven.fabricmc.net/")
        maven("https://maven.playpro.com")
        maven("https://jitpack.io")
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        maven("https://reposilite.astrainteractive.ru/releases") {
            content { includeGroupAndSubgroups("ru.astrainteractive") }
        }
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        maven("https://papermc.io/repo/repository/maven-public/")
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://oss.sonatype.org/content/groups/public/")
        maven("https://nexus.scarsz.me/content/groups/public/")
        maven("https://repo.dmulloy2.net/repository/public/")
        maven("https://repo.essentialsx.net/snapshots/")
        maven("https://repo.essentialsx.net/releases/")
        maven("https://files.minecraftforge.net/maven")
        maven("https://repo.maven.apache.org/maven2/")
        maven("https://maven.enginehub.org/repo/")
        maven("https://maven.minecraftforge.net/")
        maven("https://libraries.minecraft.net/")
        maven("https://maven.neoforged.net/releases")
        maven("https://repo1.maven.org/maven2/")
        maven("https://maven.fabricmc.net/")
        maven("https://maven.playpro.com")
        maven("https://jitpack.io")
        exclusiveContent {
            forRepository {
                ivy("https://piston-data.mojang.com/v1/objects/") {
                    patternLayout { artifact("[revision]/server.[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("com.mojang.minecraft") }
        }
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "AstraLibs"

include(":core")
include(":core-bukkit")
include(":core-fabric")
include(":core-neoforge")
include(":core-forge")
include(":core-minecraft")
include(":localization")
include(":menu-bukkit")
include(":command")
include(":command-bukkit")
include(":benchmarks")

val isIdeSync = providers.systemProperty("idea.sync.active").getOrElse("false").toBoolean()
if (!isIdeSync) {
    val versions = providers.fileContents(layout.settingsDirectory.file("gradle/minecraft-versions.json")).asText.get()
    (JsonSlurper().parseText(versions) as List<*>)
        .map { version -> version as Map<*, *> }
        .forEach { version ->
            val suffix = version["minecraft"].toString().replace('.', '-')
            val modules = mapOf(
                "core-mc-$suffix" to "core-minecraft",
                "core-fabric-$suffix" to "core-fabric",
                "core-neoforge-$suffix" to "core-neoforge",
                "core-forge-$suffix" to "core-forge"
            )
            modules
                .filterValues { module -> module != "core-forge" || "forge" in version }
                .forEach { (name, module) ->
                    include(":versions:$name")
                    project(":versions:$name").apply {
                        projectDir.mkdirs()
                        buildFileName = "../../$module/build.gradle.kts"
                    }
                }
        }
}
