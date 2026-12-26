package ru.astrainteractive.astralibs.buildlogic

import org.gradle.api.file.FileTreeElement
import org.gradle.api.specs.Spec
import java.io.File

class ReplacedSourceSpec(private val directories: List<File>) : Spec<FileTreeElement> {
    override fun isSatisfiedBy(element: FileTreeElement): Boolean {
        if (element.isDirectory) return false
        val newest = directories.map { directory -> directory.resolve(element.path) }.lastOrNull(File::exists)
        return newest != null && newest != element.file
    }
}
