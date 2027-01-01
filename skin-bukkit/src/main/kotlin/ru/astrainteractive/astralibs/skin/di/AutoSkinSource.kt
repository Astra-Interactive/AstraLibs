package ru.astrainteractive.astralibs.skin.di

import kotlinx.coroutines.CoroutineDispatcher
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSource
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import java.util.concurrent.ConcurrentHashMap
import kotlin.Result.Companion.success
import kotlin.reflect.KClass

public class AutoSkinSource(
    private val ioDispatcher: CoroutineDispatcher
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-AutoSkinSource") {
    private val skinsRestorerSkinSource by lazy { SkinsRestorerSkinSource(ioDispatcher) }

    private val loggedErrorTypes = ConcurrentHashMap.newKeySet<KClass<out Throwable>>()

    private fun findEnabledSource(): SkinSource? {
        if (Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")) return skinsRestorerSkinSource
        return null
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        val source = findEnabledSource() ?: return success(null)
        return source.loadSkin(owner).onFailure { t ->
            if (!loggedErrorTypes.add(t::class)) return@onFailure
            error(t) { "#loadSkin skin of ${owner.name} was not loaded" }
        }
    }
}
