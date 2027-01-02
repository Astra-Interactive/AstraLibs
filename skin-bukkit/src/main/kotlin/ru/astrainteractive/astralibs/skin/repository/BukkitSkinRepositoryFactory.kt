package ru.astrainteractive.astralibs.skin.repository

import kotlinx.coroutines.CoroutineDispatcher
import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.decorator.CompositeSkinSource
import ru.astrainteractive.astralibs.skin.decorator.LazyPluginSkinSource
import ru.astrainteractive.astralibs.skin.minecraft.BukkitOnlineSkinReader
import ru.astrainteractive.astralibs.skin.minecraft.MinecraftMojangSkinSource
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerPlayerSkinSource
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSync
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerStoredSkinSource
import ru.astrainteractive.astralibs.skin.storage.FileSkinDiskStore
import ru.astrainteractive.astralibs.skin.storage.resolveSharedSkinCacheDirectory
import ru.astrainteractive.astralibs.skin.sync.BukkitSkinSync
import ru.astrainteractive.astralibs.skin.sync.CompositeSkinSync
import ru.astrainteractive.astralibs.skin.sync.LazyPluginSkinSync

public class BukkitSkinRepositoryFactory(
    private val plugin: Plugin,
    private val ioDispatcher: CoroutineDispatcher
) : SkinRepository.Factory {
    override fun create(config: SkinRepositoryConfig): SkinRepository {
        val onlineSkinReader = BukkitOnlineSkinReader()
        val diskStore = FileSkinDiskStore(resolveSharedSkinCacheDirectory(plugin))
        val fastSource = LazyPluginSkinSource(SKINS_RESTORER_PLUGIN) {
            SkinsRestorerStoredSkinSource()
        }
        val networkSource = CompositeSkinSource(
            listOf(
                LazyPluginSkinSource(SKINS_RESTORER_PLUGIN) {
                    SkinsRestorerPlayerSkinSource()
                },
                MinecraftMojangSkinSource()
            )
        )
        val skinSync = CompositeSkinSync(
            listOf(
                BukkitSkinSync(plugin = plugin, onlineSkinReader = onlineSkinReader),
                LazyPluginSkinSync(SKINS_RESTORER_PLUGIN) {
                    SkinsRestorerSkinSync(plugin = plugin)
                }
            )
        )
        return DefaultSkinRepository(
            fastSource = fastSource,
            networkSource = networkSource,
            onlineSkinReader = onlineSkinReader,
            diskStore = diskStore,
            ioDispatcher = ioDispatcher,
            skinSync = skinSync,
            config = config
        )
    }

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
