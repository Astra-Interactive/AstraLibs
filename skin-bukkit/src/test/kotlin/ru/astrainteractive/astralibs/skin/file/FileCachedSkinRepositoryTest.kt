package ru.astrainteractive.astralibs.skin.file

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class FileCachedSkinRepositoryTest {
    private suspend fun withTempDirectory(block: suspend (File) -> Unit) {
        val directory = Files.createTempDirectory("skin-repo-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun GIVEN_signed_skin_WHEN_saved_and_loaded_THEN_matches_original(): TestResult {
        return runTest {
            withTempDirectory { directory ->
                val repository = FileCachedSkinRepository(
                    directory = directory,
                    json = JSON,
                    ioDispatcher = StandardTestDispatcher(testScheduler)
                )
                val entry = CachedSkin(
                    skin = PlayerSkin.Signed(value = "base64-value", signature = "sig-value"),
                    updatedAt = Instant.fromEpochMilliseconds(1_700_000_000_123L)
                )

                repository.save(UUID_A, entry)

                assertEquals(entry, repository.load(UUID_A))
            }
        }
    }

    @Test
    fun GIVEN_unsigned_skin_WHEN_saved_and_loaded_THEN_matches_original(): TestResult {
        return runTest {
            withTempDirectory { directory ->
                val repository = FileCachedSkinRepository(
                    directory = directory,
                    json = JSON,
                    ioDispatcher = StandardTestDispatcher(testScheduler)
                )
                val entry = CachedSkin(
                    skin = PlayerSkin.Unsigned(value = "base64-value"),
                    updatedAt = Instant.fromEpochMilliseconds(1_700_000_000_456L)
                )

                repository.save(UUID_A, entry)

                assertEquals(entry, repository.load(UUID_A))
            }
        }
    }

    @Test
    fun GIVEN_corrupted_json_file_WHEN_loaded_THEN_returns_null(): TestResult {
        return runTest {
            withTempDirectory { directory ->
                directory.resolve("$UUID_A.json").writeText("{not-valid-json")
                val repository = FileCachedSkinRepository(
                    directory = directory,
                    json = JSON,
                    ioDispatcher = StandardTestDispatcher(testScheduler)
                )

                assertNull(repository.load(UUID_A))
            }
        }
    }

    private companion object {
        val JSON: Json = Json { ignoreUnknownKeys = true }
        val UUID_A: UUID = UUID.fromString("11111111-1111-4111-8111-111111111111")
    }
}
