package ru.astrainteractive.astralibs.command.api.exception

import com.mojang.brigadier.context.CommandContext
import kotlinx.coroutines.CoroutineExceptionHandler

/** Handles failures thrown synchronously or inside coroutines launched from command handlers. */
public interface CommandExceptionHandler {
    public fun onFailure(ctx: CommandContext<Any>, t: Throwable)

    public fun coroutineExceptionHandler(ctx: CommandContext<Any>): CoroutineExceptionHandler
}
