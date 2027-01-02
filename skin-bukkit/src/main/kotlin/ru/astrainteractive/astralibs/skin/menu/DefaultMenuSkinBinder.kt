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
    private data class SlotBinding(
        val slotIndex: Int,
        val owner: SkinOwner,
        val appliedSkin: PlayerSkin?
    )

    private val stateLock = Any()
    private val isAttached = AtomicBoolean(false)
    private val boundSlots = LinkedHashMap<Int, SkinOwner>()
    private val appliedSkins = HashMap<Int, PlayerSkin?>()
    private val renderedSkins = HashMap<UUID, PlayerSkin?>()

    override fun findCached(uuid: UUID): PlayerSkin? {
        val skin = skinRepository.findCached(uuid)
        synchronized(stateLock) {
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
        val ownersToRequest = synchronized(stateLock) {
            boundSlots.clear()
            appliedSkins.clear()
            for ((slotIndex, owner) in headSlots) {
                boundSlots[slotIndex] = owner
                val appliedSkin = if (renderedSkins.containsKey(owner.uuid)) {
                    renderedSkins[owner.uuid]
                } else {
                    skinRepository.findCached(owner.uuid)
                }
                appliedSkins[slotIndex] = appliedSkin
            }
            renderedSkins.clear()
            boundSlots.values.toList()
        }
        patchUpdatedSlots(menu)
        skinRepository.request(this, ownersToRequest)
    }

    override fun clear() {
        synchronized(stateLock) {
            boundSlots.clear()
            appliedSkins.clear()
            renderedSkins.clear()
        }
        skinRepository.cancelRequest(this)
    }

    private fun patchUpdatedSlots(menu: Menu) {
        val snapshot = synchronized(stateLock) {
            boundSlots.entries.map { entry ->
                SlotBinding(
                    slotIndex = entry.key,
                    owner = entry.value,
                    appliedSkin = appliedSkins[entry.key]
                )
            }
        }
        for (binding in snapshot) {
            val cachedSkin = skinRepository.findCached(binding.owner.uuid) ?: continue
            if (cachedSkin == binding.appliedSkin) continue
            val patched = slotPatcher.patch(menu, binding.slotIndex, binding.owner.uuid, cachedSkin)
            if (patched) {
                synchronized(stateLock) {
                    if (boundSlots[binding.slotIndex] == binding.owner) {
                        appliedSkins[binding.slotIndex] = cachedSkin
                    }
                }
            }
        }
    }
}
