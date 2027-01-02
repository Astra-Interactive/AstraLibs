package ru.astrainteractive.astralibs.skin.repository

import kotlinx.coroutines.CoroutineDispatcher
import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.decorator.CompositeSkinSource
import ru.astrainteractive.astralibs.skin.minecraft.BukkitOnlineSkinReader
import ru.astrainteractive.astralibs.skin.minecraft.MinecraftMojangSkinSource
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerPlayerSkinSource
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerStoredSkinSource
import ru.astrainteractive.astralibs.skin.storage.FileSkinDiskStore
import ru.astrainteractive.astralibs.skin.storage.resolveSharedSkinCacheDirectory
import ru.astrainteractive.astralibs.skin.sync.BukkitSkinSync

public fun createBukkitSkinRepository(
    plugin: Plugin,
    ioDispatcher: CoroutineDispatcher,
    config: SkinRepositoryConfig = SkinRepositoryConfig()
): SkinRepository {
    val onlineSkinReader = BukkitOnlineSkinReader()
    val diskStore = FileSkinDiskStore(resolveSharedSkinCacheDirectory(plugin))
    val fastSource = SkinsRestorerStoredSkinSource()
    val networkSource = CompositeSkinSource(
        listOf(
            SkinsRestorerPlayerSkinSource(),
            MinecraftMojangSkinSource()
        )
    )
    var repositoryRef: SkinRepository? = null
    val syncLifecycle: Lifecycle = BukkitSkinSync(
        plugin = plugin,
        onlineSkinReader = onlineSkinReader,
        onSkinUpdated = { uuid, skin -> repositoryRef?.put(uuid, skin) }
    )
    val repository = DefaultSkinRepository(
        fastSource = fastSource,
        networkSource = networkSource,
        onlineSkinReader = onlineSkinReader,
        diskStore = diskStore,
        ioDispatcher = ioDispatcher,
        syncLifecycle = syncLifecycle,
        config = config
    )
    repositoryRef = repository
    return repository
}
