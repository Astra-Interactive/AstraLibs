package ru.astrainteractive.astralibs.skin.decorator

import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class LazyPluginSkinSource(
    private val pluginName: String,
    private val isPluginEnabled: () -> Boolean = {
        Bukkit.getPluginManager().isPluginEnabled(pluginName)
    },
    private val provider: () -> SkinSource
) : SkinSource {
    private val delegate: SkinSource by lazy(provider)

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        if (!isPluginEnabled()) return Result.success(null)
        return delegate.loadSkin(owner)
    }
}
