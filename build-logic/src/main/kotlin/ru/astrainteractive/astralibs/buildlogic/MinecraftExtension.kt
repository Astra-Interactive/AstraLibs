package ru.astrainteractive.astralibs.buildlogic

import org.gradle.api.file.FileCollection
import java.io.File

class MinecraftExtension(
    val version: MinecraftVersion,
    val server: FileCollection,
    val sourceDirectories: List<File>,
    val corePath: String,
    val artifactId: String
)
