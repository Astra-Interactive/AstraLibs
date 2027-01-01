package ru.astrainteractive.astralibs.skin.decorator

import io.github.reactivecircus.cache4k.Cache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.minecraft.MinecraftSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSource
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import kotlin.Result.Companion.success
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

public class AutoSkinSource(
    private val dispatcher: CoroutineDispatcher,
    errorLogInterval: Duration = 5.minutes
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-AutoSkinSource") {
    private val skinsRestorerSkinSource by lazy { SkinsRestorerSkinSource() }

    private val minecraftSkinSource = MinecraftSkinSource()

    private val loggedErrorTypes = Cache.Builder<KClass<out Throwable>, Unit>()
        .expireAfterWrite(errorLogInterval)
        .build()

    private fun findEnabledSources(): List<SkinSource> {
        return buildList {
            if (Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")) add(skinsRestorerSkinSource)
            add(minecraftSkinSource)
        }
    }

    private suspend fun findSkin(source: SkinSource, owner: SkinOwner): PlayerSkin? {
        return source.loadSkin(owner)
            .onFailure { t ->
                loggedErrorTypes.get(t::class) {
                    error(t) { "#findSkin skin of ${owner.name} was not loaded" }
                }
            }
            .getOrNull()
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return withContext(dispatcher) {
            val skin = findEnabledSources().firstNotNullOfOrNull { source -> findSkin(source, owner) }
            success(skin)
        }
    }
}
