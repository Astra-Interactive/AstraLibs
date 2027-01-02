package ru.astrainteractive.astralibs.command.api.exception

import com.mojang.brigadier.context.CommandContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommand
import ru.astrainteractive.astralibs.localization.component.prepend
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/**
 * Default [CommandExceptionHandler] that maps command exceptions to localized messages from [messagesProvider]
 * and logs unexpected failures through [logger].
 */
public class DefaultCommandExceptionHandler(
    private val multiplatformCommand: MultiplatformCommand,
    private val messagesProvider: CommandErrorMessagesProvider,
    private val logger: Logger = StubLogger
) : CommandExceptionHandler {
    override fun onFailure(ctx: CommandContext<Any>, t: Throwable) {
        if (t is CancellationException) throw t

        val commandName = ctx.input?.substringBefore(' ').orEmpty()
        val sender = runCatching { with(multiplatformCommand) { ctx.getSender() } }
            .getOrElse { senderError ->
                logger.error(t) {
                    "#onFailure /$commandName failed and its sender could not be resolved: ${senderError.message}"
                }
                return
            }

        if (t is LocalizableComponentCommandException) {
            sender.sendMessage(t.localizableComponent)
            return
        }

        val messages = messagesProvider.provide()
        val template = when (t) {
            is NoPermissionException -> messages.noPermission
            is NotPlayerExecutorException -> messages.playersOnly
            is NoPlayerException -> messages.playerNotFound
            is ArgumentConverterException,
            is BadArgumentException,
            is NoPotionEffectTypeException -> messages.invalidArgument
            is CommandException -> messages.wrongUsage
            else -> {
                logger.error(t) { "#onFailure /$commandName failed with unexpected error" }
                messages.unknownError
            }
        }
        val message = messages.prefix?.let { prefix -> template.prepend(prefix) } ?: template
        sender.sendMessage(message)
    }

    override fun coroutineExceptionHandler(ctx: CommandContext<Any>): CoroutineExceptionHandler {
        return CoroutineExceptionHandler { _, t -> onFailure(ctx, t) }
    }
}
