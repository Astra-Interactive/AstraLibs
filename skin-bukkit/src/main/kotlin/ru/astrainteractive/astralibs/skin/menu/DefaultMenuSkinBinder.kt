package ru.astrainteractive.astralibs.skin.menu

import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.api.MenuSkinBinder
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.api.SkinSlotPatcher
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

public class DefaultMenuSkinBinder(
    private val skinRepository: SkinRepository,
    private val slotPatcher: SkinSlotPatcher = BukkitSkinSlotPatcher()
) : MenuSkinBinder {
    private data class PendingPatch(
        val slotIndex: Int,
        val owner: SkinOwner,
        val skin: PlayerSkin
    )

    private data class UpdateSlotsResult(
        val ownersToRequest: List<SkinOwner>,
        val revisionChangedDuringRender: Boolean
    )

    private val stateLock = Any()
    private val isAttached = AtomicBoolean(false)
    private val boundSlots = LinkedHashMap<Int, SkinOwner>()
    private val appliedSkins = HashMap<Int, PlayerSkin?>()
    private val renderedSkins = HashMap<UUID, PlayerSkin?>()
    private var renderStartRevision: Long? = null

    override fun findCached(uuid: UUID): PlayerSkin? {
        val revisionBeforeLookup = skinRepository.revision.value
        val skin = skinRepository.findCached(uuid)
        synchronized(stateLock) {
            if (renderStartRevision == null) {
                renderStartRevision = revisionBeforeLookup
            }
            renderedSkins[uuid] = skin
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
        val result = synchronized(stateLock) {
            val startRevision = renderStartRevision
            val revisionChanged = startRevision != null && skinRepository.revision.value != startRevision
            renderStartRevision = null
            boundSlots.clear()
            appliedSkins.clear()
            headSlots.forEach { (slotIndex, owner) ->
                boundSlots[slotIndex] = owner
                val appliedSkin = if (renderedSkins.containsKey(owner.uuid)) {
                    renderedSkins[owner.uuid]
                } else {
                    skinRepository.findCached(owner.uuid)
                }
                appliedSkins[slotIndex] = appliedSkin
            }
            renderedSkins.clear()
            UpdateSlotsResult(
                ownersToRequest = boundSlots.values.toList(),
                revisionChangedDuringRender = revisionChanged
            )
        }
        if (result.revisionChangedDuringRender) {
            patchUpdatedSlots(menu)
        }
        skinRepository.request(this, result.ownersToRequest)
    }

    override fun clear() {
        synchronized(stateLock) {
            renderStartRevision = null
            boundSlots.clear()
            appliedSkins.clear()
            renderedSkins.clear()
        }
        skinRepository.cancelRequest(this)
    }

    private fun patchUpdatedSlots(menu: Menu) {
        val pendingPatches = synchronized(stateLock) {
            if (boundSlots.isEmpty()) return
            var patches: MutableList<PendingPatch>? = null
            boundSlots.forEach { (slotIndex, owner) ->
                val cachedSkin = skinRepository.findCached(owner.uuid) ?: return@forEach
                if (cachedSkin == appliedSkins[slotIndex]) return@forEach
                val list = patches ?: ArrayList<PendingPatch>().also { created -> patches = created }
                list.add(PendingPatch(slotIndex = slotIndex, owner = owner, skin = cachedSkin))
            }
            patches
        } ?: return

        var applied: MutableList<PendingPatch>? = null
        pendingPatches.forEach { patch ->
            if (!slotPatcher.patch(menu, patch.slotIndex, patch.owner.uuid, patch.skin)) return@forEach
            val list = applied ?: ArrayList<PendingPatch>(pendingPatches.size).also { created -> applied = created }
            list.add(patch)
        }

        val succeeded = applied ?: return
        synchronized(stateLock) {
            succeeded.forEach { patch ->
                if (boundSlots[patch.slotIndex] == patch.owner) {
                    appliedSkins[patch.slotIndex] = patch.skin
                }
            }
        }
    }
}
