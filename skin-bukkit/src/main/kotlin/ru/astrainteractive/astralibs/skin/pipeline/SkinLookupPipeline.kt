package ru.astrainteractive.astralibs.skin.pipeline

import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinCache
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinErrorLogger
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.model.StorageStageResult
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Instant

internal class SkinLookupPipeline(
    private val fastSource: SkinSource,
    private val networkSource: SkinSource,
    private val onlineSkinReader: OnlineSkinReader,
    private val diskStore: SkinDiskStore?,
    private val cache: SkinCache,
    private val config: SkinRepositoryConfig,
    private val clock: Clock,
    private val errorLogger: SkinErrorLogger
) {
    fun findOnlineSkin(uuid: UUID): PlayerSkin? {
        return runCatching { onlineSkinReader.findOnlineSkin(uuid) }
            .onFailure { t -> errorLogger.log(t, "onlineSkinReader") }
            .getOrNull()
    }

    suspend fun executeStorageStage(owner: SkinOwner): StorageStageResult {
        val uuid = owner.uuid
        val now = clock.now()
        if (cache.isFresh(uuid, now)) return StorageStageResult.Completed(changed = false)

        val onlineSkin = findOnlineSkin(uuid)
        if (onlineSkin != null) {
            val changed = storeAndPersist(
                uuid = uuid,
                skin = onlineSkin,
                now = now,
                expectedVersion = null
            )
            return StorageStageResult.Completed(changed = changed)
        }

        val diskEntry = diskStore?.let { store ->
            runCatching { store.find(uuid) }
                .propagateCancellationException()
                .onFailure { t -> errorLogger.log(t, "diskFind") }
                .getOrNull()
        }
        val seededChanged = if (diskEntry != null) {
            val diskNow = clock.now()
            if (diskNow - diskEntry.updatedAt < config.freshTtl) {
                val changed = cache.putFromDiskIfFresher(
                    uuid = uuid,
                    cached = diskEntry,
                    now = diskNow
                )
                return StorageStageResult.Completed(changed = changed)
            }
            cache.seedStaleFromDisk(
                uuid = uuid,
                cached = diskEntry,
                now = diskNow
            )
        } else {
            false
        }

        val versionBeforeFast = cache.readEntryVersion(uuid)
        val fastResult = invokeSourceSafely(fastSource, owner)
        val fastError = fastResult.exceptionOrNull()
        if (fastError != null) {
            errorLogger.log(fastError, "fastSource")
            return StorageStageResult.NeedsNetwork(priorError = fastError, changed = seededChanged)
        }

        val fastSkin = fastResult.getOrNull()
            ?: return StorageStageResult.NeedsNetwork(priorError = null, changed = seededChanged)
        val storedChanged = storeAndPersist(
            uuid = uuid,
            skin = fastSkin,
            now = clock.now(),
            expectedVersion = versionBeforeFast
        )
        return StorageStageResult.Completed(changed = seededChanged || storedChanged)
    }

    suspend fun executeNetworkStage(owner: SkinOwner, priorError: Throwable?): Boolean {
        val uuid = owner.uuid
        val now = clock.now()
        if (cache.isFresh(uuid, now)) return false

        val onlineSkin = findOnlineSkin(uuid)
        if (onlineSkin != null) {
            return storeAndPersist(
                uuid = uuid,
                skin = onlineSkin,
                now = now,
                expectedVersion = null
            )
        }

        val versionBeforeNetwork = cache.readEntryVersion(uuid)
        val result = invokeSourceSafely(networkSource, owner)
        val completedAt = clock.now()
        if (result.isFailure) {
            val t = result.exceptionOrNull()
            if (t != null) errorLogger.log(t, "networkSource")
            cache.recordNegative(
                uuid = uuid,
                now = completedAt,
                ttl = config.errorTtl
            )
            return false
        }

        val skin = result.getOrNull()
        if (skin == null) {
            val ttl = if (priorError != null) config.errorTtl else config.missTtl
            cache.recordNegative(
                uuid = uuid,
                now = completedAt,
                ttl = ttl
            )
            return false
        }

        return storeAndPersist(
            uuid = uuid,
            skin = skin,
            now = completedAt,
            expectedVersion = versionBeforeNetwork
        )
    }

    suspend fun persistToDisk(
        uuid: UUID,
        skin: PlayerSkin,
        updatedAt: Instant,
        expectedPersistedAt: Instant?
    ) {
        val store = diskStore ?: return
        val entry = CachedSkin(skin = skin, updatedAt = updatedAt)
        runCatching { store.save(uuid, entry) }
            .propagateCancellationException()
            .onFailure { t ->
                cache.rollbackPersistedTimestamp(uuid, expectedPersistedAt)
                errorLogger.log(t, "diskSave")
            }
    }

    suspend fun pruneDisk() {
        val store = diskStore ?: return
        runCatching { store.prune(config.maxDiskEntries) }
            .propagateCancellationException()
            .onFailure { t -> errorLogger.log(t, "prune") }
    }

    private suspend fun storeAndPersist(
        uuid: UUID,
        skin: PlayerSkin,
        now: Instant,
        expectedVersion: Long?
    ): Boolean {
        val putResult = cache.putFresh(
            uuid = uuid,
            skin = skin,
            now = now,
            diskWriteThrottle = config.diskWriteThrottle,
            expectedVersion = expectedVersion
        )
        if (putResult.shouldPersist) {
            persistToDisk(
                uuid = uuid,
                skin = skin,
                updatedAt = now,
                expectedPersistedAt = putResult.persistedAt
            )
        }
        return putResult.changed
    }

    private suspend fun invokeSourceSafely(source: SkinSource, owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching { source.loadSkin(owner) }
            .propagateCancellationException()
            .fold(
                onSuccess = { innerResult -> innerResult },
                onFailure = Result.Companion::failure
            )
    }
}
