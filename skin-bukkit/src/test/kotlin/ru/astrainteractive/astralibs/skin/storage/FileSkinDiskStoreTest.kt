package ru.astrainteractive.astralibs.skin.storage

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileSkinDiskStoreTest {
    @Test
    fun GIVEN_signed_and_unsigned_skins_WHEN_saved_THEN_find_and_load_all_round_trip(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-roundtrip").toFile()
            try {
                val store = FileSkinDiskStore(tempDir)
                val signedUuid = UUID.randomUUID()
                val unsignedUuid = UUID.randomUUID()
                val unknownUuid = UUID.randomUUID()
                val signedEntry = CachedSkin(
                    skin = PlayerSkin(value = "signed-value", signature = "signed-sig"),
                    updatedAtEpochMillis = 10_000L
                )
                val unsignedEntry = CachedSkin(
                    skin = PlayerSkin(value = "unsigned-value", signature = null),
                    updatedAtEpochMillis = 20_000L
                )

                store.save(signedUuid, signedEntry)
                store.save(unsignedUuid, unsignedEntry)

                assertEquals(signedEntry, store.find(signedUuid))
                assertEquals(unsignedEntry, store.find(unsignedUuid))
                assertNull(store.find(unknownUuid))
                assertEquals(
                    mapOf(signedUuid to signedEntry, unsignedUuid to unsignedEntry),
                    store.loadAll()
                )
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_temp_and_corrupted_files_WHEN_loaded_THEN_ignores_invalid_files_without_throwing(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-corrupt").toFile()
            try {
                val store = FileSkinDiskStore(tempDir)
                val validUuid = UUID.randomUUID()
                val validEntry = CachedSkin(
                    skin = PlayerSkin(value = "valid-value", signature = "valid-sig"),
                    updatedAtEpochMillis = 30_000L
                )
                store.save(validUuid, validEntry)

                val badVersionUuid = UUID.randomUUID()
                val badTimestampUuid = UUID.randomUUID()
                val blankValueUuid = UUID.randomUUID()
                val tooShortUuid = UUID.randomUUID()
                val tooLongUuid = UUID.randomUUID()

                writeRawFile(tempDir, "${UUID.randomUUID()}.1234.tmp", "v1\n1000\ntmp-value\ntmp-sig\n")
                writeRawFile(tempDir, "not-a-uuid.skin", "v1\n1000\nvalue\nsig\n")
                writeRawFile(tempDir, "$badVersionUuid.skin", "v99\n1000\nvalue\nsig\n")
                writeRawFile(tempDir, "$badTimestampUuid.skin", "v1\nnot-a-long\nvalue\nsig\n")
                writeRawFile(tempDir, "$blankValueUuid.skin", "v1\n1000\n   \nsig\n")
                writeRawFile(tempDir, "$tooShortUuid.skin", "v1\n1000\n")
                writeRawFile(tempDir, "$tooLongUuid.skin", "v1\n1000\nvalue\nsig\nextra\n")

                assertEquals(mapOf(validUuid to validEntry), store.loadAll())
                assertNull(store.find(badVersionUuid))
                assertNull(store.find(badTimestampUuid))
                assertNull(store.find(blankValueUuid))
                assertNull(store.find(tooShortUuid))
                assertNull(store.find(tooLongUuid))
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_more_files_than_max_entries_WHEN_prune_called_THEN_keeps_newest_and_deletes_older(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-prune").toFile()
            try {
                val store = FileSkinDiskStore(tempDir)
                val oldestUuid = UUID.randomUUID()
                val secondOldestUuid = UUID.randomUUID()
                val secondNewestUuid = UUID.randomUUID()
                val newestUuid = UUID.randomUUID()

                val orderedUuids = listOf(oldestUuid, secondOldestUuid, secondNewestUuid, newestUuid)
                orderedUuids.forEachIndexed { index, uuid ->
                    val entry = CachedSkin(
                        skin = PlayerSkin(value = "skin-$index", signature = "sig-$index"),
                        updatedAtEpochMillis = (index + 1) * 1_000L
                    )
                    store.save(uuid, entry)
                    Files.setLastModifiedTime(
                        tempDir.resolve("$uuid.skin").toPath(),
                        FileTime.fromMillis((index + 1) * 10_000L)
                    )
                }

                store.prune(maxEntries = 2)

                val remaining = store.loadAll()
                assertEquals(setOf(secondNewestUuid, newestUuid), remaining.keys)
                assertNull(store.find(oldestUuid))
                assertNull(store.find(secondOldestUuid))
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_existing_skin_file_WHEN_saved_again_THEN_atomically_overwrites_with_latest(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-overwrite").toFile()
            try {
                val store = FileSkinDiskStore(tempDir)
                val uuid = UUID.randomUUID()
                val initialEntry = CachedSkin(
                    skin = PlayerSkin(value = "initial-value", signature = "initial-sig"),
                    updatedAtEpochMillis = 1_000L
                )
                val updatedEntry = CachedSkin(
                    skin = PlayerSkin(value = "updated-value", signature = null),
                    updatedAtEpochMillis = 2_000L
                )

                store.save(uuid, initialEntry)
                store.save(uuid, updatedEntry)

                assertEquals(updatedEntry, store.find(uuid))
                assertEquals(mapOf(uuid to updatedEntry), store.loadAll())
                val leftoverTempFiles = tempDir.listFiles().orEmpty().filter { file ->
                    file.name.endsWith(".tmp")
                }
                assertTrue(leftoverTempFiles.isEmpty())
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    private fun writeRawFile(directory: File, fileName: String, content: String) {
        Files.writeString(directory.resolve(fileName).toPath(), content, StandardCharsets.UTF_8)
    }
}
