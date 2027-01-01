package ru.astrainteractive.astralibs.skin.decorator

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
import java.util.concurrent.ConcurrentHashMap
import kotlin.Result.Companion.success
import kotlin.reflect.KClass

public class AutoSkinSource(
    private val dispatcher: CoroutineDispatcher
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-AutoSkinSource") {
    private val skinsRestorerSkinSource by lazy { SkinsRestorerSkinSource() }

    private val minecraftSkinSource = MinecraftSkinSource()

    private val loggedErrorTypes = ConcurrentHashMap.newKeySet<KClass<out Throwable>>()

    private fun findEnabledSources(): List<SkinSource> {
        return buildList {
            if (Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")) add(skinsRestorerSkinSource)
            add(minecraftSkinSource)
        }
    }

    private suspend fun findSkin(source: SkinSource, owner: SkinOwner): PlayerSkin? {
        return source.loadSkin(owner)
            .onFailure { t ->
                if (!loggedErrorTypes.add(t::class)) return@onFailure
                error(t) { "#findSkin skin of ${owner.name} was not loaded" }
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
