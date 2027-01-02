package ru.astrainteractive.astralibs.skin.decorator

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.fake.FakeOnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.fake.FakePluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AutoSkinSourceTest {
    @Test
    fun GIVEN_online_player_skin_WHEN_load_skin_called_THEN_skips_fallback_sources(): TestResult {
        return runTest {
            val owner = createOwner("OnlinePlayer")
            val onlineSkin = PlayerSkin(value = "online-value", signature = "online-sig")
            var skinsRestorerConstructed = false
            val srSkin = PlayerSkin(value = "sr", signature = null)
            val mojangSkin = PlayerSkin(value = "mojang", signature = null)
            val skinsRestorerSource = FakeSkinSource { Result.success(srSkin) }
            val mojangSource = FakeSkinSource { Result.success(mojangSkin) }
            val source = AutoSkinSource(
                onlineSkinReader = FakeOnlineSkinReader { onlineSkin },
                pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
                skinsRestorerSource = lazy {
                    skinsRestorerConstructed = true
                    skinsRestorerSource
                },
                minecraftMojangSource = mojangSource
            )

            val result = source.loadSkin(owner)

            assertEquals(Result.success(onlineSkin), result)
            assertFalse(skinsRestorerConstructed)
            assertTrue(skinsRestorerSource.recordedUuids.isEmpty())
            assertTrue(mojangSource.recordedUuids.isEmpty())
        }
    }

    @Test
    fun GIVEN_earlier_sources_fail_WHEN_load_skin_called_THEN_returns_first_found_fallback_skin(): TestResult {
        return runTest {
            val owner = createOwner("FallbackPlayer")
            val mojangSkin = PlayerSkin(value = "mojang-value", signature = "mojang-sig")
            val skinsRestorerSource = FakeSkinSource {
                Result.failure(IllegalStateException("SR unavailable"))
            }
            val mojangSource = FakeSkinSource { Result.success(mojangSkin) }
            val source = AutoSkinSource(
                onlineSkinReader = FakeOnlineSkinReader {
                    throw IllegalStateException("online reader error")
                },
                pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
                skinsRestorerSource = lazy { skinsRestorerSource },
                minecraftMojangSource = mojangSource
            )

            val result = source.loadSkin(owner)

            assertEquals(Result.success(mojangSkin), result)
            assertEquals(listOf(owner.uuid), skinsRestorerSource.recordedUuids)
            assertEquals(listOf(owner.uuid), mojangSource.recordedUuids)
        }
    }

    @Test
    fun GIVEN_skins_restorer_returns_skin_WHEN_load_skin_called_THEN_stops_before_mojang(): TestResult {
        return runTest {
            val owner = createOwner("SkinsRestorerPlayer")
            val srSkin = PlayerSkin(value = "sr-value", signature = "sr-sig")
            val mojangSkin = PlayerSkin(value = "mojang", signature = null)
            val skinsRestorerSource = FakeSkinSource { Result.success(srSkin) }
            val mojangSource = FakeSkinSource { Result.success(mojangSkin) }
            val source = AutoSkinSource(
                onlineSkinReader = FakeOnlineSkinReader { null },
                pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
                skinsRestorerSource = lazy { skinsRestorerSource },
                minecraftMojangSource = mojangSource
            )

            val result = source.loadSkin(owner)

            assertEquals(Result.success(srSkin), result)
            assertEquals(listOf(owner.uuid), skinsRestorerSource.recordedUuids)
            assertTrue(mojangSource.recordedUuids.isEmpty())
        }
    }

    @Test
    fun GIVEN_skins_restorer_disabled_WHEN_load_skin_called_THEN_skips_it_and_uses_mojang(): TestResult {
        return runTest {
            val owner = createOwner("MojangOnlyPlayer")
            val mojangSkin = PlayerSkin(value = "mojang-value", signature = null)
            var skinsRestorerConstructed = false
            val mojangSource = FakeSkinSource { Result.success(mojangSkin) }
            val source = AutoSkinSource(
                onlineSkinReader = FakeOnlineSkinReader { null },
                pluginStatusProvider = FakePluginStatusProvider(),
                skinsRestorerSource = lazy {
                    skinsRestorerConstructed = true
                    FakeSkinSource()
                },
                minecraftMojangSource = mojangSource
            )

            val result = source.loadSkin(owner)

            assertEquals(Result.success(mojangSkin), result)
            assertFalse(skinsRestorerConstructed)
            assertEquals(listOf(owner.uuid), mojangSource.recordedUuids)
        }
    }

    @Test
    fun GIVEN_earlier_source_failed_and_later_returns_null_WHEN_load_skin_called_THEN_returns_failure(): TestResult {
        return runTest {
            val owner = createOwner("FailurePlayer")
            val expectedError = IllegalStateException("SR failed")
            val skinsRestorerSource = FakeSkinSource { Result.failure(expectedError) }
            val mojangSource = FakeSkinSource { Result.success(null) }
            val source = AutoSkinSource(
                onlineSkinReader = FakeOnlineSkinReader { null },
                pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
                skinsRestorerSource = lazy { skinsRestorerSource },
                minecraftMojangSource = mojangSource
            )

            val result = source.loadSkin(owner)

            assertTrue(result.isFailure)
            assertSame(expectedError, result.exceptionOrNull())
        }
    }

    @Test
    fun GIVEN_all_sources_succeed_with_null_WHEN_load_skin_called_THEN_returns_success_null(): TestResult {
        return runTest {
            val owner = createOwner("UnknownPlayer")
            val source = AutoSkinSource(
                onlineSkinReader = FakeOnlineSkinReader { null },
                pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
                skinsRestorerSource = lazy { FakeSkinSource { Result.success(null) } },
                minecraftMojangSource = FakeSkinSource { Result.success(null) }
            )

            val result = source.loadSkin(owner)

            assertTrue(result.isSuccess)
            assertNull(result.getOrNull())
        }
    }

    private fun createOwner(name: String): SkinOwner {
        return SkinOwner(uuid = UUID.randomUUID(), name = name)
    }

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
