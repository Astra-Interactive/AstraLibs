package ru.astrainteractive.astralibs.command.api.reload

import com.charleskorn.kaml.Yaml
import com.mojang.brigadier.CommandDispatcher
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import net.kyori.adventure.text.format.NamedTextColor
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommand
import ru.astrainteractive.astralibs.command.api.exception.NoPermissionException
import ru.astrainteractive.astralibs.command.fake.FakeMultiplatformCommands
import ru.astrainteractive.astralibs.command.fake.RecordingConsoleKCommandSender
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.component.toPlainText
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText
import ru.astrainteractive.astralibs.server.permission.Permission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("TestFunctionName")
class ReloadCommandExtTest {

    private class TestPermission(override val value: String) : Permission

    private data class TestReloadMessages(
        override val started: LocalizableComponent,
        override val completed: LocalizableComponent
    ) : ReloadMessages

    @Test
    fun GIVEN_sender_without_permission_WHEN_reloadCommand_executed_THEN_reports_no_permission_and_skips_reload() {
        val sender = RecordingConsoleKCommandSender(permissions = emptySet())
        val multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender })
        var reloadCalled = false
        val capturedErrors = mutableListOf<Throwable>()
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            multiplatformCommand.reloadCommand(
                alias = "reload",
                permission = TestPermission("plugin.reload"),
                lifecycle = Lifecycle.Lambda(onReload = { reloadCalled = true }),
                messagesProvider = {
                    TestReloadMessages(
                        started = LocalizedText.shared("started"),
                        completed = LocalizedText.shared("completed")
                    )
                },
                onFailure = { _, t -> capturedErrors.add(t) }
            )
        )

        dispatcher.execute("reload", Any())

        assertEquals(false, reloadCalled)
        assertTrue(sender.messages.isEmpty())
        assertEquals(1, capturedErrors.size)
        assertIs<NoPermissionException>(capturedErrors.single())
    }

    @Test
    fun GIVEN_sender_with_permission_WHEN_onReload_updates_messages_THEN_completed_uses_new_translation() {
        val sender = RecordingConsoleKCommandSender(permissions = setOf("plugin.reload"))
        val multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender })
        val events = mutableListOf<String>()
        var currentMessages = TestReloadMessages(
            started = LocalizedText.shared("old started"),
            completed = LocalizedText.shared("old completed")
        )
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            multiplatformCommand.reloadCommand(
                alias = "reload",
                permission = TestPermission("plugin.reload"),
                lifecycle = Lifecycle.Lambda(
                    onReload = {
                        events.add("reload:${sender.plainMessages.lastOrNull()}")
                        currentMessages = TestReloadMessages(
                            started = LocalizedText.shared("new started"),
                            completed = LocalizedText.shared("new completed")
                        )
                    }
                ),
                messagesProvider = { currentMessages }
            )
        )

        dispatcher.execute("reload", Any())

        assertEquals(listOf("reload:old started"), events)
        assertEquals(listOf("old started", "new completed"), sender.plainMessages)
    }

    @Test
    fun GIVEN_parent_node_WHEN_appendReloadSubcommand_called_THEN_attaches_reload_child_and_executes() {
        val sender = RecordingConsoleKCommandSender(permissions = setOf("plugin.reload"))
        val multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender })
        var reloadCount = 0
        val messages = TestReloadMessages(
            started = LocalizedText.shared("reloading"),
            completed = LocalizedText.shared("reloaded")
        )
        val rootBuilder = multiplatformCommand.command("plugin") {
            multiplatformCommand.appendReloadSubcommand(
                parent = this,
                permission = TestPermission("plugin.reload"),
                lifecycle = Lifecycle.Lambda(onReload = { reloadCount++ }),
                messagesProvider = { messages }
            )
        }
        val dispatcher = CommandDispatcher<Any>()
        val registeredNode = dispatcher.register(rootBuilder)

        assertNotNull(registeredNode.getChild("reload"))

        dispatcher.execute("plugin reload", Any())

        assertEquals(1, reloadCount)
        assertEquals(listOf("reloading", "reloaded"), sender.plainMessages)
    }

    @Test
    fun GIVEN_withFailureHandler_WHEN_runs_throws_without_explicit_onFailure_THEN_forwards_to_default_handler() {
        val sender = RecordingConsoleKCommandSender()
        val capturedErrors = mutableListOf<Throwable>()
        val base = MultiplatformCommand(FakeMultiplatformCommands { sender })
        val withHandler = base.withFailureHandler { _, t -> capturedErrors.add(t) }
        val failure = IllegalStateException("handler boom")
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            with(withHandler) {
                command("fail") {
                    runs { throw failure }
                }
            }
        )

        dispatcher.execute("fail", Any())

        assertEquals(1, capturedErrors.size)
        assertSame(failure, capturedErrors.single())
    }

    @Test
    fun GIVEN_reload_messages_with_legacy_prefix_WHEN_reloadCommand_executed_THEN_prepends_prefix_and_inherits_color() {
        val sender = RecordingConsoleKCommandSender(
            locale = MinecraftLocales.EN_US,
            permissions = setOf("plugin.reload")
        )
        val multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender })
        val messages = DefaultReloadMessages(
            prefix = LocalizedText.shared("&a[Plugin] "),
            started = LocalizedText.shared("Starting..."),
            completed = LocalizedText.shared("Done!")
        )
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            multiplatformCommand.reloadCommand(
                alias = "reload",
                permission = TestPermission("plugin.reload"),
                lifecycle = Lifecycle.Lambda(),
                messagesProvider = { messages }
            )
        )

        dispatcher.execute("reload", Any())

        assertEquals(listOf("[Plugin] Starting...", "[Plugin] Done!"), sender.plainMessages)
        assertEquals(NamedTextColor.GREEN, sender.messages[0].color())
        assertEquals(NamedTextColor.GREEN, sender.messages[1].color())
    }

    @Test
    fun GIVEN_withPrefix_WHEN_onReload_updates_prefix_THEN_completed_uses_new_prefix() {
        val sender = RecordingConsoleKCommandSender(
            locale = MinecraftLocales.EN_US,
            permissions = setOf("plugin.reload")
        )
        val multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender })
        val baseMessages = TestReloadMessages(
            started = LocalizedText.shared("Reloading..."),
            completed = LocalizedText.shared("Reloaded.")
        )
        var currentPrefix: LocalizableComponent = LocalizedText.shared("&7[Old] ")
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            multiplatformCommand.reloadCommand(
                alias = "reload",
                permission = TestPermission("plugin.reload"),
                lifecycle = Lifecycle.Lambda(
                    onReload = {
                        currentPrefix = LocalizedText.shared("&b[New] ")
                    }
                ),
                messagesProvider = { baseMessages.withPrefix(currentPrefix) }
            )
        )

        dispatcher.execute("reload", Any())

        assertEquals(listOf("[Old] Reloading...", "[New] Reloaded."), sender.plainMessages)
        assertEquals(NamedTextColor.GRAY, sender.messages[0].color())
        assertEquals(NamedTextColor.AQUA, sender.messages[1].color())
    }

    @Test
    fun GIVEN_withDefaultPrefix_WHEN_yaml_round_tripped_and_overridden_THEN_keeps_baked_prefixes_and_override() {
        val baked = DefaultReloadMessages.withDefaultPrefix(LocalizedText.shared("&6[Orders] "))
        assertNull(baked.prefix)

        val encoded = Yaml.default.encodeToString(baked)
        val roundTripped = Yaml.default.decodeFromString<DefaultReloadMessages>(encoded)
        assertEquals(baked, roundTripped)
        assertEquals("[Orders] Reloading...", roundTripped.started.toPlainText(MinecraftLocales.EN_US))
        assertEquals("[Orders] Перезагрузка...", roundTripped.started.toPlainText(MinecraftLocales.RU_RU))
        assertEquals("[Orders] Reload completed.", roundTripped.completed.toPlainText(MinecraftLocales.EN_US))
        assertEquals("[Orders] Перезагрузка завершена.", roundTripped.completed.toPlainText(MinecraftLocales.RU_RU))

        val editedYaml = encoded.replace(
            Regex("""completed:\n(?:\s+.*\n?)+$"""),
            "completed: \"<green>Custom done\"\n"
        )
        val decoded = Yaml.default.decodeFromString<DefaultReloadMessages>(editedYaml)
        assertNull(decoded.prefix)

        val sender = RecordingConsoleKCommandSender(
            locale = MinecraftLocales.EN_US,
            permissions = setOf("orders.reload")
        )
        val multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender })
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            multiplatformCommand.reloadCommand(
                alias = "reload",
                permission = TestPermission("orders.reload"),
                lifecycle = Lifecycle.Lambda(),
                messagesProvider = { decoded }
            )
        )

        dispatcher.execute("reload", Any())

        assertEquals(listOf("[Orders] Reloading...", "Custom done"), sender.plainMessages)
    }
}
