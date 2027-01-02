package ru.astrainteractive.astralibs.command.api.reload

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText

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

/** Serializable default [ReloadMessages] with English and Russian translations. */
@Serializable
public data class DefaultReloadMessages(
    @SerialName("prefix")
    override val prefix: LocalizedText? = null,
    @SerialName("started")
    override val started: LocalizedText = DEFAULT_STARTED,
    @SerialName("completed")
    override val completed: LocalizedText = DEFAULT_COMPLETED
) : ReloadMessages {
    public companion object {
        private val DEFAULT_STARTED: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<yellow>Reloading...")
            translation(MinecraftLocales.RU_RU, "<yellow>Перезагрузка...")
        }
        private val DEFAULT_COMPLETED: LocalizedText = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "<green>Reload completed.")
            translation(MinecraftLocales.RU_RU, "<green>Перезагрузка завершена.")
        }

        /**
         * Creates [DefaultReloadMessages] with [prefix] baked into every default message via
         * [LocalizedText.concat] and [DefaultReloadMessages.prefix] left `null`, allowing server
         * administrators to edit or remove prefixes per line.
         */
        public fun withDefaultPrefix(prefix: LocalizedText): DefaultReloadMessages {
            return DefaultReloadMessages(
                prefix = null,
                started = prefix.concat(DEFAULT_STARTED),
                completed = prefix.concat(DEFAULT_COMPLETED)
            )
        }
    }
}
