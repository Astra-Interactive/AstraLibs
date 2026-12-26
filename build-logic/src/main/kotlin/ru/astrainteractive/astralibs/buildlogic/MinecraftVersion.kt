package ru.astrainteractive.astralibs.buildlogic

data class MinecraftVersion(
    val id: String,
    val java: String,
    val server: String,
    val mappings: String?,
    val fabric: String,
    val neoforge: String,
    val forge: String?,
    val eventbus: String?
)
