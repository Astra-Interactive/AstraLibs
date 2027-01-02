package ru.astrainteractive.astralibs.server.bridge

import ru.astrainteractive.astralibs.localization.component.LocalizableComponent
import ru.astrainteractive.astralibs.server.sendMessage

/** Sends [message] to every currently online player, rendered in each player's locale. */
public fun PlatformServer.broadcast(message: LocalizableComponent) {
    getOnlinePlayers().sendMessage(message)
}
