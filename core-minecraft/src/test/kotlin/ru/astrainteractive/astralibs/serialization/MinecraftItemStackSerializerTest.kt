package ru.astrainteractive.astralibs.serialization

import com.charleskorn.kaml.Yaml
import kotlinx.serialization.SerializationException
import ru.astrainteractive.astralibs.serialization.model.ServerUnavailableError
import ru.astrainteractive.astralibs.server.util.MinecraftUtil
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MinecraftItemStackSerializerTest {
    @Test
    fun GIVEN_no_running_server_WHEN_decodeFromString_called_THEN_returns_server_unavailable_error() {
        MinecraftUtil.setServer(null)

        val result = MinecraftItemStackSerializer.decodeFromString("{id:\"minecraft:stone\",count:1}")

        assertTrue(result.isFailure)
        assertIs<ServerUnavailableError>(result.exceptionOrNull())
    }

    @Test
    fun GIVEN_no_running_server_WHEN_deserialize_called_THEN_throws_serialization_exception() {
        MinecraftUtil.setServer(null)

        val t = assertFailsWith<SerializationException> {
            Yaml.default.decodeFromString(MinecraftItemStackSerializer, "\"{id:stone}\"")
        }

        assertIs<ServerUnavailableError>(t.cause)
    }
}
