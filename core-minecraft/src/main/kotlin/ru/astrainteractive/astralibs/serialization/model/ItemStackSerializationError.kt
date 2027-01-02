package ru.astrainteractive.astralibs.serialization.model

public sealed class ItemStackSerializationError(
    message: String,
    cause: Throwable?
) : Exception(message, cause)

public class ServerUnavailableError : ItemStackSerializationError(
    message = "Minecraft server is not running",
    cause = null
)

public class ItemStackEncodeError(
    cause: Throwable
) : ItemStackSerializationError(
    message = "Could not encode ItemStack to SNBT",
    cause = cause
)

public class ItemStackDecodeError(
    message: String,
    cause: Throwable?
) : ItemStackSerializationError(message, cause)
