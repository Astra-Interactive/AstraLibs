package ru.astrainteractive.astralibs.menu.slot

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import java.util.Locale

/** Serializable button appearance config (material name and optional custom model data). */
@Serializable
public data class MenuButtonConfig(
    @SerialName("material")
    val material: String,
    @SerialName("custom_model_data")
    val customModelData: Int = 0
)

/**
 * Resolves [MenuButtonConfig.material] (falling back to [fallback]) and builds an [ItemStack],
 * applying [MenuButtonConfig.customModelData] when non-zero.
 */
public fun MenuButtonConfig.toItemStack(fallback: Material = Material.PAPER): ItemStack {
    val resolvedMaterial = Material.matchMaterial(material)
        ?: Material.getMaterial(material.uppercase(Locale.ROOT))
        ?: fallback
    val itemStack = ItemStack(resolvedMaterial)
    if (customModelData != 0) {
        itemStack.editMeta { meta ->
            meta.setCustomModelData(customModelData)
        }
    }
    return itemStack
}
