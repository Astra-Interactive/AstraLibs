package ru.astrainteractive.astralibs.command.api.exception

import ru.astrainteractive.astralibs.localization.component.LocalizableComponent

/** Localized messages displayed to command senders when command execution fails. */
public interface CommandErrorMessages {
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
