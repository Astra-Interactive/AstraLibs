@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.localization.duration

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
    private val translation = DurationTranslation()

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
    fun GIVEN_markup_component_WHEN_to_plain_text_THEN_strips_minimessage_and_legacy_formatting() {
        val miniMessage = LocalizedText.shared("<red><bold>Hello</bold> <gold>world</gold>!")
        val legacy = LocalizedText.shared("&a&lGreen &rtext")

        assertEquals("Hello world!", miniMessage.toPlainText(MinecraftLocales.EN_US))
        assertEquals("Green text", legacy.toPlainText(MinecraftLocales.EN_US))
    }
}
