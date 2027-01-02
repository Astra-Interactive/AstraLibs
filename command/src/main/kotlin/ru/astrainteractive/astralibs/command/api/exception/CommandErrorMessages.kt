package ru.astrainteractive.astralibs.command.api.exception

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText

/** Localized messages displayed to command senders when command execution fails. */
public interface CommandErrorMessages {
    public val prefix: LocalizableComponent?
        get() = null
    public val noPermission: LocalizableComponent
    public val playersOnly: LocalizableComponent
    public val playerNotFound: LocalizableComponent
    public val invalidArgument: LocalizableComponent
    public val wrongUsage: LocalizableComponent
    public val unknownError: LocalizableComponent
}

/**
 * Supplies the active [CommandErrorMessages], resolved per failure so reloaded translations take effect
 * immediately.
 */
public fun interface CommandErrorMessagesProvider {
    public fun provide(): CommandErrorMessages
}

/** Returns a [CommandErrorMessages] view delegating all messages to this instance while applying [prefix]. */
public fun CommandErrorMessages.withPrefix(prefix: LocalizableComponent): CommandErrorMessages {
    return object : CommandErrorMessages by this {
        override val prefix: LocalizableComponent = prefix
    }
}

/** Serializable default [CommandErrorMessages] with English and Russian translations. */
@Serializable
public data class DefaultCommandErrorMessages(
    @SerialName("prefix")
    override val prefix: LocalizedText? = null,
    @SerialName("no_permission")
    override val noPermission: LocalizedText = DEFAULT_NO_PERMISSION,
    @SerialName("players_only")
    override val playersOnly: LocalizedText = DEFAULT_PLAYERS_ONLY,
    @SerialName("player_not_found")
    override val playerNotFound: LocalizedText = DEFAULT_PLAYER_NOT_FOUND,
    @SerialName("invalid_argument")
    override val invalidArgument: LocalizedText = DEFAULT_INVALID_ARGUMENT,
    @SerialName("wrong_usage")
    override val wrongUsage: LocalizedText = DEFAULT_WRONG_USAGE,
    @SerialName("unknown_error")
    override val unknownError: LocalizedText = DEFAULT_UNKNOWN_ERROR
) : CommandErrorMessages {
    public companion object {
        private val DEFAULT_NO_PERMISSION: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<red>You do not have permission to use this command.")
            translation(MinecraftLocales.RU_RU, "<red>У вас нет прав для использования этой команды.")
        }
        private val DEFAULT_PLAYERS_ONLY: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<red>This command can only be executed by a player.")
            translation(MinecraftLocales.RU_RU, "<red>Эту команду может выполнить только игрок.")
        }
        private val DEFAULT_PLAYER_NOT_FOUND: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<red>Player not found.")
            translation(MinecraftLocales.RU_RU, "<red>Игрок не найден.")
        }
        private val DEFAULT_INVALID_ARGUMENT: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<red>Invalid command argument.")
            translation(MinecraftLocales.RU_RU, "<red>Некорректный аргумент команды.")
        }
        private val DEFAULT_WRONG_USAGE: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<red>Invalid command usage.")
            translation(MinecraftLocales.RU_RU, "<red>Неверное использование команды.")
        }
        private val DEFAULT_UNKNOWN_ERROR: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<red>An unexpected error occurred while executing the command.")
            translation(MinecraftLocales.RU_RU, "<red>Произошла непредвиденная ошибка при выполнении команды.")
        }

        /**
         * Creates [DefaultCommandErrorMessages] with [prefix] baked into every default message via
         * [LocalizedText.concat] and [DefaultCommandErrorMessages.prefix] left `null`, allowing server
         * administrators to edit or remove prefixes per line.
         */
        public fun withDefaultPrefix(prefix: LocalizedText): DefaultCommandErrorMessages {
            return DefaultCommandErrorMessages(
                prefix = null,
                noPermission = prefix.concat(DEFAULT_NO_PERMISSION),
                playersOnly = prefix.concat(DEFAULT_PLAYERS_ONLY),
                playerNotFound = prefix.concat(DEFAULT_PLAYER_NOT_FOUND),
                invalidArgument = prefix.concat(DEFAULT_INVALID_ARGUMENT),
                wrongUsage = prefix.concat(DEFAULT_WRONG_USAGE),
                unknownError = prefix.concat(DEFAULT_UNKNOWN_ERROR)
            )
        }
    }
}
