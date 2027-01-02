package ru.astrainteractive.astralibs.menu.slot

import net.kyori.adventure.text.Component

public fun interface LoadingTitleProvider {
    public fun provide(): Component
}
