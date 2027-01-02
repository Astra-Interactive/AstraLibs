package ru.astrainteractive.astralibs.localization.duration

import ru.astrainteractive.astralibs.localization.component.LocalizableComponent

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
