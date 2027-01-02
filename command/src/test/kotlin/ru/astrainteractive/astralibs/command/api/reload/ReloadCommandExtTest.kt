package ru.astrainteractive.astralibs.command.api.reload

import com.mojang.brigadier.CommandDispatcher
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommand
import ru.astrainteractive.astralibs.command.api.exception.NoPermissionException
import ru.astrainteractive.astralibs.command.fake.FakeMultiplatformCommands
import ru.astrainteractive.astralibs.command.fake.RecordingConsoleKCommandSender
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.text.LocalizedText
import ru.astrainteractive.astralibs.server.permission.Permission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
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
}
