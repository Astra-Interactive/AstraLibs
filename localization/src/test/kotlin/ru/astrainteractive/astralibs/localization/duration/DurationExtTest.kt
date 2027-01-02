@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.localization.duration

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.localization.component.asLocalizableComponent
import ru.astrainteractive.astralibs.localization.component.prepend
import ru.astrainteractive.astralibs.localization.component.toPlainText
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class DurationExtTest {
    private class TestDurationTranslation : DurationTranslation {
        override val daysHoursMinutes: LocalizableComponent = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "%days%d %hours%h %minutes%m")
            translation(MinecraftLocales.RU_RU, "%days%д %hours%ч %minutes%м")
        }
        override val hoursMinutes: LocalizableComponent = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "%hours%h %minutes%m")
            translation(MinecraftLocales.RU_RU, "%hours%ч %minutes%м")
        }
        override val minutes: LocalizableComponent = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "%minutes%m")
            translation(MinecraftLocales.RU_RU, "%minutes%м")
        }
        override val seconds: LocalizableComponent = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "%seconds%s")
            translation(MinecraftLocales.RU_RU, "%seconds%с")
        }
    }

    private val translation: DurationTranslation = TestDurationTranslation()

    @Test
    fun GIVEN_negative_duration_WHEN_formatted_THEN_clamped_to_zero_seconds() {
        val component = (-42).seconds.toLocalizableComponent(translation)

        assertEquals("0s", component.toPlainText(MinecraftLocales.EN_US))
        assertEquals("0с", component.toPlainText(MinecraftLocales.RU_RU))
    }

    @Test
    fun GIVEN_seconds_WHEN_formatted_THEN_renders_seconds_for_en_and_ru() {
        val component = 15.seconds.toLocalizableComponent(translation)

        assertEquals("15s", component.toPlainText(MinecraftLocales.EN_US))
        assertEquals("15с", component.toPlainText(MinecraftLocales.RU_RU))
    }

    @Test
    fun GIVEN_minutes_WHEN_formatted_THEN_renders_minutes_for_en_and_ru() {
        val component = (5.minutes + 30.seconds).toLocalizableComponent(translation)

        assertEquals("5m", component.toPlainText(MinecraftLocales.EN_US))
        assertEquals("5м", component.toPlainText(MinecraftLocales.RU_RU))
    }

    @Test
    fun GIVEN_hours_and_minutes_WHEN_formatted_THEN_renders_hours_and_minutes_for_en_and_ru() {
        val component = (3.hours + 20.minutes + 10.seconds).toLocalizableComponent(translation)

        assertEquals("3h 20m", component.toPlainText(MinecraftLocales.EN_US))
        assertEquals("3ч 20м", component.toPlainText(MinecraftLocales.RU_RU))
    }

    @Test
    fun GIVEN_days_hours_and_minutes_WHEN_formatted_THEN_renders_days_hours_minutes_for_en_and_ru() {
        val component = (2.days + 4.hours + 15.minutes + 5.seconds).toLocalizableComponent(translation)

        assertEquals("2d 4h 15m", component.toPlainText(MinecraftLocales.EN_US))
        assertEquals("2д 4ч 15м", component.toPlainText(MinecraftLocales.RU_RU))
    }

    @Test
    fun GIVEN_custom_duration_translation_WHEN_formatted_THEN_uses_custom_templates() {
        val customTranslation = object : DurationTranslation {
            override val daysHoursMinutes: LocalizableComponent =
                Component.text("D=%days% H=%hours% M=%minutes%").asLocalizableComponent()
            override val hoursMinutes: LocalizableComponent =
                Component.text("H=%hours% M=%minutes%").asLocalizableComponent()
            override val minutes: LocalizableComponent =
                Component.text("M=%minutes%").asLocalizableComponent()
            override val seconds: LocalizableComponent =
                Component.text("S=%seconds%").asLocalizableComponent()
        }

        val formattedDays = (1.days + 2.hours + 3.minutes)
            .toLocalizableComponent(customTranslation)
            .toPlainText()
        assertEquals("D=1 H=2 M=3", formattedDays)
        assertEquals("H=2 M=3", (2.hours + 3.minutes).toLocalizableComponent(customTranslation).toPlainText())
        assertEquals("M=4", 4.minutes.toLocalizableComponent(customTranslation).toPlainText())
        assertEquals("S=9", 9.seconds.toLocalizableComponent(customTranslation).toPlainText())
    }

    @Test
    fun GIVEN_markup_component_WHEN_to_plain_text_THEN_strips_minimessage_and_legacy_formatting() {
        val miniMessage = LocalizedText.shared("<red><bold>Hello</bold> <gold>world</gold>!")
        val legacy = LocalizedText.shared("&a&lGreen &rtext")

        assertEquals("Hello world!", miniMessage.toPlainText(MinecraftLocales.EN_US))
        assertEquals("Green text", legacy.toPlainText(MinecraftLocales.EN_US))
    }

    @Test
    fun GIVEN_localized_text_prefix_and_body_WHEN_prepend_THEN_inherits_legacy_color_code() {
        val prefix = LocalizedText.shared("&a[Plugin] ")
        val body = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "Done")
            translation(MinecraftLocales.RU_RU, "Готово")
        }

        val combined = body.prepend(prefix)

        assertEquals("[Plugin] Done", combined.toPlainText(MinecraftLocales.EN_US))
        assertEquals("[Plugin] Готово", combined.toPlainText(MinecraftLocales.RU_RU))
        val renderedEn = combined.toComponent(MinecraftLocales.EN_US)
        assertEquals(NamedTextColor.GREEN, renderedEn.color())
    }

    @Test
    fun GIVEN_generic_localizable_components_WHEN_prepend_THEN_renders_prefix_before_body() {
        val prefix = Component.text("[Tag] ", NamedTextColor.GOLD).asLocalizableComponent()
        val body = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "Message")
            translation(MinecraftLocales.RU_RU, "Сообщение")
        }

        val combined = body.prepend(prefix)

        assertEquals("[Tag] Message", combined.toPlainText(MinecraftLocales.EN_US))
        assertEquals("[Tag] Сообщение", combined.toPlainText(MinecraftLocales.RU_RU))
    }
}
