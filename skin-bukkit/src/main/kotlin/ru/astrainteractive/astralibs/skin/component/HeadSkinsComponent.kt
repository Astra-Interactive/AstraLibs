package ru.astrainteractive.astralibs.skin.component

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.astrainteractive.astralibs.coroutines.withTimings
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.HeadOwner
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.klibs.mikro.core.coroutines.CoroutineFeature
import ru.astrainteractive.klibs.mikro.core.dispatchers.KotlinDispatchers
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

public class HeadSkinsComponent(
    private val skinSource: SkinSource,
    private val dispatchers: KotlinDispatchers
) : CoroutineFeature by CoroutineFeature.Default(dispatchers.Main).withTimings() {
    private val loadedSkins = MutableStateFlow(emptyMap<UUID, PlayerSkin>())
    public val skins: StateFlow<Map<UUID, PlayerSkin>> = loadedSkins.asStateFlow()
    public val skinArrivals: Flow<Unit> = loadedSkins
        .filter(Map<UUID, PlayerSkin>::isNotEmpty)
        .transform {
            emit(Unit)
            delay(ARRIVALS_INTERVAL)
        }

    private var shownOwners = emptyList<HeadOwner>()
    private var pageJob: Job? = null

    private suspend fun showSkin(owner: HeadOwner) {
        val skin = skinSource.loadSkin(owner.uuid, owner.name).getOrNull() ?: return
        loadedSkins.update { current -> current + mapOf(owner.uuid to skin) }
    }

    public fun onHeadsShown(owners: List<HeadOwner>) {
        if (owners == shownOwners) return
        shownOwners = owners
        pageJob?.cancel()
        pageJob = launch(dispatchers.IO) {
            owners.forEach { owner -> launch { showSkin(owner) } }
        }
    }

    private companion object {
        private val ARRIVALS_INTERVAL = 250.milliseconds
    }
}
