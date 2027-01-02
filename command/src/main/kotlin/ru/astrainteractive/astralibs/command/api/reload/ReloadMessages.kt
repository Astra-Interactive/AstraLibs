package ru.astrainteractive.astralibs.command.api.reload

import ru.astrainteractive.astralibs.localization.component.LocalizableComponent

/** Localized messages displayed while reloading a plugin or module. */
public interface ReloadMessages {
    public val started: LocalizableComponent
    public val completed: LocalizableComponent
}
