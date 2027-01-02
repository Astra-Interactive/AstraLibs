package ru.astrainteractive.astralibs.skin.memory

import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

internal class SkinInterner {
    private val pool = ConcurrentHashMap<WeakSkinKey, WeakSkinKey>()
    private val referenceQueue = ReferenceQueue<PlayerSkin>()

    fun intern(skin: PlayerSkin): PlayerSkin {
        generateSequence { referenceQueue.poll() }.forEach { stale ->
            pool.remove(stale, stale)
        }
        val probe = WeakSkinKey(referent = skin, queue = null)
        pool[probe]?.get()?.let { existing -> return existing }

        val candidate = WeakSkinKey(referent = skin, queue = referenceQueue)
        while (true) {
            val existingKey = pool.putIfAbsent(candidate, candidate) ?: return skin
            val existingSkin = existingKey.get()
            if (existingSkin != null) return existingSkin
            pool.remove(existingKey, existingKey)
        }
    }

    private class WeakSkinKey(
        referent: PlayerSkin,
        queue: ReferenceQueue<PlayerSkin>?
    ) : WeakReference<PlayerSkin>(referent, queue) {
        private val hash: Int = referent.hashCode()

        override fun hashCode(): Int = hash

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is WeakSkinKey) return false
            val left = get() ?: return false
            val right = other.get() ?: return false
            return left == right
        }
    }
}
