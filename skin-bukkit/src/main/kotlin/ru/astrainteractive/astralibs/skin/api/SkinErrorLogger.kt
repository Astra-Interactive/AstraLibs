package ru.astrainteractive.astralibs.skin.api

internal fun interface SkinErrorLogger {
    fun log(t: Throwable, context: String)
}
