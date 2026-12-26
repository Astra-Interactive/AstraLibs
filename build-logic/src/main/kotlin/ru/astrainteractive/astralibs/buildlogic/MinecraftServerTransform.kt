package ru.astrainteractive.astralibs.buildlogic

import net.fabricmc.mappingio.format.proguard.ProGuardFileReader
import net.fabricmc.mappingio.tree.MemoryMappingTree
import net.fabricmc.tinyremapper.OutputConsumerPath
import net.fabricmc.tinyremapper.TinyRemapper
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
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

@CacheableTransform
abstract class MinecraftServerTransform : TransformAction<MinecraftServerTransform.Parameters> {
    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val server: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        ZipFile(server.get().asFile).use { zip ->
            val (games, libraries) = zip.entries()
                .asSequence()
                .filter { entry -> entry.name.endsWith(".jar") }
                .partition { entry -> entry.name.startsWith("META-INF/versions/") }
            val game = games.single()
            val libraryFiles = libraries.map { library -> zip.unpack(library, outputs.file(library.fileName)) }
            val output = outputs.file("minecraft-${game.fileName}")
            val mappings = parameters.mappings.singleOrNull()
            if (mappings == null) {
                zip.unpack(game, output)
            } else {
                val official = zip.unpack(game, File.createTempFile("minecraft", ".jar"))
                try {
                    rename(official, output, mappings, libraryFiles)
                } finally {
                    official.delete()
                }
            }
        }
    }

    private fun rename(official: File, output: File, mappings: File, libraries: List<File>) {
        val tree = MemoryMappingTree()
        mappings.reader().use { reader -> ProGuardFileReader.read(reader, "mojang", "official", tree) }
        val remapper = TinyRemapper.newRemapper()
            .withMappings(TinyUtils.createMappingProvider(tree, "official", "mojang"))
            .build()
        try {
            OutputConsumerPath.Builder(output.toPath()).build().use { consumer ->
                remapper.readInputs(official.toPath())
                remapper.readClassPath(*libraries.map(File::toPath).toTypedArray())
                remapper.apply(consumer)
            }
        } finally {
            remapper.finish()
        }
    }

    private val ZipEntry.fileName: String
        get() = name.substringAfterLast('/')

    private fun ZipFile.unpack(entry: ZipEntry, target: File): File {
        getInputStream(entry).use { input -> target.outputStream().use(input::copyTo) }
        return target
    }

    interface Parameters : TransformParameters {
        @get:InputFiles
        @get:PathSensitive(PathSensitivity.NONE)
        val mappings: ConfigurableFileCollection
    }
}
