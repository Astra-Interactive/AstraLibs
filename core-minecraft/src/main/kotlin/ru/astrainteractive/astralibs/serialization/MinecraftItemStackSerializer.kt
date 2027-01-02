package ru.astrainteractive.astralibs.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.TagParser
import net.minecraft.world.item.ItemStack
import ru.astrainteractive.astralibs.server.util.MinecraftUtil

/** [KSerializer] for Mojang [ItemStack] backed by SNBT serialization. */
public object MinecraftItemStackSerializer : KSerializer<ItemStack> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "MinecraftItemStack",
        kind = PrimitiveKind.STRING
    )

    private fun requireRegistryAccess(): HolderLookup.Provider {
        return MinecraftUtil.serverOrNull?.registryAccess() ?: error("Server is not running")
    }

    /**
     * Encodes [itemStack] into an SNBT string using the running server's registry access.
     *
     * @throws IllegalStateException if no server is currently registered in [MinecraftUtil]
     */
    public fun encodeToString(itemStack: ItemStack): String {
        return itemStack.save(requireRegistryAccess()).toString()
    }

    /** Decodes an SNBT string produced by [encodeToString] into an [ItemStack]. */
    public fun decodeFromString(raw: String): Result<ItemStack> {
        val registryAccess = MinecraftUtil.serverOrNull?.registryAccess()
            ?: return Result.failure(IllegalStateException("Server is not running"))
        val parsed = runCatching {
            val parsedTag = TagParser.parseTag(raw)
            val nbt = CompoundTag().apply { merge(parsedTag) }
            ItemStack.parse(registryAccess, nbt).orElse(null)
        }.getOrElse { t -> return Result.failure(t) }
        return parsed?.let(Result.Companion::success)
            ?: Result.failure(IllegalArgumentException("Could not parse ItemStack from SNBT"))
    }

    override fun serialize(encoder: Encoder, value: ItemStack) {
        encoder.encodeString(encodeToString(value))
    }

    override fun deserialize(decoder: Decoder): ItemStack {
        return decodeFromString(decoder.decodeString()).getOrThrow()
    }
}
