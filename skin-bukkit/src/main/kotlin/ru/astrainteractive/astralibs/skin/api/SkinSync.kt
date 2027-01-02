package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.lifecycle.Lifecycle

public interface SkinSync {
    public fun bind(consumer: SkinUpdateConsumer): Lifecycle

    public object Empty : SkinSync {
        override fun bind(consumer: SkinUpdateConsumer): Lifecycle = Lifecycle.Empty
    }
}
