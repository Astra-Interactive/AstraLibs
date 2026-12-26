package ru.astrainteractive.astralibs.buildlogic

data class MinecraftVersion(
    val id: String,
    val server: String,
    val mappings: String?,
    val neoforge: String,
    val forge: String?,
    val eventbus: String?
)
