package ru.astrainteractive.astralibs.command.fake

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import ru.astrainteractive.astralibs.command.api.brigadier.sender.ConsoleKCommandSender
import ru.astrainteractive.astralibs.server.permission.Permission
import java.util.Locale

internal class RecordingConsoleKCommandSender(
    override val locale: Locale = Locale.US,
    private val permissions: Set<String> = emptySet()
) : ConsoleKCommandSender {
    val messages: MutableList<Component> = mutableListOf()
    val plainMessages: List<String>
        get() = messages.map { component -> PlainTextComponentSerializer.plainText().serialize(component) }

    override fun sendMessage(component: Component) {
        messages.add(component)
    }

    override fun hasPermission(permission: Permission): Boolean {
        return permission.value in permissions
    }

    override fun maxPermissionSize(permission: Permission): Int? = null

    override fun minPermissionSize(permission: Permission): Int? = null

    override fun permissionSizes(permission: Permission): List<Int> = emptyList()

    override fun dispatchCommand(command: String) = Unit
}
