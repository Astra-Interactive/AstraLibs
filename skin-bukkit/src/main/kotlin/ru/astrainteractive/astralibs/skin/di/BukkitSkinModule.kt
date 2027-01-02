package ru.astrainteractive.astralibs.skin.di

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.MenuSkinBinder
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.PluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.SkinCache
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinErrorLogger
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.api.SkinSlotPatcher
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.codec.SkinFileCodec
import ru.astrainteractive.astralibs.skin.decorator.CompositeSkinSource
import ru.astrainteractive.astralibs.skin.decorator.LazyPluginSkinSource
import ru.astrainteractive.astralibs.skin.file.FileSkinDiskStore
import ru.astrainteractive.astralibs.skin.loader.DefaultSkinRepository
import ru.astrainteractive.astralibs.skin.loader.SkinWorkDispatcher
import ru.astrainteractive.astralibs.skin.loader.SkinWorkQueue
import ru.astrainteractive.astralibs.skin.logging.RateLimitedSkinErrorLogger
import ru.astrainteractive.astralibs.skin.memory.InMemorySkinCache
import ru.astrainteractive.astralibs.skin.memory.SkinInterner
import ru.astrainteractive.astralibs.skin.menu.BukkitSkinSlotPatcher
import ru.astrainteractive.astralibs.skin.menu.DefaultMenuSkinBinder
import ru.astrainteractive.astralibs.skin.minecraft.BukkitOnlineSkinReader
import ru.astrainteractive.astralibs.skin.minecraft.BukkitPluginStatusProvider
import ru.astrainteractive.astralibs.skin.minecraft.MinecraftMojangSkinSource
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.pipeline.SkinLookupPipeline
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerPlayerSkinSource
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSync
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerStoredSkinSource
import ru.astrainteractive.astralibs.skin.sync.BukkitSkinSync
import ru.astrainteractive.astralibs.skin.sync.CompositeSkinSync
import ru.astrainteractive.astralibs.skin.sync.LazyPluginSkinSync
import ru.astrainteractive.astralibs.skin.util.resolveSharedSkinCacheDirectory
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import kotlin.time.Clock

public class BukkitSkinModule(
    plugin: Plugin,
    ioDispatcher: CoroutineDispatcher,
    config: SkinRepositoryConfig = SkinRepositoryConfig.Default
) {
    private val clock: Clock = Clock.System
    private val pluginStatusProvider: PluginStatusProvider = BukkitPluginStatusProvider()
    private val onlineSkinReader: OnlineSkinReader = BukkitOnlineSkinReader()
    private val slotPatcher: SkinSlotPatcher = BukkitSkinSlotPatcher()
    private val interner: SkinInterner = SkinInterner()
    private val cache: SkinCache = InMemorySkinCache(config = config, interner = interner)
    private val errorLogger: SkinErrorLogger = RateLimitedSkinErrorLogger(
        interval = config.errorLogInterval,
        clock = clock,
        logger = JUtiltLogger("AstraLibs-SkinRepository")
    )
    private val codec: SkinFileCodec = SkinFileCodec()
    private val diskStore: SkinDiskStore = FileSkinDiskStore(
        directory = resolveSharedSkinCacheDirectory(plugin),
        codec = codec,
        errorLogger = errorLogger
    )
    private val fastSource: SkinSource = LazyPluginSkinSource(
        pluginName = SKINS_RESTORER_PLUGIN,
        pluginStatusProvider = pluginStatusProvider,
        delegate = lazy(::SkinsRestorerStoredSkinSource)
    )
    private val networkSource: SkinSource = CompositeSkinSource(
        listOf(
            LazyPluginSkinSource(
                pluginName = SKINS_RESTORER_PLUGIN,
                pluginStatusProvider = pluginStatusProvider,
                delegate = lazy(::SkinsRestorerPlayerSkinSource)
            ),
            MinecraftMojangSkinSource()
        )
    )
    private val skinSync: SkinSync = CompositeSkinSync(
        listOf(
            BukkitSkinSync(plugin = plugin, onlineSkinReader = onlineSkinReader),
            LazyPluginSkinSync(
                pluginName = SKINS_RESTORER_PLUGIN,
                pluginStatusProvider = pluginStatusProvider,
                delegate = lazy { SkinsRestorerSkinSync(plugin = plugin) }
            )
        )
    )
    private val pipeline: SkinLookupPipeline = SkinLookupPipeline(
        fastSource = fastSource,
        networkSource = networkSource,
        onlineSkinReader = onlineSkinReader,
        diskStore = diskStore,
        cache = cache,
        config = config,
        clock = clock,
        errorLogger = errorLogger
    )
    private val queue: SkinWorkQueue = SkinWorkQueue()
    private val revision: MutableStateFlow<Long> = MutableStateFlow(0L)
    private val dispatcher: SkinWorkDispatcher = SkinWorkDispatcher(
        ioDispatcher = ioDispatcher,
        config = config,
        cache = cache,
        queue = queue,
        pipeline = pipeline,
        clock = clock,
        revision = revision
    )

    public val skinRepository: SkinRepository = DefaultSkinRepository(
        cache = cache,
        queue = queue,
        dispatcher = dispatcher,
        pipeline = pipeline,
        skinSync = skinSync,
        diskStore = diskStore,
        config = config,
        clock = clock,
        revisionFlow = revision
    )

    public val menuSkinBinderFactory: MenuSkinBinder.Factory = MenuSkinBinder.Factory {
        DefaultMenuSkinBinder(skinRepository = skinRepository, slotPatcher = slotPatcher)
    }

    public val lifecycle: Lifecycle = skinRepository.lifecycle

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
