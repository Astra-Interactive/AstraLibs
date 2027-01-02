package ru.astrainteractive.astralibs.command.api.reload

import ru.astrainteractive.astralibs.localization.component.LocalizableComponent

/** Localized messages displayed while reloading a plugin or module. */
public interface ReloadMessages {
    public val prefix: LocalizableComponent?
        get() = null
    public val started: LocalizableComponent
    public val completed: LocalizableComponent
}

/** Returns a [ReloadMessages] view delegating all messages to this instance while applying [prefix]. */
public fun ReloadMessages.withPrefix(prefix: LocalizableComponent): ReloadMessages {
    return object : ReloadMessages by this {
        override val prefix: LocalizableComponent = prefix
    }
}
