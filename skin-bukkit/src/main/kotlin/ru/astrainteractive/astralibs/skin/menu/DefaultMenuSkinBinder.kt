package ru.astrainteractive.astralibs.skin.menu

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.api.MenuSkinBinder
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.api.SkinSlotPatcher
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

public class DefaultMenuSkinBinder(
    private val skinRepository: SkinRepository,
    private val slotPatcher: SkinSlotPatcher
) : MenuSkinBinder {
    private val isAttached = AtomicBoolean(false)
    private val state = MutableStateFlow(BinderState.Empty)

    override fun findCached(uuid: UUID): PlayerSkin? {
        val revisionBeforeLookup = skinRepository.revision.value
        val skin = skinRepository.findCached(uuid)
        state.update { current ->
            val nextRenderedSkins = buildMap {
                putAll(current.renderedSkins)
                put(uuid, skin)
            }
            current.copy(
                renderedSkins = nextRenderedSkins,
                renderStartRevision = current.renderStartRevision ?: revisionBeforeLookup
            )
        }
        return skin
    }

    override fun attach(menu: Menu) {
        if (!isAttached.compareAndSet(false, true)) return
        menu.menuScope.coroutineContext.job.invokeOnCompletion {
            skinRepository.cancelRequest(this)
        }
        menu.menuScope.launch {
            skinRepository.revision.collect {
                patchUpdatedSlots(menu)
            }
        }
    }

    override fun updateSlots(menu: Menu, headSlots: Map<Int, SkinOwner>) {
        val nextBoundSlots = headSlots.toMap()
        val renderedSnapshot = state.value.renderedSkins
        val fallbackSkins = buildMap {
            nextBoundSlots.values.forEach { owner ->
                if (owner.uuid !in renderedSnapshot) {
                    put(owner.uuid, skinRepository.findCached(owner.uuid))
                }
            }
        }
        val previousState = state.getAndUpdate { current ->
            val nextAppliedSkins = buildMap {
                nextBoundSlots.forEach { (slotIndex, owner) ->
                    val appliedSkin = if (owner.uuid in current.renderedSkins) {
                        current.renderedSkins[owner.uuid]
                    } else {
                        fallbackSkins[owner.uuid]
                    }
                    put(slotIndex, appliedSkin)
                }
            }
            BinderState(
                boundSlots = nextBoundSlots,
                appliedSkins = nextAppliedSkins,
                renderedSkins = emptyMap(),
                renderStartRevision = null
            )
        }
        val startRevision = previousState.renderStartRevision
        if (startRevision != null && skinRepository.revision.value != startRevision) {
            patchUpdatedSlots(menu)
        }
        skinRepository.request(this, nextBoundSlots.values.toList())
    }

    override fun clear() {
        state.value = BinderState.Empty
        skinRepository.cancelRequest(this)
    }

    private fun patchUpdatedSlots(menu: Menu) {
        val snapshot = state.value
        if (snapshot.boundSlots.isEmpty()) return
        val pendingPatches = buildList {
            snapshot.boundSlots.forEach { (slotIndex, owner) ->
                val cachedSkin = skinRepository.findCached(owner.uuid) ?: return@forEach
                if (cachedSkin == snapshot.appliedSkins[slotIndex]) return@forEach
                add(
                    PendingPatch(
                        slotIndex = slotIndex,
                        owner = owner,
                        skin = cachedSkin
                    )
                )
            }
        }
        if (pendingPatches.isEmpty()) return

        val applied = pendingPatches.filter { patch ->
            slotPatcher.patch(
                menu = menu,
                slotIndex = patch.slotIndex,
                uuid = patch.owner.uuid,
                skin = patch.skin
            )
        }
        if (applied.isEmpty()) return

        state.update { current ->
            val nextApplied = buildMap {
                putAll(current.appliedSkins)
                applied.forEach { patch ->
                    if (current.boundSlots[patch.slotIndex] == patch.owner) {
                        put(patch.slotIndex, patch.skin)
                    }
                }
            }
            current.copy(appliedSkins = nextApplied)
        }
    }

    private data class PendingPatch(
        val slotIndex: Int,
        val owner: SkinOwner,
        val skin: PlayerSkin
    )

    private data class BinderState(
        val boundSlots: Map<Int, SkinOwner>,
        val appliedSkins: Map<Int, PlayerSkin?>,
        val renderedSkins: Map<UUID, PlayerSkin?>,
        val renderStartRevision: Long?
    ) {
        companion object {
            val Empty: BinderState = BinderState(
                boundSlots = emptyMap(),
                appliedSkins = emptyMap(),
                renderedSkins = emptyMap(),
                renderStartRevision = null
            )
        }
    }
}
