package ru.astrainteractive.astralibs.buildlogic

import org.gradle.api.file.FileCollection
import org.gradle.api.file.SourceDirectorySet
import java.io.File

class MinecraftExtension(
    val version: MinecraftVersion,
    val server: FileCollection,
    val mappings: FileCollection,
    val corePath: String,
    val artifactId: String,
    private val sourceDirectories: List<File>,
    private val replacedSources: ReplacedSourceSpec
) {
    fun addSources(sources: SourceDirectorySet) {
        sources.srcDirs(sourceDirectories)
        sources.exclude(replacedSources)
    }
}
