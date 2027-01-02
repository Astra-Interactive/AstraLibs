package ru.astrainteractive.astralibs.localization.duration

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText

/**
 * Localized templates for formatting a [kotlin.time.Duration] with `%days%`, `%hours%`, `%minutes%`,
 * and `%seconds%` placeholders.
 */
public interface DurationTranslation {
    public val daysHoursMinutes: LocalizableComponent
    public val hoursMinutes: LocalizableComponent
    public val minutes: LocalizableComponent
    public val seconds: LocalizableComponent
}

/**
 * Default serializable [DurationTranslation] with English and Russian templates for embedding in configuration
 * files.
 */
@Serializable
public data class DefaultDurationTranslation(
    @SerialName("days_hours_minutes")
    override val daysHoursMinutes: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "%days%d %hours%h %minutes%m")
        translation(MinecraftLocales.RU_RU, "%days%д %hours%ч %minutes%м")
    },
    @SerialName("hours_minutes")
    override val hoursMinutes: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "%hours%h %minutes%m")
        translation(MinecraftLocales.RU_RU, "%hours%ч %minutes%м")
    },
    @SerialName("minutes")
    override val minutes: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "%minutes%m")
        translation(MinecraftLocales.RU_RU, "%minutes%м")
    },
    @SerialName("seconds")
    override val seconds: LocalizedText = LocalizedText.build {
        translation(MinecraftLocales.EN_US, "%seconds%s")
        translation(MinecraftLocales.RU_RU, "%seconds%с")
    }
) : DurationTranslation
