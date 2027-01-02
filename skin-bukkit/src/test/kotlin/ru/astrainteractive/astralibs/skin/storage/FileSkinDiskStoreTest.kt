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
    fun GIVEN_signed_and_unsigned_skins_WHEN_saved_THEN_find_round_trips_entries(): TestResult {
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
                val fileNames = tempDir.listFiles().orEmpty().map(File::getName).toSet()
                assertEquals(setOf("$signedUuid.skin", "$unsignedUuid.skin"), fileNames)
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_crlf_and_unsigned_skin_files_WHEN_find_called_THEN_parses_all_valid_variants(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-crlf").toFile()
            try {
                val store = FileSkinDiskStore(tempDir)
                val crlfSignedUuid = UUID.randomUUID()
                val crlfThreeLineUuid = UUID.randomUUID()
                val crlfFourLineBlankSigUuid = UUID.randomUUID()
                val lfThreeLineNoTrailingNewlineUuid = UUID.randomUUID()

                writeRawFile(tempDir, "$crlfSignedUuid.skin", "v1\r\n10000\r\nsigned-val\r\nsigned-sig\r\n")
                writeRawFile(tempDir, "$crlfThreeLineUuid.skin", "v1\r\n20000\r\nunsigned-3-line\r\n")
                writeRawFile(tempDir, "$crlfFourLineBlankSigUuid.skin", "v1\r\n30000\r\nunsigned-4-line\r\n\r\n")
                writeRawFile(tempDir, "$lfThreeLineNoTrailingNewlineUuid.skin", "v1\n40000\nunsigned-no-nl")

                assertEquals(
                    CachedSkin(PlayerSkin(value = "signed-val", signature = "signed-sig"), 10_000L),
                    store.find(crlfSignedUuid)
                )
                assertEquals(
                    CachedSkin(PlayerSkin(value = "unsigned-3-line", signature = null), 20_000L),
                    store.find(crlfThreeLineUuid)
                )
                assertEquals(
                    CachedSkin(PlayerSkin(value = "unsigned-4-line", signature = null), 30_000L),
                    store.find(crlfFourLineBlankSigUuid)
                )
                assertEquals(
                    CachedSkin(PlayerSkin(value = "unsigned-no-nl", signature = null), 40_000L),
                    store.find(lfThreeLineNoTrailingNewlineUuid)
                )
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_temp_and_corrupted_files_WHEN_find_called_THEN_ignores_invalid_files_without_throwing(): TestResult {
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

                assertEquals(validEntry, store.find(validUuid))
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

                val remainingNames = tempDir.listFiles().orEmpty().map(File::getName).toSet()
                assertEquals(setOf("$secondNewestUuid.skin", "$newestUuid.skin"), remainingNames)
                assertNull(store.find(oldestUuid))
                assertNull(store.find(secondOldestUuid))
                assertEquals("skin-2", store.find(secondNewestUuid)?.skin?.value)
                assertEquals("skin-3", store.find(newestUuid)?.skin?.value)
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
                val fileNames = tempDir.listFiles().orEmpty().map(File::getName)
                assertEquals(listOf("$uuid.skin"), fileNames)
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_directory_deleted_after_initial_save_WHEN_saving_again_THEN_recreates_directory_and_succeeds(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-recovery").toFile()
            try {
                val store = FileSkinDiskStore(tempDir)
                val uuid1 = UUID.randomUUID()
                val uuid2 = UUID.randomUUID()
                val entry1 = CachedSkin(
                    skin = PlayerSkin(value = "first-value", signature = "first-sig"),
                    updatedAtEpochMillis = 1_000L
                )
                val entry2 = CachedSkin(
                    skin = PlayerSkin(value = "second-value", signature = "second-sig"),
                    updatedAtEpochMillis = 2_000L
                )

                store.save(uuid1, entry1)
                assertTrue(tempDir.deleteRecursively())

                store.save(uuid2, entry2)

                assertEquals(entry2, store.find(uuid2))
                assertNull(store.find(uuid1))
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    private fun writeRawFile(directory: File, fileName: String, content: String) {
        Files.writeString(directory.resolve(fileName).toPath(), content, StandardCharsets.UTF_8)
    }
}
