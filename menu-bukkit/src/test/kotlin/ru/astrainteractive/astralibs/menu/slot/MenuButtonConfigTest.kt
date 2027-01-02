package ru.astrainteractive.astralibs.menu.slot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("TestFunctionName")
class MenuButtonConfigTest {

    private val json = Json

    @Test
    fun GIVEN_config_with_custom_model_data_WHEN_serialized_and_deserialized_THEN_preserves_fields_and_snake_case_key() {
        val config = MenuButtonConfig(material = "DIAMOND", customModelData = 42)

        val encoded = json.encodeToString(MenuButtonConfig.serializer(), config)
        val jsonObject = json.parseToJsonElement(encoded).jsonObject

        assertEquals("DIAMOND", jsonObject["material"]?.jsonPrimitive?.content)
        assertEquals(42, jsonObject["custom_model_data"]?.jsonPrimitive?.int)

        val decoded = json.decodeFromString(MenuButtonConfig.serializer(), encoded)
        assertEquals(config, decoded)
    }

    @Test
    fun GIVEN_json_without_custom_model_data_WHEN_deserialized_THEN_defaults_to_zero() {
        val rawJson = """{"material":"EMERALD"}"""

        val decoded = json.decodeFromString(MenuButtonConfig.serializer(), rawJson)

        assertEquals("EMERALD", decoded.material)
        assertEquals(0, decoded.customModelData)
    }
}
