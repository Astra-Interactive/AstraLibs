package ru.astrainteractive.astralibs.command.api.reload

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommand
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.localization.component.prepend
import ru.astrainteractive.astralibs.server.permission.Permission

/**
 * Builds a reload command node that enforces [permission], invokes [Lifecycle.onReload],
 * and resolves [messagesProvider] before and after reload so updated translations take effect immediately.
 */
public fun MultiplatformCommand.reloadCommand(
    alias: String,
    permission: Permission,
    lifecycle: Lifecycle,
    messagesProvider: () -> ReloadMessages,
    onFailure: ((CommandContext<Any>, Throwable) -> Unit)? = null
): LiteralArgumentBuilder<Any> {
    val action: LiteralArgumentBuilder<Any>.(CommandContext<Any>) -> Unit = { ctx ->
        ctx.requirePermission(permission)
        val sender = ctx.getSender()
        val beforeMessages = messagesProvider.invoke()
        val startedMessage = beforeMessages.prefix
            ?.let { prefix -> beforeMessages.started.prepend(prefix) }
            ?: beforeMessages.started
        sender.sendMessage(startedMessage)
        lifecycle.onReload()
        val afterMessages = messagesProvider.invoke()
        val completedMessage = afterMessages.prefix
            ?.let { prefix -> afterMessages.completed.prepend(prefix) }
            ?: afterMessages.completed
        sender.sendMessage(completedMessage)
    }
    return command(alias) {
        if (onFailure == null) {
            runs(block = action)
        } else {
            runs(onFailure = onFailure, block = action)
        }
    }
}

/**
 * Appends a reload subcommand node to [parent].
 *
 * @see reloadCommand
 */
public fun MultiplatformCommand.appendReloadSubcommand(
    parent: LiteralArgumentBuilder<Any>,
    alias: String = "reload",
    permission: Permission,
    lifecycle: Lifecycle,
    messagesProvider: () -> ReloadMessages,
    onFailure: ((CommandContext<Any>, Throwable) -> Unit)? = null
) {
    parent.then(
        reloadCommand(
            alias = alias,
            permission = permission,
            lifecycle = lifecycle,
            messagesProvider = messagesProvider,
            onFailure = onFailure
        )
    )
}
