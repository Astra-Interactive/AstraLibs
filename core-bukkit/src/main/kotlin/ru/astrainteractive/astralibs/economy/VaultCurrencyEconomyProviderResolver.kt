package ru.astrainteractive.astralibs.economy

import net.milkbowl.vault.economy.Economy
import org.bukkit.plugin.java.JavaPlugin
import ru.astrainteractive.astralibs.server.plugin.PluginStatusProvider
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/**
 * [CurrencyEconomyProviderResolver] backed by Vault service registrations, falling back to EssentialsX
 * for the default provider when no Vault economy is registered.
 */
public class VaultCurrencyEconomyProviderResolver(
    private val plugin: JavaPlugin,
    private val pluginStatusProvider: PluginStatusProvider,
    private val logger: Logger = StubLogger
) : CurrencyEconomyProviderResolver {
    override fun findByCurrencyId(currencyId: CurrencyId): EconomyFacade? {
        if (currencyId.value.isBlank()) {
            logger.warn { "#findByCurrencyId received blank currency id" }
            return null
        }
        if (!pluginStatusProvider.isPluginEnabled(VAULT_PLUGIN_NAME)) {
            return null
        }
        val provider = runCatching {
            plugin.server.servicesManager
                .getRegistrations(Economy::class.java)
                .mapNotNull { registration -> registration.provider }
                .firstOrNull { economy -> economy.currencyNameSingular() == currencyId.value }
        }.getOrElse { t ->
            logger.error(t) { "#findByCurrencyId failed to resolve Vault economy for '${currencyId.value}'" }
            return null
        }
        if (provider == null) {
            logger.warn { "#findByCurrencyId could not find economy provider for currency '${currencyId.value}'" }
            return null
        }
        return VaultEconomyFacade(provider)
    }

    override fun findDefault(): EconomyFacade? {
        if (pluginStatusProvider.isPluginEnabled(VAULT_PLUGIN_NAME)) {
            val vaultFacade = runCatching { VaultEconomyFacade(plugin) }.getOrNull()
            if (vaultFacade != null) return vaultFacade
        }
        if (pluginStatusProvider.isPluginEnabled(ESSENTIALS_PLUGIN_NAME)) {
            return EssentialsEconomyFacade
        }
        return null
    }

    private companion object {
        const val VAULT_PLUGIN_NAME = "Vault"
        const val ESSENTIALS_PLUGIN_NAME = "Essentials"
    }
}
