package ru.astrainteractive.astralibs.menu.slot

import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

public class DefaultMenuButtonItemResolver(
    private val customProviders: List<CustomItemProvider> = emptyList(),
    private val fallbackMaterial: Material = Material.PAPER,
    private val logger: Logger = StubLogger
) : MenuButtonItemResolver {
    override fun resolve(config: MenuButtonConfig): ItemStack = when (config) {
        is MenuButtonConfig.Vanilla -> config.toItemStack(
            fallback = fallbackMaterial,
            logger = logger
        )
        is MenuButtonConfig.Custom -> resolveCustom(config)
    }

    private fun resolveCustom(config: MenuButtonConfig.Custom): ItemStack {
        val provider = customProviders.firstOrNull { candidate ->
            candidate.providerId.equals(config.provider, ignoreCase = true)
        }
        if (provider == null) {
            logger.warn {
                "#resolve custom item provider '${config.provider}' not registered for item '${config.id}'"
            }
            return resolveFallback(config)
        }
        val itemResult = runCatching { provider.findItem(config.id) }
        return itemResult.fold(
            onSuccess = { item ->
                if (item != null) {
                    item
                } else {
                    logger.warn {
                        "#resolve custom item '${config.id}' not found in provider '${config.provider}'"
                    }
                    resolveFallback(config)
                }
            },
            onFailure = { t ->
                logger.error(t) {
                    "#resolve failed to resolve custom item '${config.id}' from provider '${config.provider}'"
                }
                resolveFallback(config)
            }
        )
    }

    private fun resolveFallback(config: MenuButtonConfig.Custom): ItemStack {
        return config.fallback?.toItemStack(
            fallback = fallbackMaterial,
            logger = logger
        ) ?: ItemStack(fallbackMaterial)
    }
}
