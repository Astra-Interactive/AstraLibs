package ru.astrainteractive.astralibs.localization.duration

import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.component.PlaceholderReplacement
import ru.astrainteractive.astralibs.localization.component.replaceAll
import kotlin.time.Duration

/**
 * Formats this duration using [translation], clamping negative durations to [Duration.ZERO].
 */
public fun Duration.toLocalizableComponent(translation: DurationTranslation): LocalizableComponent {
    return coerceAtLeast(Duration.ZERO).toComponents { days, hours, minutes, seconds, _ ->
        val template = when {
            days > 0 -> translation.daysHoursMinutes
            hours > 0 -> translation.hoursMinutes
            minutes > 0 -> translation.minutes
            else -> translation.seconds
        }
        template.replaceAll(
            PlaceholderReplacement.plain("%days%", days.toString()),
            PlaceholderReplacement.plain("%hours%", hours.toString()),
            PlaceholderReplacement.plain("%minutes%", minutes.toString()),
            PlaceholderReplacement.plain("%seconds%", seconds.toString())
        )
    }
}
