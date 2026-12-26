package ru.astrainteractive.astralibs.buildlogic

import net.fabricmc.mappingio.adapter.MappingSourceNsSwitch
import net.fabricmc.mappingio.format.proguard.ProGuardFileReader
import net.fabricmc.mappingio.format.tiny.Tiny2FileReader
import net.fabricmc.mappingio.tree.MappingTree
import net.fabricmc.mappingio.tree.MemoryMappingTree
import net.fabricmc.tinyremapper.TinyUtils
import org.gradle.api.artifacts.transform.CacheableTransform
import org.gradle.api.artifacts.transform.InputArtifact
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import java.util.zip.ZipFile

@CacheableTransform
abstract class FabricApiTransform : TransformAction<FabricApiTransform.Parameters> {
    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val fabricApi: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val input = fabricApi.get().asFile
        JarRenamer(TinyUtils.createMappingProvider(readNames(), "intermediary", "mojang"))
            .rename(input, outputs.file(input.name), emptyList())
    }

    private fun readNames(): MappingTree {
        val names = MemoryMappingTree()
        ZipFile(parameters.intermediary.singleFile).use { zip ->
            zip.getInputStream(zip.getEntry("mappings/mappings.tiny")).reader().use { reader ->
                Tiny2FileReader.read(reader, names)
            }
        }
        parameters.mappings.singleFile.reader().use { reader ->
            ProGuardFileReader.read(reader, "mojang", "official", MappingSourceNsSwitch(names, "official"))
        }
        return names
    }

    interface Parameters : TransformParameters {
        @get:InputFiles
        @get:PathSensitive(PathSensitivity.NONE)
        val mappings: ConfigurableFileCollection

        @get:InputFiles
        @get:PathSensitive(PathSensitivity.NONE)
        val intermediary: ConfigurableFileCollection
    }
}
