package ru.astrainteractive.astralibs.skin.file

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinErrorLogger
import ru.astrainteractive.astralibs.skin.codec.SkinFileCodec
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
import kotlin.time.Instant

class FileSkinDiskStoreTest {
    @Test
    fun GIVEN_signed_and_unsigned_skins_WHEN_saved_THEN_find_round_trips_entries(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-roundtrip").toFile()
            try {
                val store = createStore(tempDir)
                val signedUuid = UUID.randomUUID()
                val unsignedUuid = UUID.randomUUID()
                val unknownUuid = UUID.randomUUID()
                val signedEntry = CachedSkin(
                    skin = PlayerSkin(value = "signed-value", signature = "signed-sig"),
                    updatedAt = Instant.fromEpochMilliseconds(10_000L)
                )
                val unsignedEntry = CachedSkin(
                    skin = PlayerSkin(value = "unsigned-value", signature = null),
                    updatedAt = Instant.fromEpochMilliseconds(20_000L)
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
                val store = createStore(tempDir)
                val crlf = "$CR$LF"
                val crlfSignedUuid = UUID.randomUUID()
                val crlfThreeLineUuid = UUID.randomUUID()
                val crlfFourLineUuid = UUID.randomUUID()
                val lfNoTrailingUuid = UUID.randomUUID()

                writeJoined(tempDir, "$crlfSignedUuid.skin", crlf, "v1", "10000", "signed-val", "signed-sig", "")
                writeJoined(tempDir, "$crlfThreeLineUuid.skin", crlf, "v1", "20000", "unsigned-3-line", "")
                writeJoined(tempDir, "$crlfFourLineUuid.skin", crlf, "v1", "30000", "unsigned-4-line", "", "")
                writeRawFile(
                    tempDir,
                    "$lfNoTrailingUuid.skin",
                    """
                        v1
                        40000
                        unsigned-no-nl
                    """.trimIndent()
                )

                assertEquals(cached("signed-val", "signed-sig", 10_000L), store.find(crlfSignedUuid))
                assertEquals(cached("unsigned-3-line", null, 20_000L), store.find(crlfThreeLineUuid))
                assertEquals(cached("unsigned-4-line", null, 30_000L), store.find(crlfFourLineUuid))
                assertEquals(cached("unsigned-no-nl", null, 40_000L), store.find(lfNoTrailingUuid))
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
                val store = createStore(tempDir)
                val validUuid = UUID.randomUUID()
                val validEntry = cached("valid-value", "valid-sig", 30_000L)
                store.save(validUuid, validEntry)

                val badVersionUuid = UUID.randomUUID()
                val badTimestampUuid = UUID.randomUUID()
                val blankValueUuid = UUID.randomUUID()
                val tooShortUuid = UUID.randomUUID()
                val tooLongUuid = UUID.randomUUID()
                val lf = LF.toString()

                writeJoined(tempDir, "${UUID.randomUUID()}.1234.tmp", lf, "v1", "1000", "tmp-value", "tmp-sig", "")
                writeJoined(tempDir, "not-a-uuid.skin", lf, "v1", "1000", "value", "sig", "")
                writeJoined(tempDir, "$badVersionUuid.skin", lf, "v99", "1000", "value", "sig", "")
                writeJoined(tempDir, "$badTimestampUuid.skin", lf, "v1", "not-a-long", "value", "sig", "")
                writeJoined(tempDir, "$blankValueUuid.skin", lf, "v1", "1000", "   ", "sig", "")
                writeJoined(tempDir, "$tooShortUuid.skin", lf, "v1", "1000", "")
                writeJoined(tempDir, "$tooLongUuid.skin", lf, "v1", "1000", "value", "sig", "extra", "")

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
                val store = createStore(tempDir)
                val oldestUuid = UUID.randomUUID()
                val secondOldestUuid = UUID.randomUUID()
                val secondNewestUuid = UUID.randomUUID()
                val newestUuid = UUID.randomUUID()

                val orderedUuids = listOf(oldestUuid, secondOldestUuid, secondNewestUuid, newestUuid)
                orderedUuids.forEachIndexed { index, uuid ->
                    store.save(uuid, cached("skin-$index", "sig-$index", (index + 1) * 1_000L))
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
                val store = createStore(tempDir)
                val uuid = UUID.randomUUID()
                val initialEntry = cached("initial-value", "initial-sig", 1_000L)
                val updatedEntry = cached("updated-value", null, 2_000L)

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
    fun GIVEN_deleted_directory_WHEN_saving_again_THEN_recreates_directory_and_succeeds(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("file-skin-store-recovery").toFile()
            try {
                val store = createStore(tempDir)
                val uuid1 = UUID.randomUUID()
                val uuid2 = UUID.randomUUID()
                val entry1 = cached("first-value", "first-sig", 1_000L)
                val entry2 = cached("second-value", "second-sig", 2_000L)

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

    private fun createStore(directory: File): FileSkinDiskStore {
        return FileSkinDiskStore(
            directory = directory,
            codec = SkinFileCodec(),
            errorLogger = FakeSkinErrorLogger()
        )
    }

    private fun cached(value: String, signature: String?, epochMillis: Long): CachedSkin {
        return CachedSkin(
            skin = PlayerSkin(value = value, signature = signature),
            updatedAt = Instant.fromEpochMilliseconds(epochMillis)
        )
    }

    private fun writeJoined(directory: File, fileName: String, separator: String, vararg lines: String) {
        writeRawFile(directory, fileName, lines.joinToString(separator))
    }

    private fun writeRawFile(directory: File, fileName: String, content: String) {
        Files.writeString(directory.resolve(fileName).toPath(), content, StandardCharsets.UTF_8)
    }

    private companion object {
        const val CR: Char = '\r'
        const val LF: Char = '\n'
    }
}
