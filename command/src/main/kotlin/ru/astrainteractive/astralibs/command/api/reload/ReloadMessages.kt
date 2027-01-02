package ru.astrainteractive.astralibs.command.api.reload

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText

/** Localized messages displayed while reloading a plugin or module. */
public interface ReloadMessages {
    public val started: LocalizableComponent
    public val completed: LocalizableComponent
}

/** Serializable default [ReloadMessages] with English and Russian translations. */
@Serializable
public data class DefaultReloadMessages(
    @SerialName("started")
    override val started: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<yellow>Reloading...")
        translation(MinecraftLocales.RU_RU, "<yellow>Перезагрузка...")
    },
    @SerialName("completed")
    override val completed: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "<green>Reload completed.")
        translation(MinecraftLocales.RU_RU, "<green>Перезагрузка завершена.")
    }
) : ReloadMessages
