package ru.astrainteractive.astralibs.testing.command

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import ru.astrainteractive.astralibs.command.api.brigadier.sender.ConsoleKCommandSender
import ru.astrainteractive.astralibs.testing.permission.FakeKPermissible
import java.util.Locale

/**
 * In-memory [ConsoleKCommandSender] that records sent messages and dispatched commands.
 *
 * Inherits [FakeKPermissible] so console permissions and sizes can be configured per test.
 */
public class RecordingConsoleKCommandSender(
    override val locale: Locale = Locale.ROOT,
    grantedPermissions: Set<String> = emptySet(),
    permissionSizes: Map<String, Int> = emptyMap()
) : FakeKPermissible(
    grantedPermissions = grantedPermissions,
    permissionSizes = permissionSizes
),
    ConsoleKCommandSender {
    private val _sentComponents: MutableList<Component> = mutableListOf()

    /** All [Component] messages delivered to the console sender in order. */
    public val sentComponents: List<Component>
        get() = _sentComponents.toList()

    /** All delivered messages rendered as plain text in order. */
    public val sentPlainMessages: List<String>
        get() = _sentComponents.map { component ->
            PlainTextComponentSerializer.plainText().serialize(component)
        }

    private val _dispatchedCommands: MutableList<String> = mutableListOf()

    /** All commands dispatched by the console sender in order. */
    public val dispatchedCommands: List<String>
        get() = _dispatchedCommands.toList()

    override fun sendMessage(component: Component) {
        _sentComponents.add(component)
    }

    override fun dispatchCommand(command: String) {
        _dispatchedCommands.add(command)
    }
}
