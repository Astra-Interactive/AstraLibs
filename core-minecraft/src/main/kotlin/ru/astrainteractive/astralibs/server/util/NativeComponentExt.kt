package ru.astrainteractive.astralibs.server.util

import com.mojang.serialization.JsonOps
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.kyori.adventure.text.serializer.json.JSONOptions
import net.minecraft.SharedConstants
import net.minecraft.core.HolderLookup
import net.minecraft.core.RegistryAccess
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import ru.astrainteractive.astralibs.localization.markup.KyoriComponentSerializer
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger

private val logger = JUtiltLogger("NativeComponentExt")

private val gameVersionSerializer: GsonComponentSerializer by lazy {
    GsonComponentSerializer.builder()
        .options(JSONOptions.byDataVersion().at(SharedConstants.WORLD_VERSION))
        .build()
}

/**
 * Registries a component may resolve entries against.
 *
 * Falls back to [RegistryAccess.EMPTY] before a server exists: text and formatting survive, only the
 * parts that look up registry entries degrade.
 */
private fun registryProvider(): HolderLookup.Provider {
    return MinecraftUtil.serverOrNull
        ?.registryAccess()
        ?: RegistryAccess.EMPTY
}

/**
 * Converts this Adventure [net.kyori.adventure.text.Component] to a vanilla [Component] via JSON.
 * Returns [Component.empty] when the JSON round-trip produces an unparseable result.
 *
 * @see [toKyori]
 */
public fun net.kyori.adventure.text.Component.toNative(): Component {
    val operations = registryProvider().createSerializationContext(JsonOps.INSTANCE)

    return ComponentSerialization.CODEC
        .parse(operations, gameVersionSerializer.serializeToTree(this))
        .resultOrPartial { message -> logger.error { "#toNative $message" } }
        .orElseGet(Component::empty)
}

/**
 * Converts this vanilla [Component] to an Adventure [net.kyori.adventure.text.Component] via JSON.
 *
 * @see [toNative]
 */
public fun Component.toKyori(): net.kyori.adventure.text.Component {
    val operations = registryProvider().createSerializationContext(JsonOps.INSTANCE)
    val json = ComponentSerialization.CODEC.encodeStart(operations, this).orThrow

    return gameVersionSerializer.deserializeFromTree(json)
}

public fun net.kyori.adventure.text.Component.toPlain(): String {
    return KyoriComponentSerializer.Plain.serializer.serialize(this)
}

public fun Component.toPlain(): String {
    return toKyori().toPlain()
}
