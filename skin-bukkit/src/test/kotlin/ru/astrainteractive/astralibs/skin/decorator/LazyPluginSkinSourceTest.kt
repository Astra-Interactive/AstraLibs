package ru.astrainteractive.astralibs.skin.decorator

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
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
    fun GIVEN_plugin_disabled_WHEN_load_skin_called_THEN_returns_null_without_invoking_provider(): TestResult {
        return runTest {
            val owner = SkinOwner(uuid = UUID.randomUUID(), name = "DisabledOwner")
            var providerInvoked = false
            val source = LazyPluginSkinSource(
                pluginName = "SkinsRestorer",
                isPluginEnabled = { false },
                provider = {
                    providerInvoked = true
                    FakeSkinSource()
                }
            )

            val firstResult = source.loadSkin(owner)
            val secondResult = source.loadSkin(owner)

            assertTrue(firstResult.isSuccess)
            assertNull(firstResult.getOrNull())
            assertTrue(secondResult.isSuccess)
            assertNull(secondResult.getOrNull())
            assertFalse(providerInvoked)
        }
    }

    @Test
    fun GIVEN_plugin_enabled_WHEN_load_skin_called_multiple_times_THEN_invokes_provider_once_and_reuses_delegate():
        TestResult {
        return runTest {
            val owner1 = SkinOwner(uuid = UUID.randomUUID(), name = "EnabledOwner1")
            val owner2 = SkinOwner(uuid = UUID.randomUUID(), name = "EnabledOwner2")
            val expectedSkin = PlayerSkin(value = "lazy-value", signature = "lazy-sig")
            var providerInvocations = 0
            val delegate = FakeSkinSource { Result.success(expectedSkin) }
            val source = LazyPluginSkinSource(
                pluginName = "SkinsRestorer",
                isPluginEnabled = { true },
                provider = {
                    providerInvocations += 1
                    delegate
                }
            )

            val firstResult = source.loadSkin(owner1)
            val secondResult = source.loadSkin(owner2)

            assertEquals(Result.success(expectedSkin), firstResult)
            assertEquals(Result.success(expectedSkin), secondResult)
            assertEquals(1, providerInvocations)
            assertEquals(listOf(owner1.uuid, owner2.uuid), delegate.recordedUuids)
        }
    }
}
