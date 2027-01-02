package ru.astrainteractive.astralibs.skin.storage

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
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

    private val directoryEnsured = AtomicBoolean(false)

    override suspend fun find(uuid: UUID): CachedSkin? {
        val file = skinFile(uuid)
        if (!file.isFile) return null
        return parseFile(file)
    }

    override suspend fun save(uuid: UUID, entry: CachedSkin) {
        ensureDirectory()
        val target = skinFile(uuid).toPath()
        val tempFile = directory
            .resolve("$uuid.${System.nanoTime()}-${Thread.currentThread().threadId()}$TEMP_EXTENSION")
            .toPath()
        val payload = formatEntry(entry)
        try {
            writeTempFile(tempFile, payload)
            moveAtomically(tempFile, target)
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
        skinFiles
            .map { file -> FileTimestamp(file = file, lastModified = file.lastModified()) }
            .sortedBy(FileTimestamp::lastModified)
            .take(excessCount)
            .forEach { entry ->
                runCatching { Files.deleteIfExists(entry.file.toPath()) }
            }
    }

    private fun ensureDirectory() {
        if (directoryEnsured.get()) return
        if (directory.isDirectory || directory.mkdirs()) {
            directoryEnsured.set(true)
        }
    }

    private fun writeTempFile(tempFile: Path, payload: String) {
        try {
            Files.writeString(tempFile, payload, StandardCharsets.UTF_8)
        } catch (_: NoSuchFileException) {
            directoryEnsured.set(false)
            ensureDirectory()
            Files.writeString(tempFile, payload, StandardCharsets.UTF_8)
        }
    }

    private fun moveAtomically(source: Path, target: Path) {
        try {
            Files.move(
                source,
                target,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source,
                target,
                StandardCopyOption.REPLACE_EXISTING
            )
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
        val raw = runCatching { Files.readString(file.toPath(), StandardCharsets.UTF_8) }
            .getOrNull()
            ?: return null
        val contentEnd = stripSingleTrailingNewline(raw)
        val nl1 = indexOfNewline(raw, 0, contentEnd)
        if (nl1 < 0) return null
        if (sliceLine(raw, 0, nl1) != FORMAT_VERSION) return null

        val nl2 = indexOfNewline(raw, nl1 + 1, contentEnd)
        if (nl2 < 0) return null
        val updatedAtEpochMillis = sliceLine(raw, nl1 + 1, nl2).toLongOrNull() ?: return null

        val nl3 = indexOfNewline(raw, nl2 + 1, contentEnd)
        val valueEnd = if (nl3 < 0) contentEnd else nl3
        val value = sliceLine(raw, nl2 + 1, valueEnd).takeIf(String::isNotBlank) ?: return null

        if (nl3 < 0) {
            return CachedSkin(
                skin = PlayerSkin(value = value, signature = null),
                updatedAtEpochMillis = updatedAtEpochMillis
            )
        }
        if (indexOfNewline(raw, nl3 + 1, contentEnd) >= 0) return null
        val signature = sliceLine(raw, nl3 + 1, contentEnd).takeIf(String::isNotBlank)
        return CachedSkin(
            skin = PlayerSkin(value = value, signature = signature),
            updatedAtEpochMillis = updatedAtEpochMillis
        )
    }

    private fun stripSingleTrailingNewline(raw: String): Int {
        var end = raw.length
        if (end == 0 || raw[end - 1] != '\n') return end
        end -= 1
        if (end > 0 && raw[end - 1] == '\r') {
            end -= 1
        }
        return end
    }

    private fun indexOfNewline(raw: String, fromIndex: Int, endExclusive: Int): Int {
        if (fromIndex >= endExclusive) return -1
        val index = raw.indexOf('\n', fromIndex)
        return if (index in fromIndex until endExclusive) index else -1
    }

    private fun sliceLine(raw: String, start: Int, endExclusive: Int): String {
        val trimmedEnd = if (endExclusive > start && raw[endExclusive - 1] == '\r') {
            endExclusive - 1
        } else {
            endExclusive
        }
        return raw.substring(start, trimmedEnd)
    }

    private companion object {
        const val FORMAT_VERSION: String = "v1"
        const val SKIN_EXTENSION: String = ".skin"
        const val TEMP_EXTENSION: String = ".tmp"
    }
}
