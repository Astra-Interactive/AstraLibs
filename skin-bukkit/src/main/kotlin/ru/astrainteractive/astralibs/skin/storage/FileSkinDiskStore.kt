package ru.astrainteractive.astralibs.skin.storage

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin

public class FileSkinDiskStore(
    private val directory: File
) : SkinDiskStore {
    private data class FileTimestamp(
        val file: File,
        val lastModified: Long
    )

    override suspend fun loadAll(): Map<UUID, CachedSkin> {
        if (!directory.isDirectory) return emptyMap()
        val files = directory.listFiles() ?: return emptyMap()
        val loaded = LinkedHashMap<UUID, CachedSkin>(files.size)
        for (file in files) {
            if (!file.isFile || !file.name.endsWith(SKIN_EXTENSION)) continue
            val stem = file.name.removeSuffix(SKIN_EXTENSION)
            val uuid = runCatching { UUID.fromString(stem) }.getOrNull() ?: continue
            val cached = parseFile(file) ?: continue
            loaded[uuid] = cached
        }
        return loaded
    }

    override suspend fun find(uuid: UUID): CachedSkin? {
        val file = skinFile(uuid)
        if (!file.isFile) return null
        return parseFile(file)
    }

    override suspend fun save(uuid: UUID, entry: CachedSkin) {
        directory.mkdirs()
        val target = skinFile(uuid).toPath()
        val tempFile = directory
            .resolve("$uuid.${System.nanoTime()}-${Thread.currentThread().threadId()}$TEMP_EXTENSION")
            .toPath()
        try {
            Files.writeString(tempFile, formatEntry(entry), StandardCharsets.UTF_8)
            try {
                Files.move(
                    tempFile,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tempFile,
                    target,
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } finally {
            runCatching { Files.deleteIfExists(tempFile) }
        }
    }

    override suspend fun prune(maxEntries: Int) {
        if (maxEntries < 0 || !directory.isDirectory) return
        val skinFiles = directory.listFiles { file ->
            file.isFile && file.name.endsWith(SKIN_EXTENSION)
        } ?: return
        val excessCount = skinFiles.size - maxEntries
        if (excessCount <= 0) return
        val sortedByAge = skinFiles
            .map { file -> FileTimestamp(file = file, lastModified = file.lastModified()) }
            .sortedBy(FileTimestamp::lastModified)
        for (index in 0 until excessCount) {
            runCatching { Files.deleteIfExists(sortedByAge[index].file.toPath()) }
        }
    }

    private fun skinFile(uuid: UUID): File {
        return directory.resolve("$uuid$SKIN_EXTENSION")
    }

    private fun formatEntry(entry: CachedSkin): String {
        return buildString {
            append(FORMAT_VERSION)
            append('\n')
            append(entry.updatedAtEpochMillis)
            append('\n')
            append(entry.skin.value)
            append('\n')
            append(entry.skin.signature.orEmpty())
            append('\n')
        }
    }

    private fun parseFile(file: File): CachedSkin? {
        val lines = runCatching { Files.readAllLines(file.toPath(), StandardCharsets.UTF_8) }
            .getOrNull()
            ?: return null
        if (lines.size < MIN_LINE_COUNT || lines.size > MAX_LINE_COUNT) return null
        if (lines[0] != FORMAT_VERSION) return null
        val updatedAtEpochMillis = lines[1].toLongOrNull() ?: return null
        val value = lines[2].takeIf(String::isNotBlank) ?: return null
        val signature = lines.getOrNull(3)?.takeIf(String::isNotBlank)
        return CachedSkin(
            skin = PlayerSkin(value = value, signature = signature),
            updatedAtEpochMillis = updatedAtEpochMillis
        )
    }

    private companion object {
        const val FORMAT_VERSION: String = "v1"
        const val SKIN_EXTENSION: String = ".skin"
        const val TEMP_EXTENSION: String = ".tmp"
        const val MIN_LINE_COUNT: Int = 3
        const val MAX_LINE_COUNT: Int = 4
    }
}
