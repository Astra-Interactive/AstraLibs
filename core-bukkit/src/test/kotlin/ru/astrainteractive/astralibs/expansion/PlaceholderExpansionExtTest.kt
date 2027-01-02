package ru.astrainteractive.astralibs.expansion

import ru.astrainteractive.astralibs.server.plugin.PluginStatusProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceholderExpansionExtTest {
    private class RecordingExpansionFacade(
        private var registered: Boolean = false,
        private val isPapiAvailable: () -> Boolean = { true }
    ) : PlaceholderExpansionFacade {
        val calls = mutableListOf<String>()

        override fun isRegistered(): Boolean {
            if (!isPapiAvailable()) {
                throw NullPointerException("PlaceholderAPIPlugin.getInstance() is null")
            }
            return registered
        }

        override fun register(): Boolean {
            calls += "register"
            registered = true
            return true
        }

        override fun unregister(): Boolean {
            if (!isPapiAvailable()) {
                throw NullPointerException("PlaceholderAPIPlugin.getInstance() is null")
            }
            calls += "unregister"
            registered = false
            return true
        }
    }

    @Test
    fun GIVEN_papi_disabled_WHEN_onEnable_called_THEN_does_not_register() {
        val queriedPlugins = mutableListOf<String>()
        val facade = RecordingExpansionFacade(isPapiAvailable = { false })
        val lifecycle = facade.asLifecycle(
            pluginStatusProvider = PluginStatusProvider { name ->
                queriedPlugins += name
                false
            }
        )

        lifecycle.onEnable()

        assertEquals(emptyList(), facade.calls)
        assertEquals(listOf("PlaceholderAPI"), queriedPlugins)
    }

    @Test
    fun GIVEN_papi_enabled_WHEN_onEnable_called_THEN_registers() {
        val queriedPlugins = mutableListOf<String>()
        val facade = RecordingExpansionFacade()
        val lifecycle = facade.asLifecycle(
            pluginStatusProvider = PluginStatusProvider { name ->
                queriedPlugins += name
                true
            }
        )

        lifecycle.onEnable()

        assertEquals(listOf("register"), facade.calls)
        assertEquals(listOf("PlaceholderAPI"), queriedPlugins)
        assertTrue(facade.isRegistered())
    }

    @Test
    fun GIVEN_custom_plugin_name_WHEN_onEnable_called_THEN_queries_custom_plugin_name() {
        val queriedPlugins = mutableListOf<String>()
        val facade = RecordingExpansionFacade()
        val lifecycle = facade.asLifecycle(
            pluginStatusProvider = PluginStatusProvider { name ->
                queriedPlugins += name
                name == "CustomPAPI"
            },
            pluginName = "CustomPAPI"
        )

        lifecycle.onEnable()

        assertEquals(listOf("register"), facade.calls)
        assertEquals(listOf("CustomPAPI"), queriedPlugins)
    }

    @Test
    fun GIVEN_registered_and_papi_enabled_WHEN_onReload_called_THEN_unregisters_then_registers() {
        val facade = RecordingExpansionFacade(registered = true)
        val lifecycle = facade.asLifecycle(pluginStatusProvider = PluginStatusProvider { true })

        lifecycle.onReload()

        assertEquals(listOf("unregister", "register"), facade.calls)
        assertTrue(facade.isRegistered())
    }

    @Test
    fun GIVEN_papi_disabled_and_isRegistered_throws_npe_WHEN_onReload_called_THEN_skips_without_throwing() {
        var papiEnabled = true
        val facade = RecordingExpansionFacade(isPapiAvailable = { papiEnabled })
        val lifecycle = facade.asLifecycle(pluginStatusProvider = PluginStatusProvider { papiEnabled })

        lifecycle.onEnable()
        papiEnabled = false
        lifecycle.onReload()

        assertEquals(listOf("register"), facade.calls)
    }

    @Test
    fun GIVEN_papi_disabled_and_isRegistered_throws_npe_WHEN_onDisable_called_THEN_skips_without_throwing() {
        var papiEnabled = true
        val facade = RecordingExpansionFacade(isPapiAvailable = { papiEnabled })
        val lifecycle = facade.asLifecycle(pluginStatusProvider = PluginStatusProvider { papiEnabled })

        lifecycle.onEnable()
        papiEnabled = false
        lifecycle.onDisable()

        assertEquals(listOf("register"), facade.calls)
    }

    @Test
    fun GIVEN_not_registered_WHEN_onDisable_called_THEN_does_not_unregister() {
        val facade = RecordingExpansionFacade(registered = false)
        val lifecycle = facade.asLifecycle(pluginStatusProvider = PluginStatusProvider { true })

        lifecycle.onDisable()

        assertEquals(emptyList(), facade.calls)
    }

    @Test
    fun GIVEN_registered_WHEN_onDisable_called_THEN_unregisters() {
        val facade = RecordingExpansionFacade(registered = true)
        val lifecycle = facade.asLifecycle(pluginStatusProvider = PluginStatusProvider { true })

        lifecycle.onDisable()

        assertEquals(listOf("unregister"), facade.calls)
        assertFalse(facade.isRegistered())
    }
}
