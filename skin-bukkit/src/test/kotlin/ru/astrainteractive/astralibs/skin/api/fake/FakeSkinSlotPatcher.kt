package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.api.SkinSlotPatcher
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeSkinSlotPatcher(
    private var patchResult: Boolean = true
) : SkinSlotPatcher {
    private val _patches = CopyOnWriteArrayList<RecordedPatch>()

    val patches: List<RecordedPatch>
        get() = _patches.toList()

    fun setPatchResult(result: Boolean) {
        patchResult = result
    }

    fun clearRecorded() {
        _patches.clear()
    }

    override fun patch(menu: Menu, slotIndex: Int, uuid: UUID, skin: PlayerSkin): Boolean {
        _patches.add(RecordedPatch(slotIndex = slotIndex, uuid = uuid, skin = skin))
        return patchResult
    }

    data class RecordedPatch(
        val slotIndex: Int,
        val uuid: UUID,
        val skin: PlayerSkin
    )
}
