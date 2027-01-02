package ru.astrainteractive.astralibs.skin.file

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.astrainteractive.astralibs.skin.api.CachedSkinRepository
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

internal class FileCachedSkinRepository(
    private val directory: File,
    private val json: Json,
    private val ioDispatcher: CoroutineDispatcher
) : CachedSkinRepository {
    private fun resolveSkinFile(uuid: UUID): File = directory.resolve("$uuid$SKIN_EXTENSION_WITH_DOT")

    private fun moveTempToTarget(tempFile: Path, target: Path) {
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
    }

    override suspend fun load(uuid: UUID): CachedSkin? {
        return withContext(ioDispatcher) {
            val file = resolveSkinFile(uuid).toPath()
            if (!Files.isRegularFile(file)) return@withContext null
            runCatching {
                val raw = Files.readString(file, StandardCharsets.UTF_8)
                json.decodeFromString<CachedSkin>(raw)
            }
                .propagateCancellationException()
                .getOrNull()
        }
    }

    override suspend fun save(uuid: UUID, entry: CachedSkin) {
        withContext(ioDispatcher) {
            val dirPath = directory.toPath()
            val target = resolveSkinFile(uuid).toPath()
            val tempFile = directory.resolve("$uuid.${UUID.randomUUID()}$TEMP_EXTENSION_WITH_DOT").toPath()
            val payload = json.encodeToString(entry)
            try {
                runCatching {
                    Files.createDirectories(dirPath)
                    Files.writeString(tempFile, payload, StandardCharsets.UTF_8)
                    moveTempToTarget(tempFile, target)
                }
                    .propagateCancellationException()
                    .getOrNull()
            } finally {
                withContext(NonCancellable) {
                    runCatching { Files.deleteIfExists(tempFile) }
                        .propagateCancellationException()
                        .getOrNull()
                }
            }
        }
    }

    private companion object {
        const val SKIN_EXTENSION_WITH_DOT: String = ".json"
        const val TEMP_EXTENSION_WITH_DOT: String = ".tmp"
    }
}
