package ru.astrainteractive.astralibs.skin.di

import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.cache4k.CachingSkinSource
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSource
import ru.astrainteractive.klibs.mikro.core.dispatchers.KotlinDispatchers
import kotlin.Result.Companion.success

public class SkinModule(dispatchers: KotlinDispatchers) {
    public val skinSource: SkinSource = if (Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")) {
        CachingSkinSource(SkinsRestorerSkinSource(dispatchers.IO.limitedParallelism(LOOKUP_PARALLELISM)))
    } else {
        SkinSource { _, _ -> success(null) }
    }

    private companion object {
        private const val LOOKUP_PARALLELISM = 8
    }
}
