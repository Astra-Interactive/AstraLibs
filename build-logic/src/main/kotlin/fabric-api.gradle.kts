import org.gradle.api.artifacts.type.ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE
import ru.astrainteractive.astralibs.buildlogic.FabricApiTransform
import ru.astrainteractive.astralibs.buildlogic.MinecraftExtension

plugins {
    id("minecraft-version")
}

val minecraft = extensions.getByType<MinecraftExtension>()
val fabricModules = setOf("fabric-api-base", "fabric-command-api-v2", "fabric-lifecycle-events-v1")
val isObfuscated = minecraft.version.mappings != null

val fabricApi = configurations.detachedConfiguration(
    dependencies.create("net.fabricmc.fabric-api:fabric-api:${minecraft.version.fabric}")
)
fabricApi.attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_API))

if (isObfuscated) {
    val intermediary = configurations.detachedConfiguration(
        dependencies.create("net.fabricmc:intermediary:${minecraft.version.id}:v2")
    )
    dependencies {
        registerTransform(FabricApiTransform::class) {
            from.attribute(ARTIFACT_TYPE_ATTRIBUTE, "jar")
            to.attribute(ARTIFACT_TYPE_ATTRIBUTE, "fabric-api")
            parameters.mappings.from(minecraft.mappings)
            parameters.intermediary.from(intermediary)
        }
    }
}

extensions.add<FileCollection>(
    "fabricApi",
    fabricApi.incoming
        .artifactView {
            attributes.attribute(ARTIFACT_TYPE_ATTRIBUTE, if (isObfuscated) "fabric-api" else "jar")
            componentFilter { id -> id is ModuleComponentIdentifier && id.module in fabricModules }
        }
        .files
)
