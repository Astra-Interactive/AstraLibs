package ru.astrainteractive.astralibs.skin.sync

import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSync
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class LazyPluginSkinSyncTest {
    @Test
    fun GIVEN_plugin_disabled_WHEN_lifecycle_toggled_THEN_never_invokes_provider() {
        var providerInvoked = false
        val sync = LazyPluginSkinSync(
            pluginName = "SkinsRestorer",
            isPluginEnabled = { false },
            provider = {
                providerInvoked = true
                FakeSkinSync()
            }
        )
        val lifecycle = sync.bind(SkinUpdateConsumer { _, _ -> })

        lifecycle.onEnable()
        lifecycle.onDisable()

        assertFalse(providerInvoked)
    }

    @Test
    fun GIVEN_plugin_enabled_WHEN_lifecycle_enabled_and_disabled_THEN_binds_once_and_forwards_events() {
        var providerInvocations = 0
        val delegate = FakeSkinSync()
        val sync = LazyPluginSkinSync(
            pluginName = "SkinsRestorer",
            isPluginEnabled = { true },
            provider = {
                providerInvocations += 1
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

        assertEquals(1, providerInvocations)
        assertEquals(1, delegate.bindCount)
        assertEquals(2, delegate.enableCount)
        assertEquals(1, delegate.disableCount)
        assertEquals(mapOf(uuid to skin), received)
    }
}
