package ru.astrainteractive.astralibs.skin.pipeline

import java.util.UUID
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.storage.SkinMemoryCache
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException

internal class SkinLookupPipeline(
    private val fastSource: SkinSource,
    private val networkSource: SkinSource,
    private val onlineSkinReader: OnlineSkinReader,
    private val diskStore: SkinDiskStore?,
    private val memoryCache: SkinMemoryCache,
    private val config: SkinRepositoryConfig,
    private val clockMillis: () -> Long,
    private val errorLogger: RateLimitedErrorLogger,
    private val onSkinChanged: () -> Unit
) {
    fun findOnlineSkin(uuid: UUID): PlayerSkin? {
        return runCatching { onlineSkinReader.findOnlineSkin(uuid) }
            .onFailure { throwable -> errorLogger.log(throwable, "onlineSkinReader") }
            .getOrNull()
    }

    suspend fun executeStorageStage(owner: SkinOwner): StorageStageResult {
        val uuid = owner.uuid
        val now = clockMillis()
        if (memoryCache.isFresh(uuid, now)) return StorageStageResult.Completed

        val onlineSkin = findOnlineSkin(uuid)
        if (onlineSkin != null) {
            storeAndPersist(uuid = uuid, skin = onlineSkin, now = now)
            return StorageStageResult.Completed
        }

        if (tryResolveFromDisk(uuid)) return StorageStageResult.Completed

        val fastResult = invokeSourceSafely(fastSource, owner)
        if (fastResult.isFailure) {
            val fastError = fastResult.exceptionOrNull()
            if (fastError != null) errorLogger.log(fastError, "fastSource")
            return StorageStageResult.NeedsNetwork(priorError = fastError)
        }

        val fastSkin = fastResult.getOrNull() ?: return StorageStageResult.NeedsNetwork(priorError = null)
        storeAndPersist(uuid = uuid, skin = fastSkin, now = clockMillis())
        return StorageStageResult.Completed
    }

    suspend fun executeNetworkStage(owner: SkinOwner, priorError: Throwable?) {
        val uuid = owner.uuid
        val now = clockMillis()
        if (memoryCache.isFresh(uuid, now)) return

        val onlineSkin = findOnlineSkin(uuid)
        if (onlineSkin != null) {
            storeAndPersist(uuid = uuid, skin = onlineSkin, now = now)
            return
        }

        val result = invokeSourceSafely(networkSource, owner)
        val completedAt = clockMillis()
        if (result.isFailure) {
            val throwable = result.exceptionOrNull()
            if (throwable != null) errorLogger.log(throwable, "networkSource")
            memoryCache.recordNegative(uuid = uuid, now = completedAt, ttl = config.errorTtl)
            return
        }

        val skin = result.getOrNull()
        if (skin == null) {
            val ttl = if (priorError != null) config.errorTtl else config.missTtl
            memoryCache.recordNegative(uuid = uuid, now = completedAt, ttl = ttl)
            return
        }

        storeAndPersist(uuid = uuid, skin = skin, now = completedAt)
    }

    suspend fun persistToDisk(
        uuid: UUID,
        skin: PlayerSkin,
        updatedAtMillis: Long,
        expectedPersistTimestamp: Long
    ) {
        val store = diskStore ?: return
        val entry = CachedSkin(skin = skin, updatedAtEpochMillis = updatedAtMillis)
        runCatching { store.save(uuid, entry) }
            .propagateCancellationException()
            .onFailure { throwable ->
                memoryCache.rollbackPersistedTimestamp(uuid, expectedPersistTimestamp)
                errorLogger.log(throwable, "diskSave")
            }
    }

    suspend fun pruneDisk() {
        val store = diskStore ?: return
        runCatching { store.prune(config.maxDiskEntries) }
            .propagateCancellationException()
            .onFailure { throwable -> errorLogger.log(throwable, "prune") }
    }

    private suspend fun tryResolveFromDisk(uuid: UUID): Boolean {
        val store = diskStore ?: return false
        val cached = runCatching { store.find(uuid) }
            .propagateCancellationException()
            .onFailure { throwable -> errorLogger.log(throwable, "diskFind") }
            .getOrNull()
            ?: return false

        val diskNow = clockMillis()
        val isDiskFresh = diskNow - cached.updatedAtEpochMillis < config.freshTtl.inWholeMilliseconds
        if (isDiskFresh) {
            if (memoryCache.putFromDiskIfFresher(uuid = uuid, cached = cached, now = diskNow)) {
                onSkinChanged()
            }
            return true
        }
        if (memoryCache.seedStaleFromDisk(uuid = uuid, cached = cached, now = diskNow)) {
            onSkinChanged()
        }
        return false
    }

    private suspend fun storeAndPersist(uuid: UUID, skin: PlayerSkin, now: Long) {
        val putResult = memoryCache.putFresh(
            uuid = uuid,
            skin = skin,
            now = now,
            diskWriteThrottle = config.diskWriteThrottle
        )
        if (putResult.changed) {
            onSkinChanged()
        }
        if (!putResult.shouldPersist) return
        persistToDisk(
            uuid = uuid,
            skin = skin,
            updatedAtMillis = now,
            expectedPersistTimestamp = putResult.persistedTimestamp
        )
    }

    private suspend fun invokeSourceSafely(source: SkinSource, owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching { source.loadSkin(owner) }
            .propagateCancellationException()
            .fold(
                onSuccess = { innerResult -> innerResult },
                onFailure = { throwable -> Result.failure(throwable) }
            )
    }
}
