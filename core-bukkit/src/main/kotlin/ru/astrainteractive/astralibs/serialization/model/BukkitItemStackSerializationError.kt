package ru.astrainteractive.astralibs.serialization.model

public sealed class BukkitItemStackSerializationError(
    message: String,
    cause: Throwable?
) : Exception(message, cause)

public class BukkitItemStackEncodeError(
    cause: Throwable
) : BukkitItemStackSerializationError(
    message = "Could not encode Bukkit ItemStack to YAML",
    cause = cause
)

public class BukkitItemStackDecodeError(
    message: String,
    cause: Throwable?
) : BukkitItemStackSerializationError(message, cause)
