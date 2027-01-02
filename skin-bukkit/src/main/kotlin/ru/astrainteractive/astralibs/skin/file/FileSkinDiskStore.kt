package ru.astrainteractive.astralibs.skin.file

import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinErrorLogger
import ru.astrainteractive.astralibs.skin.codec.SkinFileCodec
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal class FileSkinDiskStore(
    private val directory: File,
    private val codec: SkinFileCodec,
    private val errorLogger: SkinErrorLogger
) : SkinDiskStore {
    private val directoryEnsured = AtomicBoolean(false)

    override suspend fun find(uuid: UUID): CachedSkin? {
        val file = resolveSkinFile(uuid)
        if (!file.isFile) return null
        val raw = runCatching { Files.readString(file.toPath(), StandardCharsets.UTF_8) }
            .propagateCancellationException()
            .onFailure { t ->
                if (t !is NoSuchFileException) errorLogger.log(t, "diskRead")
            }
            .getOrNull()
            ?: return null
        return codec.parse(raw)
            .onFailure { t -> errorLogger.log(t, "diskParse") }
            .getOrNull()
    }

    override suspend fun save(uuid: UUID, entry: CachedSkin) {
        ensureDirectory()
        val target = resolveSkinFile(uuid).toPath()
        val tempFile = directory
            .resolve("$uuid.${UUID.randomUUID()}$TEMP_EXTENSION")
            .toPath()
        val payload = codec.format(entry)
        try {
            try {
                Files.writeString(
                    tempFile,
                    payload,
                    StandardCharsets.UTF_8
                )
            } catch (_: NoSuchFileException) {
                directoryEnsured.set(false)
                ensureDirectory()
                Files.writeString(
                    tempFile,
                    payload,
                    StandardCharsets.UTF_8
                )
            }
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
                .propagateCancellationException()
                .onFailure { t -> errorLogger.log(t, "diskCleanup") }
        }
    }

    override suspend fun prune(maxEntries: Int) {
        if (maxEntries < 0 || !directory.isDirectory) return
        val skinFiles = directory.listFiles { file ->
            file.isFile && file.name.endsWith(SKIN_EXTENSION)
        } ?: return
        val excessCount = skinFiles.size - maxEntries
        if (excessCount <= 0) return
        skinFiles
            .map { file -> FileTimestamp(file = file, lastModified = file.lastModified()) }
            .sortedBy(FileTimestamp::lastModified)
            .take(excessCount)
            .forEach { entry ->
                runCatching { Files.deleteIfExists(entry.file.toPath()) }
                    .propagateCancellationException()
                    .onFailure { t -> errorLogger.log(t, "diskCleanup") }
            }
    }

    private fun ensureDirectory() {
        if (directoryEnsured.get()) return
        if (directory.isDirectory || directory.mkdirs()) {
            directoryEnsured.set(true)
        }
    }

    private fun resolveSkinFile(uuid: UUID): File = directory.resolve("$uuid$SKIN_EXTENSION")

    private data class FileTimestamp(
        val file: File,
        val lastModified: Long
    )

    private companion object {
        const val SKIN_EXTENSION: String = ".skin"
        const val TEMP_EXTENSION: String = ".tmp"
    }
}
