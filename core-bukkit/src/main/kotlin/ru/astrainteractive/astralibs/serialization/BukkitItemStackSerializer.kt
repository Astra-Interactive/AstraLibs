package ru.astrainteractive.astralibs.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.ItemStack

/** [KSerializer] for Bukkit [ItemStack] backed by [YamlConfiguration]. */
public object BukkitItemStackSerializer : KSerializer<ItemStack> {
    private const val ITEM_KEY = "item"

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "BukkitItemStack",
        kind = PrimitiveKind.STRING
    )

    /** Encodes [itemStack] into a YAML string via [YamlConfiguration]. */
    public fun encodeToString(itemStack: ItemStack): String {
        val config = YamlConfiguration()
        config.set(ITEM_KEY, itemStack)
        return config.saveToString()
    }

    /** Decodes a YAML string produced by [encodeToString] into an [ItemStack]. */
    public fun decodeFromString(raw: String): Result<ItemStack> {
        val item = runCatching {
            val config = YamlConfiguration()
            config.loadFromString(raw)
            config.getItemStack(ITEM_KEY)
        }.getOrElse { t -> return Result.failure(t) }
        return item?.let(Result.Companion::success)
            ?: Result.failure(IllegalArgumentException("Missing '$ITEM_KEY' entry in serialized ItemStack"))
    }

    override fun serialize(encoder: Encoder, value: ItemStack) {
        encoder.encodeString(encodeToString(value))
    }

    override fun deserialize(decoder: Decoder): ItemStack {
        return decodeFromString(decoder.decodeString()).getOrThrow()
    }
}
