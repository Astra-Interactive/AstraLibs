package ru.astrainteractive.astralibs.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.ItemStack
import ru.astrainteractive.astralibs.serialization.model.BukkitItemStackDecodeError
import ru.astrainteractive.astralibs.serialization.model.BukkitItemStackEncodeError

/** [KSerializer] for Bukkit [ItemStack] backed by [YamlConfiguration]. */
public object BukkitItemStackSerializer : KSerializer<ItemStack> {
    private const val ITEM_KEY = "item"

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "BukkitItemStack",
        kind = PrimitiveKind.STRING
    )

    /** Encodes [itemStack] into a YAML string via [YamlConfiguration]. */
    public fun encodeToString(itemStack: ItemStack): Result<String> {
        return runCatching {
            val config = YamlConfiguration()
            config.set(ITEM_KEY, itemStack)
            config.saveToString()
        }.fold(
            onSuccess = Result.Companion::success,
            onFailure = { t -> Result.failure(BukkitItemStackEncodeError(t)) }
        )
    }

    /** Decodes a YAML string produced by [encodeToString] into an [ItemStack]. */
    public fun decodeFromString(raw: String): Result<ItemStack> {
        val item = runCatching {
            val config = YamlConfiguration()
            config.loadFromString(raw)
            config.getItemStack(ITEM_KEY)
        }.getOrElse { t ->
            return Result.failure(BukkitItemStackDecodeError("Could not decode Bukkit ItemStack from YAML", t))
        }
        return item?.let(Result.Companion::success)
            ?: Result.failure(BukkitItemStackDecodeError("Missing '$ITEM_KEY' entry in serialized ItemStack", null))
    }

    override fun serialize(encoder: Encoder, value: ItemStack) {
        val encoded = encodeToString(value).getOrElse { t ->
            throw SerializationException(t.message ?: "Could not encode Bukkit ItemStack", t)
        }
        encoder.encodeString(encoded)
    }

    override fun deserialize(decoder: Decoder): ItemStack {
        return decodeFromString(decoder.decodeString()).getOrElse { t ->
            throw SerializationException(t.message ?: "Could not decode Bukkit ItemStack", t)
        }
    }
}
