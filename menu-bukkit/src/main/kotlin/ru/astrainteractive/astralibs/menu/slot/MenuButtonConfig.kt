package ru.astrainteractive.astralibs.menu.slot

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger
import java.util.Locale

/** Serializable button appearance config supporting vanilla materials and custom item providers. */
@Serializable
public sealed interface MenuButtonConfig {
    @Serializable
    @SerialName("vanilla")
    public data class Vanilla(
        @SerialName("material")
        val material: String,
        @SerialName("custom_model_data")
        val customModelData: Int = 0
    ) : MenuButtonConfig

    @Serializable
    @SerialName("custom")
    public data class Custom(
        @SerialName("provider")
        val provider: String,
        @SerialName("id")
        val id: String,
        @SerialName("fallback")
        val fallback: Vanilla? = null
    ) : MenuButtonConfig
}

/**
 * Resolves [MenuButtonConfig.Vanilla.material] (falling back to [fallback]) and builds an [ItemStack],
 * applying [MenuButtonConfig.Vanilla.customModelData] when non-zero.
 */
public fun MenuButtonConfig.Vanilla.toItemStack(
    fallback: Material = Material.PAPER,
    logger: Logger = StubLogger
): ItemStack {
    val matchedMaterial = Material.matchMaterial(material)
        ?: Material.getMaterial(material.uppercase(Locale.ROOT))
    val resolvedMaterial = if (matchedMaterial != null) {
        matchedMaterial
    } else {
        logger.warn {
            "#toItemStack unknown material '$material', falling back to ${fallback.name}"
        }
        fallback
    }
    val itemStack = ItemStack(resolvedMaterial)
    if (customModelData != 0) {
        itemStack.editMeta { meta ->
            meta.setCustomModelData(customModelData)
        }
    }
    return itemStack
}
