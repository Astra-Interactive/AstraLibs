package ru.astrainteractive.astralibs.buildlogic

import net.fabricmc.tinyremapper.IMappingProvider
import net.fabricmc.tinyremapper.OutputConsumerPath
import net.fabricmc.tinyremapper.TinyRemapper
import java.io.File

internal class JarRenamer(private val names: IMappingProvider) {
    fun rename(input: File, output: File, classpath: List<File>) {
        val remapper = TinyRemapper.newRemapper()
            .withMappings(names)
            .build()
        try {
            OutputConsumerPath.Builder(output.toPath()).build().use { consumer ->
                remapper.readInputs(input.toPath())
                remapper.readClassPath(*classpath.map(File::toPath).toTypedArray())
                remapper.apply(consumer)
            }
        } finally {
            remapper.finish()
        }
    }
}
