package ru.astrainteractive.astralibs.skin.decorator

import ru.astrainteractive.astralibs.skin.api.PluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class LazyPluginSkinSource(
    private val pluginName: String,
    private val pluginStatusProvider: PluginStatusProvider,
    private val delegate: Lazy<SkinSource>
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        if (!pluginStatusProvider.isPluginEnabled(pluginName)) return Result.success(null)
        return delegate.value.loadSkin(owner)
    }
}
