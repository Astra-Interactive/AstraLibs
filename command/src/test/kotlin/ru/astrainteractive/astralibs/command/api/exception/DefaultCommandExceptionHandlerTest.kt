package ru.astrainteractive.astralibs.command.api.exception

import com.charleskorn.kaml.Yaml
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.context.CommandContextBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import ru.astrainteractive.astralibs.command.api.argumenttype.IntArgumentConverter
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommand
import ru.astrainteractive.astralibs.command.fake.FakeMultiplatformCommands
import ru.astrainteractive.astralibs.command.fake.RecordingConsoleKCommandSender
import ru.astrainteractive.astralibs.command.fake.RecordingLogger
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.component.toPlainText
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText
import ru.astrainteractive.astralibs.server.permission.Permission
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("TestFunctionName")
class DefaultCommandExceptionHandlerTest {

    private class TestPermission(override val value: String) : Permission

    private data class TestMessages(
        override val noPermission: LocalizableComponent = LocalizedText.shared("no_permission_msg"),
        override val playersOnly: LocalizableComponent = LocalizedText.shared("players_only_msg"),
        override val playerNotFound: LocalizableComponent = LocalizedText.shared("player_not_found_msg"),
        override val invalidArgument: LocalizableComponent = LocalizedText.shared("invalid_argument_msg"),
        override val wrongUsage: LocalizableComponent = LocalizedText.shared("wrong_usage_msg"),
        override val unknownError: LocalizableComponent = LocalizedText.shared("unknown_error_msg")
    ) : CommandErrorMessages

    private fun createContext(input: String = "test arg1"): CommandContext<Any> {
        val dispatcher = CommandDispatcher<Any>()
        val source = Any()
        return CommandContextBuilder(
            dispatcher,
            source,
            dispatcher.root,
            0
        ).build(input)
    }

    private fun renderPlain(component: LocalizableComponent, locale: Locale = Locale.US): String {
        return PlainTextComponentSerializer.plainText().serialize(component.toComponent(locale))
    }

    @Test
    fun GIVEN_localizable_component_command_exception_WHEN_onFailure_THEN_sends_exception_component() {
        val sender = RecordingConsoleKCommandSender()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { TestMessages() }
        )
        val customMessage = LocalizedText.shared("custom localized error")

        handler.onFailure(createContext(), LocalizableComponentCommandException(customMessage))

