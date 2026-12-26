import org.gradle.api.artifacts.type.ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE
import ru.astrainteractive.astralibs.buildlogic.MinecraftExtension
import ru.astrainteractive.astralibs.buildlogic.MinecraftServerTransform
import ru.astrainteractive.astralibs.buildlogic.MinecraftVersionTable

val homeVersion = "1.21.1"
val moduleDirectory: File = buildFile.parentFile
val nameSuffix: String? = Regex("-(\\d[\\d-]*)$").find(name)?.groupValues?.last()
val versionId = nameSuffix?.replace('-', '.')
    ?: providers.gradleProperty("minecraft.version").getOrElse(homeVersion)

val table = providers.fileContents(layout.settingsDirectory.file("gradle/minecraft-versions.json"))
    .asText
    .map(::MinecraftVersionTable)
    .get()
val minecraftVersion = table.getVersion(versionId)

val seamDirectories = moduleDirectory.resolve("src")
    .listFiles { file -> file.isDirectory && file.name != "main" && file.name != "test" }
    .orEmpty()
    .mapNotNull { seam ->
        val versions = seam.listFiles(File::isDirectory).orEmpty().map(File::getName)
        table.findNewestNotAfter(versionId, versions)?.let(seam::resolve)
    }
    .map { directory -> directory.resolve("kotlin") }

val server = configurations.detachedConfiguration(
    dependencies.create("com.mojang.minecraft:server:${minecraftVersion.server}@jar")
)
val mappings = configurations.detachedConfiguration(
    *listOfNotNull(minecraftVersion.mappings)
        .map { hash -> dependencies.create("com.mojang.minecraft:mappings:$hash@txt") }
        .toTypedArray()
)

dependencies {
    registerTransform(MinecraftServerTransform::class) {
        from.attribute(ARTIFACT_TYPE_ATTRIBUTE, "jar")
        to.attribute(ARTIFACT_TYPE_ATTRIBUTE, "minecraft")
        parameters.mappings.from(mappings)
    }
}

extensions.add(
    "minecraft",
    MinecraftExtension(
        version = minecraftVersion,
        server = server.incoming
            .artifactView { attributes.attribute(ARTIFACT_TYPE_ATTRIBUTE, "minecraft") }
            .files,
        sourceDirectories = listOf(moduleDirectory.resolve("src/main/kotlin")) + seamDirectories,
        corePath = nameSuffix?.let { suffix -> ":versions:core-mc-$suffix" } ?: ":core-minecraft",
        artifactId = when {
            nameSuffix != null -> "${name.removeSuffix(nameSuffix)}$versionId"
            versionId == homeVersion -> name
            else -> "$name-$versionId"
        }
    )
)

if (nameSuffix == null) {
    pluginManager.apply("ru.astrainteractive.gradleplugin.dokka")
    pluginManager.apply("ru.astrainteractive.gradleplugin.linter")
}
