package ru.astrainteractive.astralibs.command.api.exception

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText

/** Localized messages displayed to command senders when command execution fails. */
public interface CommandErrorMessages {
    public val noPermission: LocalizableComponent
    public val playersOnly: LocalizableComponent
    public val playerNotFound: LocalizableComponent
    public val invalidArgument: LocalizableComponent
    public val wrongUsage: LocalizableComponent
    public val unknownError: LocalizableComponent
}

/** Serializable default [CommandErrorMessages] with English and Russian translations. */
@Serializable
public data class DefaultCommandErrorMessages(
    @SerialName("no_permission")
    override val noPermission: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<red>You do not have permission to use this command.")
        translation(MinecraftLocales.RU_RU, "<red>У вас нет прав для использования этой команды.")
    },
    @SerialName("players_only")
    override val playersOnly: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<red>This command can only be executed by a player.")
        translation(MinecraftLocales.RU_RU, "<red>Эту команду может выполнить только игрок.")
    },
    @SerialName("player_not_found")
    override val playerNotFound: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<red>Player not found.")
        translation(MinecraftLocales.RU_RU, "<red>Игрок не найден.")
    },
    @SerialName("invalid_argument")
    override val invalidArgument: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<red>Invalid command argument.")
        translation(MinecraftLocales.RU_RU, "<red>Некорректный аргумент команды.")
    },
    @SerialName("wrong_usage")
    override val wrongUsage: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<red>Invalid command usage.")
        translation(MinecraftLocales.RU_RU, "<red>Неверное использование команды.")
    },
    @SerialName("unknown_error")
    override val unknownError: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<red>An unexpected error occurred while executing the command.")
        translation(MinecraftLocales.RU_RU, "<red>Произошла непредвиденная ошибка при выполнении команды.")
    }
) : CommandErrorMessages
