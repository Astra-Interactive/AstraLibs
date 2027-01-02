@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.astrainteractive.klibs.kstorage.api.value.ValueFactory
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SuspendKrateOfTest {
    @Serializable
    sealed interface Reward {
        @Serializable
        @SerialName("coins")
        data class Coins(
            @SerialName("amount")
            val amount: Int
        ) : Reward

        @Serializable
        @SerialName("item")
        data class Item(
            @SerialName("material")
            val material: String,
            @SerialName("count")
            val count: Int = 1
        ) : Reward
    }

    private val format = YamlStringFormat()

    private fun newTempDir(): File = Files.createTempDirectory("astralibs-suspend-krate-test").toFile()

    @Test
    fun GIVEN_missing_file_WHEN_get_value_THEN_creates_file_from_factory_and_returns_success() = runTest {
        val file = File(newTempDir(), "config.yml")
        val default = PersistedConfig(name = "default", count = 4)
        val krate = format.suspendKrateOf(
            file = file,
            factory = ValueFactory { default },
            ioDispatcher = Dispatchers.IO
        )

        val result = krate.getValue()

        assertTrue(result.isSuccess)
        assertEquals(default, result.getOrThrow())
        assertTrue(file.exists())
        assertEquals(default, format.parse<PersistedConfig>(file).getOrThrow())
    }

    @Test
    fun GIVEN_invalid_yaml_WHEN_get_value_THEN_returns_failure_and_leaves_file_untouched() = runTest {
        val file = File(newTempDir(), "broken.yml")
        val raw = "- not\n- an\n- object"
        file.writeText(raw)
        val krate = format.suspendKrateOf(
            file = file,
            factory = ValueFactory { PersistedConfig(name = "default", count = 0) },
            ioDispatcher = Dispatchers.IO
        )

        val result = krate.getValue()

        assertTrue(result.isFailure)
        assertEquals(raw, file.readText())
    }

    @Test
    fun GIVEN_existing_file_WHEN_save_success_null_THEN_deletes_file() = runTest {
        val file = File(newTempDir(), "nullable.yml")
        val krate = format.suspendKrateOf<PersistedConfig?>(
            file = file,
            factory = ValueFactory { PersistedConfig(name = "default", count = 0) },
            ioDispatcher = Dispatchers.IO
        )
        krate.save(Result.success(PersistedConfig(name = "saved", count = 1)))
        assertTrue(file.exists())

        krate.save(Result.success(null))

        assertFalse(file.exists())
    }

    @Test
    fun GIVEN_polymorphic_sealed_interface_WHEN_saved_and_loaded_with_property_polymorphism_THEN_round_trips() =
        runTest {
            val file = File(newTempDir(), "reward.yml")
            val propertyFormat = YamlStringFormat.withPropertyPolymorphism()
            val expected: Reward = Reward.Item(material = "DIAMOND", count = 3)
            val krate = propertyFormat.suspendKrateOf<Reward>(
                file = file,
                factory = ValueFactory { Reward.Coins(amount = 10) },
                ioDispatcher = Dispatchers.IO
            )

            krate.save(Result.success(expected))
            val loaded = krate.getValue().getOrThrow()

            assertEquals(expected, loaded)
            assertTrue(file.readText().contains("type:"))
        }

    @Test
    fun GIVEN_concurrent_saves_and_reads_WHEN_using_suspend_krate_THEN_operations_serialize_without_corruption() =
        runTest {
            val file = File(newTempDir(), "concurrent.yml")
            val krate = format.suspendKrateOf(
                file = file,
                factory = ValueFactory { PersistedConfig(name = "initial", count = 0) },
                ioDispatcher = Dispatchers.IO
            )

            val jobs = List(12) { index ->
                launch(Dispatchers.IO) {
                    krate.save(Result.success(PersistedConfig(name = "worker-$index", count = index)))
                    val loaded = krate.getValue()
                    assertTrue(loaded.isSuccess)
                }
            }
            jobs.joinAll()

            val persisted = format.parse<PersistedConfig>(file).getOrThrow()
            assertTrue(persisted.name.startsWith("worker-"))
            assertTrue(persisted.count in 0 until 12)
        }
}
