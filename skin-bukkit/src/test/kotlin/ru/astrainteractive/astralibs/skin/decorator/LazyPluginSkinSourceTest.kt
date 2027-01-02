package ru.astrainteractive.astralibs.skin.decorator

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.fake.FakePluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LazyPluginSkinSourceTest {
    @Test
    fun GIVEN_plugin_disabled_WHEN_load_skin_called_THEN_returns_null_without_invoking_delegate(): TestResult {
        return runTest {
            val owner = SkinOwner(uuid = UUID.randomUUID(), name = "DisabledOwner")
            var delegateInitialized = false
            val source = LazyPluginSkinSource(
                pluginName = SKINS_RESTORER_PLUGIN,
                pluginStatusProvider = FakePluginStatusProvider(),
                delegate = lazy {
                    delegateInitialized = true
                    FakeSkinSource()
                }
            )

            val firstResult = source.loadSkin(owner)
            val secondResult = source.loadSkin(owner)

            assertTrue(firstResult.isSuccess)
            assertNull(firstResult.getOrNull())
            assertTrue(secondResult.isSuccess)
            assertNull(secondResult.getOrNull())
            assertFalse(delegateInitialized)
        }
    }

    @Test
    fun GIVEN_plugin_enabled_WHEN_loaded_twice_THEN_initializes_delegate_once_and_reuses_it(): TestResult {
        return runTest {
            val owner1 = SkinOwner(uuid = UUID.randomUUID(), name = "EnabledOwner1")
            val owner2 = SkinOwner(uuid = UUID.randomUUID(), name = "EnabledOwner2")
            val expectedSkin = PlayerSkin(value = "lazy-value", signature = "lazy-sig")
            var initializations = 0
            val delegate = FakeSkinSource { Result.success(expectedSkin) }
            val source = LazyPluginSkinSource(
                pluginName = SKINS_RESTORER_PLUGIN,
                pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
                delegate = lazy {
                    initializations += 1
                    delegate
                }
            )

            val firstResult = source.loadSkin(owner1)
            val secondResult = source.loadSkin(owner2)

            assertEquals(Result.success(expectedSkin), firstResult)
            assertEquals(Result.success(expectedSkin), secondResult)
            assertEquals(1, initializations)
            assertEquals(listOf(owner1.uuid, owner2.uuid), delegate.recordedUuids)
        }
    }

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
