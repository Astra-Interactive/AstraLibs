package ru.astrainteractive.astralibs.skin.util

import java.util.UUID

private const val MOJANG_ACCOUNT_VERSION = 4

internal fun UUID.isMojangAccount(): Boolean {
    return version() == MOJANG_ACCOUNT_VERSION
}
