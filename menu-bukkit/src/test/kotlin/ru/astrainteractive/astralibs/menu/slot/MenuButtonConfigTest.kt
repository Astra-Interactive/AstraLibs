package ru.astrainteractive.astralibs.menu.slot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.`when`
import ru.astrainteractive.astralibs.menu.fake.FakeLogger
import ru.astrainteractive.astralibs.util.YamlStringFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("TestFunctionName")
class MenuButtonConfigTest {

    private val json = Json
    private val yaml = YamlStringFormat.withPropertyPolymorphism()

    private inline fun withMockedItemStacks(block: () -> Unit) {
        mockConstruction(ItemStack::class.java) { mockItem, context ->
            val material = context.arguments().firstOrNull() as? Material ?: Material.AIR
            `when`(mockItem.type).thenReturn(material)
        }.use { _ ->
            block()
        }
    }

    @Test
    fun GIVEN_vanilla_config_WHEN_json_round_tripped_THEN_preserves_fields_and_discriminator() {
        val config: MenuButtonConfig = MenuButtonConfig.Vanilla(material = "DIAMOND", customModelData = 42)

        val encoded = json.encodeToString(MenuButtonConfig.serializer(), config)
        val jsonObject = json.parseToJsonElement(encoded).jsonObject

        assertEquals("vanilla", jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("DIAMOND", jsonObject["material"]?.jsonPrimitive?.content)
        assertEquals(42, jsonObject["custom_model_data"]?.jsonPrimitive?.int)

        val decoded = json.decodeFromString(MenuButtonConfig.serializer(), encoded)
        assertEquals(config, decoded)
    }

    @Test
    fun GIVEN_vanilla_json_without_custom_model_data_WHEN_deserialized_THEN_defaults_to_zero() {
        val rawJson = """{"type":"vanilla","material":"EMERALD"}"""

        val decoded = json.decodeFromString(MenuButtonConfig.serializer(), rawJson)

        val vanilla = assertIs<MenuButtonConfig.Vanilla>(decoded)
        assertEquals("EMERALD", vanilla.material)
        assertEquals(0, vanilla.customModelData)
    }

    @Test
    fun GIVEN_custom_config_with_fallback_WHEN_json_round_tripped_THEN_preserves_fields() {
        val config: MenuButtonConfig = MenuButtonConfig.Custom(
            provider = "itemsadder",
            id = "namespace:magic_wand",
            fallback = MenuButtonConfig.Vanilla(material = "STICK", customModelData = 7)
        )

        val encoded = json.encodeToString(MenuButtonConfig.serializer(), config)
        val decoded = json.decodeFromString(MenuButtonConfig.serializer(), encoded)

        assertEquals(config, decoded)
    }

    @Test
    fun GIVEN_vanilla_and_custom_configs_WHEN_yaml_round_tripped_with_property_polymorphism_THEN_preserves_values() {
        val vanilla: MenuButtonConfig = MenuButtonConfig.Vanilla(material = "GOLD_INGOT", customModelData = 11)
        val custom: MenuButtonConfig = MenuButtonConfig.Custom(
            provider = "oraxen",
            id = "ruby_sword",
            fallback = MenuButtonConfig.Vanilla(material = "DIAMOND_SWORD")
        )

        val encodedVanilla = yaml.encodeToString(MenuButtonConfig.serializer(), vanilla)
        val encodedCustom = yaml.encodeToString(MenuButtonConfig.serializer(), custom)

        assertTrue(encodedVanilla.contains("type: vanilla") || encodedVanilla.contains("type: \"vanilla\""))
        assertTrue(encodedCustom.contains("type: custom") || encodedCustom.contains("type: \"custom\""))
        assertEquals(vanilla, yaml.decodeFromString(MenuButtonConfig.serializer(), encodedVanilla))
        assertEquals(custom, yaml.decodeFromString(MenuButtonConfig.serializer(), encodedCustom))
    }

    @Test
    fun GIVEN_unknown_vanilla_material_WHEN_to_item_stack_called_THEN_logs_warning_and_uses_fallback() {
        val logger = FakeLogger()

        withMockedItemStacks {
            val itemStack = MenuButtonConfig.Vanilla(material = "NOT_A_REAL_MATERIAL")
                .toItemStack(fallback = Material.BARRIER, logger = logger)

            assertEquals(Material.BARRIER, itemStack.type)
        }

        assertEquals(1, logger.warnings.size)
        assertTrue(logger.warnings.single().contains("NOT_A_REAL_MATERIAL"))
    }

    @Test
    fun GIVEN_matching_custom_provider_ignoring_case_WHEN_resolved_THEN_returns_provider_item() {
        val expectedItem = mock(ItemStack::class.java)
        val logger = FakeLogger()
        val provider = object : CustomItemProvider {
            override val providerId: String = "ItemsAdder"
            override fun findItem(id: String): ItemStack? = if (id == "custom:btn") expectedItem else null
        }
        val resolver = DefaultMenuButtonItemResolver(
            customProviders = listOf(provider),
            logger = logger
        )

        val resolved = resolver.resolve(MenuButtonConfig.Custom(provider = "itemsadder", id = "custom:btn"))

        assertSame(expectedItem, resolved)
        assertTrue(logger.warnings.isEmpty())
        assertTrue(logger.errors.isEmpty())
    }

    @Test
    fun GIVEN_throwing_custom_provider_WHEN_resolved_THEN_logs_error_and_falls_back() {
        val failure = IllegalStateException("provider broken")
        val logger = FakeLogger()
        val provider = object : CustomItemProvider {
            override val providerId: String = "itemsadder"
            override fun findItem(id: String): ItemStack? = throw failure
        }
        val resolver = DefaultMenuButtonItemResolver(
            customProviders = listOf(provider),
            fallbackMaterial = Material.BARRIER,
            logger = logger
        )

        withMockedItemStacks {
            val resolved = resolver.resolve(
                MenuButtonConfig.Custom(
                    provider = "itemsadder",
                    id = "broken:item",
                    fallback = MenuButtonConfig.Vanilla(material = "STONE")
                )
            )

            assertEquals(Material.STONE, resolved.type)
        }

        assertEquals(1, logger.errors.size)
        assertSame(failure, logger.errors.single())
        assertTrue(logger.warnings.isEmpty())
    }

    @Test
    fun GIVEN_missing_custom_provider_WHEN_resolved_THEN_logs_warning_and_falls_back() {
        val logger = FakeLogger()
        val resolver = DefaultMenuButtonItemResolver(
            customProviders = emptyList(),
            fallbackMaterial = Material.PAPER,
            logger = logger
        )

        withMockedItemStacks {
            val resolved = resolver.resolve(
                MenuButtonConfig.Custom(
                    provider = "nexo",
                    id = "missing:item",
                    fallback = MenuButtonConfig.Vanilla(material = "EMERALD")
                )
            )

            assertEquals(Material.EMERALD, resolved.type)
        }

        assertEquals(1, logger.warnings.size)
        assertTrue(logger.warnings.single().contains("nexo"))
        assertTrue(logger.warnings.single().contains("missing:item"))
        assertTrue(logger.errors.isEmpty())
    }

    @Test
    fun GIVEN_provider_returning_null_WHEN_resolved_THEN_logs_warning_and_uses_default_fallback_material() {
        val logger = FakeLogger()
        val provider = object : CustomItemProvider {
            override val providerId: String = "nexo"
            override fun findItem(id: String): ItemStack? = null
        }
        val resolver = DefaultMenuButtonItemResolver(
            customProviders = listOf(provider),
            fallbackMaterial = Material.PAPER,
            logger = logger
        )

        withMockedItemStacks {
            val resolved = resolver.resolve(
                MenuButtonConfig.Custom(
                    provider = "nexo",
                    id = "unknown:item",
                    fallback = null
                )
            )

            assertEquals(Material.PAPER, resolved.type)
        }

        assertEquals(1, logger.warnings.size)
        assertTrue(logger.warnings.single().contains("unknown:item"))
        assertTrue(logger.errors.isEmpty())
    }
}
