package ru.astrainteractive.astralibs.localization.component

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import ru.astrainteractive.astralibs.localization.text.LocalizedText
import java.util.Locale

/** Returns this component if non-null, or [Component.empty]. */
public fun Component?.orEmpty(): Component = this ?: Component.empty()

/** Returns `true` if this component equals [Component.empty]. */
public fun Component.isEmpty(): Boolean = this == Component.empty()

/** Returns `true` if this component does not equal [Component.empty]. */
public fun Component.isNotEmpty(): Boolean = this != Component.empty()

/** Attaches a callback click event that invokes [onClick] when the component is clicked in chat. */
public fun Component.clickable(onClick: (Audience) -> Unit): Component {
    return clickEvent(
        ClickEvent.callback { audience ->
            onClick.invoke(audience)
        }
    )
}

/** Item names and lore render italic unless told otherwise, while config text is meant to be upright. */
internal fun Component.withItalicOffByDefault(): Component {
    return decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
}

/** A ready component that looks the same in every language. */
public fun Component.asLocalizableComponent(): LocalizableComponent {
    return LocalizableComponent { _ -> this }
}

/**
 * Places [other] after this one as a sibling, so the style of this component does not leak into [other].
 * This is the only `plus` for localizable components; joining the markup of two texts as strings is
 * [ru.astrainteractive.astralibs.localization.text.LocalizedText.concat].
 */
public operator fun LocalizableComponent.plus(other: LocalizableComponent): LocalizableComponent {
    val first = this
    return LocalizableComponent { locale ->
        Component.textOfChildren(first.toComponent(locale), other.toComponent(locale))
    }
}

/**
 * Prepends [prefix] before this component. When both are [LocalizedText], joins their markup via
 * [LocalizedText.concat] so `&` color codes in [prefix] carry into this text; otherwise appends the rendered
 * components sequentially.
 */
public fun LocalizableComponent.prepend(prefix: LocalizableComponent): LocalizableComponent {
    if (prefix is LocalizedText && this is LocalizedText) {
        return prefix.concat(this)
    }
    val body = this
    return LocalizableComponent { locale ->
        Component.empty()
            .append(prefix.toComponent(locale))
            .append(body.toComponent(locale))
    }
}

/** Renders this component for [locale] and strips all formatting to plain text. */
public fun LocalizableComponent.toPlainText(locale: Locale = Locale.ROOT): String {
    return PlainTextComponentSerializer.plainText().serialize(toComponent(locale))
}
