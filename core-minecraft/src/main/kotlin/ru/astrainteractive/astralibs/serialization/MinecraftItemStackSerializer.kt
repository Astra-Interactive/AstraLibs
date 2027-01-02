package ru.astrainteractive.astralibs.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.TagParser
import net.minecraft.world.item.ItemStack
import ru.astrainteractive.astralibs.serialization.model.ItemStackDecodeError
import ru.astrainteractive.astralibs.serialization.model.ItemStackEncodeError
import ru.astrainteractive.astralibs.serialization.model.ServerUnavailableError
import ru.astrainteractive.astralibs.server.util.MinecraftUtil

/** [KSerializer] for Mojang [ItemStack] backed by SNBT serialization. */
public object MinecraftItemStackSerializer : KSerializer<ItemStack> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "MinecraftItemStack",
        kind = PrimitiveKind.STRING
    )

    /** Encodes [itemStack] into an SNBT string using the running server's registry access. */
    public fun encodeToString(itemStack: ItemStack): Result<String> {
        val registryAccess = MinecraftUtil.serverOrNull?.registryAccess()
            ?: return Result.failure(ServerUnavailableError())
        return runCatching { itemStack.save(registryAccess).toString() }
            .fold(
                onSuccess = Result.Companion::success,
                onFailure = { t -> Result.failure(ItemStackEncodeError(t)) }
            )
    }

    /** Decodes an SNBT string produced by [encodeToString] into an [ItemStack]. */
    public fun decodeFromString(raw: String): Result<ItemStack> {
        val registryAccess = MinecraftUtil.serverOrNull?.registryAccess()
            ?: return Result.failure(ServerUnavailableError())
        val parsed = runCatching {
            val parsedTag = TagParser.parseTag(raw)
            val nbt = CompoundTag().apply { merge(parsedTag) }
            ItemStack.parse(registryAccess, nbt).orElse(null)
        }.getOrElse { t ->
            return Result.failure(ItemStackDecodeError("Could not decode ItemStack from SNBT", t))
        }
        return parsed?.let(Result.Companion::success)
            ?: Result.failure(ItemStackDecodeError("Could not parse ItemStack from SNBT", null))
    }

    override fun serialize(encoder: Encoder, value: ItemStack) {
        val encoded = encodeToString(value).getOrElse { t ->
            throw SerializationException(t.message ?: "Could not encode ItemStack", t)
        }
        encoder.encodeString(encoded)
    }

    override fun deserialize(decoder: Decoder): ItemStack {
        return decodeFromString(decoder.decodeString()).getOrElse { t ->
            throw SerializationException(t.message ?: "Could not decode ItemStack", t)
        }
    }
}
