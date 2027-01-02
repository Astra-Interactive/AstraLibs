package ru.astrainteractive.astralibs.testing.command

import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommands
import ru.astrainteractive.astralibs.command.api.brigadier.sender.KCommandSender

/**
 * In-memory [MultiplatformCommands] that builds plain Brigadier nodes and resolves senders
 * via [senderProvider].
 */
public class FakeMultiplatformCommands(
    private val senderProvider: () -> KCommandSender = {
        error("Sender resolution is not configured")
    }
) : MultiplatformCommands {
    /** Creates a [FakeMultiplatformCommands] that always returns [sender], or throws if `null`. */
    public constructor(sender: KCommandSender?) : this(
        senderProvider = {
            sender ?: error("Sender resolution is not configured")
        }
    )

    override fun literal(literal: String): LiteralArgumentBuilder<Any> {
        return LiteralArgumentBuilder.literal(literal)
    }

    override fun <T : Any> argument(
        name: String,
        argumentType: ArgumentType<T>
    ): RequiredArgumentBuilder<Any, T> {
        return RequiredArgumentBuilder.argument(name, argumentType)
    }

    override fun getSender(context: CommandContext<*>): KCommandSender {
        return senderProvider.invoke()
    }
}