        assertEquals(listOf("custom localized error"), sender.plainMessages)
    }

    @Test
    fun GIVEN_no_permission_exception_WHEN_onFailure_THEN_sends_no_permission_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(createContext(), NoPermissionException(TestPermission("test.perm")))

        assertEquals(listOf(renderPlain(messages.noPermission)), sender.plainMessages)
    }

    @Test
    fun GIVEN_not_player_executor_exception_WHEN_onFailure_THEN_sends_players_only_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(createContext(), NotPlayerExecutorException())

        assertEquals(listOf(renderPlain(messages.playersOnly)), sender.plainMessages)
    }

    @Test
    fun GIVEN_no_player_exception_WHEN_onFailure_THEN_sends_player_not_found_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(createContext(), NoPlayerException("Steve"))

        assertEquals(listOf(renderPlain(messages.playerNotFound)), sender.plainMessages)
    }

    @Test
    fun GIVEN_argument_converter_exception_WHEN_onFailure_THEN_sends_invalid_argument_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(
            createContext(),
            ArgumentConverterException(IntArgumentConverter::class.java, "abc")
        )

        assertEquals(listOf(renderPlain(messages.invalidArgument)), sender.plainMessages)
    }

    @Test
    fun GIVEN_bad_argument_exception_WHEN_onFailure_THEN_sends_invalid_argument_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(createContext(), BadArgumentException("count", IntArgumentConverter))

        assertEquals(listOf(renderPlain(messages.invalidArgument)), sender.plainMessages)
    }

    @Test
    fun GIVEN_no_potion_effect_type_exception_WHEN_onFailure_THEN_sends_invalid_argument_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(createContext(), NoPotionEffectTypeException("speed"))

        assertEquals(listOf(renderPlain(messages.invalidArgument)), sender.plainMessages)
    }

    @Test
    fun GIVEN_base_command_exception_WHEN_onFailure_THEN_sends_wrong_usage_message() {
        val sender = RecordingConsoleKCommandSender()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )

        handler.onFailure(createContext(), CommandException("generic command failure"))

        assertEquals(listOf(renderPlain(messages.wrongUsage)), sender.plainMessages)
    }

    @Test
    fun GIVEN_unexpected_runtime_exception_WHEN_onFailure_THEN_sends_unknown_error_and_logs() {
        val sender = RecordingConsoleKCommandSender()
        val logger = RecordingLogger()
        val messages = TestMessages()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages },
            logger = logger
        )
        val failure = RuntimeException("boom")

        handler.onFailure(createContext("mycmd arg1"), failure)

        assertEquals(listOf(renderPlain(messages.unknownError)), sender.plainMessages)
        assertEquals(1, logger.errors.size)
        assertSame(failure, logger.errors.single())
        assertTrue(logger.errorMessages.single().contains("/mycmd"))
    }

    @Test
    fun GIVEN_cancellation_exception_WHEN_onFailure_THEN_rethrows_without_sending_or_logging() {
        val sender = RecordingConsoleKCommandSender()
        val logger = RecordingLogger()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { TestMessages() },
            logger = logger
        )
        val cancellation = CancellationException("cancelled")

        val thrown = assertFailsWith<CancellationException> {
            handler.onFailure(createContext(), cancellation)
        }

        assertSame(cancellation, thrown)
        assertTrue(sender.messages.isEmpty())
        assertTrue(logger.errors.isEmpty())
    }

    @Test
    fun GIVEN_unresolvable_sender_WHEN_onFailure_THEN_logs_error_and_does_not_throw() {
        val logger = RecordingLogger()
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(
                FakeMultiplatformCommands { throw IllegalStateException("no sender") }
            ),
            messagesProvider = { TestMessages() },
            logger = logger
        )
        val failure = NoPermissionException(TestPermission("admin.use"))

        handler.onFailure(createContext("admin reload"), failure)

        assertEquals(1, logger.errors.size)
        assertSame(failure, logger.errors.single())
        val logged = logger.errorMessages.single()
        assertTrue(logged.contains("/admin"))
        assertTrue(logged.contains("no sender"))
    }

    @Test
    fun GIVEN_messages_provider_changes_WHEN_onFailure_called_again_THEN_uses_new_translation() {
        val sender = RecordingConsoleKCommandSender()
        var currentMessages = TestMessages(noPermission = LocalizedText.shared("old translation"))
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { currentMessages }
        )

        handler.onFailure(createContext(), NoPermissionException(TestPermission("test.perm")))
        currentMessages = TestMessages(noPermission = LocalizedText.shared("new translation"))
        handler.onFailure(createContext(), NoPermissionException(TestPermission("test.perm")))

        assertEquals(listOf("old translation", "new translation"), sender.plainMessages)
    }

    @Test
    fun GIVEN_coroutine_exception_handler_WHEN_coroutine_fails_THEN_routes_failure_to_onFailure(): TestResult =
        runTest {
            val sender = RecordingConsoleKCommandSender()
            val logger = RecordingLogger()
            val messages = TestMessages()
            val handler = DefaultCommandExceptionHandler(
                multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
                messagesProvider = { messages },
                logger = logger
            )
            val failure = RuntimeException("coroutine boom")
            val ctx = createContext("async_cmd")
            val scope = SupervisorJob()
                .plus(handler.coroutineExceptionHandler(ctx))
                .let(::CoroutineScope)

            try {
                scope.launch { throw failure }.join()
            } finally {
                scope.cancel()
            }

            assertEquals(listOf(renderPlain(messages.unknownError)), sender.plainMessages)
            assertEquals(1, logger.errors.size)
            assertSame(failure, logger.errors.single())
            assertTrue(logger.errorMessages.single().contains("/async_cmd"))
        }

    @Test
    fun GIVEN_default_messages_with_legacy_prefix_WHEN_onFailure_THEN_prepends_prefix_and_inherits_color() {
        val sender = RecordingConsoleKCommandSender(locale = MinecraftLocales.EN_US)
        val messages = DefaultCommandErrorMessages(
            prefix = LocalizedText.shared("&c[Plugin] "),
            noPermission = LocalizedText.build {
                translation(MinecraftLocales.EN_US, "No access")
                translation(MinecraftLocales.RU_RU, "Нет доступа")
            }
        )
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = CommandErrorMessagesProvider { messages }
        )

        handler.onFailure(createContext(), NoPermissionException(TestPermission("test.perm")))

        assertEquals(listOf("[Plugin] No access"), sender.plainMessages)
        assertEquals(NamedTextColor.RED, sender.messages.single().color())
    }

    @Test
    fun GIVEN_messages_with_withPrefix_WHEN_prefix_reloaded_THEN_subsequent_failure_uses_new_prefix() {
        val sender = RecordingConsoleKCommandSender(locale = MinecraftLocales.EN_US)
        val baseMessages = TestMessages(noPermission = LocalizedText.shared("No access"))
        var currentPrefix: LocalizableComponent = LocalizedText.shared("&7[Old] ")
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { baseMessages.withPrefix(currentPrefix) }
        )

        handler.onFailure(createContext(), NoPermissionException(TestPermission("test.perm")))
        currentPrefix = LocalizedText.shared("&a[New] ")
        handler.onFailure(createContext(), NoPermissionException(TestPermission("test.perm")))

        assertEquals(listOf("[Old] No access", "[New] No access"), sender.plainMessages)
        assertEquals(NamedTextColor.GRAY, sender.messages[0].color())
        assertEquals(NamedTextColor.GREEN, sender.messages[1].color())
    }

    @Test
    fun GIVEN_messages_with_prefix_WHEN_localizable_component_command_exception_THEN_does_not_prepend_prefix() {
        val sender = RecordingConsoleKCommandSender(locale = MinecraftLocales.EN_US)
        val messages = DefaultCommandErrorMessages(prefix = LocalizedText.shared("[Prefix] "))
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { messages }
        )
        val customMessage = LocalizedText.shared("[Domain] custom error")

        handler.onFailure(createContext(), LocalizableComponentCommandException(customMessage))

        assertEquals(listOf("[Domain] custom error"), sender.plainMessages)
    }

    @Test
    fun GIVEN_withDefaultPrefix_WHEN_yaml_round_tripped_and_overridden_THEN_keeps_baked_prefixes_and_override() {
        val baked = DefaultCommandErrorMessages.withDefaultPrefix(LocalizedText.shared("&6[Orders] "))
        assertNull(baked.prefix)

        val encoded = Yaml.default.encodeToString(baked)
        val roundTripped = Yaml.default.decodeFromString<DefaultCommandErrorMessages>(encoded)
        assertEquals(baked, roundTripped)
        assertEquals(
            "[Orders] You do not have permission to use this command.",
            roundTripped.noPermission.toPlainText(MinecraftLocales.EN_US)
        )
        assertEquals(
            "[Orders] У вас нет прав для использования этой команды.",
            roundTripped.noPermission.toPlainText(MinecraftLocales.RU_RU)
        )

        val editedYaml = encoded.replace(
            Regex("""no_permission:\n(?:\s+.*\n)+"""),
            "no_permission: \"<red>Custom no perm\"\n"
        )
        val decoded = Yaml.default.decodeFromString<DefaultCommandErrorMessages>(editedYaml)
        assertNull(decoded.prefix)

        val sender = RecordingConsoleKCommandSender(locale = MinecraftLocales.EN_US)
        val handler = DefaultCommandExceptionHandler(
            multiplatformCommand = MultiplatformCommand(FakeMultiplatformCommands { sender }),
            messagesProvider = { decoded }
        )
        handler.onFailure(createContext(), NoPermissionException(TestPermission("orders.admin")))
        handler.onFailure(createContext(), NotPlayerExecutorException())

        assertEquals(
            listOf(
                "Custom no perm",
                "[Orders] This command can only be executed by a player."
            ),
            sender.plainMessages
        )
    }
}
