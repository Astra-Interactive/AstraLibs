package ru.astrainteractive.astralibs.skin.sync

import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import ru.astrainteractive.astralibs.skin.api.fake.FakePluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSync
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class LazyPluginSkinSyncTest {
    @Test
    fun GIVEN_plugin_disabled_WHEN_lifecycle_toggled_THEN_never_initializes_delegate() {
        var delegateInitialized = false
        val sync = LazyPluginSkinSync(
            pluginName = SKINS_RESTORER_PLUGIN,
            pluginStatusProvider = FakePluginStatusProvider(),
            delegate = lazy {
                delegateInitialized = true
                FakeSkinSync()
            }
        )
        val lifecycle = sync.bind(SkinUpdateConsumer { _, _ -> })

        lifecycle.onEnable()
        lifecycle.onDisable()

        assertFalse(delegateInitialized)
    }

    @Test
    fun GIVEN_plugin_enabled_WHEN_lifecycle_toggled_THEN_binds_once_and_forwards_updates() {
        var initializations = 0
        val delegate = FakeSkinSync()
        val sync = LazyPluginSkinSync(
            pluginName = SKINS_RESTORER_PLUGIN,
            pluginStatusProvider = FakePluginStatusProvider(setOf(SKINS_RESTORER_PLUGIN)),
            delegate = lazy {
                initializations += 1
                delegate
            }
        )
        val received = LinkedHashMap<UUID, PlayerSkin>()
        val lifecycle = sync.bind(
            SkinUpdateConsumer { uuid, skin ->
                received[uuid] = skin
            }
        )
        val uuid = UUID.randomUUID()
        val skin = PlayerSkin(value = "sync-value", signature = "sync-sig")

        lifecycle.onEnable()
        delegate.emitUpdate(uuid, skin)
        lifecycle.onEnable()
        lifecycle.onDisable()

        assertEquals(1, initializations)
        assertEquals(1, delegate.bindCount)
        assertEquals(2, delegate.enableCount)
        assertEquals(1, delegate.disableCount)
        assertEquals(mapOf(uuid to skin), received)
    }

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
